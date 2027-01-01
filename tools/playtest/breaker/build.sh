#!/bin/sh
# Usage: build.sh <paper server folder> <output folder>   Makes Breaker-1.jar and Breaker-2.jar.
set -e
here=$(cd "$(dirname "$0")" && pwd)
mkdir -p "$2" && cd "$2"
cp=$(find "$1/libraries" -name '*.jar' | tr '\n' ';')
for v in 1 2; do
  mkdir -p "c$v"
  javac --release 21 -nowarn -cp "$cp" -d "c$v" "$here/Breaker.java"
  printf 'name: Breaker\nversion: "%s"\nmain: Breaker\napi-version: "1.21"\n' $v > "c$v/plugin.yml"
  jar cf "Breaker-$v.jar" -C "c$v" .
  rm -r "c$v"
done
