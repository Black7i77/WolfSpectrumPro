package labs.wolfflex.spectrum;

import static labs.wolfflex.spectrum.Engine.*;

import java.io.*;
import java.util.*;

public class Verify {
  static void ok(boolean b) {
    if (!b) throw new AssertionError();
  }

  static float[] signal(int bin, double level) {
    double[] x = new double[N];
    for (int i = 0; i < N; i++) x[i] = level * Math.sin(2 * Math.PI * bin * i / N);
    return FFT.spectrum(x);
  }

  public static void main(String[] args) throws Exception {
    Wave w = new Wave(new FileInputStream("assets/WolfFlex-21kHz.wav"));
    Session s = new Session(w.rate, "WAV");
    while (w.remaining > 0) {
      double dt = Math.min(N, w.remaining) / (double) w.rate;
      s.feed(FFT.spectrum(w.next()), dt, -65, 15);
    }
    System.out.println(s.note + " " + s.best + " " + s.max + " " + s.time);
    ok(
        s.alerts == 1
            && s.best == 1792
            && Math.abs(s.max + 48) < .01
            && Math.abs(s.time - 2) < 1e-6);
    ok(s.report().split("\\n").length == 25);
    s = new Session(48000, "mic");
    s.learn();
    float[] hum = signal(5, .001), loud = signal(200, .1);
    for (int i = 0; i < 61; i++) s.feed(hum, N / 48000., -65, 15);
    ok(s.ready && !s.alert && s.shape.equals("Low hum"));
    for (int i = 0; i < 5; i++) s.feed(loud, N / 48000., -65, 15);
    ok(!s.alert);
    s.feed(loud, N / 48000., -65, 15);
    ok(s.alert && s.shape.equals("Steady tone"));
    s.feed(hum, .1, -65, 15);
    ok(!s.alert && s.alerts == 1 && s.best == 200);
    s.resetHold();
    ok(s.top == null);
    double[] noise = new double[N];
    Random r = new Random(4);
    for (int i = 0; i < N; i++) noise[i] = r.nextGaussian() * .01;
    ok(Model.classOf(FFT.spectrum(noise), 48000).equals("Broadband noise"));
    for (int i = 0; i < N; i++)
      noise[i] = Math.sin(.03 * i) + .6 * Math.sin(.06 * i) + .4 * Math.sin(.09 * i);
    ok(Model.classOf(FFT.spectrum(noise), 48000).equals("Harmonic sound"));
    for (int f : new int[] {100, 440, 1000, 4000})
      for (int v : new int[] {0, 25, 100}) {
        short[] data = tone(f, v);
        double[] buffer = new double[N];
        ok(data.length == 24000 && data[0] == 0 && data[23999] == 0);
        for (short x : data) ok(Math.abs(x) <= 1036 && (v > 0 || x == 0));
        for (int i = 0; i < N; i++) buffer[i] = data[i + 5000] / 32768.;
        if (v > 0) ok(Math.abs(FFT.peak(FFT.spectrum(buffer)) * 48000. / N - f) < 6);
      }
    for (String file : args) {
      try (FileInputStream in = new FileInputStream(file)) {
        Wave ww = new Wave(in);
        double[] x = ww.next();
        ok(
            !file.contains("bad")
                && Math.abs(FFT.peak(FFT.spectrum(x)) * ww.rate / (double) N - 1000) < 13);
      } catch (IOException e) {
        ok(file.contains("bad"));
      }
    }
    System.out.println("PASS");
  }
}
