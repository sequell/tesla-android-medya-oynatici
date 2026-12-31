package com.teslaandroid.oynatici;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.media.AudioAttributes;
import android.media.AudioFocusRequest;
import android.media.AudioManager;
import android.media.MediaMetadata;
import android.media.MediaPlayer;
import android.media.session.MediaSession;
import android.media.session.PlaybackState;
import android.net.Uri;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.PowerManager;
import android.os.SystemClock;
import android.provider.MediaStore;
import android.widget.Toast;
import java.util.ArrayList;
import java.util.List;

/**
 * The music player. Unlike a video, a song keeps playing when its screen is
 * left, so playback lives in this foreground service and the screens only
 * show it. The media session is published the same way as the video
 * player's: title, artist, album, length, position with its timestamp, and
 * the cover; commands from the car act on the player directly.
 *
 * Two MediaPlayers make the mix: near the end of a song the next one is
 * prepared, then both play while the sound cross-fades.
 */
public class MusicService extends Service implements Oturum.Owner {
  static final String OPEN = "com.teslaandroid.oynatici.MUZIK_AC";
  private static final String PLAY_PAUSE = "com.teslaandroid.oynatici.MUZIK_OYNAT";
  private static final String NEXT = "com.teslaandroid.oynatici.MUZIK_SONRAKI";
  private static final String PREVIOUS = "com.teslaandroid.oynatici.MUZIK_ONCEKI";
  private static final String CHANNEL = "muzik";
  private static final int NOTIFICATION = 1;
  static final long SKIP_MS = 10_000;
  private static final long MIX_MS = 4000;          // cross-fade length
  private static final long PRELOAD_MS = 6000;      // next song prepared this early
  private static final long EDGE_MS = 10_000;            // intro / outro skipped
  private static final long EDGE_MIN_LENGTH = 40_000;    // shorter songs play whole; also no mix
  private static final int TICK_MS = 200;
  static final String[] REPEAT_LABEL = {"Tekrar: Kapalı", "Tekrar: Liste", "Tekrar: Tek"};
  private static final AudioAttributes MUSIC = new AudioAttributes.Builder()
      .setUsage(AudioAttributes.USAGE_MEDIA)
      .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build();

  // --- screens -----------------------------------------------------------------

  /** The running service, or null. Main thread only. */
  static MusicService instance;

  interface Listener {
    /** Song, play state, list or a setting changed. */
    void onMusicChanged();
  }

  private static final List<Listener> LISTENERS = new ArrayList<>();

  static void listen(Listener l) {
    if (!LISTENERS.contains(l)) LISTENERS.add(l);
  }

  static void unlisten(Listener l) {
    LISTENERS.remove(l);
  }

  private static void changed() {
    for (Listener l : new ArrayList<>(LISTENERS)) l.onMusicChanged();
  }

  // How a list starts: as the shuffle setting is, "Karışık başlat" (shuffle on,
  // at a random song not played yet) or "Sırayla çal" (shuffle off).
  static final int AS_SET = 0, SHUFFLED = 1, IN_ORDER = 2;

  /** Plays `ids` from `index`. `resume`: continue where it stopped (the round and the position). */
  static void open(Context c, long[] ids, int index, String name, boolean resume) {
    open(c, ids, index, name, resume, AS_SET);
  }

  static void open(Context c, long[] ids, int index, String name, boolean resume, int how) {
    c.startForegroundService(new Intent(c, MusicService.class).setAction(OPEN)
        .putExtra("ids", ids).putExtra("index", index).putExtra("name", name)
        .putExtra("devam", resume).putExtra("nasil", how));
  }

  /** A file from another app ("birlikte aç"). */
  static void open(Context c, Uri uri) {
    c.startForegroundService(new Intent(c, MusicService.class).setAction(OPEN).setData(uri));
  }

  // --- state -------------------------------------------------------------------

  private final Handler ui = new Handler(Looper.getMainLooper());
  private final List<VideoStore.Video> playlist = new ArrayList<>();
  final Sira sira = new Sira();
  private String listName = "";
  private boolean mix, skipEdges, skipSilence;
  private Deck deckA, deckB, active, incoming, outgoing;
  private long mixElapsed, lastTick;
  private int ticks;
  private boolean wantPlaying;
  private boolean pausedByFocus;
  private boolean preloadFailed;
  private boolean foreground;
  private MediaSession session;
  private AudioManager audio;
  private AudioFocusRequest focus;
  private Bitmap cover;
  private byte[] bars;        // the playing song's Winamp bars (Sessiz), null until scanned
  private volatile VideoStore.Video barsFor;   // the song they are scanned for (read by the scan)
  private volatile long barsAt = -1;            // where that song plays, ms: the scan starts there
  private int audioSession;   // shared by both players, so one equalizer covers the mix
  private Ekolayzir eq;

