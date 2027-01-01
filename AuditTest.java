package labs.wolfflex.spectrum;

import java.util.Arrays;

class AuditTest {
  public static void main(String[] args) {
    Audit a = new Audit();
    float[] f = new float[2048];
    Arrays.fill(f, -160);
    f[1792] = -48;
    for (int i = 0; i < 15; i++) a.add(f, 48000, 0.1, 1792);
    String base = a.encode(48000);
    if (!a.steady(48000).contains("21,000") || !a.table(48000, base).contains("+0.0"))
      throw new AssertionError();
    f[1792] = -43;
    a.add(f, 48000, 0.1, 1792);
    if (!a.table(48000, base).contains("+5.0") || !a.table(8000, base).contains("differ"))
      throw new AssertionError();
    f[1792] = -100;
    a.add(f, 48000, .1, 1792);
    if (a.run != 0) throw new AssertionError();
    System.out.println("PASS reference delta, rate mismatch, persistence and dropout");
  }
}
