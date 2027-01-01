package labs.wolfflex.spectrum;

import java.nio.file.*;

class Test {
  public static void main(String[] args) throws Exception {
    byte[] b = Files.readAllBytes(Paths.get("assets/WolfFlex-21kHz.wav"));
    int hits = 0;
    for (int i = 0; i < 96000; i += 2048) {
      float[] z = FFT.spectrum(FFT.wave(b, i));
      int k = FFT.peak(z);
      if (i >= 18000 && i < 74000) {
        if (k != 1792 || Math.abs(z[k] + 48) > .01) throw new Error();
        hits++;
      }
      if (i == 0 && z[k] > -150) throw new Error();
    }
    for (int k : new int[] {35, 96, 1500}) {
      double[] a = new double[4096];
      for (int i = 0; i < a.length; i++) a[i] = .5 * Math.sin(2 * Math.PI * i * k / 4096);
      float[] z = FFT.spectrum(a);
      if (FFT.peak(z) != k || Math.abs(z[k] + 6.02) > .01) throw new Error();
    }
    System.out.println(hits + " full level frames, silence and 3 control tones passed");
  }
}
