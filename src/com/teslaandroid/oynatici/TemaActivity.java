package com.teslaandroid.oynatici;

import android.app.Activity;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/**
 * Theme settings: ready-made themes, then a row of colours for each part
 * (accent, buttons, transport keys, background, bars, cards) and the corners.
 * A preview beside them shows every change at once; the other screens follow
 * when they come back.
 */
public final class TemaActivity extends Activity {
  private ScrollView scroll;

  @Override protected void onCreate(Bundle saved) {
    super.onCreate(saved);
    show(0);
  }

  /** Builds the screen with the colours as they are now, at the same scroll place. */
  private void show(int scrollY) {
    getWindow().setStatusBarColor(Ui.SURFACE);
    getWindow().setNavigationBarColor(Ui.BG);
    LinearLayout root = new LinearLayout(this);
    root.setOrientation(LinearLayout.VERTICAL);
    root.setBackgroundColor(Ui.BG);
    root.addView(topBar());

    boolean wide = getResources().getDisplayMetrics().widthPixels
        > getResources().getDisplayMetrics().heightPixels;
    LinearLayout body = new LinearLayout(this);
    body.setOrientation(wide ? LinearLayout.HORIZONTAL : LinearLayout.VERTICAL);

    scroll = new ScrollView(this);
    LinearLayout list = new LinearLayout(this);
    list.setOrientation(LinearLayout.VERTICAL);
    int p = Ui.dp(this, 16);
    list.setPadding(p, Ui.dp(this, 8), p, p);
    list.addView(heading(Dil.t("Hazır temalar"), null));
    list.addView(presets());
    for (int part = 0; part < Tema.LABEL.length; part++) {
      list.addView(heading(Dil.t(Tema.LABEL[part]), Dil.t(Tema.HINT[part])));
      list.addView(swatches(part));
    }
    list.addView(heading(Dil.t("Köşeler"), Dil.t("Düğmelerin, kartların ve panellerin yuvarlaklığı")));
    list.addView(corners());
    scroll.addView(list);

    View preview = preview();
    if (wide) {
      body.addView(scroll, new LinearLayout.LayoutParams(0, -1, 1.45f));
      LinearLayout.LayoutParams pp = new LinearLayout.LayoutParams(0, -1, 1);
      pp.setMargins(0, Ui.dp(this, 12), Ui.dp(this, 12), Ui.dp(this, 12));
      body.addView(preview, pp);
    } else {
      LinearLayout.LayoutParams pp = new LinearLayout.LayoutParams(-1, Ui.dp(this, 200));
      pp.setMargins(Ui.dp(this, 12), Ui.dp(this, 12), Ui.dp(this, 12), 0);
      body.addView(preview, pp);
      body.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
    }
    root.addView(body, new LinearLayout.LayoutParams(-1, 0, 1));
    setContentView(root);
    if (scrollY > 0) scroll.post(() -> scroll.scrollTo(0, scrollY));
  }

  private void changed() {
    show(scroll == null ? 0 : scroll.getScrollY());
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
    TextView title = Ui.text(this, Dil.t("🎨  Tema"), 20, Ui.TEXT, true);
    bar.addView(title, new LinearLayout.LayoutParams(0, -2, 1));
    TextView reset = Ui.text(this, Dil.t("Varsayılana dön"), 14, Ui.ACCENT, true);
    reset.setPadding(Ui.dp(this, 14), Ui.dp(this, 8), Ui.dp(this, 14), Ui.dp(this, 8));
    Ui.rounded(reset, Ui.CARD, 18);
    reset.setOnClickListener(v -> {
      Tema.preset(this, 0);
      Tema.setCorner(this, 2);
      changed();
    });
    bar.addView(reset);
    return bar;
  }

  private View heading(String title, String hint) {
    LinearLayout h = new LinearLayout(this);
    h.setOrientation(LinearLayout.VERTICAL);
    h.setPadding(0, Ui.dp(this, 14), 0, Ui.dp(this, 8));
    h.addView(Ui.text(this, title, 16, Ui.TEXT, true));
    if (hint != null) h.addView(Ui.text(this, hint, 12, Ui.SUBTEXT, false));
    return h;
  }

  private static HorizontalScrollView sideways(View row) {
    HorizontalScrollView s = new HorizontalScrollView(row.getContext());
    s.setHorizontalScrollBarEnabled(false);
    s.addView(row);
    return s;
  }

