#!/usr/bin/env bash
set -euo pipefail

# İmzalı HayTube telefon/tablet ve Android TV APK'larını oluşturur ve GitLab Release'e yükler.
# Gereksinimler: JDK 17, Android SDK, curl, jq, Git, iki keystore.properties dosyası ve GITLAB_TOKEN.
# GITLAB_TOKEN yalnızca yerel ortam değişkeni olarak verilmelidir; depoya eklenmemelidir.

die() { echo "Hata: $*" >&2; exit 1; }
command -v curl >/dev/null || die "curl gerekli"
command -v jq >/dev/null || die "jq gerekli"
[[ -n "${GITLAB_TOKEN:-}" ]] || die "GITLAB_TOKEN ortam değişkeni gerekli"
[[ -f haytube-mobile/keystore.properties ]] || die "Telefon imzalama dosyası bulunamadı: haytube-mobile/keystore.properties"
[[ -f smarttubetv/keystore.properties ]] || die "TV imzalama dosyası bulunamadı: smarttubetv/keystore.properties"

PHONE_VERSION=$(sed -n 's/.*versionName "\(.*\)"/\1/p' haytube-mobile/build.gradle | head -1)
TV_VERSION=$(sed -n 's/.*versionName "\(.*\)"/\1/p' smarttubetv/build.gradle | head -1)
[[ -n "$PHONE_VERSION" && "$PHONE_VERSION" == "$TV_VERSION" ]] || die "Telefon ve TV sürüm adları eşleşmiyor"
VERSION="$PHONE_VERSION"
TAG="v$VERSION"
PROJECT_ID="89992085"
API="${GITLAB_API_V4_URL:-https://gitlab.com/api/v4}"
DIST="dist/haytube-$VERSION"

[[ "$(git branch --show-current)" == "main" ]] || die "Sürüm yayını main dalından yapılmalıdır"
[[ ! -e "$DIST" ]] || die "Dağıtım klasörü zaten var: $DIST"

chmod +x ./gradlew
./gradlew --no-daemon clean \
  :haytube-mobile:testStbetaDebugUnitTest \
  :haytube-mobile:assembleStbetaRelease \
  :smarttubetv:assembleStstableRelease

mkdir -p "$DIST"
cp "haytube-mobile/build/outputs/apk/stbeta/release/HayTube_${VERSION}_release.apk" "$DIST/"
cp smarttubetv/build/outputs/apk/ststable/release/HayTubeTV_stable_"$VERSION"_*.apk "$DIST/"

ASSETS='[]'
for file in "$DIST"/*.apk; do
  [[ -f "$file" ]] || continue
  name="$(basename "$file")"
  package_url="$API/projects/$PROJECT_ID/packages/generic/haytube/$TAG/$name"
  curl --fail --silent --show-error --header "PRIVATE-TOKEN: $GITLAB_TOKEN" --upload-file "$file" "$package_url"
  ASSETS="$(printf '%s' "$ASSETS" | jq -c --arg name "$name" --arg url "$package_url" --arg path "/$name" '. + [{name:$name,url:$url,direct_asset_path:$path,link_type:"package"}]')"
done

[[ "$ASSETS" != "[]" ]] || die "Yüklenecek APK bulunamadı"
NOTES="$(awk -v v="$VERSION" '$0 ~ "^## " v {found=1; next} found && /^## / {exit} found {print}' CHANGELOG.md)"
PAYLOAD="$(jq -n --arg name "HayTube $VERSION" --arg tag "$TAG" --arg description "$NOTES" --argjson links "$ASSETS" '{name:$name,tag_name:$tag,description:$description,assets:{links:$links}}')"
curl --fail --silent --show-error --request POST \
  --header "PRIVATE-TOKEN: $GITLAB_TOKEN" \
  --header "Content-Type: application/json" \
  --data "$PAYLOAD" "$API/projects/$PROJECT_ID/releases"

python3 tools/release/tv_update_manifest.py
if ! git diff --quiet -- update/haytube_tv.json; then
  git add update/haytube_tv.json
  git commit -m "HayTube TV $VERSION güncelleme manifesti"
  git push origin main
fi

echo "HayTube $VERSION GitLab Release olarak yayımlandı."
