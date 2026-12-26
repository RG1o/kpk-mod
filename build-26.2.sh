#!/usr/bin/env bash
# Builds build-26.2/kpk-1.0.39-mc26.2.jar: the 26.3 sources with the few names that differ in 26.2 put back.
set -e
cd "$(dirname "$0")"
M="$APPDATA/ModrinthApp"
JDK="/c/Program Files/Java/jdk-25.0.2/bin"
O=build-26.2
rm -rf $O && mkdir -p $O/classes $O/fapi $O/port
cp -r src res $O/port/
find $O/port/src -name '*.java' -exec sed -i -E -e "s/\.isSwinging\(\)/.swinging/g" \
  -e 's/pose\.rotateDegrees\((Axis\.[XYZ]P), (.*)\);/pose.mulPose(\1.rotationDegrees(\2));/' \
  -e 's/FirstPersonHandsAndItemsRenderer/ItemInHandRenderer/g' \
  -e 's/com\.mojang\.blaze3d\.Blaze3D\.openPath\(/net.minecraft.util.Util.getPlatform().openPath(/g' {} +
sed -i -E 's/("minecraft"\s*:\s*)"[^"]*"/\1"~26.2"/' $O/port/res/fabric.mod.json
unzip -q -o -j "$(ls "$M"/profiles/*/mods/fabric-api-*+26.2.jar | head -1)" 'META-INF/jars/*.jar' -d $O/fapi
{
  cygpath -m "$M/meta/versions/26.2-0.19.5/26.2-0.19.5.jar"
  find "$(cygpath -m "$M/meta/libraries")" -name "*.jar" ! -path "*/intermediary/*" ! -path "*sponge-mixin/0.15*"
  cygpath -m "$PWD"/$O/fapi/*.jar
  cygpath -m "$(ls "$M"/profiles/*/mods/modmenu-*.jar | head -1)"
} | paste -sd ';' > $O/cp.txt
printf -- '--release 25 -proc:none -encoding UTF-8 -d %s/classes -cp "%s"\n' $O "$(cat $O/cp.txt)" > $O/javac.args
find $O/port/src -name '*.java' >> $O/javac.args
"$JDK/javac" @$O/javac.args
cp -r $O/port/res/. $O/classes/
"$JDK/jar" --create --file $O/kpk-1.0.39-mc26.2.jar -C $O/classes .
echo "OK: $O/kpk-1.0.39-mc26.2.jar"