  /** One tile per ready-made theme: a small picture of it and its name. */
  private View presets() {
    LinearLayout row = new LinearLayout(this);
    int now = Tema.currentPreset();
    for (int k = 0; k < Tema.PRESET.length; k++) {
      final int which = k;
      int[] c = Tema.PRESET[k];
      LinearLayout tile = new LinearLayout(this);
      tile.setOrientation(LinearLayout.VERTICAL);
      tile.setGravity(Gravity.CENTER_HORIZONTAL);
      int tp = Ui.dp(this, 6);
      tile.setPadding(tp, tp, tp, tp);
      GradientDrawable frame = new GradientDrawable();
      frame.setCornerRadius(Ui.dp(this, 12) * Ui.CORNER);
      frame.setColor(Ui.CARD);
      if (k == now) frame.setStroke(Ui.dp(this, 3), Ui.ACCENT);
      tile.setBackground(frame);

      // The miniature: background, bar on top, a card and an accent button.
      LinearLayout mini = new LinearLayout(this);
      mini.setOrientation(LinearLayout.VERTICAL);
      mini.setClipToOutline(true);
      Ui.rounded(mini, c[Tema.BG], 8);
      View top = new View(this);
      top.setBackgroundColor(c[Tema.SURFACE]);
      mini.addView(top, new LinearLayout.LayoutParams(-1, Ui.dp(this, 12)));
      LinearLayout inner = new LinearLayout(this);
      inner.setGravity(Gravity.CENTER_VERTICAL);
      int ip = Ui.dp(this, 6);
      inner.setPadding(ip, ip, ip, ip);
      View card = new View(this);
      Ui.rounded(card, c[Tema.CARD], 4);
      inner.addView(card, new LinearLayout.LayoutParams(Ui.dp(this, 34), Ui.dp(this, 26)));
      LinearLayout side = new LinearLayout(this);
      side.setOrientation(LinearLayout.VERTICAL);
      side.setPadding(Ui.dp(this, 6), 0, 0, 0);
      View button = new View(this);
      Ui.rounded(button, c[Tema.BUTTON], 6);
      side.addView(button, new LinearLayout.LayoutParams(Ui.dp(this, 40), Ui.dp(this, 12)));
      View line = new View(this);
      line.setBackgroundColor(c[Tema.ACCENT]);
      LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(Ui.dp(this, 28), Ui.dp(this, 3));
      lp.setMargins(0, Ui.dp(this, 6), 0, 0);
      side.addView(line, lp);
      inner.addView(side);
      mini.addView(inner);
      tile.addView(mini, new LinearLayout.LayoutParams(Ui.dp(this, 104), -2));

      TextView name = Ui.text(this, Dil.t(Tema.PRESET_NAME[k]), 13, k == now ? Ui.ACCENT : Ui.TEXT, true);
      name.setPadding(0, Ui.dp(this, 6), 0, 0);
      tile.addView(name);
      tile.setOnClickListener(v -> {
        Tema.preset(this, which);
        changed();
      });
      LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(-2, -2);
      tl.setMargins(0, 0, Ui.dp(this, 10), 0);
      row.addView(tile, tl);
    }
    return sideways(row);
  }

  /** The colours offered for one part, round; the one in use has a ring. */
  private View swatches(int part) {
    LinearLayout row = new LinearLayout(this);
    row.setGravity(Gravity.CENTER_VERTICAL);
    int now = Tema.get(part);
    int size = Ui.dp(this, 44);
    for (int color : Tema.PALETTE[part]) {
      FrameLayout hit = new FrameLayout(this);
      View dot = new View(this);
      GradientDrawable d = new GradientDrawable();
      d.setShape(GradientDrawable.OVAL);
      d.setColor(color);
      // Dark colours on a dark screen: a faint edge so they can be seen.
      d.setStroke(Ui.dp(this, color == now ? 4 : 1), color == now ? Ui.TEXT : 0x33FFFFFF);
      dot.setBackground(d);
      hit.addView(dot, new FrameLayout.LayoutParams(size, size, Gravity.CENTER));
      if (color == now) {
        TextView tick = Ui.text(this, "✓", 18, light(color) ? 0xFF111111 : 0xFFFFFFFF, true);
        tick.setGravity(Gravity.CENTER);
        hit.addView(tick, new FrameLayout.LayoutParams(size, size, Gravity.CENTER));
      }
      hit.setOnClickListener(v -> {
        Tema.set(this, part, color);
        changed();
      });
      LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(size + Ui.dp(this, 10), size + Ui.dp(this, 6));
      row.addView(hit, lp);
    }
    return sideways(row);
  }

  private static boolean light(int c) {
    int r = (c >> 16) & 0xFF, g = (c >> 8) & 0xFF, b = c & 0xFF;
    return r * 299 + g * 587 + b * 114 > 150_000;
  }

  /** Four buttons, each drawn with the corners it stands for. */
  private View corners() {
    LinearLayout row = new LinearLayout(this);
    int now = Tema.corner(this);
    for (int k = 0; k < Tema.CORNER_NAME.length; k++) {
      final int which = k;
      TextView t = Ui.text(this, Dil.t(Tema.CORNER_NAME[k]), 15, k == now ? Ui.TEXT : Ui.SUBTEXT, true);
      t.setGravity(Gravity.CENTER);
      t.setPadding(Ui.dp(this, 18), Ui.dp(this, 12), Ui.dp(this, 18), Ui.dp(this, 12));
      GradientDrawable d = new GradientDrawable();
      d.setColor(k == now ? Ui.ACCENT_DIM : Ui.CARD);
      d.setCornerRadius(Ui.dp(this, 12) * Tema.CORNER[k]);
      t.setBackground(d);
      t.setOnClickListener(v -> {
        Tema.setCorner(this, which);
        changed();
      });
      LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
      lp.setMargins(0, 0, Ui.dp(this, 10), 0);
      row.addView(t, lp);
    }
    return sideways(row);
  }

