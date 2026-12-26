#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
case "$(uname -s)" in
  Darwin) default_types=(dmg); image='target/images/Command Atlas.app'; launcher="$image/Contents/MacOS/Command Atlas" ;;
  Linux) default_types=(deb rpm); image='target/images/Command Atlas'; launcher="$image/bin/Command Atlas" ;;
  *) echo 'Use package.ps1 on Windows.' >&2; exit 1 ;;
esac
types=("${@:-}")
if [[ $# -eq 0 ]]; then types=("${default_types[@]}"); fi
for type in "${types[@]}"; do
  case "$(uname -s):$type" in
    Darwin:dmg|Linux:deb|Linux:rpm) ;;
    *) echo "Unsupported package type: $type" >&2; exit 1 ;;
  esac
done
command -v jpackage >/dev/null || { echo 'Install JDK 25.' >&2; exit 1; }
mvn -B clean verify
shopt -s nullglob
jars=(target/command-atlas-*.jar)
[[ ${#jars[@]} -eq 1 ]] || { echo 'Expected one application JAR.' >&2; exit 1; }
jar="${jars[0]##*/}"
version="${jar#command-atlas-}"; version="${version%.jar}"
cp "target/$jar" target/package-input/
java packaging/PackageNotices.java target/package-input
java packaging/GenerateIcons.java target/icons
if [[ "$(uname -s)" == Darwin ]]; then icon=target/icons/command-atlas.icns
else icon=target/icons/command-atlas.png; fi
mkdir -p target/images target/installers
jpackage --type app-image --name 'Command Atlas' --app-version "$version" --vendor 'Command Atlas' \
  --description 'Cross-platform desktop command manager' --input target/package-input \
  --main-jar "$jar" --main-class uicmd.ui.Launcher --dest target/images \
  --icon "$icon" \
  --add-modules java.se,jdk.unsupported,jdk.crypto.ec,jdk.charsets,jdk.localedata \
  --jlink-options '--strip-debug --no-man-pages --no-header-files' \
  --java-options '--enable-native-access=ALL-UNNAMED'
"$launcher" --self-test "$PWD/target/image-self-test.txt"
cat target/image-self-test.txt
for type in "${types[@]}"; do
  common=(--type "$type" --name 'Command Atlas' --app-version "$version" --vendor 'Command Atlas'
    --app-image "$image" --dest target/installers)
  if [[ "$type" == deb || "$type" == rpm ]]; then
    jpackage "${common[@]}" --linux-package-name command-atlas --linux-shortcut
  else
    jpackage "${common[@]}"
  fi
  bash packaging/check-package.sh record "$type"
done
