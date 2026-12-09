package com.teslaandroid.oynatici;

import android.content.Context;
import android.media.audiofx.Equalizer;

/**
 * The equalizer, one for music and video alike: Android's own Equalizer
 * effect on an audio session (the music service's, the video screen's; both
 * players of a mix share their session). The settings are one, so a change
 * is heard at once wherever something plays. What is heard is
 *   the bands of a ready-made setting (Pop, Rock...) or the user's own ("Özel"),
 *   plus Bass on the low bands and Tiz on the high bands.
 * Everything is remembered; off means the effect is bypassed.
 */
final class Ekolayzir {
  static final int CUSTOM = -1;

  /** Every equalizer on a session now; a change of the settings goes to all. Main thread. */
  private static final java.util.List<Ekolayzir> LIVE = new java.util.ArrayList<>();
  static final int TONE_MAX = 1000;   // Bass / Tiz: ±10 dB, in millibels

  private Equalizer eq;
  private final Context c;
  short bands;
  short min, max;         // band level range, mB
  private String[] presetNames = new String[0];
  private short[][] presetLevels = new short[0][];

  Ekolayzir(Context context, int audioSession) {
    c = context;
    try {
      eq = new Equalizer(0, audioSession);
      bands = eq.getNumberOfBands();
      short[] range = eq.getBandLevelRange();
      min = range[0];
      max = range[1];
      int n = eq.getNumberOfPresets();
      presetNames = new String[n];
      presetLevels = new short[n][bands];
      for (short p = 0; p < n; p++) {
        presetNames[p] = eq.getPresetName(p);
        eq.usePreset(p);
        for (short b = 0; b < bands; b++) presetLevels[p][b] = eq.getBandLevel(b);
      }
      apply();
      LIVE.add(this);
    } catch (Throwable t) {
      // The device has no equalizer effect: the screen says so.
      eq = null;
    }
  }

  boolean available() {
    return eq != null && bands > 0;
  }

  void release() {
    LIVE.remove(this);
    if (eq != null) {
      try { eq.release(); } catch (Exception ignored) { }
    }
    eq = null;
  }

  // --- settings (remembered) ---------------------------------------------------

  boolean on() {
    return Ui.flag(c, "eq_acik", false);
  }

  int preset() {
    int p = Ui.number(c, "eq_hazir", 0);
    return p == CUSTOM || (p >= 0 && p < presetNames.length) ? p : 0;
  }

  int bass() {
    return Ui.number(c, "eq_bas", 0);
  }

  int treble() {
    return Ui.number(c, "eq_tiz", 0);
  }

  /** The preset names in the chosen language (Android gives them in English). */
  String[] presets() {
    String[] out = new String[presetNames.length];
    for (int i = 0; i < out.length; i++) out[i] = Dil.en ? presetNames[i] : turkish(presetNames[i]);
    return out;
  }

  void setOn(boolean v) {
    Ui.setFlag(c, "eq_acik", v);
    applyAll();
  }

  void setPreset(int p) {
    Ui.setNumber(c, "eq_hazir", p);
    applyAll();
  }

  void setBass(int mB) {
    Ui.setNumber(c, "eq_bas", clampTone(mB));
    applyAll();
  }

  void setTreble(int mB) {
    Ui.setNumber(c, "eq_tiz", clampTone(mB));
    applyAll();
  }

  /**
   * One band moved by hand: from now on "Özel". Coming from a ready-made
   * setting, its bands are the starting point.
   */
  void setBand(int band, int mB) {
    short[] levels = base();
    levels[band] = (short) Math.max(min, Math.min(max, mB));
    StringBuilder b = new StringBuilder();
    for (short l : levels) {
      if (b.length() > 0) b.append(',');
      b.append(l);
    }
    Ui.prefs(c).edit().putString("eq_ozel", b.toString()).putInt("eq_hazir", CUSTOM).apply();
    applyAll();
  }

  /** Flat custom bands, no Bass or Tiz. */
  void reset() {
    Ui.prefs(c).edit().remove("eq_ozel").putInt("eq_hazir", CUSTOM)
        .putInt("eq_bas", 0).putInt("eq_tiz", 0).apply();
    applyAll();
  }

  /** The bands before Bass and Tiz: the ready-made setting's, or the user's own. */
  short[] base() {
    short[] out = new short[bands];
    int p = preset();
    if (p >= 0 && p < presetLevels.length) {
      System.arraycopy(presetLevels[p], 0, out, 0, bands);
      return out;
    }
    String[] parts = Ui.prefs(c).getString("eq_ozel", "").split(",");
    if (parts.length == bands) {
      try {
        for (int i = 0; i < bands; i++) out[i] = Short.parseShort(parts[i]);
      } catch (NumberFormatException e) {
        java.util.Arrays.fill(out, (short) 0);
      }
    }
    return out;
  }

  /** "60 Hz", "3,6 kHz". */
  String bandName(int band) {
    if (eq == null) return "";
    int hz = eq.getCenterFreq((short) band) / 1000;
    if (hz < 1000) return hz + " Hz";
    String k = new java.math.BigDecimal(hz / 1000.0).setScale(hz < 10_000 ? 1 : 0,
        java.math.RoundingMode.HALF_UP).stripTrailingZeros().toPlainString();
    return k.replace('.', ',') + " kHz";
  }

  /** What each band gets of Bass (the lowest ones) and Tiz (the highest ones). */
  private float bassShare(int band) {
    float f = bands <= 1 ? 0 : band / (float) (bands - 1);
    return Math.max(0f, 1f - f * 2.5f);      // 5 bands: 1, 0.375, 0, 0, 0
  }

  private float trebleShare(int band) {
    float f = bands <= 1 ? 0 : band / (float) (bands - 1);
    return Math.max(0f, (f - 0.6f) / 0.4f);  // 5 bands: 0, 0, 0, 0.375, 1
  }

  void apply() {
    if (eq == null) return;
    try {
      short[] levels = base();
      int bass = bass(), treble = treble();
      for (short b = 0; b < bands; b++) {
        int l = Math.round(levels[b] + bass * bassShare(b) + treble * trebleShare(b));
        eq.setBandLevel(b, (short) Math.max(min, Math.min(max, l)));
      }
      eq.setEnabled(on());
    } catch (Exception ignored) {
      // the effect was taken away (another app with priority): the music still plays
    }
  }

  /** The settings changed: every equalizer follows. */
  private static void applyAll() {
    for (Ekolayzir e : new java.util.ArrayList<>(LIVE)) e.apply();
  }

  private static int clampTone(int mB) {
    return Math.max(-TONE_MAX, Math.min(TONE_MAX, mB));
  }

  /** Android's preset names in Turkish. */
  private static String turkish(String name) {
    if (name == null) return "";
    switch (name) {
      case "Normal": return "Normal";
      case "Classical": return "Klasik";
      case "Dance": return "Dans";
      case "Flat": return "Düz";
      case "Folk": return "Halk";
      case "Heavy Metal": return "Heavy Metal";
      case "Hip Hop": return "Hip Hop";
      case "Jazz": return "Caz";
      case "Pop": return "Pop";
      case "Rock": return "Rock";
      default: return name;
    }
  }
}
