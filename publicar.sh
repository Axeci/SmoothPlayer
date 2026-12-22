#!/data/data/com.termux/files/usr/bin/bash
cd ~/SmoothPlayer
set -e

VER_NOW=$(grep -o 'android:versionName="[^"]*"' AndroidManifest.xml | cut -d'"' -f2)
git tag -f "v${VER_NOW}" -m "SmoothPlayer v${VER_NOW}"
git push -f origin "v${VER_NOW}"

echo "🚀 Publicando SmoothPlayer v${VER_NOW} en GitHub Releases..."
gh workflow run build.yml
sleep 5
RUN_ID=$(gh run list --event workflow_dispatch -L 1 --json databaseId -q '.[0].databaseId')
gh run watch "$RUN_ID" --exit-status
echo "✅ Publicado en https://github.com"
