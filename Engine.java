package labs.wolfflex.spectrum;

import java.io.*;
import java.util.*;

final class Engine {
  static final int N = 4096;

  static String fmt(String f, Object... a) {
    return String.format(Locale.US, f, a);
  }

  static int clamp(int x, int lo, int hi) {
    return Math.max(lo, Math.min(hi, x));
  }

  static short[] tone(int hz, int volume) {
    hz = clamp(hz, 100, 4000);
    volume = clamp(volume, 0, 100);
    short[] s = new short[24000];
    for (int i = 0; i < s.length; i++) {
      double gain = Math.min(1, Math.min(i, s.length - 1 - i) / 960.);
      s[i] =
          (short)
              Math.round(1036 * (volume / 100.) * gain * Math.sin(2 * Math.PI * hz * i / 48000));
    }
    return s;
  }

  static class Wave {
    DataInputStream in;
    int channels, rate, bits, bytes, remaining;

    Wave(InputStream src) throws IOException {
      in = new DataInputStream(new BufferedInputStream(src));
      if (in.readInt() != 0x52494646) throw new IOException("Requires a RIFF WAV file");
      in.readInt();
      if (in.readInt() != 0x57415645) throw new IOException("Missing WAVE header");
      for (int i = 0; i < 128; i++) {
        int id = in.readInt(), size = Integer.reverseBytes(in.readInt());
        if (size < 0) throw new IOException("Invalid chunk");
        if (id == 0x64617461) {
          if (bytes == 0 || size < bytes || size % bytes != 0)
            throw new IOException("Invalid sample data");
          remaining = size / bytes;
          if (remaining > rate * 300) throw new IOException("Limit is five minutes");
          return;
        }
        if (size > 4194304) throw new IOException("Metadata too large");
        int skip = size + (size & 1);
        if (id == 0x666d7420) {
          if (size < 16 || u16() != 1) throw new IOException("Use uncompressed PCM WAV");
          channels = u16();
          rate = Integer.reverseBytes(in.readInt());
          in.readInt();
          int alignment = u16();
          bits = u16();
          skip -= 16;
          if ((bits != 16 && bits != 24)
              || (channels != 1 && channels != 2)
              || rate < 8000
              || rate > 96000
              || alignment != bits / 8 * channels)
            throw new IOException("Use 16/24-bit mono or stereo PCM, 8–96 kHz");
          bytes = alignment;
        }
        while (skip > 0) {
          int n = in.skipBytes(skip);
          if (n == 0) {
            in.readByte();
            n = 1;
          }
          skip -= n;
        }
      }
      throw new IOException("Missing audio");
    }

    int u16() throws IOException {
      return Short.reverseBytes(in.readShort()) & 65535;
    }

    double[] next() throws IOException {
      double[] x = new double[N];
      int n = Math.min(N, remaining);
      for (int i = 0; i < n; i++)
        for (int c = 0; c < channels; c++) {
          int k = in.readUnsignedByte() | (in.readByte() << 8);
          if (bits == 24) k = (k & 65535) | (in.readByte() << 16);
          if (c == 0) x[i] = k / (bits == 24 ? 8388608. : 32768.);
        }
      remaining -= n;
      return x;
    }
  }

  // A small k-nearest-neighbour model of spectral shapes. No speech recognition.
  static final class Model {
    static final String[] names = {"Low hum", "Steady tone", "Harmonic sound", "Broadband noise"};
    static final ArrayList<double[]> train = new ArrayList<>();
    static final Random rng = new Random(17);

    static {
      for (int cls = 0; cls < 4; cls++)
        for (int j = 0; j < 12; j++) {
          double[] x = new double[N];
          double hz = cls == 0 ? 45 + 10 * j : cls == 1 ? 250 + j * 1580 : 100 + j * 25;
          for (int i = 0; i < N; i++) {
            double a = 2 * Math.PI * hz * i / 48000;
            x[i] =
                cls == 3 ? rng.nextGaussian() * .1 : .25 * Math.sin(a) + .002 * rng.nextGaussian();
            if (cls == 2) for (int h = 2; h < 9; h++) x[i] += .15 * Math.sin(a * h) / Math.sqrt(h);
          }
          train.add(features(FFT.spectrum(x), 48000));
        }
    }

