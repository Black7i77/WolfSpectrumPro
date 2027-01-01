#!/bin/bash
set -eu
cd "$(dirname "$0")"
B=${B:-../build/android-15}
J=${J:-../build/android-35/android.jar}
E=${E:-../build/ecj.jar}
K=${K:-../build/test.jks}
mkdir -p out/classes
"$B/aapt2" compile --dir res -o out/res.zip
"$B/aapt2" link -A assets -I "$J" --manifest AndroidManifest.xml -o out/base.apk out/res.zip
java -jar "$E" -8 -proc:none -warn:none -classpath "$J" -d out/classes Main.java FFT.java Engine.java Plot.java Audit.java
java -cp "$B/lib/d8.jar" com.android.tools.r8.D8 --min-api 29 --lib "$J" --output out out/classes/labs/wolfflex/spectrum/*.class
zip -qj out/base.apk out/classes.dex
"$B/zipalign" -f 4 out/base.apk out/aligned.apk
java -jar "$B/lib/apksigner.jar" sign --ks "$K" --ks-pass pass:android --out WolfSpectrumPro-v1.0.0.apk out/aligned.apk
java -jar "$B/lib/apksigner.jar" verify --verbose WolfSpectrumPro-v1.0.0.apk
"$B/aapt" dump permissions WolfSpectrumPro-v1.0.0.apk
