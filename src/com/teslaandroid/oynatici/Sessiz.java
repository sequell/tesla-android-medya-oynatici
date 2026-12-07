package com.teslaandroid.oynatici;

import android.content.Context;
import android.media.AudioFormat;
import android.media.MediaCodec;
import android.media.MediaExtractor;
import android.media.MediaFormat;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.BooleanSupplier;
import java.util.function.LongSupplier;
import java.util.function.Consumer;

/**
 * Scans a song once: its silent parts, and its loudness in frequency bands
 * over time (the Winamp-style bars of the music screen, played back in step
 * with the song; no microphone permission is needed this way).
 *
 * Silence: the file is decoded once in the background, its loudness measured in 50 ms windows, and the quiet runs
 * kept: at the start from 0.5 s, in the middle from 2 s (hidden tracks,
 * long pauses), at the end from 0.5 s. The result is remembered per file.
 *
 * A result is a flat list of ranges in ms: start, end, start, end...
 * An end of Long.MAX_VALUE means "silent until the end of the song".
 */
final class Sessiz {
  private Sessiz() {}

  static final long TO_END = Long.MAX_VALUE;
  private static final float QUIET = 0.006f;           // peak below about -44 dBFS
  private static final long WINDOW_US = 50_000;
  private static final long EDGE_MIN_MS = 500;
  private static final long MIDDLE_MIN_MS = 2000;
  private static final long LONGEST_MS = 20 * 60_000;   // longer files (DJ sets) are not scanned
  private static final long TIME_LIMIT_MS = 90_000;

  // One at a time: the Pi also plays the music while it scans.
  private static final ExecutorService POOL = Executors.newSingleThreadExecutor();
  private static final Handler MAIN = new Handler(Looper.getMainLooper());

  static final int BANDS = 16;          // bars on the screen
  static final int FRAME_MS = (int) (WINDOW_US / 1000);
  private static final int FFT = 1024;

  /**
   * One scan of a song at a time; a second caller for the same song (the
   * silence and the bars) waits for the same scan instead of queueing another.
   * Guarded by JOBS.
   */
  private static final Map<String, Job> JOBS = new HashMap<>();
  private static final long PARTIAL_EVERY_MS = 250;

  private static final class Job {
    final VideoStore.Video v;
    final List<Consumer<long[]>> silence = new ArrayList<>();
    final List<Consumer<byte[]>> bars = new ArrayList<>();
    final List<BooleanSupplier> wanted = new ArrayList<>();
    final List<LongSupplier> where = new ArrayList<>();   // where the music is, ms (-1: unknown)
    byte[] partial;   // the bars scanned so far

    Job(VideoStore.Video v) {
      this.v = v;
    }
  }

  /**
   * The silent ranges of `v`, given to `done` on the main thread (empty when
   * none or unknown). The scan stops early once `wanted` (and every other
   * caller's) turns false.
   */
  static void request(Context c, VideoStore.Video v, BooleanSupplier wanted, Consumer<long[]> done) {
    long[] saved = savedSilence(c, v);
    if (saved != null) {
      done.accept(saved);
      return;
    }
    attach(c, v, wanted, j -> j.silence.add(done));
  }

  /**
   * The bars of `v`: BANDS bytes (0..255) per FRAME_MS of the song, given to
   * `done` on the main thread, more than once: the part scanned so far while
   * the scan runs (it runs well ahead of the music), then the whole. Null when
   * the song cannot be scanned at all. `where` (ms, -1 when unknown) is where
   * the music is: the scan begins there, and follows it when it jumps.
   */
  static void spectrum(Context c, VideoStore.Video v, BooleanSupplier wanted, LongSupplier where,
      Consumer<byte[]> done) {
    attach(c, v, wanted, j -> {
      j.bars.add(done);
      j.where.add(where);
      final byte[] p = j.partial;
      if (p != null) MAIN.post(() -> done.accept(p));
    });
  }

  private static void attach(Context c, VideoStore.Video v, BooleanSupplier wanted, Consumer<Job> add) {
    final Context app = c.getApplicationContext();
    final String key = v.id >= 0 ? v.id + "_" + v.modified : "uri_" + v.uri();
    synchronized (JOBS) {
      Job j = JOBS.get(key);
      boolean fresh = j == null;
      if (fresh) {
        j = new Job(v);
        JOBS.put(key, j);
      }
      j.wanted.add(wanted);
      add.accept(j);
      if (!fresh) return;
      final Job job = j;
      POOL.execute(() -> run(app, key, job));
    }
  }

