package com.teslaandroid.oynatici;

import android.content.Context;
import android.content.SharedPreferences;

/**
 * The colour theme: ready-made themes, the colours offered for each part, and
 * the saved choice. The colours live in {@link Ui}; every screen reads them
 * when it builds its views, and a screen built under an older theme builds
 * itself again when it comes back ({@link Ui#themeVersion}).
 */
final class Tema {
  private Tema() {}

  // The parts that can be coloured, in the order of the settings screen.
  static final int ACCENT = 0, BUTTON = 1, ICON = 2, BG = 3, SURFACE = 4, CARD = 5;

  static final String[] LABEL = {"Vurgu rengi", "Buton rengi", "Tuş rengi", "Arka plan",
      "Üst çubuk ve paneller", "Kartlar"};
  static final String[] HINT = {
      "Seçili yazılar, ilerleme çizgisi, etkin öğeler",
      "Büyük düğmeler, etkin sekme",
      "Oynat, duraklat, önceki, sonraki simgeleri",
      "Ekranların zemini",
      "Üst çubuk, alt çubuk, açılır paneller",
      "Klasör, şarkı ve video kartları"};
  private static final String[] KEY = {"tema_vurgu", "tema_buton", "tema_tus", "tema_zemin",
      "tema_yuzey", "tema_kart"};

  /** The colours offered for each part. */
  static final int[][] PALETTE = {
      {0xFF14B8A6, 0xFF3B82F6, 0xFF0EA5E9, 0xFF6366F1, 0xFFA855F7, 0xFFEC4899,
       0xFFEF4444, 0xFFF97316, 0xFFF59E0B, 0xFF22C55E, 0xFF84CC16, 0xFFCBD5E1},
      {0xFF0F766E, 0xFF1D4ED8, 0xFF0369A1, 0xFF4338CA, 0xFF7E22CE, 0xFFBE185D,
       0xFFB91C1C, 0xFFC2410C, 0xFFB45309, 0xFF15803D, 0xFF4D7C0F, 0xFF475569},
      {0xFFECEFF4, 0xFFFFFFFF, 0xFF14B8A6, 0xFF3B82F6, 0xFF0EA5E9, 0xFFA855F7,
       0xFFEC4899, 0xFFEF4444, 0xFFF97316, 0xFFF59E0B, 0xFF22C55E, 0xFF94A3B8},
      {0xFF0E1116, 0xFF000000, 0xFF0B1220, 0xFF0F172A, 0xFF120E1A, 0xFF120C0E,
       0xFF140F0C, 0xFF0C120E, 0xFF111111, 0xFF18181B, 0xFF1A1A1A},
      {0xFF171C24, 0xFF0A0A0A, 0xFF111A2E, 0xFF1E293B, 0xFF1B1526, 0xFF1C1316,
       0xFF1F1712, 0xFF13201A, 0xFF1C1C1C, 0xFF27272A, 0xFF262626},
      {0xFF202734, 0xFF161616, 0xFF1A2540, 0xFF334155, 0xFF261D36, 0xFF281B1F,
       0xFF2A1F18, 0xFF1B2B22, 0xFF2A2A2A, 0xFF3F3F46, 0xFF333333}};

  /** Ready-made themes: name, then the six colours in the order above. */
  static final String[] PRESET_NAME = {"Turkuaz", "Okyanus", "Mor", "Gün batımı", "Yakut",
      "Orman", "Gece", "Grafit"};
  static final int[][] PRESET = {
      {0xFF14B8A6, 0xFF0F766E, 0xFFECEFF4, 0xFF0E1116, 0xFF171C24, 0xFF202734},
      {0xFF3B82F6, 0xFF1D4ED8, 0xFFECEFF4, 0xFF0B1220, 0xFF111A2E, 0xFF1A2540},
      {0xFFA855F7, 0xFF7E22CE, 0xFFECEFF4, 0xFF120E1A, 0xFF1B1526, 0xFF261D36},
      {0xFFF97316, 0xFFC2410C, 0xFFECEFF4, 0xFF140F0C, 0xFF1F1712, 0xFF2A1F18},
      {0xFFEF4444, 0xFFB91C1C, 0xFFECEFF4, 0xFF120C0E, 0xFF1C1316, 0xFF281B1F},
      {0xFF22C55E, 0xFF15803D, 0xFFECEFF4, 0xFF0C120E, 0xFF13201A, 0xFF1B2B22},
      {0xFF14B8A6, 0xFF0F766E, 0xFFFFFFFF, 0xFF000000, 0xFF0A0A0A, 0xFF161616},
      {0xFFCBD5E1, 0xFF475569, 0xFFFFFFFF, 0xFF18181B, 0xFF27272A, 0xFF3F3F46}};

  /** Corners: how much of each element's own rounding is kept. */
  static final String[] CORNER_NAME = {"Keskin", "Az", "Normal", "Yuvarlak"};
  static final float[] CORNER = {0f, 0.45f, 1f, 1.7f};
  private static final int CORNER_DEFAULT = 2;

  static int get(int part) {
    switch (part) {
      case ACCENT: return Ui.ACCENT;
      case BUTTON: return Ui.ACCENT_DIM;
      case ICON: return Ui.ICON;
      case BG: return Ui.BG;
      case SURFACE: return Ui.SURFACE;
      default: return Ui.CARD;
    }
  }

  private static void put(int part, int color) {
    switch (part) {
      case ACCENT: Ui.ACCENT = color; break;
      case BUTTON: Ui.ACCENT_DIM = color; break;
      case ICON: Ui.ICON = color; break;
      case BG: Ui.BG = color; break;
      case SURFACE: Ui.SURFACE = color; break;
      default: Ui.CARD = color; break;
    }
  }

  static int corner(Context c) {
    int v = Ui.prefs(c).getInt("tema_kose", CORNER_DEFAULT);
    return v < 0 || v >= CORNER.length ? CORNER_DEFAULT : v;
  }

  /** At the start of the app: the saved theme, or the first ready-made one. */
  static void load(Context c) {
    SharedPreferences p = Ui.prefs(c);
    for (int i = 0; i < KEY.length; i++) put(i, p.getInt(KEY[i], PRESET[0][i]));
    Ui.CORNER = CORNER[corner(c)];
  }

  static void set(Context c, int part, int color) {
    put(part, color);
    Ui.prefs(c).edit().putInt(KEY[part], color).apply();
    Ui.themeVersion++;
  }

  static void preset(Context c, int which) {
    SharedPreferences.Editor e = Ui.prefs(c).edit();
    for (int i = 0; i < KEY.length; i++) {
      put(i, PRESET[which][i]);
      e.putInt(KEY[i], PRESET[which][i]);
    }
    e.apply();
    Ui.themeVersion++;
  }

  static void setCorner(Context c, int which) {
    Ui.CORNER = CORNER[which];
    Ui.prefs(c).edit().putInt("tema_kose", which).apply();
    Ui.themeVersion++;
  }

  /** The ready-made theme the colours match now, or -1 (changed by hand). */
  static int currentPreset() {
    for (int k = 0; k < PRESET.length; k++) {
      boolean same = true;
      for (int i = 0; i < KEY.length && same; i++) same = PRESET[k][i] == get(i);
      if (same) return k;
    }
    return -1;
  }
}