  /** One MediaPlayer and the song in it. */
  private final class Deck {
    MediaPlayer mp;
    volatile VideoStore.Video song;   // also read by the silence scan
    int listIndex = -1;
    boolean prepared;
    boolean done;       // played to the end
    boolean fromStart;  // no remembered position: the intro and a quiet start may be skipped
    long startAt;
    long duration;
    long[] silence;     // Sessiz ranges, null until known

    void load(VideoStore.Video v, int i, long at) {
      release();
      song = v;
      listIndex = i;
      done = false;
      duration = v.duration;
      startAt = at;
      fromStart = at <= 0;
      silence = null;
      if (skipSilence) findSilence(this);
      final MediaPlayer m = new MediaPlayer();
      mp = m;
      m.setAudioAttributes(MUSIC);
      m.setAudioSessionId(audioSession);
      m.setWakeMode(MusicService.this, PowerManager.PARTIAL_WAKE_LOCK);
      try {
        m.setDataSource(MusicService.this, v.uri());
      } catch (Exception e) {
        ui.post(() -> { if (mp == m) onDeckFailed(this); });
        return;
      }
      m.setOnPreparedListener(x -> { if (mp == m) onDeckPrepared(this); });
      m.setOnCompletionListener(x -> { if (mp == m) onDeckCompleted(this); });
      m.setOnErrorListener((x, what, extra) -> {
        if (mp == m) onDeckFailed(this);
        return true;
      });
      m.setOnSeekCompleteListener(x -> { if (mp == m && this == active) publishState(); });
      m.prepareAsync();
    }

    void release() {
      if (mp != null) {
        try { mp.release(); } catch (Exception ignored) { }
      }
      mp = null;
      prepared = false;
      song = null;
      listIndex = -1;
    }

    boolean playing() {
      return mp != null && prepared && mp.isPlaying();
    }

    long position() {
      return mp != null && prepared ? mp.getCurrentPosition() : Math.max(0, startAt);
    }

    void start() {
      if (mp != null && prepared) mp.start();
    }

    void pause() {
      if (playing()) mp.pause();
    }

    void volume(float v) {
      if (mp != null) mp.setVolume(v, v);
    }
  }

  // --- lifecycle -----------------------------------------------------------------

  @Override public void onCreate() {
    super.onCreate();
    instance = this;
    audio = getSystemService(AudioManager.class);
    audioSession = audio.generateAudioSessionId();
    eq = new Ekolayzir(this, audioSession);
    deckA = new Deck();
    deckB = new Deck();
    active = deckA;
    sira.shuffle = Ui.flag(this, Ui.MUSIC + "karistir", false);
    sira.repeat = Math.max(0, Math.min(2, Ui.number(this, Ui.MUSIC + "tekrar", 0)));
    mix = Ui.flag(this, Ui.MUSIC + "mix", false);
    skipEdges = Ui.flag(this, Ui.MUSIC + "atla", false);
    skipSilence = Ui.flag(this, Ui.MUSIC + "sessiz", false);
    getSystemService(NotificationManager.class).createNotificationChannel(
        new NotificationChannel(CHANNEL, Dil.t("Müzik"), NotificationManager.IMPORTANCE_LOW));
    setupSession();
    ui.post(ticker);
  }

  @Override public int onStartCommand(Intent in, int flags, int startId) {
    // Started with startForegroundService: foreground at once, every time.
    goForeground();
    String action = in == null ? null : in.getAction();
    if (OPEN.equals(action)) {
      readIntent(in);
    } else if (PLAY_PAUSE.equals(action)) {
      toggle();
    } else if (NEXT.equals(action)) {
      next();
    } else if (PREVIOUS.equals(action)) {
      previous();
    }
    if (playlist.isEmpty()) stopEverything();
    return START_NOT_STICKY;
  }

  @Override public IBinder onBind(Intent intent) {
    return null;
  }

  @Override public void onDestroy() {
    savePosition();
    ui.removeCallbacksAndMessages(null);
    barsFor = null;   // a running scan for the bars stops
    deckA.release();
    deckB.release();
    eq.release();
    if (focus != null) audio.abandonAudioFocusRequest(focus);
    session.setActive(false);
    session.release();
    Oturum.release(this);
    instance = null;
    changed();
    super.onDestroy();
  }

