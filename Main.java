package labs.wolfflex.spectrum;

import static labs.wolfflex.spectrum.Engine.*;

import android.app.*;
import android.content.*;
import android.graphics.*;
import android.graphics.drawable.*;
import android.media.*;
import android.net.Uri;
import android.os.*;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.util.*;
import java.util.concurrent.*;

public class Main extends Activity {
  static final int BG = 0xff071427,
      PANEL = 0xff112944,
      MINT = 0xff68f1d2,
      SOFT = 0xffb3c9e2,
      AMBER = 0xffffc36e;
  int tab, theme, floor, threshold, sensitivity, toneHz = 440, volume = 25, lower, upper = 24000;
  boolean showHold, alerting, saved, active, live;
  volatile int generation;
  volatile boolean eco;
  SharedPreferences prefs;
  Session s = new Session(48000, "Silent test");
  LinearLayout body, nav;
  ScrollView scroll;
  Plot plot;
  TextView status, hz, detail, summary, notice, analysis, liveButton;
  Handler handler = new Handler(Looper.getMainLooper());
  final ExecutorService work = Executors.newSingleThreadExecutor();
  AudioTrack track;
  String message = "Ready";
  String pendingCsv;
  Bitmap pendingGraph;

  int dp(int v) {
    return Math.round(v * getResources().getDisplayMetrics().density);
  }

  int lo() {
    return clamp((int) Math.round(lower * N / (double) s.rate), 1, 2046);
  }

  int hi() {
    return clamp((int) Math.ceil(upper * N / (double) s.rate), lo() + 1, 2048);
  }

  void toast(String msg) {
    Toast.makeText(this, msg, Toast.LENGTH_SHORT).show();
  }

  void pad(View v, int x, int y) {
    v.setPadding(dp(x), dp(y), dp(x), dp(y));
  }

  void box(View v, int col) {
    GradientDrawable d = new GradientDrawable();
    d.setColor(col);
    d.setCornerRadius(dp(10));
    v.setBackground(d);
  }

  LinearLayout line() {
    LinearLayout l = new LinearLayout(this);
    l.setGravity(Gravity.CENTER_VERTICAL);
    return l;
  }

