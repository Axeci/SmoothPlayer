#!/data/data/com.termux/files/usr/bin/bash
cd ~/SmoothPlayer
set -e
git add .
git commit -m "Actualizacion SmoothPlayer" || echo "Subiendo..."
git push origin main
echo "⏳ Compilando en los servidores de GitHub (sin usar tu RAM)..."
sleep 4
RUN_ID=$(gh run list -L 1 --json databaseId -q '.[0].databaseId')
gh run watch "$RUN_ID" --exit-status
rm -rf /sdcard/Download/SmoothPlayer.apk /sdcard/Download/SmoothPlayer-APK
gh run download "$RUN_ID" -n SmoothPlayer-APK -D /sdcard/Download/
ls -lh /sdcard/Download/SmoothPlayer.apk
echo "✅ Listo: /sdcard/Download/SmoothPlayer.apk actualizado."
