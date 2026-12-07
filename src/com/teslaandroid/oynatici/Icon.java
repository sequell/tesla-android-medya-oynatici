package com.teslaandroid.oynatici;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.view.View;

/**
 * Transport icons drawn as plain white shapes. The text glyphs (⏸ ⏮ ⏭) were
 * drawn by the colour emoji font, so pause came out orange; shapes are white
 * and sharp at any size.
 */
final class Icon extends View {
  static final int PLAY = 0, PAUSE = 1, PREVIOUS = 2, NEXT = 3, FULLSCREEN = 4, EXIT_FULLSCREEN = 5;

  private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
  private final Paint line = new Paint(Paint.ANTI_ALIAS_FLAG);
  private final Path path = new Path();
  private final RectF rect = new RectF();
  private int kind;
  private final float scale;   // the glyph's share of the touch area

  Icon(Context c, int kind, float scale) {
    super(c);
    this.kind = kind;
    this.scale = scale;
    paint.setColor(Ui.ICON);
    paint.setStyle(Paint.Style.FILL);
    line.setColor(Ui.ICON);
    line.setStyle(Paint.Style.STROKE);
    line.setStrokeCap(Paint.Cap.ROUND);
    line.setStrokeJoin(Paint.Join.ROUND);
    setClickable(true);
    // Light round highlight under the finger, so a press is visible.
    setBackground(new android.graphics.drawable.RippleDrawable(
        android.content.res.ColorStateList.valueOf(0x40FFFFFF), null,
        new android.graphics.drawable.ShapeDrawable(new android.graphics.drawable.shapes.OvalShape())));
  }

  void setKind(int kind) {
    if (this.kind == kind) return;
    this.kind = kind;
    invalidate();
  }

  @Override protected void onDraw(Canvas canvas) {
    float w = getWidth(), h = getHeight();
    float s = Math.min(w, h) * scale;          // glyph box edge
    float l = (w - s) / 2, t = (h - s) / 2;    // its top-left corner
    float r = Math.max(2f, s * 0.06f);         // corner rounding of the bars
    path.reset();
    switch (kind) {
      case PLAY:
        // Optically centred: a triangle's weight sits left of its box centre.
        triangle(l + s * 0.18f, t + s * 0.05f, l + s * 0.95f, t + s * 0.5f, t + s * 0.95f);
        canvas.drawPath(path, paint);
        break;
      case PAUSE:
        rect.set(l + s * 0.18f, t + s * 0.08f, l + s * 0.40f, t + s * 0.92f);
        canvas.drawRoundRect(rect, r, r, paint);
        rect.set(l + s * 0.60f, t + s * 0.08f, l + s * 0.82f, t + s * 0.92f);
        canvas.drawRoundRect(rect, r, r, paint);
        break;
      case NEXT:
        triangle(l + s * 0.10f, t + s * 0.12f, l + s * 0.72f, t + s * 0.5f, t + s * 0.88f);
        canvas.drawPath(path, paint);
        rect.set(l + s * 0.74f, t + s * 0.12f, l + s * 0.88f, t + s * 0.88f);
        canvas.drawRoundRect(rect, r, r, paint);
        break;
      case PREVIOUS:
        // NEXT mirrored.
        path.moveTo(l + s * 0.90f, t + s * 0.12f);
        path.lineTo(l + s * 0.28f, t + s * 0.5f);
        path.lineTo(l + s * 0.90f, t + s * 0.88f);
        path.close();
        canvas.drawPath(path, paint);
        rect.set(l + s * 0.12f, t + s * 0.12f, l + s * 0.26f, t + s * 0.88f);
        canvas.drawRoundRect(rect, r, r, paint);
        break;
      case FULLSCREEN:
      case EXIT_FULLSCREEN: {
        // Four corner brackets: pointing out to enter, pointing in to leave.
        line.setStrokeWidth(Math.max(2f, s * 0.1f));
        boolean out = kind == FULLSCREEN;
        float a = s * 0.12f, b = s * 0.40f;   // bracket from the edge in to b
        for (int corner = 0; corner < 4; corner++) {
          float sx = corner % 2 == 0 ? 1 : -1, sy = corner < 2 ? 1 : -1;
          float cx = sx > 0 ? l : l + s, cy = sy > 0 ? t : t + s;
          path.reset();
          if (out) {
            path.moveTo(cx + sx * a, cy + sy * b);
            path.lineTo(cx + sx * a, cy + sy * a);
            path.lineTo(cx + sx * b, cy + sy * a);
          } else {
            path.moveTo(cx + sx * a, cy + sy * b);
            path.lineTo(cx + sx * b, cy + sy * b);
            path.lineTo(cx + sx * b, cy + sy * a);
          }
          canvas.drawPath(path, line);
        }
        break;
      }
      default:
        break;
    }
  }

  /** A dark round backdrop, for an icon that sits on the picture itself. */
  Icon withBackdrop() {
    android.graphics.drawable.GradientDrawable dot = new android.graphics.drawable.GradientDrawable();
    dot.setShape(android.graphics.drawable.GradientDrawable.OVAL);
    dot.setColor(Ui.OVERLAY);
    setBackground(new android.graphics.drawable.RippleDrawable(
        android.content.res.ColorStateList.valueOf(0x40FFFFFF), dot, null));
    return this;
  }

  /** Right-pointing triangle: left edge at x0 from yTop to yBottom, tip at (x1, yMid). */
  private void triangle(float x0, float yTop, float x1, float yMid, float yBottom) {
    path.moveTo(x0, yTop);
    path.lineTo(x1, yMid);
    path.lineTo(x0, yBottom);
    path.close();
  }
}
