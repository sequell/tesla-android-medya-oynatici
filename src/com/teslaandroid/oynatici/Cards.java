package com.teslaandroid.oynatici;

import android.app.Activity;
import android.content.Context;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.GridView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

/** The grid and card views shared by the folder and video screens. */
final class Cards {
  private Cards() {}

  /** A frame whose height follows its width: 16:9 for videos, square for album covers. */
  static final class Wide extends FrameLayout {
    private final boolean square;

    Wide(Context c, boolean square) {
      super(c);
      this.square = square;
    }

    @Override protected void onMeasure(int w, int h) {
      int width = MeasureSpec.getSize(w);
      int height = square ? width : width * 9 / 16;
      super.onMeasure(w, MeasureSpec.makeMeasureSpec(height, MeasureSpec.EXACTLY));
    }
  }

  static final class Holder {
    LinearLayout root;
    ImageView thumb;
    TextView badge;
    View progress;
    FrameLayout progressTrack;
    TextView title;
    TextView sub;
    TextView more;      // "⋮": the file's choices; shown only where files are managed
    boolean row;        // the list's row (Liste), not the grid's card
  }

  /** The card or the row, as the view is set now; `convert` is used again when it is the same kind. */
  static Holder get(Context c, View convert, boolean square) {
    boolean row = Ui.listView(c);
    if (convert != null && convert.getTag() instanceof Holder && ((Holder) convert.getTag()).row == row) {
      return (Holder) convert.getTag();
    }
    return row ? makeRow(c, square) : make(c, square);
  }

  /**
   * One row of the list view: the picture on the left (16:9, or square for an
   * album), with its length and the watched part, then the name and the line
   * under it, and "⋮" on the right where files are managed.
   */
  static Holder makeRow(Context c, boolean square) {
    Holder h = new Holder();
    h.row = true;
    h.root = new LinearLayout(c);
    h.root.setOrientation(LinearLayout.HORIZONTAL);
    h.root.setGravity(Gravity.CENTER_VERTICAL);
    int pad = Ui.dp(c, 6);
    h.root.setPadding(pad, pad, Ui.dp(c, 10), pad);
    Ui.rounded(h.root, Ui.CARD, 10);

    FrameLayout frame = new FrameLayout(c);
    h.thumb = new ImageView(c);
    h.thumb.setScaleType(ImageView.ScaleType.CENTER_CROP);
    h.thumb.setClipToOutline(true);
    Ui.rounded(h.thumb, Ui.SURFACE, 6);
    frame.addView(h.thumb, new FrameLayout.LayoutParams(-1, -1));
    h.badge = Ui.text(c, "", 11, Ui.TEXT, true);
    h.badge.setPadding(Ui.dp(c, 4), Ui.dp(c, 1), Ui.dp(c, 4), Ui.dp(c, 1));
    Ui.rounded(h.badge, Ui.OVERLAY, 4);
    FrameLayout.LayoutParams bp = new FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.END);
    bp.setMargins(0, 0, Ui.dp(c, 4), Ui.dp(c, 5));
    frame.addView(h.badge, bp);
    h.progressTrack = new FrameLayout(c);
    h.progress = new View(c);
    h.progress.setBackgroundColor(Ui.ACCENT);
    h.progressTrack.addView(h.progress, new FrameLayout.LayoutParams(0, -1));
    frame.addView(h.progressTrack, new FrameLayout.LayoutParams(-1, Ui.dp(c, 3), Gravity.BOTTOM));
    int ph = Ui.dp(c, 62);
    h.root.addView(frame, new LinearLayout.LayoutParams(square ? ph : ph * 16 / 9, ph));

    LinearLayout texts = new LinearLayout(c);
    texts.setOrientation(LinearLayout.VERTICAL);
    texts.setPadding(Ui.dp(c, 14), 0, Ui.dp(c, 8), 0);
    h.title = Ui.text(c, "", 16, Ui.TEXT, true);
    h.title.setSingleLine(true);
    h.title.setEllipsize(android.text.TextUtils.TruncateAt.END);
    texts.addView(h.title);
    h.sub = Ui.text(c, "", 13, Ui.SUBTEXT, false);
    h.sub.setSingleLine(true);
    h.sub.setEllipsize(android.text.TextUtils.TruncateAt.END);
    texts.addView(h.sub);
    h.root.addView(texts, new LinearLayout.LayoutParams(0, -2, 1));

