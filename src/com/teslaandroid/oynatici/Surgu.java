package com.teslaandroid.oynatici;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.view.MotionEvent;
import android.view.View;

/**
 * The equalizer's slider, upright (a band: up is more, down is less) or
 * lying (Bass, Tiz: right is more). 0 is marked in the middle and the
 * coloured part runs from 0 to the value, so plus and minus are seen at a
 * glance. The whole view is the touch area: easy to catch on the car screen.
 * Values are in millibels, in steps of `step`.
 */
final class Surgu extends View {
  interface Listener {
    void onChange(int value);
  }

  private final boolean upright;
  private int min = -1500, max = 1500, step = 100, value;
  private Listener listener;
  private final Paint track = new Paint(Paint.ANTI_ALIAS_FLAG);
  private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
  private final Paint zero = new Paint(Paint.ANTI_ALIAS_FLAG);
  private final Paint knob = new Paint(Paint.ANTI_ALIAS_FLAG);
  private final float line, knobR;

  Surgu(Context c, boolean upright) {
    super(c);
    this.upright = upright;
    line = Ui.dp(c, 8);
    knobR = Ui.dp(c, 13);
    track.setColor(0x33FFFFFF);
    fill.setColor(Ui.ACCENT);
    zero.setColor(Ui.SUBTEXT);
    zero.setStrokeWidth(Ui.dp(c, 2));
    knob.setColor(Ui.TEXT);
    setClickable(true);
  }

  void setRange(int min, int max, int step) {
    this.min = min;
    this.max = Math.max(min + 1, max);
    this.step = Math.max(1, step);
    invalidate();
  }

  void setListener(Listener l) {
    listener = l;
  }

  /** From the settings; does not call the listener. */
  void setValue(int v) {
    value = Math.max(min, Math.min(max, v));
    invalidate();
  }

  int value() {
    return value;
  }

  @Override public void setEnabled(boolean on) {
    super.setEnabled(on);
    setAlpha(on ? 1f : 0.35f);
  }

  // Track ends: the knob stays whole inside the view.
  private float from() {
    return knobR + (upright ? getPaddingTop() : getPaddingLeft());
  }

  private float to() {
    return (upright ? getHeight() - getPaddingBottom() : getWidth() - getPaddingRight()) - knobR;
  }

  /** Where `v` is along the track (upright: max at the top). */
  private float at(int v) {
    float f = (v - min) / (float) (max - min);
    return upright ? to() - (to() - from()) * f : from() + (to() - from()) * f;
  }

  private int valueAt(float pos) {
    float f = (pos - from()) / Math.max(1f, to() - from());
    if (upright) f = 1f - f;
    f = Math.max(0f, Math.min(1f, f));
    int v = Math.round((min + f * (max - min)) / (float) step) * step;
    return Math.max(min, Math.min(max, v));
  }

  @Override public boolean onTouchEvent(MotionEvent e) {
    if (!isEnabled()) return false;
    switch (e.getActionMasked()) {
      case MotionEvent.ACTION_DOWN:
        getParent().requestDisallowInterceptTouchEvent(true);
        // fall through
      case MotionEvent.ACTION_MOVE: {
        int v = valueAt(upright ? e.getY() : e.getX());
        if (v != value) {
          value = v;
          invalidate();
          if (listener != null) listener.onChange(v);
        }
        return true;
      }
      default:
        return true;
    }
  }

  @Override protected void onMeasure(int w, int h) {
    int thick = Ui.dp(getContext(), 48);
    if (upright) {
      setMeasuredDimension(resolveSize(thick, w), getDefaultSize(Ui.dp(getContext(), 160), h));
    } else {
      setMeasuredDimension(getDefaultSize(Ui.dp(getContext(), 160), w), resolveSize(thick, h));
    }
  }

  @Override protected void onDraw(Canvas c) {
    float mid = upright ? getWidth() / 2f : getHeight() / 2f;
    float half = line / 2;
    float a = from() - half, b = to() + half;
    float z = at(Math.max(min, Math.min(max, 0)));
    float p = at(value);
    if (upright) {
      c.drawRoundRect(mid - half, a, mid + half, b, half, half, track);
      c.drawRect(mid - half, Math.min(z, p), mid + half, Math.max(z, p), fill);
      c.drawLine(mid - knobR * 1.3f, z, mid + knobR * 1.3f, z, zero);
      c.drawCircle(mid, p, knobR, knob);
    } else {
      c.drawRoundRect(a, mid - half, b, mid + half, half, half, track);
      c.drawRect(Math.min(z, p), mid - half, Math.max(z, p), mid + half, fill);
      c.drawLine(z, mid - knobR * 1.3f, z, mid + knobR * 1.3f, zero);
      c.drawCircle(p, mid, knobR, knob);
    }
  }
}
