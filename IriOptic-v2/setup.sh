#!/usr/bin/env bash
# Prepara Codespaces: JDK 17, Android SDK 36 y gradle wrapper. Solo hace falta una vez.
set -euo pipefail
cd "$(dirname "$0")"

export ANDROID_HOME="${ANDROID_HOME:-$HOME/android-sdk}"
if [ ! -x "$ANDROID_HOME/cmdline-tools/latest/bin/sdkmanager" ]; then
  echo "==> Instalando Android command-line tools en $ANDROID_HOME"
  mkdir -p "$ANDROID_HOME/cmdline-tools"
  curl -L -o /tmp/cmdtools.zip https://dl.google.com/android/repository/commandlinetools-linux-11076708_latest.zip
  unzip -q -o /tmp/cmdtools.zip -d "$ANDROID_HOME/cmdline-tools"
  rm -rf "$ANDROID_HOME/cmdline-tools/latest"
  mv "$ANDROID_HOME/cmdline-tools/cmdline-tools" "$ANDROID_HOME/cmdline-tools/latest"
fi
yes | "$ANDROID_HOME/cmdline-tools/latest/bin/sdkmanager" --licenses >/dev/null || true
"$ANDROID_HOME/cmdline-tools/latest/bin/sdkmanager" "platform-tools" "platforms;android-36" "build-tools;36.0.0"
echo "sdk.dir=$ANDROID_HOME" > local.properties

if [ ! -f gradle/wrapper/gradle-wrapper.jar ]; then
  echo "==> Generando gradle wrapper (8.13)"
  if command -v gradle >/dev/null 2>&1; then
    gradle wrapper --gradle-version 8.13
  else
    curl -L -o /tmp/gradle.zip https://services.gradle.org/distributions/gradle-8.13-bin.zip
    unzip -q -o /tmp/gradle.zip -d /tmp
    /tmp/gradle-8.13/bin/gradle wrapper --gradle-version 8.13
  fi
fi
chmod +x gradlew
echo "Listo. Siguiente: tools/extract-game-classes.sh /ruta/IriOptic_1_0.apk  y luego  ./gradlew :app:assembleDebug"
