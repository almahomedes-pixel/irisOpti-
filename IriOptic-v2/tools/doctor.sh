#!/usr/bin/env bash
# Comprueba que todo está listo antes de compilar. Uso: tools/doctor.sh
cd "$(dirname "$0")/.."
ok(){ echo "  OK     $1"; }; bad(){ echo "  FALTA  $1"; fails=1; }
fails=0
echo "== Entorno =="
v=$(java -version 2>&1 | head -1 | sed -E 's/.*"([0-9]+).*/\1/')
[ "${v:-0}" -ge 17 ] 2>/dev/null && ok "Java $v" || bad "Java 17+ (tienes: ${v:-ninguno})"
SDK="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-$(grep -s '^sdk.dir=' local.properties | cut -d= -f2)}}"
[ -n "$SDK" ] && [ -d "$SDK/platforms/android-36" ] && ok "Android SDK 36 en $SDK" || bad "Android SDK 36 (ejecuta ./setup.sh)"
[ -f gradle/wrapper/gradle-wrapper.jar ] && ok "gradle wrapper" || bad "gradle-wrapper.jar (ejecuta ./setup.sh)"
echo "== Proyecto =="
for f in libSphynix libdobby libmaesdk libPlayFabMultiplayer libpairipcore; do
  [ -f app/src/main/jniLibs/arm64-v8a/$f.so ] && ok "$f.so" || bad "$f.so en app/src/main/jniLibs/arm64-v8a"
done
if [ -f app/libs/game-classes.jar ]; then
  unzip -l app/libs/game-classes.jar | grep -q 'com/mojang/minecraftpe/MainActivity.class' \
    && ok "game-classes.jar con MainActivity" || bad "game-classes.jar sin MainActivity (repite extract-game-classes.sh)"
else bad "app/libs/game-classes.jar (ejecuta tools/extract-game-classes.sh /ruta/IriOptic_1_0.apk)"; fi
[ "$fails" = 0 ] && echo "Todo listo. Ejecuta ./build.sh" || { echo "Arregla lo marcado como FALTA."; exit 1; }