  /**
   * The app was closed from the recent apps: the music ends with it, and the
   * notification goes. Going to the home screen or another app is not this.
   */
  @Override public void onTaskRemoved(Intent root) {
    stopEverything();
  }

  /** The video player started: step aside completely. */
  @Override public void yieldSession() {
    stopEverything();
  }

  /** Saves, takes the session and the notification off, and ends the service. */
  void stopEverything() {
    if (!playlist.isEmpty()) pause();
    session.setActive(false);
    stopForeground(STOP_FOREGROUND_REMOVE);
    foreground = false;
    stopSelf();
  }

  // --- list ------------------------------------------------------------------------

  private void readIntent(Intent in) {
    List<VideoStore.Video> list = new ArrayList<>();
    long[] ids = in.getLongArrayExtra("ids");
    int start = 0;
    String name = "";
    if (ids != null) {
      list.addAll(MusicStore.byIds(this, ids));
      start = in.getIntExtra("index", 0);
      name = in.getStringExtra("name") == null ? "" : in.getStringExtra("name");
    } else if (in.getData() != null) {
      VideoStore.Video v = fromUri(in.getData());
      if (v != null) list.add(v);
    }
    if (list.isEmpty()) {
      if (playlist.isEmpty()) Toast.makeText(this, Dil.t("Şarkı bulunamadı"), Toast.LENGTH_SHORT).show();
      return;
    }
    savePosition();
    playlist.clear();
    playlist.addAll(list);
    listName = name;
    sira.reset(playlist.size(), start);
    // The songs played from this list stay played until the list is cleared
    // ("Temizle") or every song has had its turn, also when the same folder
    // is opened again. Shuffle does not bring them back before that.
    boolean same = sameListAsLastTime();
    if (same) {
      for (int p : Ui.lastPlayed(this, Ui.MUSIC)) if (p >= 0 && p < playlist.size()) sira.played.add(p);
    }
    boolean resume = in.getBooleanExtra("devam", false) && same;
    int how = in.getIntExtra("nasil", AS_SET);
    if (how == IN_ORDER) {
      sira.shuffle = false;
      Ui.setFlag(this, Ui.MUSIC + "karistir", false);
    }
    if (how == SHUFFLED) {
      sira.shuffle = true;
      Ui.setFlag(this, Ui.MUSIC + "karistir", true);
      if (sira.played.size() >= playlist.size()) sira.played.clear();
      List<Integer> fresh = new ArrayList<>();
      for (int i = 0; i < playlist.size(); i++) if (!sira.played.contains(i)) fresh.add(i);
      sira.index = fresh.get(new java.util.Random().nextInt(fresh.size()));
    }
    if (!(resume && sira.restore(Ui.lastOrder(this, Ui.MUSIC)))) sira.build();
    VideoStore.Video v = playlist.get(sira.index);
    open(resume ? Ui.songPosition(this, v.id) : 0);
  }

  private boolean sameListAsLastTime() {
    long[] saved = Ui.lastIds(this, Ui.MUSIC);
    if (saved.length != playlist.size()) return false;
    for (int i = 0; i < saved.length; i++) if (playlist.get(i).id != saved[i]) return false;
    return true;
  }

  /** A file opened from another app: its MediaStore row if there is one. */
  private VideoStore.Video fromUri(Uri uri) {
    if ("content".equals(uri.getScheme()) && "media".equals(uri.getAuthority())) {
      try {
        long id = Long.parseLong(uri.getLastPathSegment());
        List<VideoStore.Video> found = MusicStore.byIds(this, new long[] {id});
        if (!found.isEmpty()) return found.get(0);
      } catch (NumberFormatException ignored) {
        // not a plain item uri
      }
    }
    if ("file".equals(uri.getScheme()) && uri.getPath() != null) {
      List<VideoStore.Video> found = MusicStore.query(this,
          MediaStore.Audio.Media.DATA + "=?", new String[] {uri.getPath()});
      if (!found.isEmpty()) return found.get(0);
    }
    // Not in MediaStore: playable, but nothing is remembered for it.
    VideoStore.Video v = new VideoStore.Video();
    v.audio = true;
    v.id = -1;
    v.raw = uri;
    v.folder = "";
    v.title = Dil.t("Şarkı");
    try (Cursor c = getContentResolver().query(uri,
        new String[] {MediaStore.MediaColumns.DISPLAY_NAME}, null, null, null)) {
      if (c != null && c.moveToFirst() && c.getString(0) != null) {
        v.title = VideoStore.stripExtension(c.getString(0));
      }
    } catch (Exception ignored) {
      if (uri.getLastPathSegment() != null) v.title = VideoStore.stripExtension(uri.getLastPathSegment());
    }
    return v;
  }

