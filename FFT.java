package labs.wolfflex.spectrum;

final class FFT {
  static final int N = 4096;

  static double[] wave(byte[] data, int offset) {
    double[] x = new double[N];
    for (int i = 0; i < N; i++) {
      int p = 44 + 3 * (i + offset);
      if (p + 2 < data.length)
        x[i] = ((data[p] & 255) | ((data[p + 1] & 255) << 8) | (data[p + 2] << 16)) / 8388608.;
    }
    return x;
  }

  static float[] spectrum(double[] x) {
    double[] y = new double[N];
    for (int i = 0; i < N; i++) x[i] *= .5 - .5 * Math.cos(2 * Math.PI * i / N);
    for (int i = 1, j = 0; i < N; i++) {
      int k = N / 2;
      while ((j & k) != 0) {
        j ^= k;
        k >>= 1;
      }
      j |= k;
      if (i < j) {
        double tmp = x[i];
        x[i] = x[j];
        x[j] = tmp;
      }
    }
    for (int len = 2; len <= N; len *= 2) {
      double angle = -2 * Math.PI / len, u = Math.cos(angle), v = Math.sin(angle);
      for (int i = 0; i < N; i += len) {
        double c = 1, s = 0;
        for (int j = i; j < i + len / 2; j++) {
          int b = j + len / 2;
          double r = x[b] * c - y[b] * s, t = x[b] * s + y[b] * c;
          x[b] = x[j] - r;
          y[b] = y[j] - t;
          x[j] += r;
          y[j] += t;
          double q = c * u - s * v;
          s = s * u + c * v;
          c = q;
        }
      }
    }
    float[] z = new float[N / 2];
    for (int i = 0; i < z.length; i++)
      z[i] =
          (float) (20 * Math.log10(Math.max(1e-8, Math.hypot(x[i], y[i]) * (i == 0 ? 2 : 4) / N)));
    return z;
  }

  static int peak(float[] z) {
    int k = 1;
    for (int i = 2; i < z.length; i++) if (z[i] > z[k]) k = i;
    return k;
  }
}
