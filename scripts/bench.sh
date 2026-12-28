#!/bin/sh
# Runs the JMH benchmarks: scripts/bench.sh [JMH arguments], for example "Rasterizer -p scene=hall"
set -eu
cd "$(dirname "$0")/.."
mvn -B -q install -DskipTests
mvn -B -q -pl sol-bench exec:exec \
  -Dexec.args="--add-modules=jdk.incubator.vector -cp %classpath org.openjdk.jmh.Main $*"
