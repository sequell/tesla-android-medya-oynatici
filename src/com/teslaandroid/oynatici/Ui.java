package com.teslaandroid.oynatici;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.util.TypedValue;
import android.view.View;
import android.widget.TextView;

/** Colours, sizes and the small persistent memory shared by the screens. */
final class Ui {
  private Ui() {}

  // Dark slate with a teal accent; deliberately our own palette.
  static final int BG = Color.parseColor("#0E1116");
  static final int SURFACE = Color.parseColor("#171C24");
  static final int CARD = Color.parseColor("#202734");
  static final int ACCENT = Color.parseColor("#14B8A6");
  static final int ACCENT_DIM = Color.parseColor("#0F766E");
  static final int TEXT = Color.parseColor("#ECEFF4");
  static final int SUBTEXT = Color.parseColor("#9AA4B2");
  static final int OVERLAY = Color.parseColor("#B3000000");

  /** Thumbnail widths in dp for the three sizes (small, medium, large). */
  static final int[] THUMB_DP = {150, 210, 300};
  static final String[] THUMB_LABEL = {"Küçük", "Orta", "Büyük"};

  static int dp(Context c, float v) {
    return Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v,
        c.getResources().getDisplayMetrics()));
  }

  static TextView text(Context c, String s, float sp, int color, boolean bold) {
    TextView t = new TextView(c);
    t.setText(s);
    t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
    t.setTextColor(color);
    if (bold) t.setTypeface(t.getTypeface(), android.graphics.Typeface.BOLD);
    return t;
  }

  static void rounded(View v, int color, float radiusDp) {
    GradientDrawable d = new GradientDrawable();
    d.setColor(color);
    d.setCornerRadius(dp(v.getContext(), radiusDp));
    v.setBackground(d);
  }

  /** "1:02:03" or "3:07"; "--:--" when unknown. */
  static String time(long ms) {
    if (ms <= 0) return "--:--";
    long s = ms / 1000;
    long h = s / 3600, m = (s % 3600) / 60, sec = s % 60;
    return h > 0 ? String.format(java.util.Locale.ROOT, "%d:%02d:%02d", h, m, sec)
                 : String.format(java.util.Locale.ROOT, "%d:%02d", m, sec);
  }

  static String size(long bytes) {
    if (bytes <= 0) return "";
    double mb = bytes / (1024.0 * 1024.0);
    return mb >= 1024 ? String.format(java.util.Locale.ROOT, "%.1f GB", mb / 1024)
                      : String.format(java.util.Locale.ROOT, "%.0f MB", mb);
  }

  // --- memory -------------------------------------------------------------
  // Everything the player must not forget across a restart of the app or the
  // Pi: per-video position, the last playlist with its index, the thumbnail
  // size. SharedPreferences are committed synchronously at the important
  // moments because the Pi is often switched off with the car.

  static SharedPreferences prefs(Context c) {
    return c.getSharedPreferences("hafiza", Context.MODE_PRIVATE);
  }

  static int thumbSize(Context c) {
    int v = prefs(c).getInt("kucuk_resim", 1);
    return v < 0 || v >= THUMB_DP.length ? 1 : v;
  }

  static void setThumbSize(Context c, int v) {
    prefs(c).edit().putInt("kucuk_resim", v).apply();
  }

  // Player settings: karistir, tekrar (0 off, 1 list, 2 one), atla (intro and
  // outro), mix (cross-fade between videos), hiz (playback speed).
  static boolean flag(Context c, String key, boolean fallback) {
    return prefs(c).getBoolean(key, fallback);
  }

  static void setFlag(Context c, String key, boolean value) {
    prefs(c).edit().putBoolean(key, value).apply();
  }

  static int number(Context c, String key, int fallback) {
    return prefs(c).getInt(key, fallback);
  }

  static void setNumber(Context c, String key, int value) {
    prefs(c).edit().putInt(key, value).apply();
  }

  static float speed(Context c) {
    return prefs(c).getFloat("hiz", 1f);
  }

  static void setSpeed(Context c, float value) {
    prefs(c).edit().putFloat("hiz", value).apply();
  }

  /** Like time(), but 0 is "0:00" (a position, not an unknown length). */
  static String clock(long ms) {
    return ms < 1000 ? "0:00" : time(ms);
  }

  static long position(Context c, long id) {
    return prefs(c).getLong("konum_" + id, 0);
  }

  static void savePosition(Context c, long id, long ms, long duration) {
    SharedPreferences.Editor e = prefs(c).edit();
    // Near the end counts as watched: next time it starts from the top.
    if (ms < 5000 || (duration > 0 && ms > duration - 5000)) e.remove("konum_" + id);
    else e.putLong("konum_" + id, ms);
    e.commit();
  }

  /** The last playlist: ids in order, the index playing, the folder name. */
  static void saveSession(Context c, long[] ids, int index, String name) {
    StringBuilder b = new StringBuilder();
    for (long id : ids) {
      if (b.length() > 0) b.append(',');
      b.append(id);
    }
    prefs(c).edit().putString("son_liste", b.toString()).putInt("son_sira", index)
        .putString("son_ad", name == null ? "" : name).commit();
  }

  static long[] lastIds(Context c) {
    String s = prefs(c).getString("son_liste", "");
    if (s.isEmpty()) return new long[0];
    String[] parts = s.split(",");
    long[] ids = new long[parts.length];
    int n = 0;
    for (String p : parts) {
      try {
        ids[n++] = Long.parseLong(p);
      } catch (NumberFormatException ignored) {
        // a damaged entry is skipped
      }
    }
    return java.util.Arrays.copyOf(ids, n);
  }

  /**
   * The shuffled play order (playlist indexes) and the position in it. Without
   * it a restart drew a new order with the current video first, so "30 / 462"
   * came back as "1 / 462" (2 Dec 2026).
   */
  static void saveOrder(Context c, int[] order, int pos, java.util.Collection<Integer> played) {
    prefs(c).edit().putString("son_dizi", csv(order)).putInt("son_dizi_sira", pos)
        .putString("son_calinan", csv(played.stream().mapToInt(Integer::intValue).toArray()))
        .commit();
  }

  private static String csv(int[] values) {
    StringBuilder b = new StringBuilder();
    for (int i : values) {
      if (b.length() > 0) b.append(',');
      b.append(i);
    }
    return b.toString();
  }

  static int[] lastOrder(Context c) {
    return ints(prefs(c).getString("son_dizi", ""));
  }

  /** Playlist indexes played in this round, in the order they were played. */
  static int[] lastPlayed(Context c) {
    return ints(prefs(c).getString("son_calinan", ""));
  }

  private static int[] ints(String s) {
    if (s.isEmpty()) return new int[0];
    String[] parts = s.split(",");
    int[] order = new int[parts.length];
    try {
      for (int i = 0; i < parts.length; i++) order[i] = Integer.parseInt(parts[i]);
    } catch (NumberFormatException e) {
      return new int[0];   // damaged: a new order is drawn
    }
    return order;
  }

  static int lastOrderPos(Context c) {
    return prefs(c).getInt("son_dizi_sira", -1);
  }

  static int lastIndex(Context c) {
    return prefs(c).getInt("son_sira", 0);
  }

  static String lastName(Context c) {
    return prefs(c).getString("son_ad", "");
  }
}
