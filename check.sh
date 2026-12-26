#!/usr/bin/env bash
# Type-checks the sources into a private temp directory; safe to run in parallel (does not touch build/).
set -e
cd "$(dirname "$0")"
out=$(mktemp -d)
printf -- '--release 25 -proc:none -encoding UTF-8 -d "%s" -cp "%s"\n' "$(cygpath -m "$out")" "$(cat build/cp.txt)" > "$out/args"
find src -name '*.java' >> "$out/args"
"/c/Program Files/Java/jdk-25.0.2/bin/javac" @"$(cygpath -m "$out/args")" && echo OK
rm -rf "$out"
