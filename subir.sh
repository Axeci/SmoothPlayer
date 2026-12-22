#!/data/data/com.termux/files/usr/bin/bash
cd ~/SmoothPlayer
set -e

python3 - << 'PYEOF'
import re
with open("AndroidManifest.xml", "r", encoding="utf-8") as f:
    xml = f.read()

m_code = re.search(r'android:versionCode="(\d+)"', xml)
cur_code = int(m_code.group(1))
new_code = cur_code + 1
builds = new_code - 10
minor = max(0, builds // 5)
ver_name = f"1.{minor}"

xml = re.sub(r'android:versionCode="\d+"', f'android:versionCode="{new_code}"', xml, count=1)
xml = re.sub(r'android:versionName="[^"]*"', f'android:versionName="{ver_name}"', xml, count=1)

with open("AndroidManifest.xml", "w", encoding="utf-8") as f:
    f.write(xml)

print(f"📦 Build #{builds} -> Versión {ver_name} (versionCode {new_code})")
PYEOF

VER_NOW=$(grep -o 'android:versionName="[^"]*"' AndroidManifest.xml | cut -d'"' -f2)
CODE_NOW=$(grep -o 'android:versionCode="[^"]*"' AndroidManifest.xml | cut -d'"' -f2)
BUILD_NUM=$((CODE_NOW - 10))

git add .
git commit -m "SmoothPlayer v${VER_NOW} (Build ${BUILD_NUM})" || echo "Subiendo..."
git push origin main

if [ $((BUILD_NUM % 5)) -eq 0 ] && [ "$BUILD_NUM" -gt 0 ]; then
  git tag -f "v${VER_NOW}" -m "SmoothPlayer v${VER_NOW}"
  git push -f origin "v${VER_NOW}"
fi

echo "⏳ Compilando en los servidores de GitHub (sin usar tu RAM)..."
sleep 4
RUN_ID=$(gh run list -L 1 --json databaseId -q '.[0].databaseId')
gh run watch "$RUN_ID" --exit-status
rm -rf /sdcard/Download/SmoothPlayer.apk /sdcard/Download/SmoothPlayer-APK
gh run download "$RUN_ID" -n SmoothPlayer-APK -D /sdcard/Download/
ls -lh /sdcard/Download/SmoothPlayer.apk
echo "✅ Listo: /sdcard/Download/SmoothPlayer.apk (v${VER_NOW} Build ${BUILD_NUM}) actualizado."