  /** A small copy of the app in the colours chosen: bar, tabs, a card, a button, the keys. */
  private View preview() {
    LinearLayout box = new LinearLayout(this);
    box.setOrientation(LinearLayout.VERTICAL);
    box.setClipToOutline(true);
    GradientDrawable frame = new GradientDrawable();
    frame.setColor(Ui.BG);
    frame.setCornerRadius(Ui.dp(this, 14) * Ui.CORNER);
    frame.setStroke(Ui.dp(this, 1), 0x33FFFFFF);
    box.setBackground(frame);

    TextView label = Ui.text(this, Dil.t("Önizleme"), 12, Ui.SUBTEXT, true);
    label.setPadding(Ui.dp(this, 12), Ui.dp(this, 8), 0, Ui.dp(this, 4));
    box.addView(label);

    LinearLayout bar = new LinearLayout(this);
    bar.setGravity(Gravity.CENTER_VERTICAL);
    bar.setBackgroundColor(Ui.SURFACE);
    int bp = Ui.dp(this, 8);
    bar.setPadding(bp, bp, bp, bp);
    TextView on = Ui.text(this, Dil.t("🎬 Video"), 13, Ui.TEXT, true);
    on.setPadding(Ui.dp(this, 12), Ui.dp(this, 5), Ui.dp(this, 12), Ui.dp(this, 5));
    Ui.rounded(on, Ui.ACCENT_DIM, 16);
    bar.addView(on);
    TextView off = Ui.text(this, Dil.t("🎵 Müzik"), 13, Ui.SUBTEXT, true);
    off.setPadding(Ui.dp(this, 12), Ui.dp(this, 5), Ui.dp(this, 12), Ui.dp(this, 5));
    bar.addView(off, new LinearLayout.LayoutParams(0, -2, 1));
    TextView size = Ui.text(this, Dil.t("Görünüm"), 12, Ui.ACCENT, true);
    size.setPadding(Ui.dp(this, 10), Ui.dp(this, 5), Ui.dp(this, 10), Ui.dp(this, 5));
    Ui.rounded(size, Ui.CARD, 16);
    bar.addView(size);
    box.addView(bar);

    LinearLayout card = new LinearLayout(this);
    card.setGravity(Gravity.CENTER_VERTICAL);
    int cp = Ui.dp(this, 8);
    card.setPadding(cp, cp, cp, cp);
    Ui.rounded(card, Ui.CARD, 10);
    View thumb = new View(this);
    Ui.rounded(thumb, 0xFF3A4150, 6);
    card.addView(thumb, new LinearLayout.LayoutParams(Ui.dp(this, 64), Ui.dp(this, 36)));
    LinearLayout texts = new LinearLayout(this);
    texts.setOrientation(LinearLayout.VERTICAL);
    texts.setPadding(Ui.dp(this, 10), 0, 0, 0);
    texts.addView(Ui.text(this, Dil.t("Şarkı adı"), 14, Ui.TEXT, true));
    texts.addView(Ui.text(this, Dil.t("▶  Şimdi çalıyor"), 12, Ui.ACCENT, false));
    View progress = new View(this);
    progress.setBackgroundColor(Ui.ACCENT);
    LinearLayout.LayoutParams pl = new LinearLayout.LayoutParams(Ui.dp(this, 70), Ui.dp(this, 3));
    pl.setMargins(0, Ui.dp(this, 5), 0, 0);
    texts.addView(progress, pl);
    card.addView(texts);
    LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(-1, -2);
    int m = Ui.dp(this, 10);
    cl.setMargins(m, m, m, 0);
    box.addView(card, cl);

    TextView button = Ui.text(this, Dil.t("🔀  Karışık çal"), 14, Ui.TEXT, true);
    button.setGravity(Gravity.CENTER);
    button.setPadding(Ui.dp(this, 14), Ui.dp(this, 9), Ui.dp(this, 14), Ui.dp(this, 9));
    Ui.rounded(button, Ui.ACCENT_DIM, 14);
    LinearLayout.LayoutParams bl = new LinearLayout.LayoutParams(-2, -2);
    bl.setMargins(m, m, m, 0);
    bl.gravity = Gravity.START;
    box.addView(button, bl);

    LinearLayout keys = new LinearLayout(this);
    keys.setGravity(Gravity.CENTER);
    int k = Ui.dp(this, 46);
    keys.addView(new Icon(this, Icon.PREVIOUS, 0.5f), new LinearLayout.LayoutParams(k, k));
    keys.addView(new Icon(this, Icon.PAUSE, 0.55f), new LinearLayout.LayoutParams(k, k));
    keys.addView(new Icon(this, Icon.NEXT, 0.5f), new LinearLayout.LayoutParams(k, k));
    LinearLayout.LayoutParams kl = new LinearLayout.LayoutParams(-1, 0, 1);
    box.addView(keys, kl);
    return box;
  }
}
