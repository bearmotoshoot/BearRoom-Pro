# BearRoom Pro — Panduan Build APK Android Studio

Proyek Android Native ini siap langsung dibuka dan di-build di Android Studio (Ladybug / Iguana / Hedgehog atau lebih baru).

## Spesifikasi Proyek
- **Package Name**: `id.web.bearroom.pro`
- **Target SDK**: `35` · **Min SDK**: `26`
- **UI**: Jetpack Compose Material 3 Dark Mode (`Carbon & Electric Cyan`) — 100% Bahasa Indonesia
- **Alur Kerja**: Halaman Awal Ruang Kerja (Impor Selektif URI, Pilih Banyak, Tempel Setelan, Ekspor Terpilih Batch, Bersihkan Ruang Kerja) → Layar Editor Penuh (Ekspor Satuan 1 Foto)
- **GPU Engine**: OpenGL ES 3.0 dengan `GL_RGBA16F` Half-Float Framebuffer, 1D LUT Kurva Nada Cubic Spline (16 titik) & Parametrik, Masking Boolean (`Tambahkan +` / `Kecualikan -`), zebra Clipping Bayangan/Sorotan, dan dithering anti-banding
- **AI Offline**:
  - `OnnxInpainter.kt` (`assets/models/lama_fp32.onnx`, input `[1,3,512,512]` & `[1,1,512,512]`, `addNnapi()` → fallback `addXnnpack()` → fallback `TeleaInpainter`)
  - `ObjectSegmenter.kt` (`assets/models/yolov8n-seg.onnx`, ~6–12 MB, deteksi detail Subjek Utuh, Sepeda Motor Saja, Pengendara/Orang, Latar Belakang, Langit, Tap to Select, serta Deteksi Objek Pengganggu)
- **Batch Export**: Tiled Offscreen EGL (`2048x2048 px + 32px overlap`) untuk foto master 24MP (6000×4000px) bebas OutOfMemory

## Cara Build APK
1. Ekstrak ZIP proyek ini lalu buka folder root di **Android Studio**.
2. Pastikan JDK 17 dan Android SDK Platform 35 terinstal.
3. Klik **Sync Project with Gradle Files**.
4. Pilih menu **Build → Build Bundle(s) / APK(s) → Build APK(s)**.
5. File APK debug siap dipasang di Xiaomi 12 Lite (`arm64-v8a`).

## Opsional: Menambahkan Model ONNX Offline
Letakkan model opsional berikut ke dalam `app/src/main/assets/models/`:
- `lama_fp32.onnx` — penghapus objek generatif AI pada tab **Hapus AI**
- `yolov8n-seg.onnx` — segmentasi objek otomatis presisi tinggi pada tab **Masking**, **Blur Lensa**, dan **Deteksi Objek Pengganggu**

`noCompress += listOf("onnx", "ort")` sudah aktif di `app/build.gradle.kts` agar pemuatan mmap instan.
