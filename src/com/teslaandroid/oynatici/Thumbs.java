package com.teslaandroid.oynatici;

import android.content.Context;
import android.graphics.Bitmap;
import android.media.MediaMetadataRetriever;
import android.os.Handler;
import android.os.Looper;
import android.util.LruCache;
import android.util.Size;
import android.widget.ImageView;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Loads video thumbnails and album covers off the UI thread and keeps them in memory. */
final class Thumbs {
  private Thumbs() {}

  private static final ExecutorService POOL = Executors.newFixedThreadPool(2);
  private static final Handler MAIN = new Handler(Looper.getMainLooper());
  private static final LruCache<Long, Bitmap> CACHE =
      new LruCache<Long, Bitmap>((int) (Runtime.getRuntime().maxMemory() / 8)) {
        @Override protected int sizeOf(Long key, Bitmap b) { return b.getByteCount(); }
      };

  // Songs known to have no cover: not searched again on every scroll.
  private static final java.util.Set<Long> NO_COVER =
      java.util.Collections.newSetFromMap(new java.util.concurrent.ConcurrentHashMap<>());

  /** Shows the thumbnail of `v` in `view`; a recycled view is not overwritten. */
  static void load(Context c, VideoStore.Video v, ImageView view) {
    view.setTag(v.id);
    Bitmap hit = CACHE.get(v.id);
    if (hit != null) {
      view.setImageBitmap(hit);
      return;
    }
    // A song without a cover keeps the note; a video stays dark until its frame.
    if (v.audio) view.setImageBitmap(note());
    else view.setImageDrawable(null);
    if (v.audio && NO_COVER.contains(v.id)) return;
    final Context app = c.getApplicationContext();
    POOL.execute(() -> {
      Bitmap b = make(app, v, 512);
      if (b == null) {
        if (v.audio) NO_COVER.add(v.id);
        return;
      }
      CACHE.put(v.id, b);
      MAIN.post(() -> {
        if (Long.valueOf(v.id).equals(view.getTag())) view.setImageBitmap(b);
      });
    });
  }

  private static Bitmap note;
  private static int noteTheme = -1;   // the theme it was drawn in

  /** The stand-in for a song without a cover: a white note on the button colour. */
  static synchronized Bitmap note() {
    if (note != null && noteTheme == Ui.themeVersion) return note;
    Bitmap b = Bitmap.createBitmap(256, 256, Bitmap.Config.ARGB_8888);
    android.graphics.Canvas c = new android.graphics.Canvas(b);
    c.drawColor(Ui.ACCENT_DIM);
    android.graphics.Paint p = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
    p.setColor(Ui.TEXT);
    p.setTextSize(150);
    p.setTextAlign(android.graphics.Paint.Align.CENTER);
    android.graphics.Paint.FontMetrics m = p.getFontMetrics();
    c.drawText("♪", 128, 128 - (m.ascent + m.descent) / 2, p);
    note = b;
    noteTheme = Ui.themeVersion;
    return b;
  }

  /** Synchronous; also used for the media session cover. Null: a song without a cover. */
  static Bitmap make(Context c, VideoStore.Video v, int edge) {
    Bitmap hit = CACHE.get(v.id);
    if (hit != null) return hit;
    if (v.audio) return cover(c, v, edge);
    try {
      return c.getContentResolver().loadThumbnail(v.uri(), new Size(edge, edge * 9 / 16), null);
    } catch (Exception ignored) {
      // fragmented MP4s sometimes have no provider thumbnail: take a frame
    }
    MediaMetadataRetriever r = new MediaMetadataRetriever();
    try {
      r.setDataSource(c, v.uri());
      long at = Math.max(1000, VideoStore.duration(c, v) / 10) * 1000;   // µs
      Bitmap frame = r.getScaledFrameAtTime(at, MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
          edge, edge * 9 / 16);
      return frame;
    } catch (Exception e) {
      return null;
    } finally {
      try { r.release(); } catch (Exception ignored) { }
    }
  }

  /** The song's own picture: the provider's thumbnail, else the file's embedded art. */
  private static Bitmap cover(Context c, VideoStore.Video v, int edge) {
    try {
      return c.getContentResolver().loadThumbnail(v.uri(), new Size(edge, edge), null);
    } catch (Exception ignored) {
      // no cover known to the provider
    }
    MediaMetadataRetriever r = new MediaMetadataRetriever();
    try {
      r.setDataSource(c, v.uri());
      byte[] art = r.getEmbeddedPicture();
      if (art == null) return null;
      android.graphics.BitmapFactory.Options o = new android.graphics.BitmapFactory.Options();
      o.inJustDecodeBounds = true;
      android.graphics.BitmapFactory.decodeByteArray(art, 0, art.length, o);
      int sample = 1;
      while (Math.max(o.outWidth, o.outHeight) / (sample * 2) >= edge) sample *= 2;
      o = new android.graphics.BitmapFactory.Options();
      o.inSampleSize = sample;
      return android.graphics.BitmapFactory.decodeByteArray(art, 0, art.length, o);
    } catch (Exception e) {
      return null;
    } finally {
      try { r.release(); } catch (Exception ignored) { }
    }
  }
}
