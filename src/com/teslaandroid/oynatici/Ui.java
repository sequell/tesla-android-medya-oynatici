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

  // The theme's colours (see Tema): set from the saved choice when the app
  // starts and when the user changes them; the values here are the default.
  static int BG = Color.parseColor("#0E1116");
  static int SURFACE = Color.parseColor("#171C24");
  static int CARD = Color.parseColor("#202734");
  static int ACCENT = Color.parseColor("#14B8A6");
  static int ACCENT_DIM = Color.parseColor("#0F766E");
  /** The transport icons (play, pause, previous, next). */
  static int ICON = Color.parseColor("#ECEFF4");
  /** How much of every element's own corner rounding is kept (0 = square). */
  static float CORNER = 1f;
  /** Raised on every theme change; a screen built under an older one builds itself again. */
  static int themeVersion;
  static final int TEXT = Color.parseColor("#ECEFF4");
  static final int SUBTEXT = Color.parseColor("#9AA4B2");
  static final int OVERLAY = Color.parseColor("#B3000000");

  /** Thumbnail widths in dp for the three sizes (small, medium, large); then the list. */
  static final int[] THUMB_DP = {150, 210, 300};
  static final String[] THUMB_LABEL = {"Küçük", "Orta", "Büyük", "Liste"};
  /** The fourth view: one row per folder or video, picture on the left. */
  static final int LIST = 3;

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
    d.setCornerRadius(dp(v.getContext(), radiusDp * CORNER));
    v.setBackground(d);
  }

  /** The panels over the picture: the bar colour, a little see-through. */
  static int panel() {
    return 0xF2000000 | (SURFACE & 0x00FFFFFF);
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
    return v < 0 || v > LIST ? 1 : v;
  }

  static boolean listView(Context c) {
    return thumbSize(c) == LIST;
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
    saveSession(c, "", ids, index, name);
  }

  // The music player keeps its own last list under the same keys with "m_"
  // in front (MUSIC), so the video and the music "Devam et" cards never mix.
  static final String MUSIC = "m_";

  static void saveSession(Context c, String p, long[] ids, int index, String name) {
    StringBuilder b = new StringBuilder();
    for (long id : ids) {
      if (b.length() > 0) b.append(',');
      b.append(id);
    }
    prefs(c).edit().putString(p + "son_liste", b.toString()).putInt(p + "son_sira", index)
        .putString(p + "son_ad", name == null ? "" : name).commit();
  }

  static long[] lastIds(Context c) {
    return lastIds(c, "");
  }

  static long[] lastIds(Context c, String p) {
    String s = prefs(c).getString(p + "son_liste", "");
    if (s.isEmpty()) return new long[0];
    String[] parts = s.split(",");
    long[] ids = new long[parts.length];
    int n = 0;
    for (String part : parts) {
      try {
        ids[n] = Long.parseLong(part);
        n++;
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
    saveOrder(c, "", order, pos, played);
  }

  static void saveOrder(Context c, String p, int[] order, int pos,
      java.util.Collection<Integer> played) {
    prefs(c).edit().putString(p + "son_dizi", csv(order)).putInt(p + "son_dizi_sira", pos)
        .putString(p + "son_calinan", csv(played.stream().mapToInt(Integer::intValue).toArray()))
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
    return lastOrder(c, "");
  }

  static int[] lastOrder(Context c, String p) {
    return ints(prefs(c).getString(p + "son_dizi", ""));
  }

  /** Playlist indexes played in this round, in the order they were played. */
  static int[] lastPlayed(Context c) {
    return lastPlayed(c, "");
  }

  static int[] lastPlayed(Context c, String p) {
    return ints(prefs(c).getString(p + "son_calinan", ""));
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
    return lastOrderPos(c, "");
  }

  static int lastOrderPos(Context c, String p) {
    return prefs(c).getInt(p + "son_dizi_sira", -1);
  }

  static int lastIndex(Context c) {
    return lastIndex(c, "");
  }

  static int lastIndex(Context c, String p) {
    return prefs(c).getInt(p + "son_sira", 0);
  }

  static String lastName(Context c) {
    return lastName(c, "");
  }

  static String lastName(Context c, String p) {
    return prefs(c).getString(p + "son_ad", "");
  }

  /** Which side the opening screen shows: false videos, true music. */
  static boolean musicMode(Context c) {
    return prefs(c).getBoolean("mod_muzik", false);
  }

  static void setMusicMode(Context c, boolean on) {
    prefs(c).edit().putBoolean("mod_muzik", on).apply();
  }

  /**
   * Where the current song of the last music list stopped. Only one position
   * is kept for music: a song is short, and per-song positions would make
   * every song of an album start in the middle the next time round.
   */
  static long songPosition(Context c, long id) {
    return prefs(c).getLong(MUSIC + "konum_id", -1) == id ? prefs(c).getLong(MUSIC + "konum", 0) : 0;
  }

  static void saveSongPosition(Context c, long id, long ms) {
    prefs(c).edit().putLong(MUSIC + "konum_id", id).putLong(MUSIC + "konum", Math.max(0, ms)).commit();
  }
}
