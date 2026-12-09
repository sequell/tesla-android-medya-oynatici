package com.teslaandroid.oynatici;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.view.MotionEvent;
import android.view.View;

/**
 * The song's progress line. Thin while playing; held with a finger it grows
 * thick and follows the finger, and the song continues from where it is let
 * go, then the line thins again. The touch area is the whole view, much
 * taller than the line, so it is easy to catch on the car screen.
 */
final class Cubuk extends View {
  interface Listener {
    void onDrag(long at);      // the finger moved: show the target
    void onRelease(long at);   // let go: play from here
    default void onCancel() {} // taken away (the system cancelled the touch): no seek
  }

  private final Paint track = new Paint(Paint.ANTI_ALIAS_FLAG);
  private final Paint done = new Paint(Paint.ANTI_ALIAS_FLAG);
  private final Paint knob = new Paint(Paint.ANTI_ALIAS_FLAG);
  private final float thin, thick;
  private float line;            // current thickness, animated
  private ValueAnimator anim;
  private long max = 1, progress;
  private boolean held;
  private Listener listener;

  Cubuk(Context c) {
    super(c);
    thin = Ui.dp(c, 5);
    thick = Ui.dp(c, 14);
    line = thin;
    track.setColor(0x40FFFFFF);
    done.setColor(Ui.ACCENT);
    knob.setColor(Ui.TEXT);
    setClickable(true);
  }

  void setListener(Listener l) {
    listener = l;
  }

  void setMax(long m) {
    max = Math.max(1, m);
    invalidate();
  }

  /** From the player; ignored while the finger holds the line. */
  void setProgress(long p) {
    if (held) return;
    progress = Math.max(0, Math.min(max, p));
    invalidate();
  }

  boolean held() {
    return held;
  }

  private float left() {
    return getPaddingLeft() + thick / 2;
  }

  private float right() {
    return getWidth() - getPaddingRight() - thick / 2;
  }

  private long at(float x) {
    float f = (x - left()) / Math.max(1f, right() - left());
    return (long) (Math.max(0f, Math.min(1f, f)) * max);
  }

  @Override public boolean onTouchEvent(MotionEvent e) {
    switch (e.getActionMasked()) {
      case MotionEvent.ACTION_DOWN:
        held = true;
        getParent().requestDisallowInterceptTouchEvent(true);
        grow(true);
        progress = at(e.getX());
        if (listener != null) listener.onDrag(progress);
        invalidate();
        return true;
      case MotionEvent.ACTION_MOVE:
        progress = at(e.getX());
        if (listener != null) listener.onDrag(progress);
        invalidate();
        return true;
      case MotionEvent.ACTION_UP:
        held = false;
        grow(false);
        if (listener != null) listener.onRelease(at(e.getX()));
        return true;
      case MotionEvent.ACTION_CANCEL:
        held = false;
        grow(false);
        if (listener != null) listener.onCancel();
        return true;
      default:
        return true;
    }
  }

  private void grow(boolean big) {
    if (anim != null) anim.cancel();
    anim = ValueAnimator.ofFloat(line, big ? thick : thin);
    anim.setDuration(140);
    anim.addUpdateListener(a -> {
      line = (float) a.getAnimatedValue();
      invalidate();
    });
    anim.start();
  }

  @Override protected void onMeasure(int w, int h) {
    setMeasuredDimension(getDefaultSize(getSuggestedMinimumWidth(), w),
        resolveSize(Ui.dp(getContext(), 56), h));
  }

  @Override protected void onDraw(Canvas c) {
    float l = left(), r = right(), y = getHeight() / 2f, half = line / 2;
    c.drawRoundRect(l, y - half, r, y + half, half, half, track);
    float x = l + (r - l) * (progress / (float) max);
    c.drawRoundRect(l, y - half, Math.max(l + line, x), y + half, half, half, done);
    // The knob shows only while held, at the finger.
    if (held || line > thin + 1) c.drawCircle(x, y, line * 0.9f, knob);
  }
}
