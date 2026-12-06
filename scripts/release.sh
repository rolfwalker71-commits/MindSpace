#!/bin/sh
# Baut die signierte APK, committet + taggt die Version und veröffentlicht sie als GitHub-Release.
# Die App prüft später das neuste Release (Update-Mechanismus, Asset <App>-<Version>-<versionCode>.apk).
#   sh scripts/release.sh 2026120602 "Was ist neu …"
set -e
cd "$(dirname "$0")/.."
REPO=rolfwalker71-commits/MindSpace
if [ -n "$1" ]; then sh scripts/build-apk.sh "$1"; else sh scripts/build-apk.sh; fi
CODE=$(sed -n 's/.*versionCode = \([0-9]*\).*/\1/p' app/build.gradle.kts)
NAME=$(sed -n 's/.*versionName = "\(.*\)".*/\1/p' app/build.gradle.kts)
NOTES="${2:-}"
TAG="v$NAME-$CODE"
APK="apk/androidMindSpace-$NAME-$CODE.apk"

git add -A
git diff --cached --quiet || git commit -m "Release $NAME ($CODE)"
git tag -a "$TAG" -m "Mind Space $NAME ($CODE)"
git push origin HEAD "$TAG"

[ -n "$NOTES" ] || NOTES="Mind Space $NAME, Build $CODE. Installation: APK herunterladen und öffnen."
# App-Icon als icon.png mitliefern, damit die Download-Seite (repohub) es anzeigt.
gh release create "$TAG" "$APK" scripts/icon.png -R "$REPO" --title "Mind Space $NAME ($CODE)" --notes "$NOTES"
echo "Release $TAG veröffentlicht."
