#!/data/data/com.termux/files/usr/bin/bash
cd ~/SmoothPlayer
set -e
rm -rf build/* /sdcard/Download/SmoothPlayer.apk /sdcard/Download/SmoothPlayer.apk.idsig
mkdir -p build/classes build/unzipped/lib/arm64-v8a build/unzipped/lib/armeabi-v7a
RES_JAR="/system/framework/framework-res.apk"
CODE_JAR="/data/data/com.termux/files/usr/share/java/android.jar"
LIBS_CP=$(echo libs/*.jar | tr ' ' ':')
aapt2 compile --dir res -o build/res.zip
aapt2 link -o build/raw.apk -I "$RES_JAR" --manifest AndroidManifest.xml --java src build/res.zip
javac -source 1.8 -target 1.8 -bootclasspath "$CODE_JAR" -cp "$CODE_JAR:$LIBS_CP" -d build/classes $(find src -name "*.java")
JAVA_TOOL_OPTIONS="-Xmx256m" d8 --min-api 24 --lib "$CODE_JAR" --output build/ $(find build/classes -name "*.class") libs/*.jar
unzip -q build/raw.apk -d build/unzipped
cp build/classes*.dex build/unzipped/
cp lib/arm64-v8a/libsmooth_engine.so build/unzipped/lib/arm64-v8a/
cp lib/armeabi-v7a/libsmooth_engine.so build/unzipped/lib/armeabi-v7a/
cd build/unzipped
zip -qr ../repacked.apk . -x resources.arsc lib/arm64-v8a/libsmooth_engine.so lib/armeabi-v7a/libsmooth_engine.so
zip -0 ../repacked.apk resources.arsc lib/arm64-v8a/libsmooth_engine.so lib/armeabi-v7a/libsmooth_engine.so
cd ../..
zipalign -f -p 4 build/repacked.apk build/aligned.apk
JAVA_TOOL_OPTIONS="-Xmx256m" apksigner sign --ks $HOME/cursor-rro/test.jks --ks-pass pass:123456 --ks-key-alias androiddebugkey --out /sdcard/Download/SmoothPlayer.apk build/aligned.apk
rm -rf build/*
ls -lh /sdcard/Download/SmoothPlayer.apk