    h.more = Ui.text(c, "⋮", 24, Ui.TEXT, true);
    h.more.setGravity(Gravity.CENTER);
    h.more.setVisibility(View.GONE);
    h.root.addView(h.more, new LinearLayout.LayoutParams(Ui.dp(c, 48), Ui.dp(c, 48)));

    h.root.setTag(h);
    return h;
  }

  static Holder make(Context c) {
    return make(c, false);
  }

  static Holder make(Context c, boolean square) {
    Holder h = new Holder();
    h.root = new LinearLayout(c);
    h.root.setOrientation(LinearLayout.VERTICAL);
    int pad = Ui.dp(c, 6);
    h.root.setPadding(pad, pad, pad, Ui.dp(c, 10));
    Ui.rounded(h.root, Ui.CARD, 10);

    Wide frame = new Wide(c, square);
    h.thumb = new ImageView(c);
    h.thumb.setScaleType(ImageView.ScaleType.CENTER_CROP);
    h.thumb.setBackgroundColor(Ui.SURFACE);
    h.thumb.setClipToOutline(true);
    Ui.rounded(h.thumb, Ui.SURFACE, 8);
    frame.addView(h.thumb, new FrameLayout.LayoutParams(-1, -1));

    h.badge = Ui.text(c, "", 12, Ui.TEXT, true);
    h.badge.setPadding(Ui.dp(c, 6), Ui.dp(c, 2), Ui.dp(c, 6), Ui.dp(c, 2));
    Ui.rounded(h.badge, Ui.OVERLAY, 4);
    FrameLayout.LayoutParams bp = new FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.END);
    bp.setMargins(0, 0, Ui.dp(c, 6), Ui.dp(c, 8));
    frame.addView(h.badge, bp);

    // Watched part of the video, as a thin bar under the picture.
    h.progressTrack = new FrameLayout(c);
    h.progress = new View(c);
    h.progress.setBackgroundColor(Ui.ACCENT);
    h.progressTrack.addView(h.progress, new FrameLayout.LayoutParams(0, -1));
    frame.addView(h.progressTrack,
        new FrameLayout.LayoutParams(-1, Ui.dp(c, 3), Gravity.BOTTOM));

    h.more = Ui.text(c, "⋮", 22, Ui.TEXT, true);
    h.more.setGravity(Gravity.CENTER);
    Ui.rounded(h.more, Ui.OVERLAY, 20);
    h.more.setVisibility(View.GONE);
    FrameLayout.LayoutParams mp = new FrameLayout.LayoutParams(Ui.dp(c, 40), Ui.dp(c, 40),
        Gravity.TOP | Gravity.END);
    mp.setMargins(0, Ui.dp(c, 6), Ui.dp(c, 6), 0);
    frame.addView(h.more, mp);

    h.root.addView(frame, new LinearLayout.LayoutParams(-1, -2));

    h.title = Ui.text(c, "", 14, Ui.TEXT, true);
    h.title.setMaxLines(2);
    h.title.setEllipsize(android.text.TextUtils.TruncateAt.END);
    h.title.setPadding(Ui.dp(c, 2), Ui.dp(c, 8), Ui.dp(c, 2), 0);
    h.root.addView(h.title);

    h.sub = Ui.text(c, "", 12, Ui.SUBTEXT, false);
    h.sub.setPadding(Ui.dp(c, 2), Ui.dp(c, 2), Ui.dp(c, 2), 0);
    h.root.addView(h.sub);

    h.root.setTag(h);
    return h;
  }

  /** Fraction 0..1 of the bar; hidden at 0. */
  static void setProgress(Holder h, float fraction) {
    if (fraction <= 0) {
      h.progressTrack.setVisibility(View.INVISIBLE);
      return;
    }
    h.progressTrack.setVisibility(View.VISIBLE);
    h.progressTrack.post(() -> {
      ViewGroup.LayoutParams p = h.progress.getLayoutParams();
      p.width = Math.round(h.progressTrack.getWidth() * Math.min(1f, fraction));
      h.progress.setLayoutParams(p);
    });
  }

  static GridView grid(Activity a) {
    GridView g = new GridView(a);
    g.setNumColumns(GridView.AUTO_FIT);
    g.setStretchMode(GridView.STRETCH_COLUMN_WIDTH);
    int gap = Ui.dp(a, 12);
    g.setHorizontalSpacing(gap);
    g.setVerticalSpacing(gap);
    g.setPadding(gap, gap, gap, gap);
    g.setClipToPadding(false);
    g.setSelector(new android.graphics.drawable.ColorDrawable(0));
    applySize(a, g);
    return g;
  }

  static void applySize(Activity a, GridView g) {
    if (Ui.listView(a)) {
      g.setNumColumns(1);
      g.setVerticalSpacing(Ui.dp(a, 8));
    } else {
      g.setNumColumns(GridView.AUTO_FIT);
      g.setVerticalSpacing(Ui.dp(a, 12));
      g.setColumnWidth(Ui.dp(a, Ui.THUMB_DP[Ui.thumbSize(a)]));
    }
  }

  /** A large, easy to hit button ("Karışık başlat"). */
  static TextView bigButton(Context c, String label, View.OnClickListener click) {
    TextView t = Ui.text(c, label, 17, Ui.TEXT, true);
    t.setGravity(Gravity.CENTER);
    t.setSingleLine(true);
    t.setEllipsize(android.text.TextUtils.TruncateAt.END);
    t.setPadding(Ui.dp(c, 16), Ui.dp(c, 16), Ui.dp(c, 16), Ui.dp(c, 16));
    Ui.rounded(t, Ui.ACCENT_DIM, 14);
    t.setOnClickListener(click);
    return t;
  }

  /** Half of a row, with a small gap around. */
  static LinearLayout.LayoutParams half(Context c) {
    LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1);
    int m = Ui.dp(c, 5);
    lp.setMargins(m, 0, m, 0);
    return lp;
  }

  /** Top bar: optional back arrow, title, size toggle on the right. */
  static LinearLayout topBar(Activity a, String title, boolean back, Runnable onSize) {
    TextView t = Ui.text(a, title, 20, Ui.TEXT, true);
    t.setSingleLine(true);
    t.setEllipsize(android.text.TextUtils.TruncateAt.END);
    return topBar(a, t, back, onSize);
  }

  /** The same bar with any view in the title's place (the Video | Müzik switch). */
  static LinearLayout topBar(Activity a, View head, boolean back, Runnable onSize) {
    LinearLayout bar = new LinearLayout(a);
    bar.setOrientation(LinearLayout.HORIZONTAL);
    bar.setGravity(Gravity.CENTER_VERTICAL);
    bar.setBackgroundColor(Ui.SURFACE);
    int p = Ui.dp(a, 12);
    bar.setPadding(p, p, p, p);
    if (back) {
      TextView b = Ui.text(a, "‹", 28, Ui.TEXT, true);
      b.setPadding(Ui.dp(a, 4), 0, Ui.dp(a, 16), 0);
      b.setOnClickListener(v -> a.finish());
      bar.addView(b);
    }
    bar.addView(head, new LinearLayout.LayoutParams(0, -2, 1));
    // Settings: language, the colour theme, about (asked for, 9 Dec 2026).
    TextView theme = Ui.text(a, Dil.t("⚙  Ayarlar"), 14, Ui.ACCENT, true);
    theme.setPadding(Ui.dp(a, 14), Ui.dp(a, 8), Ui.dp(a, 14), Ui.dp(a, 8));
    Ui.rounded(theme, Ui.CARD, 18);
    theme.setOnClickListener(v -> a.startActivity(new android.content.Intent(a, AyarlarActivity.class)));
    LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(-2, -2);
    tlp.setMargins(0, 0, Ui.dp(a, 8), 0);
    bar.addView(theme, tlp);
    TextView size = Ui.text(a, "", 14, Ui.ACCENT, true);
    size.setPadding(Ui.dp(a, 14), Ui.dp(a, 8), Ui.dp(a, 14), Ui.dp(a, 8));
    Ui.rounded(size, Ui.CARD, 18);
    // Küçük → Orta → Büyük → Liste → Küçük ...
    size.setText(Dil.f("Görünüm: %s", Dil.t(Ui.THUMB_LABEL[Ui.thumbSize(a)])));
    size.setOnClickListener(v -> {
      int next = (Ui.thumbSize(a) + 1) % Ui.THUMB_LABEL.length;
      Ui.setThumbSize(a, next);
      size.setText(Dil.f("Görünüm: %s", Dil.t(Ui.THUMB_LABEL[next])));
      onSize.run();
    });
    bar.addView(size);
    return bar;
  }
}
