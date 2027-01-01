#!/usr/bin/env bash
set -euo pipefail

# Script pembuat Release Keystore (.jks) untuk BearRoom Pro
# Jalankan di komputer lokal (yang sudah terpasang JDK 17+) atau terminal Android Studio.

OUT_FILE="${1:-release-keystore.jks}"
ALIAS="${2:-bearroom_release}"

if [ -f "$OUT_FILE" ]; then
  echo "File '$OUT_FILE' sudah ada. Hapus atau pilih nama lain agar keystore lama tidak tertimpa."
  exit 1
fi

if ! command -v keytool >/dev/null 2>&1; then
  echo "Error: 'keytool' tidak ditemukan. Pastikan JDK 17+ sudah terpasang dan masuk PATH."
  exit 1
fi

echo "Membuat Release Keystore '$OUT_FILE' dengan alias '$ALIAS'..."
keytool -genkeypair -v \
  -keystore "$OUT_FILE" \
  -keyalg RSA \
  -keysize 2048 \
  -validity 10000 \
  -alias "$ALIAS"

echo ""
echo "Berhasil! Keystore tersimpan di: $OUT_FILE"
echo "Langkah selanjutnya:"
echo "1) Untuk build lokal: salin 'keystore.properties.example' -> 'keystore.properties' dan isi password + alias."
echo "2) Untuk GitHub Actions: encode base64 file ini lalu simpan ke GitHub Secrets:"
echo "   base64 -w 0 $OUT_FILE"
echo "   Secrets: ANDROID_KEYSTORE_BASE64, ANDROID_KEYSTORE_PASSWORD, ANDROID_KEY_ALIAS, ANDROID_KEY_PASSWORD"
