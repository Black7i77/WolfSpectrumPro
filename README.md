<img src="res/drawable-nodpi/wolf.png" alt="Wolf Flex Labs" width="112">

# Wolf Spectrum Pro 1.0.0

[Download Android APK](https://github.com/Black7i77/WolfSpectrumPro/raw/refs/heads/main/downloads/WolfSpectrumPro-v1.0.0.apk) · [Download source ZIP](https://github.com/Black7i77/WolfSpectrumPro/raw/refs/heads/main/downloads/WolfSpectrumPro-v1.0.0-Source.zip)

Analyse live microphone input or WAV files, inspect a spectrogram, compare two sessions and save PDF, CSV or PNG reports.

APK SHA-256 `0c343a762064cd48f427d2e83e6b18faf53023b525dba3a4556b2d4d2f0ef1ba`

Test-signed build. The emulator accepted the upgrade from v0.2 and displayed the expected silent test result. A system UI timeout prevented further interaction checks. Physical microphone and PDF export testing are pending.

Wolf Flex Labs · Android 10+ · offline personal test build

The distributed APK updates Wolf Spectrum 0.1 and Pro 0.2. Its launcher name is now Wolf Spectrum Pro. Your Android media volume, other apps and microphone settings are unchanged. The only manifest permission is RECORD_AUDIO. Grant it for the live microphone or room baseline. You can use the file tools without granting it.

## Compare two sounds

1. Open Analysis after the silent test. Tap **Set reference** to freeze the session and save six band maxima locally.
2. Run the same test again and return to Analysis. Bands above the measurement floor should show a change of 0.0 dB. Now compare two recordings with the same input, gain, duration and sample rate. Positive values mean a higher peak in the new session. A dash means at least one value was at the digital floor. A different sample rate disables deltas. Bands stop at half the sample rate.
3. **Save PDF report** in Analysis or History freezes the current measurement and opens the Android save picker. The report includes band peaks, comparison, longest stable peak, event count and settings at export. Peak hold reset affects the plot separately. Clear reference and clear history are independent.
4. A stable peak is the strongest bin staying within one bin of its initial position at or above −80 dBFS for at least a second. Battery saver estimates elapsed time across skipped frames. A steady tone is not evidence of a particular device or an attack. Reports are uncalibrated measurement summaries.

## First test

1. Launch the app. A two-second, 48 kHz WAV is analysed without playback. Expect a 21,000 Hz peak at about −48 dBFS, the digital amplitude of the test file. This does not establish that your microphone detects ultrasound.
2. Tap Spectrum. Select High, or Custom Hz and enter 20000 and 22000. Tap the bright line to read a bin. The horizontal axis is in kHz. The amber line tracks the maximum in each bin since the last reset. The blue-green waterfall shows recent spectra, newest at the top. The full spectrum peak and alerts are independent of the zoomed display. Minimum width is 100 Hz.
3. On Live choose Learn room. Keep the environment steady for five seconds. Hum for a second, then check Analysis. The comparison resets when you start another session. Freeze before closing. The silent file and imported files never play through the speaker.
4. To try a short audible tone, use Settings → Enter exact Hz and volume. Try 440 Hz and a low percentage on a quiet speaker. Preview ends any ongoing measurement. There is no automatic output, loop, mixing into audio files, or ultrasonic playback. The phone's media volume and connected audio route still matter. Keep system volume low and avoid headphones. Stop tone cancels playback. Tone settings reset at next launch.
5. History → Save graph creates a PNG. Export CSV saves up to 3,600 recent frame measurements. Export freezes the current data. Export before switching sources. Previous sessions retain summaries only. Clear saved history removes those summaries. Files exported to a location you choose remain there.

## Measurement details

- Live mode requests 48 kHz, mono, 16-bit Android MIC input. Processing uses 4,096-sample non-overlapping Hann windows. At 48 kHz the bin spacing is 11.72 Hz. The display rounds peak frequency. Peak-hold levels depend on windowing and frequency alignment. No pressure calibration or dBA measurement is provided.
- Battery saver skips two of every three live analysis frames and can miss brief events. The app stops processing on pause. No raw microphone recordings are stored. It retains the last 30 session summaries locally, including completed file tests. It makes no network requests. Android's system document picker can access remote providers if you choose them.
- Import accepts standard RIFF PCM WAV, 16/24 bits, mono or stereo, 8–96 kHz, up to five minutes. The first channel is analysed at the native sample rate. The last block is padded with zeroes. The completed file view holds the strongest frame, with the waterfall and CSV retaining chronological data.
- The review uses three-nearest-neighbour classification over 48 synthetic examples generated locally from a fixed seed. Four features describe peak concentration, low-frequency power fraction, secondary peak strength and scaled peak frequency. The four training classes are hum, tone, harmonic sound and broadband noise. These are estimates of spectral shape. Patterns cannot establish who or what made a sound.
- The baseline is the running mean of frame peak levels in dBFS over the first five seconds after Learn room. The default change threshold is 15 dB above that baseline for at least half a second. The high-band monitor looks for a peak at or above 20 kHz sustained somewhere in that band for a second, initially above −65 dBFS. Visual alerts can be muted. Event counts are still calculated. No warnings are issued in the background. The high band is unavailable at sample rates of 40 kHz or less. Input processing, filters and hardware may remove or distort high frequencies.
- Volume 0% is muted. 100% is a peak amplitude of 1036 of 32768, about −30 dBFS before system gain. Preview is a 500 ms sinusoid, 100–4,000 Hz, with 20 ms ramps. A digital amplitude is not a measure of physical loudness.

## Tests

Use JDK 21 and Python 3 from the unpacked source directory.

    mkdir -p check
    javac -d check FFT.java Engine.java Test.java Verify.java Audit.java AuditTest.java
    python3 test.py

Tests cover the bundled sample, synthetic patterns, baseline changes, hold reset, high-band detection, volume limits, digital pitch, valid PCM variations and malformed input. They do not measure acoustic output.
## Rebuild on Linux

Use JDK 21, unzip, zip, Android SDK Platform 35, Android build tools 35.0.0 and Eclipse ECJ 3.39.0 from Maven Central. Run in the extracted source directory. Supply paths to your installations.

```bash
export B="$ANDROID_HOME/build-tools/35.0.0"
export J="$ANDROID_HOME/platforms/android-35/android.jar"
export E="$HOME/Downloads/ecj-3.39.0.jar"
export K="$PWD/test.jks"
keytool -genkeypair -alias test -storepass android -keypass android -keystore "$K" -dname 'CN=Local Test' -keyalg RSA -validity 3650
bash build.sh
```

Use a fresh test key only. The build script uses a public test password. Do not use for a production signing key. A differently signed APK requires uninstalling the previous build first.

## Licence

Copyright © 2027 Scott Pollock (Black7i77).

The [Wolf Spectrum Pro Non-Commercial Licence 1.0](LICENSE) allows personal and educational use for non-commercial purposes. Keep the licence and attribution when sharing covered code, and mark any changes. Commercial use requires prior written permission. See the licence for the scope of APK use and exclusions for branding, artwork and third-party materials.