  // --- opening and the end of a song ---------------------------------------------------

  /** Hard cut to sira.index, at `at` ms. */
  private void open(long at) {
    savePosition();
    endMix();
    cancelIncoming();
    preloadFailed = false;
    wantPlaying = true;
    active.load(playlist.get(sira.index), sira.index, at);
    active.volume(1f);
    onTrackChanged();
  }

  private void onDeckPrepared(Deck d) {
    d.prepared = true;
    int len = d.mp.getDuration();
    if (len > 0) d.duration = len;
    long at = d.fromStart ? introStart(d) : d.startAt;
    if (at > 0 && (d.duration <= 0 || at < d.duration - 5000)) {
      d.mp.seekTo(at, MediaPlayer.SEEK_CLOSEST);
      d.startAt = at;
    } else {
      d.startAt = 0;
    }
    if (d == active) {
      publishMetadata();
      if (wantPlaying) play();
      else publishState();
      changed();
    }
    // An incoming deck waits, paused, for the mix to start.
  }

  private void onDeckCompleted(Deck d) {
    if (d == outgoing) endMix();
    else if (d == active) advance();
  }

  private void onDeckFailed(Deck d) {
    if (d == incoming) {
      cancelIncoming();
      preloadFailed = true;
      return;
    }
    if (d == outgoing) {
      endMix();
      return;
    }
    if (d != active) return;
    final VideoStore.Video bad = d.song;
    Toast.makeText(this, Dil.f("Çalınamadı: %s", bad == null ? "" : bad.title), Toast.LENGTH_SHORT).show();
    d.prepared = false;
    d.done = true;
    publishState();
    changed();
    int n = sira.next(false);
    if (n >= 0 && n != sira.index) {
      ui.postDelayed(() -> { if (active.song == bad) advance(); }, 1500);
    }
  }

  /** Hard cut to the next song, or stop at the end of the list. */
  private void advance() {
    active.done = true;
    int n = sira.next(false);
    if (n < 0) {
      wantPlaying = false;
      active.pause();
      Ui.saveSongPosition(this, active.song == null ? -1 : active.song.id, 0);
      publishState();
      changed();
      return;
    }
    sira.commitNext(false);
    open(0);
  }

  // --- skipping: the first/last 10 s and the silent parts ------------------------------

  /** Where a song starts when it has no remembered position. */
  private long introStart(Deck d) {
    long at = skipEdges && d.duration >= EDGE_MIN_LENGTH ? EDGE_MS : 0;
    // A quiet start (or more quiet right after the skipped intro) is passed over too.
    if (skipSilence && d.silence != null) {
      for (int i = 0; i < d.silence.length; i += 2) {
        long a = d.silence[i], b = d.silence[i + 1];
        if (b != Sessiz.TO_END && a <= at && at < b) at = b;
      }
    }
    return at;
  }

  /** Where a song ends for this player: before the outro, or where the final silence begins. */
  private long outroStart(Deck d) {
    long end = d.duration;
    if (skipEdges && d.duration >= EDGE_MIN_LENGTH) end = d.duration - EDGE_MS;
    if (skipSilence && d.silence != null) {
      for (int i = 0; i < d.silence.length; i += 2) {
        if (d.silence[i + 1] == Sessiz.TO_END) end = Math.min(end, Math.max(1000, d.silence[i]));
      }
    }
    return end;
  }

  private void findSilence(Deck d) {
    final VideoStore.Video v = d.song;
    if (v == null || d.silence != null) return;
    Sessiz.request(this, v, () -> d.song == v, ranges -> {
      if (d.song != v) return;
      d.silence = ranges;
      // A song prepared but not started yet (the mix's next one) starts after its quiet start.
      if (d == incoming && d.prepared && d.fromStart) {
        long at = introStart(d);
        if (at > d.startAt && (d.duration <= 0 || at < d.duration - 5000)) {
          d.mp.seekTo(at, MediaPlayer.SEEK_CLOSEST);
          d.startAt = at;
        }
      }
    });
  }

