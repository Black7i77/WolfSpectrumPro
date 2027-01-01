package labs.wolfflex.spectrum;

import static labs.wolfflex.spectrum.Engine.*;

import java.util.*;

final class Audit {
  final int[] edge = {0, 250, 1000, 4000, 10000, 20000, 48000};
  final String[] names = {"0–250 Hz", "250–1k", "1–4 kHz", "4–10 kHz", "10–20 kHz", "20 kHz+"};
  final float[] peaks = new float[6];
  int anchor, stable;
  double run, longest;

  Audit() {
    Arrays.fill(peaks, -160);
  }

  void add(float[] data, int rate, double dt, int k) {
    int j = 0;
    for (int i = 1; i < data.length; i++) {
      while (j < 5 && i * rate >= edge[j + 1] * N) j++;
      peaks[j] = Math.max(peaks[j], data[i]);
    }
    if (data[k] < -80) {
      run = 0;
      return;
    }
    if (run == 0 || Math.abs(k - anchor) > 1) {
      run = 0;
      anchor = k;
    }
    run += dt;
    if (run > longest) {
      longest = run;
      stable = anchor;
    }
  }

  String steady(int rate) {
    return longest < 1
        ? "No stable peak lasting 1 s"
        : fmt("Stable peak   %,.0f Hz  /  %.2f s", stable * rate / (double) N, longest);
  }

  String encode(int rate) {
    StringBuilder b = new StringBuilder("" + rate);
    for (float p : peaks) b.append(",").append(p);
    return b.toString();
  }

  String table(int rate, String ref) {
    String[] r = ref.split(",");
    boolean ok = r.length == 7 && r[0].equals("" + rate);
    StringBuilder b = new StringBuilder(ok ? "Band          dBFS    Change" : "Band          dBFS");
    for (int i = 0; i < 6; i++) {
      b.append(
          fmt(
              "\n%-10s  %6s",
              names[i],
              edge[i] * 2 >= rate ? "N/A" : peaks[i] <= -159 ? "floor" : fmt("%.1f", peaks[i])));
      if (ok) {
        float prior = Float.parseFloat(r[i + 1]);
        b.append(
            prior <= -159 || peaks[i] <= -159 ? "        —" : fmt("  %+6.1f dB", peaks[i] - prior));
      }
    }
    if (!ok && !ref.isEmpty()) b.append("\nSample rates differ");
    return b.toString();
  }
}
