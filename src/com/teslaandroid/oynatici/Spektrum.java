package com.teslaandroid.oynatici;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Shader;
import android.view.View;

/**
 * Winamp-style bars: the song's bands (scanned by Sessiz) played back at the
 * song's position. Bars jump up at once and fall slowly; a small cap marks
 * each bar's recent peak and drops after a moment. Paused, they sink.
 */
final class Spektrum extends View {
  interface Source {
    byte[] bars();        // null: not scanned (yet)
    long position();
    boolean playing();
  }

  private static final float FALL = 0.9f;        // of the full height per second
  private static final float CAP_FALL = 0.45f;
  private static final long CAP_HOLD_MS = 400;

  private final Paint bar = new Paint(Paint.ANTI_ALIAS_FLAG);
  private final Paint cap = new Paint(Paint.ANTI_ALIAS_FLAG);
  private final float[] level = new float[Sessiz.BANDS];
  private final float[] peak = new float[Sessiz.BANDS];
  private final long[] peakAt = new long[Sessiz.BANDS];
  private Source source;
  private long last;
  private boolean running;

  Spektrum(Context c) {
    super(c);
    cap.setColor(Ui.TEXT);
  }

  void setSource(Source s) {
    source = s;
  }

  /** From the screen's onResume / onPause. */
  void run(boolean on) {
    running = on;
    last = 0;
    if (on) postInvalidateOnAnimation();
  }

  @Override protected void onSizeChanged(int w, int h, int ow, int oh) {
    // Green at the bottom, yellow, then red at the top, like the old players.
    bar.setShader(new LinearGradient(0, h, 0, 0,
        new int[] {0xFF22C55E, 0xFF22C55E, 0xFFEAB308, 0xFFEF4444},
        new float[] {0f, 0.5f, 0.78f, 1f}, Shader.TileMode.CLAMP));
  }

  @Override protected void onDraw(Canvas c) {
    long now = android.os.SystemClock.uptimeMillis();
    float dt = last == 0 ? 0 : Math.min(0.1f, (now - last) / 1000f);
    last = now;
    byte[] data = source == null ? null : source.bars();
    boolean playing = source != null && source.playing();
    int frames = data == null ? 0 : data.length / Sessiz.BANDS;
    float pos = source == null ? 0 : source.position() / (float) Sessiz.FRAME_MS;
    int f0 = (int) pos;
    float t = pos - f0;

    float w = getWidth(), h = getHeight();
    float slot = w / Sessiz.BANDS, gap = Math.max(2f, slot * 0.18f);
    float capH = Math.max(3f, h * 0.025f);
    boolean moving = false;
    for (int b = 0; b < Sessiz.BANDS; b++) {
      float target = 0;
      if (playing && frames > 0 && f0 < frames) {
        float a = (data[f0 * Sessiz.BANDS + b] & 0xFF) / 255f;
        float z = f0 + 1 < frames ? (data[(f0 + 1) * Sessiz.BANDS + b] & 0xFF) / 255f : a;
        target = a + (z - a) * t;
      }
      // Up at once, down slowly.
      level[b] = target >= level[b] ? target : Math.max(target, level[b] - FALL * dt);
      if (level[b] >= peak[b]) {
        peak[b] = level[b];
        peakAt[b] = now;
      } else if (now - peakAt[b] > CAP_HOLD_MS) {
        peak[b] = Math.max(level[b], peak[b] - CAP_FALL * dt);
      }
      if (level[b] > 0.001f || peak[b] > 0.001f) moving = true;

      float x0 = b * slot + gap / 2, x1 = (b + 1) * slot - gap / 2;
      float top = h - capH * 2 - (h - capH * 2) * level[b];
      if (level[b] > 0.001f) c.drawRect(x0, top, x1, h, bar);
      float py = h - capH * 2 - (h - capH * 2) * peak[b];
      c.drawRect(x0, py - capH, x1, py, cap);
    }
    if (running && (playing || moving)) postInvalidateOnAnimation();
  }
}