  /** While playing: a silent part in the middle (or at the start) is jumped over. */
  private void checkSilence(long at) {
    if (!skipSilence || active.silence == null) return;
    long[] r = active.silence;
    for (int i = 0; i < r.length; i += 2) {
      long a = r[i], b = r[i + 1];
      if (b == Sessiz.TO_END) continue;   // the end: outroStart() ends the song there
      if (at >= a && at < b - 300) {
        active.mp.seekTo(b, MediaPlayer.SEEK_CLOSEST);
        publishState(b);
        changed();
        return;
      }
    }
  }

  /** Every tick while playing: preload and start the mix, or end the song early. */
  private void checkTransition(long at) {
    long d = active.duration;
    if (d <= 0 || active.done) return;
    long end = outroStart(active);
    int n = sira.next(false);
    if (mix && n >= 0 && d >= EDGE_MIN_LENGTH && !preloadFailed) {
      if (incoming == null && at >= end - MIX_MS - PRELOAD_MS) {
        incoming = active == deckA ? deckB : deckA;
        incoming.load(playlist.get(n), n, 0);
        incoming.volume(0f);
      }
      if (incoming != null && incoming.prepared && at >= end - MIX_MS) {
        startMix();
        return;
      }
    }
    // Outro or final silence skipped (also the fallback when the next song was not ready).
    if (end < d && at >= end) advance();
  }

  private void cancelIncoming() {
    if (incoming == null) return;
    incoming.release();
    incoming = null;
  }

  private void startMix() {
    active.done = true;
    outgoing = active;
    active = incoming;
    incoming = null;
    sira.commitNext(false);
    mixElapsed = 0;
    active.volume(0f);
    if (wantPlaying) active.start();
    onTrackChanged();
  }

  /** Equal-power cross-fade, driven by the time the new song has played. */
  private void stepMix() {
    if (outgoing == null) return;
    float p = Math.min(1f, mixElapsed / (float) MIX_MS);
    active.volume((float) Math.sin(p * Math.PI / 2));
    outgoing.volume((float) Math.cos(p * Math.PI / 2));
    if (p >= 1f) endMix();
  }

  private void endMix() {
    if (outgoing == null) return;
    outgoing.release();
    outgoing = null;
    active.volume(1f);
  }

  private void onTrackChanged() {
    VideoStore.Video v = active.song;
    if (v.id >= 0) {
      long[] ids = new long[playlist.size()];
      for (int k = 0; k < ids.length; k++) ids[k] = playlist.get(k).id;
      Ui.saveSession(this, Ui.MUSIC, ids, sira.index, listName);
      sira.played.add(sira.index);
      Ui.saveOrder(this, Ui.MUSIC, sira.order, sira.pos, sira.played);
    }
    bars = null;
    barsFor = v;
    barsAt = active.position();
    // Comes more than once: the part scanned so far, growing, then the whole.
    Sessiz.spectrum(this, v, () -> barsFor == v, () -> barsFor == v ? barsAt : -1, b -> {
      if (active.song != v || b == null) return;
      boolean first = bars == null;
      bars = b;
      if (first) changed();
    });
    cover = null;
    new Thread(() -> {
      Bitmap b = Thumbs.make(this, v, 512);
      ui.post(() -> {
        if (active.song != v) return;
        cover = b;
        publishMetadata();
        changed();
      });
    }).start();
    publishMetadata();
    publishState();
    changed();
  }

  // --- transport (also used by the screens) ------------------------------------------------

  VideoStore.Video song() {
    return active.song;
  }

  Bitmap cover() {
    return cover;
  }

  List<VideoStore.Video> playlist() {
    return playlist;
  }

  String listName() {
    return listName;
  }

  boolean playing() {
    return active.playing();
  }

  boolean ready() {
    return active.prepared;
  }

  long position() {
    return active.position();
  }

  long duration() {
    return active.duration;
  }

  boolean mix() {
    return mix;
  }

  byte[] bars() {
    return bars;
  }

  Ekolayzir eq() {
    return eq;
  }

  boolean skipEdges() {
    return skipEdges;
  }

  boolean skipSilence() {
    return skipSilence;
  }

  void play() {
    if (active.song == null) return;
    wantPlaying = true;
    if (!requestFocus()) return;
    Oturum.claim(this);
    if (!session.isActive()) session.setActive(true);
    goForeground();
    if (active.done && active.prepared) {
      // Play at the end of the list: from the top of the song again.
      active.done = false;
      active.mp.seekTo(0, MediaPlayer.SEEK_CLOSEST);
    }
    active.start();
    if (outgoing != null) outgoing.start();
    publishState();
    changed();
  }

