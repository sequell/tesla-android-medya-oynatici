package com.teslaandroid.oynatici;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

/**
 * ⚙ Ayarlar / Settings, from the top bar (asked for, 9 Dec 2026): the language
 * (Türkçe / English), the colour theme (its own screen) and about, with the
 * project's GitHub address. A new language builds this screen again at once;
 * the screens behind it build themselves again when they come back, as after
 * a theme change.
 */
public final class AyarlarActivity extends Activity {
  static final String GITHUB = "https://github.com/sequell/tesla-android-medya-oynatici";

  private int themeSeen;

  @Override protected void onCreate(Bundle saved) {
    super.onCreate(saved);
    build();
  }

  @Override protected void onResume() {
    super.onResume();
    if (themeSeen != Ui.themeVersion) build();   // back from the theme screen
  }

  private void build() {
    themeSeen = Ui.themeVersion;
    getWindow().setStatusBarColor(Ui.SURFACE);
    getWindow().setNavigationBarColor(Ui.BG);
    LinearLayout root = new LinearLayout(this);
    root.setOrientation(LinearLayout.VERTICAL);
    root.setBackgroundColor(Ui.BG);
    root.addView(topBar());

    ScrollView scroll = new ScrollView(this);
    LinearLayout list = new LinearLayout(this);
    list.setOrientation(LinearLayout.VERTICAL);
    int p = Ui.dp(this, 16);
    list.setPadding(p, Ui.dp(this, 8), p, p);

    // Language: the names are written in their own language, so either can be found.
    list.addView(heading(Dil.t("Dil"), Dil.t("Uygulamanın yazıları")));
    LinearLayout langs = new LinearLayout(this);
    langs.addView(choice("Türkçe", !Dil.en, v -> setLanguage(false)), gap());
    langs.addView(choice("English", Dil.en, v -> setLanguage(true)), gap());
    list.addView(langs);

    list.addView(heading(Dil.t("Görünüm ve renkler"), Dil.t("Renkler ve köşeler")));
    LinearLayout themeRow = new LinearLayout(this);
    themeRow.addView(choice(Dil.t("🎨  Tema"), false,
        v -> startActivity(new Intent(this, TemaActivity.class))), gap());
    list.addView(themeRow);

    list.addView(heading(Dil.t("Hakkında"), null));
    LinearLayout about = new LinearLayout(this);
    about.setOrientation(LinearLayout.VERTICAL);
    int ip = Ui.dp(this, 16);
    about.setPadding(ip, ip, ip, ip);
    Ui.rounded(about, Ui.CARD, 14);
    about.addView(Ui.text(this, "Medya Oynatıcı", 18, Ui.TEXT, true));
    about.addView(Ui.text(this, Dil.f("Sürüm %s", version()), 13, Ui.SUBTEXT, false));
    TextView what = Ui.text(this, Dil.t("Tesla Android için açık kaynaklı video ve müzik oynatıcı. "
        + "Başlık, süre, konum ve kapağı Tesla'nın medya kartına eksiksiz verir."), 14, Ui.TEXT, false);
    what.setPadding(0, Ui.dp(this, 10), 0, Ui.dp(this, 10));
    about.addView(what);
    about.addView(Ui.text(this, Dil.t("Kaynak kod ve yeni sürümler (GitHub):"), 13, Ui.SUBTEXT, false));
    TextView link = Ui.text(this, GITHUB, 15, Ui.ACCENT, true);
    link.setPaintFlags(link.getPaintFlags() | android.graphics.Paint.UNDERLINE_TEXT_FLAG);
    link.setPadding(0, Ui.dp(this, 6), 0, Ui.dp(this, 10));
    link.setTextIsSelectable(false);
    link.setOnClickListener(v -> {
      try {
        startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(GITHUB)));
      } catch (Exception e) {
        // No browser on the device: the address stays written on the screen.
        Toast.makeText(this, Dil.t("Bağlantı açılamadı. Adres yukarıda yazılı."), Toast.LENGTH_LONG).show();
      }
    });
    about.addView(link);
    about.addView(Ui.text(this,
        Dil.t("Lisans: MIT. Tesla, Inc. veya Tesla Android projesiyle resmî bir bağı yoktur."),
        12, Ui.SUBTEXT, false));
    list.addView(about, new LinearLayout.LayoutParams(-1, -2));

    scroll.addView(list);
    root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
    setContentView(root);
  }

  private void setLanguage(boolean english) {
    if (english == Dil.en) return;
    Dil.set(this, english);
    Ui.themeVersion++;   // every screen behind builds itself again with the new texts
    MusicService s = MusicService.instance;
    if (s != null) s.languageChanged();
    build();
  }

  private String version() {
    try {
      return getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
    } catch (Exception e) {
      return "?";
    }
  }

  private LinearLayout topBar() {
    LinearLayout bar = new LinearLayout(this);
    bar.setGravity(Gravity.CENTER_VERTICAL);
    bar.setBackgroundColor(Ui.SURFACE);
    int p = Ui.dp(this, 12);
    bar.setPadding(p, p, p, p);
    TextView back = Ui.text(this, "‹", 28, Ui.TEXT, true);
    back.setPadding(Ui.dp(this, 4), 0, Ui.dp(this, 16), 0);
    back.setOnClickListener(v -> finish());
    bar.addView(back);
    bar.addView(Ui.text(this, Dil.t("⚙  Ayarlar"), 20, Ui.TEXT, true),
        new LinearLayout.LayoutParams(0, -2, 1));
    return bar;
  }

  private View heading(String title, String hint) {
    LinearLayout h = new LinearLayout(this);
    h.setOrientation(LinearLayout.VERTICAL);
    h.setPadding(0, Ui.dp(this, 18), 0, Ui.dp(this, 8));
    h.addView(Ui.text(this, title, 16, Ui.TEXT, true));
    if (hint != null) h.addView(Ui.text(this, hint, 12, Ui.SUBTEXT, false));
    return h;
  }

  /** A big button; the chosen one is filled. */
  private TextView choice(String label, boolean on, View.OnClickListener click) {
    TextView t = Ui.text(this, label, 17, on ? Ui.TEXT : Ui.SUBTEXT, true);
    t.setGravity(Gravity.CENTER);
    t.setPadding(Ui.dp(this, 26), Ui.dp(this, 14), Ui.dp(this, 26), Ui.dp(this, 14));
    Ui.rounded(t, on ? Ui.ACCENT_DIM : Ui.CARD, 14);
    t.setOnClickListener(click);
    return t;
  }

  private LinearLayout.LayoutParams gap() {
    LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
    lp.setMargins(0, 0, Ui.dp(this, 10), 0);
    return lp;
  }
}
