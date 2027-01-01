package labs.wolfflex.spectrum;

import static labs.wolfflex.spectrum.Engine.*;

import android.content.*;
import android.graphics.*;
import android.view.*;

final class Plot extends View {
  final Paint p = new Paint(3);
  final Main app;
  final int W = 420, H = 90;
  final Bitmap strip = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888);
  int[] pixels = new int[W * H], palette = new int[121];
  int theme = -1;
  int cursor = -1;
  float l, r;

  Plot(Main a) {
    super(a);
    app = a;
    setClickable(true);
    setContentDescription("Frequency graph and waterfall. Tap to measure a frequency.");
  }

  void palette(int t) {
    theme = t;
    for (int i = 0; i < 121; i++) {
      float v = i / 120f;
      if (t == 3) palette[i] = Color.rgb((int) (245 * v), (int) (248 * v), (int) (32 + 220 * v));
      else
        palette[i] =
            Color.HSVToColor(
                new float[] {
                  t == 0 ? 235 - 114 * v : t == 1 ? 295 - 250 * v : 345 + 55 * v,
                  .92f - .65f * v * v,
                  Math.min(1, .12f + v * 1.4f)
                });
    }
  }

  float norm(float v) {
    return Math.max(0, Math.min(1, (v - app.floor) / (float) -app.floor));
  }

  public boolean onTouchEvent(MotionEvent e) {
    if (e.getAction() == MotionEvent.ACTION_UP && r > l) {
      cursor =
          clamp(
              Math.round((e.getX() - l) / (r - l) * (app.hi() - app.lo()) + app.lo()),
              app.lo(),
              app.hi() - 1);
      performClick();
      invalidate();
    }
    return true;
  }

  public boolean performClick() {
    super.performClick();
    return true;
  }

  void trace(Canvas c, float[] v, float top, float bottom, int color) {
    Path line = new Path();
    int a = app.lo(), b = app.hi();
    for (int i = a; i < b; i++) {
      float x = l + (i - a) * (r - l) / (b - a), y = bottom - (bottom - top) * norm(v[i]);
      if (i == a) line.moveTo(x, y);
      else line.lineTo(x, y);
    }
    p.setStyle(Paint.Style.STROKE);
    p.setStrokeWidth(app.dp(1));
    p.setColor(color);
    c.drawPath(line, p);
    p.setStyle(Paint.Style.FILL);
  }

  protected void onDraw(Canvas c) {
    super.onDraw(c);
    Session s = app.s;
    if (theme != app.theme) palette(app.theme);
    int a = app.lo(), b = app.hi();
    float h = getHeight(), w = getWidth(), top = app.dp(34), mid = h * .49f, foot = h - app.dp(26);
    l = app.dp(36);
    r = w - app.dp(12);
    if (r <= l) return;
    p.setTextSize(app.dp(11));
    p.setColor(0xffbdd1ec);
    if (s.current == null) {
      c.drawText("Waiting for samples", l, top, p);
      return;
    }
    int row = 0;
    for (float[] v : s.frames) {
      for (int x = 0; x < W; x++) {
        int start = a + x * (b - a) / W, end = Math.max(start + 1, a + (x + 1) * (b - a) / W);
        float high = -160;
        for (int j = start; j < end; j++) high = Math.max(high, v[j]);
        pixels[row * W + x] = palette[(int) (120 * norm(high))];
      }
      row++;
    }
    strip.setPixels(pixels, 0, W, 0, 0, W, H);
    c.drawBitmap(
        strip,
        new Rect(0, 0, W, row),
        new RectF(l, mid + app.dp(7), r, mid + app.dp(7) + (foot - mid - app.dp(7)) * row / H),
        p);
    p.setStrokeWidth(1);
    for (int i = 0; i <= 4; i++) {
      float x = l + (r - l) * i / 4, y = top + (mid - top) * i / 4;
      p.setColor(0x405d82ae);
      c.drawLine(x, top, x, foot, p);
      c.drawLine(l, y, r, y, p);
      p.setColor(0xffa7c0dc);
      p.setTextAlign(Paint.Align.RIGHT);
      c.drawText("" + (app.floor * i / 4), l - 6, y + 5, p);
      p.setTextAlign(i == 0 ? Paint.Align.LEFT : i == 4 ? Paint.Align.RIGHT : Paint.Align.CENTER);
      c.drawText(fmt("%.2f", (a + (b - a) * i / 4.) * s.rate / (N * 1000.)), x, h - app.dp(9), p);
    }
    p.setTextAlign(Paint.Align.LEFT);
    if (app.showHold) trace(c, s.hold, top, mid, 0xffffbe62);
    trace(c, s.current, top, mid, Main.MINT);
    p.setColor(-1);
    if (cursor >= a && cursor < b) {
      float x = l + (cursor - a) * (r - l) / (b - a);
      c.drawLine(x, top, x, foot, p);
      c.drawText(
          fmt(
              "Cursor    %,.1f Hz    /    %.1f dBFS",
              cursor * s.rate / (double) N, s.current[cursor]),
          l,
          app.dp(20),
          p);
    } else c.drawText("dBFS    /    kHz       •       tap graph to inspect", l, app.dp(20), p);
  }
}