  void pause() {
    wantPlaying = false;
    active.pause();
    if (outgoing != null) outgoing.pause();
    savePosition();
    publishState();
    changed();
  }

  void toggle() {
    if (active.playing()) pause();
    else play();
  }

  void seekTo(long ms) {
    endMix();
    cancelIncoming();
    preloadFailed = false;
    long d = active.duration;
    if (d > 0) ms = Math.min(ms, d - 500);
    ms = Math.max(0, ms);
    barsAt = ms;
    if (active.prepared) {
      active.done = false;
      active.mp.seekTo(ms, MediaPlayer.SEEK_CLOSEST);
      publishState(ms);
    } else {
      active.startAt = ms;
    }
    changed();
  }

  void next() {
    int n = sira.next(true);
    if (n < 0) {
      // The last song, no repeat or shuffle: the list is over (asked for).
      listEnded();
      return;
    }
    sira.commitNext(true);
    open(0);
  }

  /** Like other music players: past 3 s, back to the start of this song first. */
  void previous() {
    if (position() > 3000 || sira.pos == 0) {
      seekTo(0);
      return;
    }
    sira.previous();
    open(0);
  }

  /** A song picked in the list panel, at order place `i`. */
  void pick(int i) {
    if (i == sira.pos || i < 0 || i >= sira.order.length) return;
    sira.pick(i);
    open(0);
  }

  // --- a song renamed or deleted from the list panel ("•••") --------------------------

  /**
   * `old` got a new name; `now` is the file under it. The list shows the new name;
   * the playing song starts again from the top, under its new name (asked for).
   */
  void renamed(VideoStore.Video old, VideoStore.Video now) {
    int p = playlist.indexOf(old);
    if (p < 0) return;
    playlist.set(p, now);
    if (p == sira.index) {
      if (old.id >= 0) Ui.saveSongPosition(this, old.id, 0);
      active.done = true;   // nothing kept for the old name's position
      open(0);
      return;
    }
    if (incoming != null && incoming.listIndex == p) cancelIncoming();   // still the old file
    preloadFailed = false;
    saveList();
    changed();
  }

  /**
   * `old` was deleted from the card: it leaves the list. When it was playing,
   * the next song plays in its place; at the end of a list that does not repeat
   * the first song is shown, paused.
   */
  void deleted(VideoStore.Video old) {
    int p = playlist.indexOf(old);
    if (p < 0) return;
    playlist.remove(p);
    int what = sira.remove(p);
    // The decks hold list indexes; the prepared next song may be the deleted one.
    cancelIncoming();
    preloadFailed = false;
    if (what == Sira.EMPTY) {
      // stopEverything() pauses only a list that has songs: this one is empty now.
      active.done = true;
      active.pause();
      stopEverything();
      return;
    }
    if (what == Sira.OTHER) {
      if (active.listIndex > p) active.listIndex--;
      saveList();
      publishState();
      changed();
      return;
    }
    active.done = true;   // its position is not saved under the deleted file's id
    if (what == Sira.ENDED) {
      listEnded();
      return;
    }
    open(0);
  }

  private boolean endedNotice;   // "Liste bitti" for the music screen, during one changed()

  /**
   * The list is over: the music stops, the first song of the list waits, paused,
   * and "Liste bitti" is shown: on the music screen when it is open, else as a
   * toast. Play starts the list again from there.
   */
  private void listEnded() {
    active.done = true;   // the last song is not resumed where it was skipped
    if (active.song != null) Ui.saveSongPosition(this, active.song.id, 0);
    sira.toStart();
    open(0);
    wantPlaying = false;
    active.pause();
    publishState();
    boolean screen = false;
    for (Listener l : LISTENERS) if (l instanceof MusicActivity) screen = true;
    if (!screen) Toast.makeText(this, Dil.t("Liste bitti"), Toast.LENGTH_SHORT).show();
    // Read by the screen inside changed() (listeners are called right here), then dropped.
    endedNotice = screen;
    changed();
    endedNotice = false;
  }

  /** True once after the list ended: the screen shows it. */
  boolean takeListEnded() {
    boolean was = endedNotice;
    endedNotice = false;
    return was;
  }

  /** The list and the play order as they are now, for "Devam et". */
  private void saveList() {
    VideoStore.Video v = active.song;
    if (v == null || v.id < 0) return;
    long[] ids = new long[playlist.size()];
    for (int k = 0; k < ids.length; k++) ids[k] = playlist.get(k).id;
    Ui.saveSession(this, Ui.MUSIC, ids, sira.index, listName);
    Ui.saveOrder(this, Ui.MUSIC, sira.order, sira.pos, sira.played);
  }

