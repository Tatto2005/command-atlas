#!/usr/bin/env bash
# Run only on a disposable macOS CI runner.
set -euo pipefail
shopt -s nullglob
bash packaging/check-package.sh verify dmg
files=(target/installers/*.dmg)
[[ ${#files[@]} -eq 1 ]] || { echo 'Expected one DMG.' >&2; exit 1; }
temp=$(mktemp -d "${TMPDIR:-/tmp}/atlas-dmg.XXXXXX")
mount="$temp/mount"
mkdir "$mount"
attached=false
cleanup() {
  if [[ "$attached" == true ]] && ! hdiutil detach "$mount" -quiet; then
    echo "Could not detach $mount; leaving temporary directory in place." >&2
    exit 1
  fi
  rm -rf -- "$temp"
}
trap cleanup EXIT
hdiutil attach "${files[0]}" -readonly -nobrowse -mountpoint "$mount" -quiet
attached=true
ditto "$mount/Command Atlas.app" "$temp/Command Atlas.app"
bash packaging/check-package.sh payload "$temp/Command Atlas.app/Contents/app"
"$temp/Command Atlas.app/Contents/MacOS/Command Atlas" --self-test "$temp/report.txt"
cat "$temp/report.txt"
