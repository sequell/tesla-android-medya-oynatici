package com.teslaandroid.oynatici;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Shader;
import android.view.View;
import java.util.Random;

/**
 * Three small bars over a cover that jump up and down at random while the
 * music plays, only to show that it is playing (not the song's sound, unlike
 * Spektrum). Stopped, they are hidden and the drawing stops.
 */
final class Dans extends View {
  private static final int N = 3;
  private final float[] level = new float[N], target = new float[N];
  private final long[] next = new long[N];
  private final Random random = new Random();
  private final Paint bar = new Paint(Paint.ANTI_ALIAS_FLAG);
  private boolean playing;
  private long last;

  Dans(Context c) {
    super(c);
    // Dark under the bars, so they show on any cover.
    setBackground(new android.graphics.drawable.GradientDrawable(
        android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM,
        new int[] {0x00000000, 0xA0000000}));
  }

  /** Also after the view was hidden: the drawing starts again. Stopped, the cover is left clear. */
  void setPlaying(boolean on) {
    if (on != playing) last = 0;
    playing = on;
    setVisibility(on ? VISIBLE : INVISIBLE);
    postInvalidateOnAnimation();
  }

  @Override protected void onSizeChanged(int w, int h, int ow, int oh) {
    // The colours of the music screen's bars: green, then yellow at the top.
    bar.setShader(new LinearGradient(0, h, 0, 0,
        new int[] {0xFF22C55E, 0xFF22C55E, 0xFFEAB308},
        new float[] {0f, 0.6f, 1f}, Shader.TileMode.CLAMP));
  }

  @Override protected void onDraw(Canvas c) {
    long now = android.os.SystemClock.uptimeMillis();
    float dt = last == 0 ? 0 : Math.min(0.1f, (now - last) / 1000f);
    last = now;
    float w = getWidth(), h = getHeight();
    float slot = w * 0.7f / N, gap = slot * 0.28f;
    float x = (w - slot * N) / 2f;
    float pad = h * 0.1f;
    boolean moving = false;
    for (int i = 0; i < N; i++) {
      if (playing && now >= next[i]) {
        target[i] = 0.2f + random.nextFloat() * 0.8f;
        next[i] = now + 110 + random.nextInt(200);
      }
      if (!playing) target[i] = 0;
      level[i] += (target[i] - level[i]) * Math.min(1f, dt * 14f);
      if (level[i] > 0.01f) moving = true;
      float top = h - pad - (h - pad * 2) * level[i];
      if (level[i] > 0.01f) {
        c.drawRoundRect(x + i * slot + gap / 2, top, x + (i + 1) * slot - gap / 2, h - pad,
            gap / 2, gap / 2, bar);
      }
    }
    if ((playing || moving) && isShown()) postInvalidateOnAnimation();
  }
}
