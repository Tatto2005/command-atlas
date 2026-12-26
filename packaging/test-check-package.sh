#!/usr/bin/env bash
# Exercise the checks without installing software or touching real artifacts.
set -euo pipefail
check="$(cd "$(dirname "$0")" && pwd)/check-package.sh"
temp=$(mktemp -d)
trap 'rm -rf -- "$temp"' EXIT
cd "$temp"
mkdir -p target/installers target/package-input/notices 'Example App/notices'
reject() {
  if bash "$check" "$@" >/dev/null 2>&1; then
    echo "Unexpected success: $*" >&2
    exit 1
  fi
}
for type in dmg deb rpm; do
  file="target/installers/Example App.$type"
  printf 'abc' > "$file"
  bash "$check" record "$type"
  bash "$check" verify "$type"
  printf 'changed' >> "$file"
  reject verify "$type"
  touch "target/installers/duplicate.$type"
  reject record "$type"
done
printf 'abc' > 'Example App/sample.jar'
printf '%s  sample.jar\n' ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad > target/package-input/notices/jars.sha256
cp target/package-input/notices/jars.sha256 'Example App/notices/'
bash "$check" payload 'Example App'
touch 'Example App/extra.jar'
reject payload 'Example App'
rm 'Example App/extra.jar'
printf 'changed' >> 'Example App/sample.jar'
reject payload 'Example App'
printf 'abc' > 'Example App/sample.jar'
printf 'changed' >> 'Example App/notices/jars.sha256'
reject payload 'Example App'
