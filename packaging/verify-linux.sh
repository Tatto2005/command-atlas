#!/usr/bin/env bash
# Only for disposable CI runners. The RPM job runs as root in Fedora.
set -euo pipefail
shopt -s nullglob
case "${1:-}" in
  deb)
    install=(sudo apt-get install -y)
    remove=(sudo apt-get remove -y)
    list=(dpkg -L)
    installed=(dpkg-query -W '-f=${db:Status-Status}' command-atlas)
    ;;
  rpm)
    install=(dnf install -y)
    remove=(dnf remove -y)
    list=(rpm -ql)
    installed=(rpm -q --qf installed command-atlas)
    ;;
  *) exit 2 ;;
esac
report="${RUNNER_TEMP:?Use a disposable CI runner}/atlas-$1-check.txt"
if [[ $("${installed[@]}" 2>/dev/null || true) == installed ]]; then
  echo 'Already installed. Use a clean runner.' >&2
  exit 1
fi
bash packaging/check-package.sh verify "$1"
"${install[@]}" ./target/installers/*."$1"
trap '"${remove[@]}" command-atlas' EXIT
launcher=$("${list[@]}" command-atlas | grep '/bin/Command Atlas$')
test -x "$launcher"
app=$("${list[@]}" command-atlas | grep '/app/notices/jars.sha256$')
bash packaging/check-package.sh payload "${app%/notices/jars.sha256}"
"$launcher" --self-test "$report"
grep -Fx 'Command Atlas package self-test passed' "$report"
trap - EXIT
"${remove[@]}" command-atlas
if [[ $("${installed[@]}" 2>/dev/null || true) == installed ]]; then
  echo 'Package still registered after removal.' >&2
  exit 1
fi
[[ ! -e "$launcher" && ! -e "$app" ]] || { echo 'Package files remain after removal.' >&2; exit 1; }
