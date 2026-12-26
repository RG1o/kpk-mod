#!/usr/bin/env bash
# Builds build/kpk-1.0.39.jar against the game files the Modrinth App already downloaded (no Gradle).
set -e
cd "$(dirname "$0")"
META="$APPDATA/ModrinthApp/meta"
JDK="/c/Program Files/Java/jdk-25.0.2/bin"
MODS="$APPDATA/ModrinthApp/profiles/by Evertime/mods"
rm -rf build && mkdir -p build/classes build/fapi
unzip -q -o -j "$(ls "$MODS"/fabric-api-*.jar | head -1)" 'META-INF/jars/*.jar' -d build/fapi
{
  cygpath -m "$META/versions/26.3-0.19.5/26.3-0.19.5.jar"
  find "$(cygpath -m "$META/libraries")" -name "*.jar" ! -path "*/intermediary/*" ! -path "*sponge-mixin/0.15*"
  cygpath -m "$PWD"/build/fapi/*.jar
  # only its API is compiled against, the mod does not need it to run
  cygpath -m "$(ls "$APPDATA"/ModrinthApp/profiles/*/mods/modmenu-*.jar | head -1)"
} | paste -sd ';' > build/cp.txt
printf -- '--release 25 -proc:none -encoding UTF-8 -d build/classes -cp "%s"\n' "$(cat build/cp.txt)" > build/javac.args
find src -name '*.java' >> build/javac.args
"$JDK/javac" @build/javac.args
cp -r res/. build/classes/
"$JDK/jar" --create --file build/kpk-1.0.39.jar -C build/classes .
echo "OK: build/kpk-1.0.39.jar"
