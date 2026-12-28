#!/bin/sh
# Runs a Sól program from the compiled classes: scripts/sol.sh render|view|game [arguments]
set -eu
root=$(cd "$(dirname "$0")/.." && pwd)
case "${1:-}" in
  render) main=io.github.ghiloufibg.sol.cli.SolCli ;;
  view) main=io.github.ghiloufibg.sol.viewer.SolViewer ;;
  game) main=io.github.ghiloufibg.sol.game.SolGame ;;
  *)
    echo "Usage: scripts/sol.sh render|view|game [arguments]" >&2
    exit 2
    ;;
esac
shift
classpath=$(printf '%s:' "$root"/sol-*/target/classes)
exec java --add-modules jdk.incubator.vector -cp "$classpath" "$main" "$@"
