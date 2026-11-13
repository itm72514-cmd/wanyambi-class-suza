#!/usr/bin/env bash
set -e

echo "============================================================"
echo "  Wanyambi Class (SUZA) - Maandalizi ya Android Studio"
echo "============================================================"

if [ ! -f "settings.gradle.kts" ]; then
  echo "[ONYO] settings.gradle.kts haipo hapa: $(pwd)"
  for d in */; do
    if [ -f "${d}settings.gradle.kts" ]; then
      echo "[IMEONEKANA!] Folda sahihi ya mradi ni: $(pwd)/${d}"
      cd "$d"
      break
    fi
  done
fi

if [ ! -f "settings.gradle.kts" ]; then
  echo "[HITILAFU] Hatukupata settings.gradle.kts. Hakikisha ume-unzip mradi mzima."
  exit 1
fi

echo "[1/2] Folda sahihi ya Gradle: $(pwd)"

if [ ! -f "debug.keystore" ] && [ -f "debug.keystore.base64" ]; then
  echo "[2/2] Tunatengeneza debug.keystore..."
  if base64 --decode debug.keystore.base64 > debug.keystore 2>/dev/null; then
    echo "     - debug.keystore imetengenezwa!"
  else
    base64 -D -i debug.keystore.base64 -o debug.keystore
    echo "     - debug.keystore imetengenezwa!"
  fi
else
  echo "[2/2] debug.keystore tayari ipo."
fi

chmod +x gradlew 2>/dev/null || true
echo "TAYARI! Fungua folda hii ndani ya Android Studio: $(pwd)"