  private static boolean wanted(Job j) {
    synchronized (JOBS) {
      for (BooleanSupplier w : j.wanted) {
        try {
          if (w.getAsBoolean()) return true;
        } catch (RuntimeException ignored) {
          // a caller gone: not wanted by it
        }
      }
      return false;
    }
  }

  /** Pool thread: from the remembered results where they exist, else one scan. */
  private static void run(Context c, String key, Job job) {
    long[] silence = savedSilence(c, job.v);
    byte[] bars = readBars(c, job.v);
    boolean scanned = false;
    List<Consumer<long[]>> silenceTo;
    List<Consumer<byte[]>> barsTo;
    while (true) {
      synchronized (JOBS) {
        boolean need = !scanned && wanted(job)
            && ((silence == null && !job.silence.isEmpty()) || (bars == null && !job.bars.isEmpty()));
        if (!need) {
          JOBS.remove(key);
          silenceTo = new ArrayList<>(job.silence);
          barsTo = new ArrayList<>(job.bars);
          break;
        }
      }
      Result r = scanAndKeep(c, job);
      scanned = true;
      if (silence == null) silence = r.silence;
      if (bars == null) bars = r.bars;
    }
    final long[] s = silence == null ? new long[0] : silence;
    final byte[] b = bars;
    final List<Consumer<long[]>> toS = silenceTo;
    final List<Consumer<byte[]>> toB = barsTo;
    MAIN.post(() -> {
      for (Consumer<long[]> d : toS) d.accept(s);
      for (Consumer<byte[]> d : toB) d.accept(b);
    });
  }

  /** Called from the scan now and then: the bars so far, to whoever waits for them. */
  private static void partial(Job job, byte[] p) {
    final List<Consumer<byte[]>> to;
    synchronized (JOBS) {
      job.partial = p;
      if (job.bars.isEmpty()) return;
      to = new ArrayList<>(job.bars);
    }
    MAIN.post(() -> {
      for (Consumer<byte[]> d : to) d.accept(p);
    });
  }

  private static String silenceKey(VideoStore.Video v) {
    return v.id >= 0 ? "sessiz_" + v.id + "_" + v.modified : null;
  }

  private static long[] savedSilence(Context c, VideoStore.Video v) {
    String key = silenceKey(v);
    String saved = key == null ? null : Ui.prefs(c).getString(key, null);
    return saved == null ? null : parse(saved);
  }

  private static java.io.File barsFile(Context c, VideoStore.Video v) {
    if (v.id < 0) return null;
    java.io.File dir = new java.io.File(c.getCacheDir(), "spektrum");
    dir.mkdirs();
    return new java.io.File(dir, v.id + "_" + v.modified + ".bin");
  }

  private static byte[] readBars(Context c, VideoStore.Video v) {
    java.io.File f = barsFile(c, v);
    if (f == null || !f.isFile() || f.length() == 0) return null;
    try {
      return java.nio.file.Files.readAllBytes(f.toPath());
    } catch (Exception e) {
      return null;
    }
  }

  private static final class Result {
    long[] silence;     // null: not known (not scanned to the end)
    byte[] bars;        // null: none; when not complete, only the start of the song
    boolean complete;
  }

  /** Scans (unless too long) and remembers what was scanned to the end. Pool thread only. */
  private static Result scanAndKeep(Context c, Job job) {
    VideoStore.Video v = job.v;
    Result r = v.duration > LONGEST_MS ? null : scan(c, job);
    if (r == null) {
      r = new Result();
      if (v.duration > LONGEST_MS) r.silence = new long[0];   // remembered as "nothing to skip"
    }
    String key = silenceKey(v);
    if (r.silence != null && key != null) Ui.prefs(c).edit().putString(key, csv(r.silence)).apply();
    java.io.File f = barsFile(c, v);
    if (r.complete && r.bars != null && f != null) {
      try {
        java.nio.file.Files.write(f.toPath(), r.bars);
      } catch (Exception ignored) {
        // kept in memory only; scanned again next time
      }
    }
    return r;
  }

  private static String csv(long[] r) {
    StringBuilder b = new StringBuilder();
    for (long x : r) {
      if (b.length() > 0) b.append(',');
      b.append(x);
    }
    return b.toString();
  }