  /**
   * On: shuffles the songs not played yet, again at every press. Off: back to
   * the list's own order.
   */
  void setShuffle(boolean on) {
    sira.shuffle = on;
    Ui.setFlag(this, Ui.MUSIC + "karistir", on);
    sira.build();
    if (active.song != null && active.song.id >= 0) {
      Ui.saveOrder(this, Ui.MUSIC, sira.order, sira.pos, sira.played);
    }
    cancelIncoming();   // the next song may have changed
    preloadFailed = false;
    publishMetadata();
    publishState();
    changed();
  }

  /** Forgets which songs were played; the current one counts as the first of a new round. */
  void clearPlayed() {
    sira.played.clear();
    if (active.song != null) sira.played.add(sira.index);
    sira.build();
    if (active.song != null && active.song.id >= 0) {
      Ui.saveOrder(this, Ui.MUSIC, sira.order, sira.pos, sira.played);
    }
    cancelIncoming();
    preloadFailed = false;
    publishMetadata();
    publishState();
    changed();
  }

  void cycleRepeat() {
    sira.repeat = (sira.repeat + 1) % 3;
    Ui.setNumber(this, Ui.MUSIC + "tekrar", sira.repeat);
    sira.forgetNextRound();
    cancelIncoming();
    preloadFailed = false;
    publishState();
    changed();
  }

  void setMix(boolean on) {
    mix = on;
    Ui.setFlag(this, Ui.MUSIC + "mix", on);
    if (!on) cancelIncoming();
    changed();
  }

  void setSkipEdges(boolean on) {
    skipEdges = on;
    Ui.setFlag(this, Ui.MUSIC + "atla", on);
    cancelIncoming();   // its start point may have changed
    preloadFailed = false;
    changed();
  }

  void setSkipSilence(boolean on) {
    skipSilence = on;
    Ui.setFlag(this, Ui.MUSIC + "sessiz", on);
    if (on) findSilence(active);
    cancelIncoming();
    preloadFailed = false;
    changed();
  }

  private void savePosition() {
    Deck d = active;
    if (d == null || d.song == null || d.song.id < 0 || !d.prepared || d.done) return;
    Ui.saveSongPosition(this, d.song.id, d.position());
  }

  private final Runnable ticker = new Runnable() {
    @Override public void run() {
      long now = SystemClock.uptimeMillis();
      long dt = lastTick == 0 ? 0 : now - lastTick;
      lastTick = now;
      if (active.prepared && active.playing()) {
        barsAt = active.position();
        // Every 5 s: the Pi can lose power with the car at any moment.
        if (++ticks % (5000 / TICK_MS) == 0) savePosition();
        if (outgoing == null) {
          checkSilence(active.position());
          checkTransition(active.position());
        }
      }
      if (outgoing != null) {
        if (active.playing()) mixElapsed += dt;
        stepMix();
      }
      ui.postDelayed(this, TICK_MS);
    }
  };

  // --- audio focus -----------------------------------------------------------------------

  private boolean requestFocus() {
    if (focus == null) {
      focus = new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
          .setAudioAttributes(MUSIC)
          .setOnAudioFocusChangeListener(change -> {
            if (change == AudioManager.AUDIOFOCUS_LOSS
                || change == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT) {
              // Another player started: step aside.
              if (active.playing()) {
                pausedByFocus = change == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT;
                pause();
              }
            } else if (change == AudioManager.AUDIOFOCUS_GAIN && pausedByFocus) {
              pausedByFocus = false;
              play();
            }
          }).build();
    }
    return audio.requestAudioFocus(focus) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED;
  }

  // --- media session and notification --------------------------------------------------------

  private void setupSession() {
    session = new MediaSession(this, "MuzikOynatici");
    session.setCallback(new MediaSession.Callback() {
      @Override public void onPlay() { play(); }
      @Override public void onPause() { pause(); }
      @Override public void onStop() { pause(); }
      @Override public void onSeekTo(long pos) { seekTo(pos); }
      @Override public void onSkipToNext() { next(); }
      @Override public void onSkipToPrevious() { previous(); }
      @Override public void onFastForward() { seekTo(position() + SKIP_MS); }
      @Override public void onRewind() { seekTo(position() - SKIP_MS); }
    });
    session.setSessionActivity(PendingIntent.getActivity(this, 0,
        new Intent(this, MusicActivity.class), PendingIntent.FLAG_IMMUTABLE));
  }

