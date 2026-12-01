package com.teslaandroid.oynatici;

import java.io.IOException;
import java.io.RandomAccessFile;
import java.util.HashMap;
import java.util.Map;

/**
 * Length of an MP4-family file from its own boxes. Same method as
 * mp4_file_duration in the configuration manager (verified on the Pi: 71
 * videos agree with MediaStore, 7 fragmented ones recovered, "Sorun Var"
 * 218471 ms vs XPlayer's 218472):
 *  1. `moov/mvhd` duration / timescale;
 *  2. if that is 0 (fragmented "iso6"), the end of the last fragment:
 *     per `traf`, `tfdt` start + `trun` sample durations (or the default
 *     from `tfhd`/`trex`), in the track's `mdhd` timescale.
 * Only box headers and the small moov/moof boxes are read.
 */
final class Mp4Duration {
  private Mp4Duration() {}

  static long read(String path) {
    if (path == null || path.isEmpty()) return 0;
    try (RandomAccessFile f = new RandomAccessFile(path, "r")) {
      long[] moov = find(f, 0, f.length(), "moov");
      if (moov == null || moov[1] > 8L * 1024 * 1024) return 0;
      byte[] m = new byte[(int) moov[1]];
      f.seek(moov[0]);
      f.readFully(m);
      long fromHeader = mvhd(m);
      long result = fromHeader > 0 ? fromHeader : fragmented(f, m);
      return result > 0 && result < 24L * 3600 * 1000 ? result : 0;
    } catch (IOException | RuntimeException e) {
      return 0;
    }
  }

  private static long be(byte[] b, int at, int n) {
    long v = 0;
    for (int i = 0; i < n; i++) v = (v << 8) | (b[at + i] & 0xFF);
    return v;
  }

  private static boolean is(byte[] b, int at, String type) {
    for (int i = 0; i < 4; i++) if (b[at + i] != (byte) type.charAt(i)) return false;
    return true;
  }

  /** [payload offset, payload size] of the first box named `type` in [start,end). */
  private static long[] find(RandomAccessFile f, long start, long end, String type) throws IOException {
    byte[] h = new byte[16];
    long at = start;
    for (int guard = 0; guard < 200000 && at + 8 <= end; guard++) {
      f.seek(at);
      f.readFully(h, 0, 8);
      long size = be(h, 0, 4);
      long header = 8;
      if (size == 1) {
        f.readFully(h, 8, 8);
        size = be(h, 8, 8);
        header = 16;
      } else if (size == 0) {
        size = end - at;
      }
      if (size < header || at + size > end) return null;
      if (is(h, 4, type)) return new long[] {at + header, size - header};
      at += size;
    }
    return null;
  }

  interface Child { void on(String type, int at, int size); }

  /** Calls fn for each child box inside b[from, from+len). */
  private static void children(byte[] b, int from, int len, Child fn) {
    int at = from, end = from + len;
    while (at + 8 <= end) {
      long size = be(b, at, 4);
      int header = 8;
      if (size == 1) {
        if (at + 16 > end) return;
        size = be(b, at + 8, 8);
        header = 16;
      } else if (size == 0) {
        size = end - at;
      }
      if (size < header || size > end - at) return;
      fn.on(new String(b, at + 4, 4, java.nio.charset.StandardCharsets.ISO_8859_1),
          at + header, (int) size - header);
      at += (int) size;
    }
  }

  private static long mvhd(byte[] m) {
    long[] out = {0};
    children(m, 0, m.length, (type, at, size) -> {
      if (!type.equals("mvhd") || size < 20) return;
      long timescale, duration;
      if (m[at] == 1 && size >= 32) {
        timescale = be(m, at + 20, 4);
        duration = be(m, at + 24, 8);
      } else {
        timescale = be(m, at + 12, 4);
        duration = be(m, at + 16, 4);
      }
      if (timescale > 0 && duration > 0 && duration != 0xFFFFFFFFL && duration != -1L) {
        out[0] = duration * 1000 / timescale;
      }
    });
    return out[0];
  }