  void add(View v, int height, int bottom) {
    LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, height);
    lp.bottomMargin = dp(bottom);
    body.addView(v, lp);
  }

  void flex(LinearLayout p, View v) {
    LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1);
    lp.setMargins(dp(2), 0, dp(2), 0);
    p.addView(v, lp);
  }

  TextView text(String str, int size, int color, boolean bold) {
    TextView t = new TextView(this);
    t.setText(str);
    t.setTextSize(size);
    t.setTextColor(color);
    t.setTypeface(Typeface.create("sans-serif", bold ? 1 : 0));
    t.setLineSpacing(dp(2), 1);
    return t;
  }

  TextView label(String str, int size, int color) {
    TextView t = text(str, size, color, size >= 18);
    add(t, -2, 10);
    return t;
  }

  TextView card(String str) {
    TextView t = text(str, 15, SOFT, false);
    box(t, PANEL);
    pad(t, 14, 13);
    add(t, -2, 11);
    return t;
  }

  TextView key(String str, boolean main, View.OnClickListener f) {
    TextView b = text(str, 15, main ? BG : MINT, true);
    box(b, main ? MINT : 0xff18364f);
    pad(b, 6, 10);
    b.setGravity(17);
    b.setMinHeight(dp(48));
    b.setOnClickListener(f);
    return b;
  }

  void button(String t, View.OnClickListener f) {
    add(key(t, false, f), -2, 10);
  }

  void pair(String x, View.OnClickListener a, String y, View.OnClickListener b) {
    LinearLayout l = line();
    flex(l, key(x, false, a));
    flex(l, key(y, false, b));
    add(l, -2, 10);
  }

  interface Change {
    void set(int x);
  }

  void slider(String name, int min, int max, int value, String unit, Change change) {
    TextView caption = label(name + "   " + value + unit, 15, SOFT);
    SeekBar bar = new SeekBar(this);
    bar.setContentDescription(name);
    bar.setMin(min);
    bar.setMax(max);
    bar.setProgress(value);
    bar.setProgressTintList(android.content.res.ColorStateList.valueOf(MINT));
    bar.setThumbTintList(android.content.res.ColorStateList.valueOf(MINT));
    add(bar, dp(40), 8);
    bar.setOnSeekBarChangeListener(
        new SeekBar.OnSeekBarChangeListener() {
          public void onProgressChanged(SeekBar b, int n, boolean user) {
            if (user) {
              caption.setText(name + "   " + n + unit);
              change.set(n);
              plot.invalidate();
            }
          }

          public void onStartTrackingTouch(SeekBar b) {}

          public void onStopTrackingTouch(SeekBar b) {
            savePrefs();
          }
        });
  }

  void savePrefs() {
    prefs
        .edit()
        .putInt("floor", floor)
        .putInt("theme", theme)
        .putInt("limit", threshold)
        .putInt("rise", sensitivity)
        .putBoolean("hold", showHold)
        .putBoolean("alerts", alerting)
        .putBoolean("eco", eco)
        .apply();
  }

  void toggle(String name, boolean initial, Change change) {
    Switch x = new Switch(this);
    x.setText(name);
    x.setTextSize(16);
    x.setTextColor(-1);
    x.setChecked(initial);
    x.setMinHeight(dp(48));
    x.setOnCheckedChangeListener(
        (v, b) -> {
          change.set(b ? 1 : 0);
          savePrefs();
          plot.invalidate();
          update();
        });
    add(x, -2, 8);
  }

  public void onCreate(Bundle b) {
    super.onCreate(b);
    prefs = getSharedPreferences("options", 0);
    theme = prefs.getInt("theme", 0);
    threshold = prefs.getInt("limit", -65);
    sensitivity = prefs.getInt("rise", 15);
    floor = prefs.getInt("floor", -110);
    showHold = prefs.getBoolean("hold", true);
    eco = prefs.getBoolean("eco", false);
    alerting = prefs.getBoolean("alerts", true);
    LinearLayout root = new LinearLayout(this);
    root.setOrientation(1);
    root.setBackgroundColor(BG);
    setContentView(root);
    root.setOnApplyWindowInsetsListener(
        (v, w) -> {
          v.setPadding(
              w.getSystemWindowInsetLeft(),
              w.getSystemWindowInsetTop(),
              w.getSystemWindowInsetRight(),
              w.getSystemWindowInsetBottom());
          return w;
        });
    LinearLayout mast = line();
    pad(mast, 14, 7);
    mast.setBackgroundColor(0xff041224);
    ImageView logo = new ImageView(this);
    logo.setImageResource(getApplicationInfo().icon);
    mast.addView(logo, dp(48), dp(48));
    TextView brand = text("WOLF FLEX LABS", 13, -1, true);
    brand.setLetterSpacing(.09f);
    pad(brand, 6, 0);
    flex(mast, brand);
    TextView chip = text("●  OFFLINE   1.0", 11, MINT, true);
    box(chip, 0xff113639);
    pad(chip, 10, 6);
    mast.addView(chip);
    root.addView(mast, -1, -2);
    scroll = new ScrollView(this);
    body = new LinearLayout(this);
    body.setOrientation(1);
    pad(body, 17, 4);
    scroll.addView(body);
    root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
    nav = line();
    nav.setBackgroundColor(PANEL);
    pad(nav, 2, 4);
    root.addView(nav, -1, -2);
    plot = new Plot(this);
    box(plot, 0xff0c2039);
    screen(0);
    start(false, null);
  }

  void screen(int t) {
    comparison = null;
    if (t != 4) silence();
    tab = t;
    body.removeAllViews();
    nav.removeAllViews();
    scroll.scrollTo(0, 0);
    status = hz = detail = summary = notice = analysis = liveButton = null;
    String[] titles = {"Live", "Spectrum", "Analysis", "History", "Settings"};
    for (int i = 0; i < 5; i++) {
      int j = i;
      TextView v = text(titles[i], 12, t == i ? MINT : SOFT, t == i);
      v.setGravity(17);
      v.setMinimumHeight(dp(54));
      v.setSelected(t == i);
      if (i == t) box(v, 0xff19415a);
      v.setOnClickListener(a -> screen(j));
      flex(nav, v);
    }
    label(t == 0 ? "Wolf Spectrum Pro" : titles[t], 26, -1);
    status = label("", 14, SOFT);
    if (tab <= 1) {
      hz = label("", 23, MINT);
      hz.setTypeface(Typeface.create("sans-serif-medium", 0));
      detail = label("", 13, SOFT);
      add(plot, dp(t == 0 ? 242 : 300), 9);
      notice = label("", 14, AMBER);
      if (tab == 0) {
        liveButton =
            key(
                "Start microphone",
                true,
                v -> {
                  if (active && live) freeze();
                  else requestMic();
                });
        add(liveButton, -2, 10);
        pair("Silent WAV test", v -> start(false, null), "Import WAV", v -> load());
        pair("Freeze", v -> freeze(), "Learn room", v -> learn());
        summary = card("");
        label(
            "Tap the graph to measure. The silent test never plays audio. Live audio stays in"
                + " memory. Import PCM WAV (first channel, up to 5 minutes).",
            14,
            SOFT);
      } else {
        pair("Full range", v -> range(0, s.rate / 2), "Voice · 0–4 kHz", v -> range(0, 4000));
        pair("High · 18 kHz+", v -> range(18000, s.rate / 2), "Custom Hz", v -> choose());
        toggle("Peak hold  /  amber", showHold, n -> showHold = n == 1);
        pair(
            "Reset hold",
            v -> {
              s.resetHold();
              plot.invalidate();
              update();
            },
            "Freeze",
            v -> freeze());
        slider("Graph floor", -140, -50, floor, " dBFS", n -> floor = n);
        label(
            "Newest frames at the top. Zoom changes the graph. Peak readings cover the full"
                + " spectrum.",
            14,
            SOFT);
      }
    } else if (t == 2) {
      heading("Compare sessions");
      comparison = card("");
      comparison.setTypeface(Typeface.MONOSPACE);
      comparison.setTextSize(13);
      pair(
          "Set reference",
          v -> pin(),
          "Clear reference",
          v -> {
            prefs.edit().remove("reference").remove("refTitle").apply();
            update();
          });
      button("Save PDF report", v -> export(4));
      label(
          "Set reference freezes this session. Start another at the same sample rate to see changes"
              + " in peak levels. Stable peaks stay within one bin for at least a second above or"
              + " at −80 dBFS.",
          14,
          SOFT);
      heading("Local sound patterns");
      summary = card("");
      notice = label("", 15, AMBER);
      analysis = card("");
      pair(
          "Learn room",
          v -> learn(),
          "Clear baseline",
          v -> {
            s.ready = s.learning = s.alert = false;
            s.rise = 0;
            s.note = "";
            update();
          });
      label(
          "Keep the room quiet for five seconds. The baseline belongs to this live session. A"
              + " sustained increase triggers a visual alert.",
          14,
          SOFT);
      heading("High-frequency monitor");
      slider("20 kHz+ threshold", -100, -35, threshold, " dBFS", n -> threshold = n);
      slider("Rise above baseline", 6, 36, sensitivity, " dB", n -> sensitivity = n);
      label(
          "The local classifier compares four spectral features with 48 synthetic examples. Labels"
              + " describe sound patterns, not speakers, sources or intent. Microphones may filter"
              + " high frequencies.",
          14,
          SOFT);
    } else if (t == 3) {
      heading("Export current session");
      button("Save PDF report", v -> export(4));
      pair("Save graph", v -> export(2), "Export CSV", v -> export(3));
      label(
          "Export freezes the current session. CSV includes the last 3,600 analysed frames. Saved"
              + " summaries below contain no audio.",
          14,
          SOFT);
      heading("Recent sessions");
      String logs = prefs.getString("logs", "");
      if (logs.isEmpty()) card("Freeze a measurement to save its summary.");
      else for (String row : logs.split("\\|")) card(row);
      button(
          "Clear saved history",
          v ->
              new AlertDialog.Builder(this)
                  .setMessage("Remove all saved summaries?")
                  .setNegativeButton("Cancel", null)
                  .setPositiveButton(
                      "Clear",
                      (d, w) -> {
                        prefs.edit().remove("logs").apply();
                        screen(3);
                      })
                  .show());
    } else {
      heading("Audible test tone");
      label(
          "Half-second preview through the current media output. Use a low speaker volume. Avoid"
              + " headphones. Your phone’s media volume stays unchanged.",
          14,
          SOFT);
      slider("Tone frequency", 100, 4000, toneHz, " Hz", n -> toneHz = n);
      slider("Tone volume", 0, 100, volume, "%", n -> volume = n);
      button("Enter exact Hz and volume", v -> exactTone());
      pair("Preview tone", v -> play(), "Stop tone", v -> silence());
      label(
          "100% here means −30 dBFS peak. This is a digital level, not a calibrated loudness."
              + " Preview stops live analysis.",
          13, SOFT);
      heading("Waterfall colour");
      String[] themes = {"Ocean", "Thermal", "Infrared", "Classic"};
      button(
          themes[theme] + "    /    Change theme",
          v ->
              new AlertDialog.Builder(this)
                  .setItems(
                      themes,
                      (d, i) -> {
                        theme = i;
                        savePrefs();
                        screen(4);
                      })
                  .show());
      toggle("Visual alerts", alerting, n -> alerting = n == 1);
      toggle("Battery saver", eco, n -> eco = n == 1);
      label(
          "Battery saver analyses every third live frame. Sessions stop when you leave the app."
              + " Only measurements and preferences are saved locally.",
          14,
          SOFT);
    }
    if (t >= 2 && active)
      button(
          "Stop analysis",
          v -> {
            freeze();
            screen(tab);
          });
    update();
  }

  void heading(String t) {
    label(t, 18, -1);
  }

  void range(int a, int b) {
    b = Math.min(b, s.rate / 2);
    if (a < 0 || b - a < 100) {
      toast("Choose a band at least 100 Hz wide within the file range");
      return;
    }
    lower = a;
    upper = b;
    plot.cursor = -1;
    plot.invalidate();
  }

  void exactTone() {
    LinearLayout fields = new LinearLayout(this);
    fields.setOrientation(1);
    pad(fields, 20, 8);
    EditText a = new EditText(this), b = new EditText(this);
    for (EditText e : new EditText[] {a, b}) {
      fields.addView(
          text(e == a ? "Frequency (100–4,000 Hz)" : "Volume (0–100%)", 14, SOFT, false));
      e.setInputType(2);
      e.setSelectAllOnFocus(true);
      fields.addView(e, -1, -2);
      e.setText("" + (e == a ? toneHz : volume));
    }
    new AlertDialog.Builder(this)
        .setTitle("Preview settings")
        .setView(fields)
        .setPositiveButton(
            "Apply",
            (d, w) -> {
              try {
                int freq = Integer.parseInt(a.getText().toString()),
                    level = Integer.parseInt(b.getText().toString());
                if (freq < 100 || freq > 4000 || level < 0 || level > 100)
                  throw new NumberFormatException();
                toneHz = freq;
                volume = level;
                screen(4);
              } catch (NumberFormatException ex) {
                toast("Use 100–4,000 Hz and 0–100%");
              }
            })
        .setNegativeButton("Cancel", null)
        .show();
  }

  void choose() {
    LinearLayout l = line();
    pad(l, 20, 10);
    EditText a = new EditText(this), b = new EditText(this);
    for (EditText e : new EditText[] {a, b}) {
      e.setInputType(2);
      flex(l, e);
    }
    a.setText("" + lower);
    b.setText("" + upper);
    new AlertDialog.Builder(this)
        .setTitle("From / to in Hz")
        .setView(l)
        .setPositiveButton(
            "Apply",
            (d, w) -> {
              try {
                range(
                    Integer.parseInt(a.getText().toString()),
                    Integer.parseInt(b.getText().toString()));
              } catch (Exception e) {
                toast("Enter two whole numbers");
              }
            })
        .setNegativeButton("Cancel", null)
        .show();
  }

  void update() {
    if (comparison != null) comparison.setText(compare());
    boolean warn = alerting && (s.alert || s.ultra);
    status.setText(message + "   •   " + fmt("%.1f s", s.time) + (warn ? "   •   Alert" : ""));
    status.setTextColor(warn ? AMBER : SOFT);
    if (liveButton != null)
      liveButton.setText(active && live ? "Stop microphone" : "Start microphone");
    if (hz != null) {
      int k = s.current == null ? 0 : FFT.peak(s.current);
      hz.setText(
          k == 0 || s.current[k] < -120
              ? "— Hz"
              : fmt("%,.0f Hz     %.1f dBFS", k * s.rate / (double) N, s.current[k]));
      detail.setText(
          fmt("%.1f kHz   /   %.2f Hz per bin", s.rate / 1000., s.rate / (double) N)
              + (showHold && s.top != null
                  ? fmt("   •   Hold %,.0f Hz", s.best * s.rate / (double) N)
                  : ""));
    }
    String room =
        s.learning
            ? fmt("Learning room   %.1f / 5 s", s.learned)
            : s.ready
                ? fmt("Room baseline %.1f dBFS   •   %+.1f dB", s.base, s.delta)
                : "Room baseline off";
    if (notice != null)
      notice.setText(
          warn
              ? (s.ultra ? "Persistent 20 kHz+ signal" : "Sustained rise above baseline")
              : s.learning
                  ? room
                  : s.rate <= 40000
                      ? "20 kHz+ unavailable at this sample rate"
                      : s.high <= -159
                          ? "20 kHz+   •   No clear signal"
                          : fmt(
                              "20 kHz+   %.1f dBFS    /    %.1f s above limit", s.high, s.persist));
    if (!active && s.current == s.top && s.top != null && notice != null)
      notice.setText(
          s.rate <= 40000
              ? "20 kHz+ unavailable"
              : fmt("Held frame  /  20 kHz+   %.1f dBFS", s.high));
    if (summary != null) summary.setText("Pattern estimate   •   " + s.shape + "\n" + room);
    if (analysis != null)
      analysis.setText(
          s.alerts
              + " threshold events   /   "
              + (alerting ? "Alerts on" : "Alerts muted")
              + "\n"
              + (s.note.isEmpty() ? "High band needs 1 s. Room change needs 0.5 s." : s.note));
    plot.invalidate();
  }

  void requestMic() {
    if (checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) != 0)
      requestPermissions(new String[] {android.Manifest.permission.RECORD_AUDIO}, 9);
    else start(true, null);
  }

  boolean learnNext;

  void learn() {
    if (active && live) {
      s.learn();
      update();
    } else {
      learnNext = true;
      requestMic();
    }
  }

  public void onRequestPermissionsResult(int code, String[] keys, int[] results) {
    super.onRequestPermissionsResult(code, keys, results);
    if (code == 9 && results.length > 0 && results[0] == 0) start(true, null);
    else {
      learnNext = false;
      toast("Microphone off. WAV analysis still works.");
    }
  }

  void freeze() {
    generation++;
    if (active) {
      active = false;
      live = false;
      message = s.source + " frozen";
      save();
      update();
    }
  }

  void save() {
    if (saved || s.current == null) return;
    saved = true;
    String row =
        new java.text.SimpleDateFormat("d MMM yyyy   HH:mm", Locale.getDefault()).format(new Date())
            + "   /   "
            + s.source
            + "\n"
            + fmt("%.1f s   •   ", s.time)
            + (s.max < -120
                ? "Low level"
                : fmt("%,.0f Hz   %.1f dBFS", s.best * s.rate / (double) N, s.max))
            + "\n"
            + s.alerts
            + " threshold events";
    String[] lines = (row + "|" + prefs.getString("logs", "")).split("\\|");
    prefs
        .edit()
        .putString("logs", String.join("|", Arrays.copyOf(lines, Math.min(30, lines.length))))
        .apply();
  }

  void start(boolean mic, Uri uri) {
    freeze();
    silence();
    int token = ++generation;
    live = mic;
    active = true;
    saved = false;
    s = new Session(48000, mic ? "Microphone" : uri == null ? "Silent test" : "Imported WAV");
    if (learnNext && mic) s.learn();
    learnNext = false;
    message = s.source;
    lower = 0;
    upper = 24000;
    plot.cursor = -1;
    screen(0);
    work.execute(
        () -> {
          try {
            if (mic) record(token);
            else {
              InputStream raw =
                  uri == null
                      ? getAssets().open("WolfFlex-21kHz.wav")
                      : getContentResolver().openInputStream(uri);
              if (raw == null) throw new IOException("File unavailable");
              try (InputStream input = raw) {
                Wave wav = new Wave(input);
                runOnUiThread(
                    () -> {
                      if (token == generation) {
                        s = new Session(wav.rate, uri == null ? "Silent test" : "Imported WAV");
                        upper = s.rate / 2;
                        update();
                      }
                    });
                long due = System.nanoTime();
                while (token == generation && wav.remaining > 0) {
                  double dt = Math.min(N, wav.remaining) / (double) wav.rate;
                  deliver(token, FFT.spectrum(wav.next()), dt);
                  due += (long) (dt * 1e9);
                  long delay = (due - System.nanoTime()) / 1000000;
                  if (delay > 0) Thread.sleep(delay);
                  else due = System.nanoTime();
                }
              }
              runOnUiThread(
                  () -> {
                    if (token != generation) return;
                    active = false;
                    message = s.source + " complete";
                    if (s.top != null) {
                      s.current = s.top;
                      s.high = -160;
                      s.persist = 0;
                      for (int q = 1; q < s.top.length; q++)
                        if (q * s.rate >= 20000 * N) s.high = Math.max(s.high, s.top[q]);
                      s.shape = Model.classOf(s.top, s.rate);
                      message += " • peak held";
                    }
                    save();
                    update();
                    if (tab >= 2) screen(tab);
                  });
            }
          } catch (Exception e) {
            runOnUiThread(
                () -> {
                  if (token == generation) {
                    freeze();
                    message = mic ? "Microphone unavailable" : "Invalid or unsupported WAV";
                    update();
                    toast(
                        mic
                            ? "Check microphone access and retry"
                            : "Use 16/24-bit PCM WAV up to 5 minutes");
                  }
                });
          }
        });
  }

  void record(int token) throws Exception {
    int min =
        AudioRecord.getMinBufferSize(
            48000, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT);
    if (min <= 0) throw new IOException();
    AudioRecord rec =
        new AudioRecord(
            MediaRecorder.AudioSource.MIC,
            48000,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
            Math.max(32768, min * 2));
    try {
      if (token != generation) return;
      rec.startRecording();
      if (rec.getRecordingState() != AudioRecord.RECORDSTATE_RECORDING) throw new IOException();
      short[] data = new short[N];
      int skipped = 0;
      while (token == generation) {
        int pos = 0;
        while (pos < N && token == generation) {
          int n = rec.read(data, pos, N - pos);
          if (n <= 0) throw new IOException();
          pos += n;
        }
        if (++skipped < (eco ? 3 : 1)) continue;
        double[] x = new double[N];
        for (int i = 0; i < N; i++) x[i] = data[i] / 32768.;
        deliver(token, FFT.spectrum(x), skipped * N / 48000.);
        skipped = 0;
      }
    } finally {
      rec.release();
    }
  }

  void deliver(int token, float[] z, double dt) {
    runOnUiThread(
        () -> {
          if (token != generation) return;
          s.feed(z, dt, threshold, sensitivity);
          update();
        });
  }

  void silence() {
    if (track != null) {
      try {
        track.pause();
        track.flush();
      } catch (Exception ignore) {
      }
      track.release();
      track = null;
    }
  }

  void play() {
    freeze();
    silence();
    if (volume == 0) {
      toast("Preview is muted");
      return;
    }
    short[] data = tone(toneHz, volume);
    try {
      track =
          new AudioTrack.Builder()
              .setAudioAttributes(
                  new AudioAttributes.Builder()
                      .setUsage(AudioAttributes.USAGE_MEDIA)
                      .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                      .build())
              .setAudioFormat(
                  new AudioFormat.Builder()
                      .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                      .setSampleRate(48000)
                      .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                      .build())
              .setBufferSizeInBytes(data.length * 2)
              .setTransferMode(AudioTrack.MODE_STATIC)
              .build();
      if (track.write(data, 0, data.length) != data.length) throw new IllegalStateException();
      track.play();
      AudioTrack playing = track;
      handler.postDelayed(
          () -> {
            if (playing == track) silence();
          },
          850);
    } catch (Exception e) {
      silence();
      toast("Preview unavailable");
    }
  }

  void load() {
    freeze();
    try {
      startActivityForResult(
          new Intent(Intent.ACTION_OPEN_DOCUMENT)
              .setType("audio/*")
              .addCategory(Intent.CATEGORY_OPENABLE),
          1);
    } catch (Exception e) {
      toast("No document picker");
    }
  }

  void export(int code) {
    if (s.current == null) {
      toast("Run a measurement first");
      return;
    }
    freeze();
    if (code == 4) pendingCsv = document();
    else if (code == 3) pendingCsv = s.report();
    else {
      pendingGraph = Bitmap.createBitmap(1200, 1080, Bitmap.Config.ARGB_8888);
      Canvas c = new Canvas(pendingGraph);
      c.drawColor(BG);
      Paint p = new Paint(3);
      p.setTextSize(32);
      p.setColor(MINT);
      c.drawText("WOLF FLEX LABS   /   WOLF SPECTRUM PRO", 50, 60, p);
      p.setColor(-1);
      p.setTextSize(29);
      c.drawText(
          s.source + fmt("    •    %.1f s    •    %d Hz sample rate", s.time, s.rate), 50, 116, p);
      c.drawText(
          s.max < -120
              ? "No clear peak"
              : fmt("Peak hold    %,.1f Hz    /    %.1f dBFS", s.best * s.rate / (double) N, s.max),
          50,
          165,
          p);
      c.translate(40, 200);
      Plot snap = new Plot(this);
      snap.layout(0, 0, 1120, 835);
      snap.draw(c);
    }
    try {
      startActivityForResult(
          new Intent(Intent.ACTION_CREATE_DOCUMENT)
              .addCategory(Intent.CATEGORY_OPENABLE)
              .setType(code == 4 ? "application/pdf" : code == 3 ? "text/csv" : "image/png")
              .putExtra(
                  Intent.EXTRA_TITLE,
                  "WolfSpectrum-"
                      + System.currentTimeMillis()
                      + (code == 4 ? ".pdf" : code == 3 ? ".csv" : ".png")),
          code);
    } catch (Exception e) {
      toast("No document picker");
    }
  }

  protected void onActivityResult(int id, int result, Intent data) {
    super.onActivityResult(id, result, data);
    if (result != RESULT_OK || data == null || data.getData() == null) {
      pendingCsv = null;
      pendingGraph = null;
      return;
    }
    Uri uri = data.getData();
    if (id == 1) {
      start(false, uri);
      return;
    }
    String csv = pendingCsv;
    Bitmap image = pendingGraph;
    pendingCsv = null;
    pendingGraph = null;
    work.execute(
        () -> {
          try (OutputStream out = getContentResolver().openOutputStream(uri, "wt")) {
            if (out == null) throw new IOException();
            if (id == 4) pdf(csv, out);
            else if (id == 3) out.write(csv.getBytes("UTF-8"));
            else if (!image.compress(Bitmap.CompressFormat.PNG, 100, out)) throw new IOException();
          } catch (Exception e) {
            runOnUiThread(() -> toast("Could not save. Try local storage."));
            return;
          }
          runOnUiThread(() -> toast("Report saved"));
        });
  }

  protected void onPause() {
    freeze();
    silence();
    savePrefs();
    super.onPause();
  }

  protected void onDestroy() {
    generation++;
    work.shutdownNow();
    super.onDestroy();
  }

  TextView comparison;

  String reference() {
    return prefs.getString("reference", "");
  }

  String compare() {
    return s.audit.steady(s.rate)
        + "\n\n"
        + s.audit.table(s.rate, reference())
        + "\n\n"
        + prefs.getString("refTitle", "No saved reference");
  }

  void pin() {
    if (s.current == null) {
      toast("Measure a sound first");
      return;
    }
    freeze();
    prefs
        .edit()
        .putString("reference", s.audit.encode(s.rate))
        .putString("refTitle", fmt("Ref · %s · %.1f s · %d Hz", s.source, s.time, s.rate))
        .apply();
    screen(2);
  }

  String document() {
    return "WOLF FLEX LABS    /    WOLF SPECTRUM PRO    1.0.0\n\nAcoustic measurement report\n"
        + new Date()
        + "\n\n"
        + s.source
        + fmt(
            "   /   %.2f s   /   %d samples per second\n"
                + "4096 samples per window   /   %.2f Hz per bin\n\n",
            s.time, s.rate, s.rate / (double) N)
        + compare()
        + "\n\n"
        + "Band values are session maxima. Change is relative to the saved reference.\n"
        + "Bands stop at half the sample rate. N/A means outside the sampled range.\n"
        + "Stable peaks stay within one bin of the starting peak at or above -80 dBFS.\n"
        + "Battery saver can skip frames. Durations are estimates.\n\n"
        + "Threshold events    "
        + s.alerts
        + "\nLast event    "
        + (s.note.isEmpty() ? "None logged" : s.note)
        + "\nRoom baseline    "
        + (s.ready ? fmt("%.1f dBFS", s.base) : "Unavailable")
        + "\nCurrent settings    "
        + threshold
        + " dBFS high band    /    "
        + sensitivity
        + " dB room rise\n\n"
        + "Digital levels are uncalibrated. Microphone filtering may alter readings.\n"
        + "No source, identity or intent can be established from this report.";
  }

  static void pdf(String content, OutputStream out) throws IOException {
    android.graphics.pdf.PdfDocument doc = new android.graphics.pdf.PdfDocument();
    try {
      android.graphics.pdf.PdfDocument.Page page =
          doc.startPage(
              new android.graphics.pdf.PdfDocument.PageInfo.Builder(595, 842, 1).create());
      Canvas c = page.getCanvas();
      Paint p = new Paint(1);
      p.setColor(BG);
      c.drawRect(0, 0, 595, 74, p);
      p.setTypeface(Typeface.MONOSPACE);
      int y = 44;
      for (String line : content.split("\n")) {
        p.setColor(y == 44 ? MINT : BG);
        p.setTextSize(y == 82 ? 19 : 11);
        if (y == 82) y += 17;
        c.drawText(line, 34, y, p);
        y += 19;
      }
      doc.finishPage(page);
      doc.writeTo(out);
    } finally {
      doc.close();
    }
  }
}