  private void publishMetadata() {
    VideoStore.Video v = active.song;
    if (v == null) return;
    String byline = v.artist.isEmpty() ? v.album : v.artist;
    MediaMetadata.Builder b = new MediaMetadata.Builder()
        .putString(MediaMetadata.METADATA_KEY_TITLE, v.title)
        .putString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE, v.title)
        .putString(MediaMetadata.METADATA_KEY_ARTIST, v.artist)
        .putString(MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE, byline)
        .putString(MediaMetadata.METADATA_KEY_ALBUM, v.album.isEmpty() ? v.folder : v.album)
        .putLong(MediaMetadata.METADATA_KEY_DURATION, Math.max(0, active.duration))
        .putLong(MediaMetadata.METADATA_KEY_TRACK_NUMBER, sira.pos + 1)
        .putLong(MediaMetadata.METADATA_KEY_NUM_TRACKS, sira.order.length);
    if (cover != null) b.putBitmap(MediaMetadata.METADATA_KEY_ART, cover);
    session.setMetadata(b.build());
    if (foreground) goForeground();
  }

  private void publishState() {
    publishState(position());
  }

  /** Position plus its timestamp: readers extrapolate while PLAYING. */
  private void publishState(long at) {
    boolean playing = active.playing();
    int state;
    if (playing) state = PlaybackState.STATE_PLAYING;
    else if (active.mp != null && !active.prepared && wantPlaying) state = PlaybackState.STATE_BUFFERING;
    else state = PlaybackState.STATE_PAUSED;
    long actions = PlaybackState.ACTION_PLAY | PlaybackState.ACTION_PAUSE
        | PlaybackState.ACTION_PLAY_PAUSE | PlaybackState.ACTION_SEEK_TO
        | PlaybackState.ACTION_FAST_FORWARD | PlaybackState.ACTION_REWIND
        | PlaybackState.ACTION_STOP | PlaybackState.ACTION_SKIP_TO_PREVIOUS;
    if (sira.next(true) >= 0) actions |= PlaybackState.ACTION_SKIP_TO_NEXT;
    session.setPlaybackState(new PlaybackState.Builder()
        .setActions(actions)
        .setState(state, Math.max(0, at), playing ? 1f : 0f)
        .build());
    if (foreground) goForeground();
  }

  /**
   * The notification stays while the service lives (also when paused), so
   * the car can resume from the background without a new foreground start.
   */
  private void goForeground() {
    startForeground(NOTIFICATION, notification(), ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK);
    foreground = true;
  }

  /** From the settings: the notification's keys in the new language. */
  void languageChanged() {
    if (foreground) goForeground();
  }

  private Notification notification() {
    VideoStore.Video v = active == null ? null : active.song;
    boolean playing = active != null && active.playing();
    Notification.Builder b = new Notification.Builder(this, CHANNEL)
        .setSmallIcon(android.R.drawable.ic_media_play)
        .setContentTitle(v == null ? Dil.t("Müzik") : v.title)
        .setContentText(v == null ? "" : MusicStore.byline(v))
        .setOngoing(true)
        .setShowWhen(false)
        .setVisibility(Notification.VISIBILITY_PUBLIC)
        .setContentIntent(session.getController().getSessionActivity())
        .addAction(action(android.R.drawable.ic_media_previous, Dil.t("Önceki"), PREVIOUS))
        .addAction(playing ? action(android.R.drawable.ic_media_pause, Dil.t("Duraklat"), PLAY_PAUSE)
                           : action(android.R.drawable.ic_media_play, Dil.t("Oynat"), PLAY_PAUSE))
        .addAction(action(android.R.drawable.ic_media_next, Dil.t("Sonraki"), NEXT))
        .setStyle(new Notification.MediaStyle()
            .setMediaSession(session.getSessionToken())
            .setShowActionsInCompactView(0, 1, 2));
    if (cover != null) b.setLargeIcon(cover);
    return b.build();
  }

  private Notification.Action action(int icon, String label, String what) {
    PendingIntent pi = PendingIntent.getService(this, what.hashCode(),
        new Intent(this, MusicService.class).setAction(what), PendingIntent.FLAG_IMMUTABLE);
    return new Notification.Action.Builder(
        android.graphics.drawable.Icon.createWithResource(this, icon), label, pi).build();
  }
}
