#!/usr/bin/env bash
# Run from the project root. Compare with the original build's inventory.
set -euo pipefail
shopt -s nullglob
if command -v sha256sum >/dev/null; then
  hash=(sha256sum)
else
  hash=(shasum -a 256)
fi
case "${1:-}" in
  record|verify)
    case "${2:-}" in dmg|deb|rpm) ;; *) exit 2 ;; esac
    cd target/installers
    files=(*."$2")
    [[ ${#files[@]} -eq 1 ]] || { echo "Expected one $2 installer." >&2; exit 1; }
    if [[ $1 == record ]]; then
      "${hash[@]}" "${files[0]}" > "$2.sha256"
    else
      actual=$("${hash[@]}" "${files[0]}")
      [[ "$actual" == "$(cat "$2.sha256")" ]] || { echo 'Installer name or checksum changed.' >&2; exit 1; }
    fi
    ;;
  payload)
    inventory="$PWD/target/package-input/notices/jars.sha256"
    test -s "$inventory"
    cd "${2:?Expected installed app directory}"
    cmp "$inventory" notices/jars.sha256
    jars=(*.jar)
    [[ ${#jars[@]} -eq $(wc -l < "$inventory") ]] || { echo 'Unexpected JAR count.' >&2; exit 1; }
    "${hash[@]}" -c "$inventory"
    ;;
  *) echo 'Expected record, verify or payload.' >&2; exit 2 ;;
esac
