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

  /** A frame whose height follows its width at 16:9. */
  static final class Wide extends FrameLayout {
    Wide(Context c) { super(c); }

    @Override protected void onMeasure(int w, int h) {
      int width = MeasureSpec.getSize(w);
      super.onMeasure(w, MeasureSpec.makeMeasureSpec(width * 9 / 16, MeasureSpec.EXACTLY));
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
  }

  static Holder make(Context c) {
    Holder h = new Holder();
    h.root = new LinearLayout(c);
    h.root.setOrientation(LinearLayout.VERTICAL);
    int pad = Ui.dp(c, 6);
    h.root.setPadding(pad, pad, pad, Ui.dp(c, 10));
    Ui.rounded(h.root, Ui.CARD, 10);

    Wide frame = new Wide(c);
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
    g.setColumnWidth(Ui.dp(a, Ui.THUMB_DP[Ui.thumbSize(a)]));
  }

  /** Top bar: optional back arrow, title, size toggle on the right. */
  static LinearLayout topBar(Activity a, String title, boolean back, Runnable onSize) {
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
    TextView t = Ui.text(a, title, 20, Ui.TEXT, true);
    t.setSingleLine(true);
    t.setEllipsize(android.text.TextUtils.TruncateAt.END);
    bar.addView(t, new LinearLayout.LayoutParams(0, -2, 1));
    TextView size = Ui.text(a, "", 14, Ui.ACCENT, true);
    size.setPadding(Ui.dp(a, 14), Ui.dp(a, 8), Ui.dp(a, 14), Ui.dp(a, 8));
    Ui.rounded(size, Ui.CARD, 18);
    size.setText("Boyut: " + Ui.THUMB_LABEL[Ui.thumbSize(a)]);
    size.setOnClickListener(v -> {
      int next = (Ui.thumbSize(a) + 1) % Ui.THUMB_DP.length;
      Ui.setThumbSize(a, next);
      size.setText("Boyut: " + Ui.THUMB_LABEL[next]);
      onSize.run();
    });
    bar.addView(size);
    return bar;
  }
}