  private static long[] parse(String s) {
    if (s.isEmpty()) return new long[0];
    String[] parts = s.split(",");
    if (parts.length % 2 != 0) return new long[0];
    long[] r = new long[parts.length];
    try {
      for (int i = 0; i < parts.length; i++) r[i] = Long.parseLong(parts[i]);
    } catch (NumberFormatException e) {
      return new long[0];
    }
    return r;
  }

  /**
   * Null when the file could not be decoded at all. Stopped early (no caller
   * wants it any more, or too slow), the result keeps the bars scanned so far
   * and no silence; neither is remembered, it is tried again next time.
   *
   * The song is scanned in pieces: first from where it plays (a song resumed
   * in the middle, or moved there with the line) to the end, then the rest.
   * A piece ends where an earlier one began. While it scans, a jump of the
   * music to a part not scanned yet moves the scan there too.
   */
  private static Result scan(Context c, Job job) {
    MediaExtractor ex = new MediaExtractor();
    MediaCodec dec = null;
    Cover cover = null;
    try {
      ex.setDataSource(c, job.v.uri(), null);
      MediaFormat f = null;
      for (int i = 0; i < ex.getTrackCount(); i++) {
        MediaFormat t = ex.getTrackFormat(i);
        String mime = t.getString(MediaFormat.KEY_MIME);
        if (mime != null && mime.startsWith("audio/")) {
          ex.selectTrack(i);
          f = t;
          break;
        }
      }
      if (f == null) return null;
      dec = MediaCodec.createDecoderByType(f.getString(MediaFormat.KEY_MIME));
      dec.configure(f, null, null, 0);
      dec.start();
      cover = new Cover(job.v.duration);
      Runs runs = new Runs(cover, f.getInteger(MediaFormat.KEY_SAMPLE_RATE),
          f.getInteger(MediaFormat.KEY_CHANNEL_COUNT), false);
      MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
      long deadline = SystemClock.uptimeMillis() + TIME_LIMIT_MS;
      long nextPartial = SystemClock.uptimeMillis() + PARTIAL_EVERY_MS;
      boolean first = true;
      boolean noSeek = false;   // a file the extractor cannot seek in: scanned from the start
      int stalls = 0;
      while (true) {
        // Where the next piece starts: where the music is, else the first gap.
        int h = noSeek ? -1 : hintFrame(job);
        int from = cover.missing(h) ? h : -1;
        if (from < 0 && h >= 0) from = cover.firstMissing(h);
        if (from < 0) from = cover.firstMissing(0);
        if (from < 0) break;   // all of it
        if (!first || from > 0) {
          ex.seekTo(from * WINDOW_US, MediaExtractor.SEEK_TO_PREVIOUS_SYNC);
          if (!first) dec.flush();
        }
        first = false;
        runs.reset();
        boolean inputDone = false;
        boolean eos = false;
        while (!runs.stopped()) {
          long now = SystemClock.uptimeMillis();
          if (now >= nextPartial) {
            nextPartial = now + PARTIAL_EVERY_MS;
            if (!wanted(job)) return early(cover);
            byte[] p = cover.bars();
            if (p != null) partial(job, p);
            // The music jumped to a part not scanned, behind or well ahead: go there.
            int g = noSeek ? -1 : hintFrame(job);
            if (runs.begun() && cover.missing(g)
                && (g < runs.at() || g > runs.at() + AHEAD_FRAMES)) break;
          }
          if (now > deadline) return early(cover);
          if (!inputDone) {
            int in = dec.dequeueInputBuffer(10_000);
            if (in >= 0) {
              ByteBuffer b = dec.getInputBuffer(in);
              int n = b == null ? -1 : ex.readSampleData(b, 0);
              if (n < 0) {
                dec.queueInputBuffer(in, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM);
                inputDone = true;
              } else {
                dec.queueInputBuffer(in, 0, n, ex.getSampleTime(), 0);
                ex.advance();
              }
            }
          }
          int out = dec.dequeueOutputBuffer(info, 10_000);
          if (out == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
            MediaFormat o = dec.getOutputFormat();
            boolean isFloat = o.containsKey(MediaFormat.KEY_PCM_ENCODING)
                && o.getInteger(MediaFormat.KEY_PCM_ENCODING) == AudioFormat.ENCODING_PCM_FLOAT;
            runs.format(o.getInteger(MediaFormat.KEY_SAMPLE_RATE),
                o.getInteger(MediaFormat.KEY_CHANNEL_COUNT), isFloat);
          } else if (out >= 0) {
            ByteBuffer b = dec.getOutputBuffer(out);
            if (b != null && info.size > 0) {
              if (!runs.begun()) {
                runs.begin(Math.max(0, info.presentationTimeUs));
                if (from > 0 && Math.abs(runs.startFrame() - from) > 40) noSeek = true;
                // Windows the decoder gives no sound for (just before where it begins): empty bars.
                for (int k = from; k < runs.startFrame() && k < from + 40; k++) {
                  if (!cover.has(k)) cover.blank(k);
                }
              }
              b.position(info.offset);
              b.limit(info.offset + info.size);
              runs.feed(b.slice().order(ByteOrder.nativeOrder()));
            }
            dec.releaseOutputBuffer(out, false);
            if ((info.flags & MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
              eos = true;
              break;
            }
          }
        }
        runs.end(eos);
        // A piece that adds nothing (a file that cannot seek, or no sound where
        // it was sent): do not go round forever.
        if (runs.added() == 0 && ++stalls > 3) return early(cover);
      }
      Result r = new Result();
      r.silence = cover.silence();
      r.bars = cover.bars();
      r.complete = true;
      return r;
    } catch (Exception e) {
      return cover == null ? null : early(cover);
    } finally {
      if (dec != null) {
        try { dec.stop(); } catch (Exception ignored) { }
        try { dec.release(); } catch (Exception ignored) { }
      }
      ex.release();
    }
  }

  /** Further ahead than this, the scan jumps to the music instead of catching up (5 s). */
  private static final int AHEAD_FRAMES = 100;

  private static int hintFrame(Job job) {
    long ms = -1;
    synchronized (JOBS) {
      for (LongSupplier w : job.where) {
        try {
          long at = w.getAsLong();
          if (at >= 0) {
            ms = at;
            break;
          }
        } catch (RuntimeException ignored) {
          // a caller gone
        }
      }
    }
    return ms < 0 ? -1 : (int) (ms / FRAME_MS);
  }

  private static Result early(Cover cover) {
    Result r = new Result();
    r.bars = cover.bars();
    return r;
  }

  private static int frameOf(long us) {
    return (int) ((us + WINDOW_US / 2) / WINDOW_US);
  }

  /** What is scanned so far: the bars per window, and the quiet runs (raw, in µs). */
  private static final class Cover {
    private byte[] bars;
    private boolean[] got;
    private int top;          // one past the last window with bars
    private int end = -1;     // windows in the song, once its end was decoded
    private long endUs;
    private final List<long[]> quiet = new ArrayList<>();

    Cover(long durationMs) {
      int n = (int) Math.max(64, Math.min(LONGEST_MS, Math.max(0, durationMs)) / FRAME_MS + 4);
      bars = new byte[n * BANDS];
      got = new boolean[n];
    }

    boolean has(int f) {
      return f >= 0 && f < got.length && got[f];
    }

    /** A window of the song (as far as known) without bars yet. */
    boolean missing(int f) {
      return f >= 0 && (end < 0 || f < end) && !has(f);
    }

    /** The first window from `from` on without bars, or -1. */
    int firstMissing(int from) {
      int limit = end >= 0 ? end : Integer.MAX_VALUE;
      for (int f = Math.max(0, from); f < limit; f++) {
        if (f >= got.length || !got[f]) return f;
      }
      return -1;
    }

    void put(int f, int band, int v) {
      if (f >= got.length) {
        int n = Math.max(f + 1, got.length * 2);
        bars = java.util.Arrays.copyOf(bars, n * BANDS);
        got = java.util.Arrays.copyOf(got, n);
      }
      bars[f * BANDS + band] = (byte) v;
    }

    void blank(int f) {
      put(f, 0, 0);
      done(f);
    }

    void done(int f) {
      got[f] = true;
      top = Math.max(top, f + 1);
    }

    void quiet(long fromUs, long toUs) {
      if (toUs > fromUs) quiet.add(new long[] {fromUs, toUs});
    }

    /** The song ends: whole windows up to `windowsUs`, its last sound at `lastUs`. */
    void ended(long windowsUs, long lastUs) {
      end = frameOf(windowsUs);
      endUs = lastUs;
    }

    byte[] bars() {
      return top == 0 ? null : java.util.Arrays.copyOf(bars, top * BANDS);
    }

    /** The quiet runs of the pieces joined, the short ones dropped (see the top). */
    long[] silence() {
      quiet.sort((x, y) -> Long.compare(x[0], y[0]));
      List<long[]> joined = new ArrayList<>();
      for (long[] q : quiet) {
        long[] last = joined.isEmpty() ? null : joined.get(joined.size() - 1);
        if (last != null && q[0] <= last[1] + WINDOW_US) last[1] = Math.max(last[1], q[1]);
        else joined.add(new long[] {q[0], q[1]});
      }
      List<Long> out = new ArrayList<>();
      for (long[] q : joined) {
        long a = q[0] / 1000;
        if (q[1] == Long.MAX_VALUE) {
          if ((endUs - q[0]) / 1000 >= EDGE_MIN_MS) {
            out.add(a);
            out.add(TO_END);
          }
          continue;
        }
        long b = q[1] / 1000;
        if (b - a >= (a == 0 ? EDGE_MIN_MS : MIDDLE_MIN_MS)) {
          out.add(a);
          out.add(b);
        }
      }
      long[] r = new long[out.size()];
      for (int i = 0; i < r.length; i++) r[i] = out.get(i);
      return r;
    }
  }

  /** One piece of the scan: loudness and bars per 50 ms window, into the Cover. */
  private static final class Runs {
    private final Cover cover;
    private int rate, channels;
    private boolean isFloat;
    private long framesInWindow;
    private long sample;          // sound frames from the start of the song, to the one just read
    private int cur;              // the window being filled
    private float peak;
    private long timeUs;          // start of the current window (cur windows of 50 ms)
    private long quietSince = -1; // start of the current quiet run, µs
    private boolean begun, stopped;
    private int startFrame, added;
    private long skip;            // samples to pass over to reach a window boundary
    // The bars: the first FFT frames of each window, mono, into a spectrum.
    private final float[] re = new float[FFT], im = new float[FFT];
    private int fill;
    private float mono;

    Runs(Cover cover, int rate, int channels, boolean isFloat) {
      this.cover = cover;
      format(rate, channels, isFloat);
    }

    void format(int r, int ch, boolean fl) {
      rate = Math.max(1, r);
      channels = Math.max(1, ch);
      isFloat = fl;
    }

    /** Where window `f` begins, in sound frames: on the 50 ms grid, so no piece drifts. */
    private long edge(int f) {
      return (long) f * rate * WINDOW_US / 1_000_000;
    }

    /** A new piece; it begins at the first sound the decoder gives. */
    void reset() {
      begun = false;
      stopped = false;
      added = 0;
    }

    /**
     * From the sound at `us` on, in the window nearest to it: samples before
     * that window's start are passed over (a decoder can begin a little early
     * after a jump, or a little late: an MP3 drops its first milliseconds).
     */
    void begin(long us) {
      begun = true;
      startFrame = frameOf(us);
      cur = startFrame;
      timeUs = cur * WINDOW_US;
      long first = (us * rate + 500_000) / 1_000_000;   // timestamps are whole µs: round
      skip = Math.max(0, edge(cur) - first);
      sample = first + skip;
      framesInWindow = 0;
      peak = 0;
      fill = 0;
      quietSince = -1;
    }

    boolean begun() {
      return begun;
    }

    boolean stopped() {
      return stopped;
    }

    int added() {
      return added;
    }

    /** The window being scanned. */
    int at() {
      return cur;
    }

    int startFrame() {
      return startFrame;
    }

    void feed(ByteBuffer b) {
      if (isFloat) {
        java.nio.FloatBuffer s = b.asFloatBuffer();
        while (!stopped && s.remaining() >= channels) {
          mono = 0;
          for (int k = 0; k < channels; k++) {
            float x = s.get();
            peak = Math.max(peak, Math.abs(x));
            mono += x;
          }
          mono /= channels;
          if (skip > 0) skip--;
          else frame();
        }
      } else {
        java.nio.ShortBuffer s = b.asShortBuffer();
        while (!stopped && s.remaining() >= channels) {
          mono = 0;
          for (int k = 0; k < channels; k++) {
            float x = s.get() / 32768f;
            peak = Math.max(peak, Math.abs(x));
            mono += x;
          }
          mono /= channels;
          if (skip > 0) skip--;
          else frame();
        }
      }
    }

    private void frame() {
      if (fill < FFT) re[fill++] = mono;
      framesInWindow++;
      if (++sample < edge(cur + 1)) return;
      int f = cur;
      // Reached a part an earlier piece scanned (the first windows may overlap it).
      if (cover.has(f) && f > startFrame + 1) {
        stop(timeUs);
        return;
      }
      if (!cover.has(f)) added++;
      spectrumOfWindow(f);
      cover.done(f);
      boolean quiet = peak < QUIET;
      if (quiet && quietSince < 0) quietSince = timeUs;
      if (!quiet && quietSince >= 0) {
        cover.quiet(quietSince, timeUs);
        quietSince = -1;
      }
      cur++;
      timeUs = cur * WINDOW_US;
      framesInWindow = 0;
      peak = 0;
    }

    private void stop(long us) {
      if (quietSince >= 0) cover.quiet(quietSince, us);
      quietSince = -1;
      stopped = true;
    }

    /** The piece is over: at the end of the song (`eos`), or cut short. */
    void end(boolean eos) {
      if (!begun || stopped) return;
      if (eos) {
        cover.ended(timeUs, timeUs + framesInWindow * 1_000_000 / rate);
        if (quietSince >= 0) cover.quiet(quietSince, Long.MAX_VALUE);
        quietSince = -1;
        stopped = true;
      } else {
        stop(timeUs);
      }
    }

    /** One window's bars: Hann window, FFT, log-spaced bands from 50 Hz to 16 kHz, in dB. */
    private void spectrumOfWindow(int f) {
      for (int i = fill; i < FFT; i++) re[i] = 0;
      for (int i = 0; i < FFT; i++) {
        re[i] *= 0.5f - 0.5f * (float) Math.cos(2 * Math.PI * i / (FFT - 1));
        im[i] = 0;
      }
      fft(re, im);
      float binHz = rate / (float) FFT;
      double lo = Math.log(50), hi = Math.log(Math.min(16_000, rate / 2.0));
      for (int b = 0; b < BANDS; b++) {
        int from = (int) Math.floor(Math.exp(lo + (hi - lo) * b / BANDS) / binHz);
        int to = (int) Math.ceil(Math.exp(lo + (hi - lo) * (b + 1) / BANDS) / binHz);
        from = Math.max(1, from);
        to = Math.min(FFT / 2, Math.max(from + 1, to));
        float sum = 0;
        for (int k = from; k < to; k++) sum = Math.max(sum, re[k] * re[k] + im[k] * im[k]);
        // Full-scale sine through the Hann window peaks near (FFT/4)^2.
        double db = 10 * Math.log10(sum / ((FFT / 4.0) * (FFT / 4.0)) + 1e-12);
        int v = (int) Math.round((db + 60) / 60 * 255);   // -60 dB .. 0 dB
        cover.put(f, b, Math.max(0, Math.min(255, v)));
      }
      fill = 0;
    }

    /** In-place radix-2 FFT. */
    private static void fft(float[] re, float[] im) {
      int n = re.length;
      for (int i = 1, j = 0; i < n; i++) {
        int bit = n >> 1;
        for (; (j & bit) != 0; bit >>= 1) j ^= bit;
        j ^= bit;
        if (i < j) {
          float t = re[i]; re[i] = re[j]; re[j] = t;
          t = im[i]; im[i] = im[j]; im[j] = t;
        }
      }
      for (int len = 2; len <= n; len <<= 1) {
        double ang = -2 * Math.PI / len;
        float wr = (float) Math.cos(ang), wi = (float) Math.sin(ang);
        for (int i = 0; i < n; i += len) {
          float cr = 1, ci = 0;
          for (int k = 0; k < len / 2; k++) {
            int a = i + k, b = i + k + len / 2;
            float xr = re[b] * cr - im[b] * ci, xi = re[b] * ci + im[b] * cr;
            re[b] = re[a] - xr;
            im[b] = im[a] - xi;
            re[a] += xr;
            im[a] += xi;
            float nr = cr * wr - ci * wi;
            ci = cr * wi + ci * wr;
            cr = nr;
          }
        }
      }
    }
  }
}
