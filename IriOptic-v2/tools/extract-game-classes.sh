#!/usr/bin/env bash
# Genera app/libs/game-classes.jar con las clases Java del juego (com.mojang, com.microsoft.xal,
# com.xbox, GameActivity de Google, FMOD, spongycastle...) a partir de TU IriOptic_1_0.apk.
# Uso:  tools/extract-game-classes.sh /ruta/IriOptic_1_0.apk
set -euo pipefail
APK="${1:?Uso: $0 /ruta/a/IriOptic_1_0.apk}"
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
WORK="$ROOT/.work-classes"

for cmd in unzip zip java curl; do
  command -v "$cmd" >/dev/null 2>&1 || { echo "FALTA el comando '$cmd'. Instálalo (apt-get install -y $cmd)."; exit 1; }
done
[ -f "$APK" ] || { echo "No existe el APK: $APK"; exit 1; }

rm -rf "$WORK"; mkdir -p "$WORK/dex" "$WORK/tools" "$WORK/jars" "$WORK/merged"

echo "==> 1/4 Extrayendo classes*.dex"
unzip -o -q "$APK" 'classes*.dex' -d "$WORK/dex"
ls "$WORK/dex"

echo "==> 2/4 Descargando dex2jar"
download_ok=0
if command -v gh >/dev/null 2>&1; then
  gh release download -R ThexXTURBOXx/dex2jar -p '*.zip' -D "$WORK/tools" --clobber 2>/dev/null && download_ok=1 || true
fi
if [ "$download_ok" = 0 ]; then
  URL=$(curl -fsSL https://api.github.com/repos/ThexXTURBOXx/dex2jar/releases/latest \
        | grep -o 'https://[^"]*\.zip' | grep -i -E 'dex' | head -1 || true)
  [ -n "$URL" ] && curl -fL "$URL" -o "$WORK/tools/dex-tools.zip" && download_ok=1 || true
fi
if [ "$download_ok" = 0 ]; then
  echo "   (fallback) dex2jar 2.4 original"
  curl -fL https://github.com/pxb1988/dex2jar/releases/download/v2.4/dex-tools-v2.4.zip -o "$WORK/tools/dex-tools.zip"
fi
for z in "$WORK"/tools/*.zip; do unzip -o -q "$z" -d "$WORK/tools"; done
D2J=$(find "$WORK/tools" -name 'd2j-dex2jar.sh' | head -1)
[ -n "$D2J" ] || { echo "No encontré d2j-dex2jar.sh tras descomprimir dex2jar."; exit 1; }
chmod +x "$(dirname "$D2J")"/*.sh

echo "==> 3/4 Convirtiendo dex -> jar"
for d in "$WORK"/dex/classes*.dex; do
  "$D2J" --force -o "$WORK/jars/$(basename "$d" .dex).jar" "$d" || echo "   aviso: dex2jar dio errores en $(basename "$d") (suele ser inofensivo)"
done
ls "$WORK/jars" | grep -q jar || { echo "dex2jar no produjo ningún jar."; exit 1; }

echo "==> 4/4 Filtrando solo las clases del juego"
for j in "$WORK"/jars/*.jar; do
  unzip -o -q "$j" \
    'com/mojang/*' 'com/microsoft/*' 'com/xbox/*' 'com/google/androidgamesdk/*' \
    'org/fmod/*' 'org/simpleframework/*' 'org/spongycastle/*' \
    'net/dongliu/*' 'com/wutka/*' 'com/bea/*' \
    -d "$WORK/merged" 2>/dev/null || true
done
rm -rf "$WORK/merged/io"   # el código propio lo compila Gradle desde app/src

mkdir -p "$ROOT/app/libs"
rm -f "$ROOT/app/libs/game-classes.jar"
( cd "$WORK/merged" && zip -q -r "$ROOT/app/libs/game-classes.jar" . )

echo "==> Verificando que están las clases imprescindibles"
JAR="$ROOT/app/libs/game-classes.jar"
missing=0
for c in com/mojang/minecraftpe/MainActivity.class com/google/androidgamesdk/GameActivity.class \
         com/microsoft/xal/browser/IntentHandler.class org/fmod/FMOD.class; do
  if unzip -l "$JAR" | grep -q "$c"; then echo "   OK    $c"; else echo "   FALTA $c"; missing=1; fi
done
[ "$missing" = 0 ] || { echo "Faltan clases: el APK no es el esperado o dex2jar falló. Pásame este mensaje."; exit 1; }
echo "==> Listo: app/libs/game-classes.jar ($(unzip -Z1 "$JAR" | grep -c '\.class$') clases)"
