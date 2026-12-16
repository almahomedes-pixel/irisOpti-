#!/usr/bin/env bash
# Compila y, si falla, te enseña solo los errores (y deja el log completo en build.log para pasármelo).
cd "$(dirname "$0")"
tools/doctor.sh || exit 1
./gradlew :app:assembleDebug --stacktrace --console=plain 2>&1 | tee build.log
status=${PIPESTATUS[0]}
if [ "$status" -eq 0 ]; then
  cp app/build/outputs/apk/debug/app-debug.apk ./IriOptic-debug.apk
  echo; echo "COMPILÓ. APK: $(pwd)/IriOptic-debug.apk"
else
  echo; echo "=========== ERRORES (resumen) ==========="
  grep -E '^e: |error:|\*\* What went wrong|Execution failed|Could not resolve|FAILED|Manifest merger|Duplicate class' -A3 build.log | head -80
  echo "========================================="
  echo "Log completo en build.log. Pásame las primeras líneas de arriba."
  exit "$status"
fi
