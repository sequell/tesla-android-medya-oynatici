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

/** Loads video thumbnails off the UI thread and keeps them in memory. */
final class Thumbs {
  private Thumbs() {}

  private static final ExecutorService POOL = Executors.newFixedThreadPool(2);
  private static final Handler MAIN = new Handler(Looper.getMainLooper());
  private static final LruCache<Long, Bitmap> CACHE =
      new LruCache<Long, Bitmap>((int) (Runtime.getRuntime().maxMemory() / 8)) {
        @Override protected int sizeOf(Long key, Bitmap b) { return b.getByteCount(); }
      };

  /** Shows the thumbnail of `v` in `view`; a recycled view is not overwritten. */
  static void load(Context c, VideoStore.Video v, ImageView view) {
    view.setTag(v.id);
    Bitmap hit = CACHE.get(v.id);
    if (hit != null) {
      view.setImageBitmap(hit);
      return;
    }
    view.setImageDrawable(null);
    final Context app = c.getApplicationContext();
    POOL.execute(() -> {
      Bitmap b = make(app, v, 512);
      if (b == null) return;
      CACHE.put(v.id, b);
      MAIN.post(() -> {
        if (Long.valueOf(v.id).equals(view.getTag())) view.setImageBitmap(b);
      });
    });
  }

  /** Synchronous; also used for the media session cover. */
  static Bitmap make(Context c, VideoStore.Video v, int edge) {
    Bitmap hit = CACHE.get(v.id);
    if (hit != null) return hit;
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
}