  private static long fragmented(RandomAccessFile f, byte[] m) throws IOException {
    final Map<Long, long[]> tracks = new HashMap<>();   // id -> {timescale, defaultDuration}
    children(m, 0, m.length, (type, at, size) -> {
      if (type.equals("trak")) {
        long[] idScale = {0, 0};
        children(m, at, size, (t2, a2, s2) -> {
          if (t2.equals("tkhd") && s2 >= 24) idScale[0] = be(m, a2 + (m[a2] == 1 ? 20 : 12), 4);
          if (t2.equals("mdia")) {
            children(m, a2, s2, (t3, a3, s3) -> {
              if (t3.equals("mdhd") && s3 >= 24) idScale[1] = be(m, a3 + (m[a3] == 1 ? 20 : 12), 4);
            });
          }
        });
        if (idScale[0] > 0 && idScale[1] > 0) {
          tracks.computeIfAbsent(idScale[0], k -> new long[2])[0] = idScale[1];
        }
      } else if (type.equals("mvex")) {
        children(m, at, size, (t2, a2, s2) -> {
          if (t2.equals("trex") && s2 >= 16) {
            tracks.computeIfAbsent(be(m, a2 + 4, 4), k -> new long[2])[1] = be(m, a2 + 12, 4);
          }
        });
      }
    });
    if (tracks.isEmpty()) return 0;

    double endSeconds = 0;
    byte[] h = new byte[16];
    long at = 0, length = f.length();
    for (int guard = 0; guard < 200000 && at + 8 <= length; guard++) {
      f.seek(at);
      f.readFully(h, 0, 8);
      long size = be(h, 0, 4);
      long header = 8;
      if (size == 1) {
        f.readFully(h, 8, 8);
        size = be(h, 8, 8);
        header = 16;
      } else if (size == 0) {
        size = length - at;
      }
      if (size < header || at + size > length) break;
      if (is(h, 4, "moof") && size - header <= 4L * 1024 * 1024) {
        byte[] mf = new byte[(int) (size - header)];
        f.readFully(mf);
        double[] best = {endSeconds};
        children(mf, 0, mf.length, (type, a1, s1) -> {
          if (!type.equals("traf")) return;
          long[] st = {0, 0, 0, 0, 0};   // id, default duration, base, total, hasBase
          children(mf, a1, s1, (t2, a2, s2) -> {
            if (t2.equals("tfhd") && s2 >= 8) {
              long flags = be(mf, a2 + 1, 3);
              st[0] = be(mf, a2 + 4, 4);
              int off = 8;
              if ((flags & 0x1) != 0) off += 8;
              if ((flags & 0x2) != 0) off += 4;
              if ((flags & 0x8) != 0 && off + 4 <= s2) st[1] = be(mf, a2 + off, 4);
            } else if (t2.equals("tfdt") && s2 >= 8) {
              st[2] = mf[a2] == 1 && s2 >= 12 ? be(mf, a2 + 4, 8) : be(mf, a2 + 4, 4);
              st[4] = 1;
            } else if (t2.equals("trun") && s2 >= 8) {
              long flags = be(mf, a2 + 1, 3);
              long count = be(mf, a2 + 4, 4);
              int off = 8;
              if ((flags & 0x1) != 0) off += 4;
              if ((flags & 0x4) != 0) off += 4;
              if ((flags & 0x100) != 0) {
                int per = 4 + ((flags & 0x200) != 0 ? 4 : 0) + ((flags & 0x400) != 0 ? 4 : 0)
                    + ((flags & 0x800) != 0 ? 4 : 0);
                for (long s = 0; s < count && off + 4 <= s2; s++) {
                  st[3] += be(mf, a2 + off, 4);
                  off += per;
                }
              } else {
                long d = st[1];
                long[] tr = tracks.get(st[0]);
                if (d == 0 && tr != null) d = tr[1];
                st[3] += count * d;
              }
            }
          });
          long[] tr = tracks.get(st[0]);
          if (st[4] == 0 || tr == null || tr[0] == 0) return;
          double end = (double) (st[2] + st[3]) / tr[0];
          if (end > best[0]) best[0] = end;
        });
        endSeconds = best[0];
      }
      at += size;
    }
    return (long) (endSeconds * 1000);
  }
}
