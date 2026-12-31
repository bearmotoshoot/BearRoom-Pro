import React from 'react';
import { FolderArchive } from 'lucide-react';
import { ANDROID_PROJECT_FILES } from '../data/androidProjectFiles';
import { buildZipBlob, triggerDownload } from '../utils/zipBuilder';

export const BuildGuideView: React.FC = () => {
  const handleDownloadZip = () => {
    const blob = buildZipBlob(
      ANDROID_PROJECT_FILES.map((f) => ({ path: f.path, content: f.content }))
    );
    triggerDownload(blob, 'BearRoomPro-Android-Studio.zip');
  };

  return (
    <div className="flex-1 overflow-y-auto br-scroll bg-[#09090B]">
      <div className="max-w-4xl mx-auto px-6 py-10 space-y-10">
        <div className="space-y-3 border-b border-[#27272A] pb-8">
          <p className="text-[12px] font-medium text-[#22D3EE]">
            id.web.bearroom.pro · Target SDK 35 · Min SDK 26 · arm64-v8a
          </p>
          <h1 className="text-3xl font-semibold tracking-tight text-[#F4F4F5] text-balance">
            Panduan Build APK BearRoom Pro untuk Xiaomi 12 Lite
          </h1>
          <p className="text-[15px] leading-relaxed text-[#A1A1AA] max-w-2xl">
            Proyek Android Native lengkap (Kotlin, Jetpack Compose Material 3 Dark Bahasa Indonesia,
            OpenGL ES 3.0 16-bit Half-Float, Kurva Nada Cubic Spline, Segmentasi YOLOv8n-Seg ONNX,
            AI Eraser LaMa ONNX, serta Tiled 24MP Exporter) siap di-build langsung menjadi APK.
          </p>
          <div className="pt-2">
            <button
              type="button"
              onClick={handleDownloadZip}
              className="inline-flex items-center gap-2 px-5 py-2.5 rounded-lg bg-[#22D3EE] hover:bg-[#67E8F9] text-[#09090B] text-[13px] font-bold transition-colors whitespace-nowrap"
            >
              <FolderArchive className="w-4 h-4" />
              Unduh BearRoomPro-Android-Studio.zip
            </button>
          </div>
        </div>

        <section className="grid sm:grid-cols-2 gap-6">
          <div className="space-y-2 pb-4 border-b border-[#27272A]">
            <h2 className="text-[15px] font-semibold text-[#F4F4F5]">
              01. Ruang Kerja Impor Selektif &amp; Ekspor Batch
            </h2>
            <p className="text-[13px] leading-relaxed text-[#A1A1AA]">
              `WorkspaceScreen.kt` tidak memindai seluruh galeri HP — hanya foto pilihan pengguna
              via <span className="font-mono text-[#F4F4F5]">PickMultipleVisualMedia(100)</span> yang
              ditambahkan. Mode <strong>Pilih Banyak</strong> mendukung Tempel Setelan, Ekspor
              Terpilih (batch), dan Keluarkan dari Daftar.
            </p>
          </div>

          <div className="space-y-2 pb-4 border-b border-[#27272A]">
            <h2 className="text-[15px] font-semibold text-[#F4F4F5]">
              02. Kurva Nada Cubic Spline &amp; Histogram RGB
            </h2>
            <p className="text-[13px] leading-relaxed text-[#A1A1AA]">
              `ToneCurveMath.kt` dan `ToneCurveView.kt` mendukung 16 titik kontrol per kanal (RGB,
              Merah, Hijau, Biru) + mode Parametrik, dirender sebagai tekstur 1D LUT pada GPU.
              Histogram menampilkan RGB + Luminansi Putih beserta segitiga clipping Bayangan/Sorotan.
            </p>
          </div>

          <div className="space-y-2 pb-4 border-b border-[#27272A]">
            <h2 className="text-[15px] font-semibold text-[#F4F4F5]">
              03. Deteksi Objek &amp; Pengecualian (Exclude -)
            </h2>
            <p className="text-[13px] leading-relaxed text-[#A1A1AA]">
              `ObjectSegmenter.kt` mendukung <span className="font-mono text-[#F4F4F5]">yolov8n-seg.onnx</span>{' '}
              (fallback cerdas offline tersedia) untuk memilih <strong>Subjek Utuh</strong>,{' '}
              <strong>Sepeda Motor Saja</strong>, <strong>Pengendara / Orang</strong>,{' '}
              <strong>Latar Belakang</strong>, <strong>Langit</strong>, dan{' '}
              <strong>Pilih via Sentuhan</strong>, lengkap dengan operasi <strong>Tambahkan (+)</strong>{' '}
              dan <strong>Kecualikan (-)</strong>.
            </p>
          </div>

          <div className="space-y-2 pb-4 border-b border-[#27272A]">
            <h2 className="text-[15px] font-semibold text-[#F4F4F5]">
              04. Hapus AI &amp; Ekspor Master 24MP
            </h2>
            <p className="text-[13px] leading-relaxed text-[#A1A1AA]">
              `OnnxInpainter.kt` (<span className="font-mono text-[#F4F4F5]">lama_fp32.onnx</span>{' '}
              via NNAPI/XNNPACK + fallback Telea) membersihkan objek pengganggu secara lokal.
              `BatchExportManager.kt` mengekspor 24MP via Tiled Offscreen EGL 2048px bebas OOM.
            </p>
          </div>
        </section>

        <section className="space-y-3">
          <h2 className="text-[16px] font-semibold text-[#F4F4F5]">
            Langkah Kompilasi APK di Android Studio
          </h2>
          <ol className="space-y-2.5 text-[13px] text-[#A1A1AA] list-decimal list-inside">
            <li>Ekstrak <span className="font-mono text-[#F4F4F5]">BearRoomPro-Android-Studio.zip</span> ke folder lokal.</li>
            <li>Buka folder root di Android Studio (Ladybug / Iguana / Hedgehog) dengan JDK 17.</li>
            <li>Pastikan Android SDK Platform 35 terinstal, lalu klik <span className="text-[#F4F4F5]">Sync Project with Gradle Files</span>.</li>
            <li>Opsional: letakkan <span className="font-mono text-[#F4F4F5]">lama_fp32.onnx</span> dan <span className="font-mono text-[#F4F4F5]">yolov8n-seg.onnx</span> di <span className="font-mono text-[#F4F4F5]">app/src/main/assets/models/</span>.</li>
            <li>Pilih <span className="text-[#F4F4F5]">Build → Build Bundle(s) / APK(s) → Build APK(s)</span>.</li>
          </ol>
        </section>
      </div>
    </div>
  );
};