    static double[] features(float[] f, int rate) {
      int k = FFT.peak(f);
      double all = 0, main = 0, lower = 0, side = 0;
      for (int i = 1; i < f.length; i++) {
        double energy = Math.pow(10, (f[i] - f[k]) / 10);
        all += energy;
        if (Math.abs(i - k) <= 2) main += energy;
        else side = Math.max(side, energy);
        if (i * rate / (double) N < 175) lower += energy;
      }
      return new double[] {main / all, lower / all, side, Math.min(1, k * rate / (N * 300.))};
    }

    static String classOf(float[] f, int rate) {
      if (f[FFT.peak(f)] < -98) return "Very low level";
      double[] x = features(f, rate);
      double[] dist = {99, 99, 99};
      int[] cls = new int[3];
      for (int j = 0; j < train.size(); j++) {
        double d = 0;
        for (int i = 0; i < x.length; i++) {
          double e = x[i] - train.get(j)[i];
          d += e * e;
        }
        for (int k = 0; k < 3; k++)
          if (d < dist[k]) {
            for (int n = 2; n > k; n--) {
              dist[n] = dist[n - 1];
              cls[n] = cls[n - 1];
            }
            dist[k] = d;
            cls[k] = j / 12;
            break;
          }
      }
      if (dist[0] > .21) return "Mixed pattern";
      return names[cls[1] == cls[2] ? cls[1] : cls[0]];
    }
  }

  static class Session {
    final Audit audit = new Audit();
    final int rate;
    final String source;
    final ArrayDeque<float[]> frames = new ArrayDeque<>();
    final ArrayDeque<String> csv = new ArrayDeque<>();
    final float[] hold = new float[N / 2];
    float[] current, top;
    int best, alerts;
    float max = -160, high = -160;
    double time, base, learned, persist, rise, delta;
    boolean learning, ready, alert, ultra;
    String shape = "Waiting", note = "";

    Session(int sr, String kind) {
      rate = sr;
      source = kind;
      Arrays.fill(hold, -160);
    }

    void learn() {
      learning = true;
      ready = false;
      learned = base = rise = 0;
      alert = false;
      note = "";
    }

    void resetHold() {
      Arrays.fill(hold, -160);
      max = -160;
      top = null;
      best = 0;
    }

    void feed(float[] z, double dt, int threshold, int sensitivity) {
      current = z;
      time += dt;
      frames.addFirst(z);
      if (frames.size() > 90) frames.removeLast();
      int k = FFT.peak(z);
      high = -160;
      audit.add(z, rate, dt, k);
      for (int i = 1; i < z.length; i++) {
        hold[i] = Math.max(hold[i], z[i]);
        if (i * rate >= 20000 * N) high = Math.max(high, z[i]);
      }
      if (z[k] > max) {
        top = z;
        max = z[k];
        best = k;
      }
      shape = Model.classOf(z, rate);
      if (learning) {
        base = (base * learned + z[k] * dt) / (learned + dt);
        learned += dt;
        if (learned >= 5) {
          learning = false;
          ready = true;
        }
      }
      delta = z[k] - base;
      rise = ready && delta >= sensitivity ? rise + dt : 0;
      persist = high >= threshold ? persist + dt : 0;
      if (rise >= .5 && !alert) {
        alerts++;
        note = fmt("%.1f s   •   Peak rose %.1f dB", time, delta);
      }
      if (persist >= 1 && !ultra) {
        alerts++;
        note = fmt("%.1f s   •   Persistent high band", time);
      }
      alert = rise >= .5;
      ultra = persist >= 1;
      csv.addLast(
          fmt(
              "%.3f,%.2f,%.2f,%s,%s,%s,%s\n",
              time,
              k * rate / (double) N,
              z[k],
              rate > 40000 ? fmt("%.2f", high) : "",
              shape,
              alert,
              ultra));
      if (csv.size() > 3600) csv.removeFirst();
    }

    String report() {
      StringBuilder b =
          new StringBuilder(
              "elapsed_s,peak_Hz,peak_dBFS,20k_plus_dBFS,shape,change_alert,high_alert\n");
      for (String s : csv) b.append(s);
      return b.toString();
    }
  }
}
