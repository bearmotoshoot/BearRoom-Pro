import React from 'react';
import { Cpu, Download, HardDrive, Sparkles, Sun, Upload, Vibrate, X } from 'lucide-react';
import { ColorSpaceOption } from '../types/editor';

export interface AppSettings {
  colorSpace: ColorSpaceOption;
  hapticSnap: boolean;
  keepScreenOn: boolean;
}

interface SettingsModalProps {
  open: boolean;
  settings: AppSettings;
  activeLutName: string | null;
  onChange: (next: AppSettings) => void;
  onClearCache: () => void;
  onBackupAll?: () => void;
  onRestoreBackup?: () => void;
  onClose: () => void;
}

export const SettingsModal: React.FC<SettingsModalProps> = ({
  open,
  settings,
  activeLutName,
  onChange,
  onClearCache,
  onBackupAll,
  onRestoreBackup,
  onClose,
}) => {
  if (!open) return null;

  return (
    <div className="fixed inset-0 z-50 flex items-center justify-center bg-black/75 p-4">
      <div className="w-full max-w-md rounded-xl bg-[#18181B] border border-[#27272A] shadow-2xl overflow-hidden max-h-[90vh] flex flex-col">
        <div className="flex items-center justify-between px-5 py-4 border-b border-[#27272A]">
          <div>
            <h2 className="text-[15px] font-semibold text-[#F4F4F5]">Pengaturan BearRoom Pro</h2>
            <p className="text-[11.5px] text-[#A1A1AA] mt-0.5">
              100% offline · tanpa login, cloud, atau API eksternal
            </p>
          </div>
          <button
            type="button"
            onClick={onClose}
            className="p-1.5 text-[#A1A1AA] hover:text-[#F4F4F5]"
            aria-label="Tutup pengaturan"
          >
            <X className="w-4 h-4" />
          </button>
        </div>

        <div className="p-5 space-y-4 overflow-y-auto br-scroll">
          {/* Ruang Warna Default */}
          <div className="space-y-2">
            <div className="text-[12.5px] font-medium text-[#F4F4F5]">Ruang Warna Ekspor Default</div>
            <div className="grid grid-cols-2 gap-2">
              {(['sRGB', 'Display P3'] as ColorSpaceOption[]).map((cs) => (
                <button
                  key={cs}
                  type="button"
                  onClick={() => onChange({ ...settings, colorSpace: cs })}
                  className={`py-2 rounded-lg border text-[12px] font-medium transition-colors ${
                    settings.colorSpace === cs
                      ? 'bg-[#082F38] border-[#22D3EE] text-[#22D3EE]'
                      : 'bg-[#121215] border-[#27272A] text-[#A1A1AA] hover:text-[#F4F4F5]'
                  }`}
                >
                  {cs}
                </button>
              ))}
            </div>
            <p className="text-[11px] text-[#A1A1AA]">
              Display P3 cocok untuk layar AMOLED warna luas; sRGB paling universal untuk media sosial.
            </p>
          </div>

          {/* Layar Tetap Menyala */}
          <div className="flex items-center justify-between pt-3 border-t border-[#27272A]/70">
            <div className="flex items-start gap-2.5">
              <Sun className="w-4 h-4 text-[#22D3EE] mt-0.5 shrink-0" />
              <div>
                <div className="text-[13px] font-medium text-[#F4F4F5]">Layar Tetap Menyala</div>
                <div className="text-[11px] text-[#A1A1AA]">
                  Cegah layar tidur saat mengedit atau ekspor batch
                </div>
              </div>
            </div>
            <button
              type="button"
              role="switch"
              aria-checked={settings.keepScreenOn}
              onClick={() => onChange({ ...settings, keepScreenOn: !settings.keepScreenOn })}
              className={`relative w-10 h-5 rounded-full transition-colors shrink-0 ${
                settings.keepScreenOn ? 'bg-[#22D3EE]' : 'bg-[#27272A]'
              }`}
            >
              <span
                className={`absolute top-0.5 left-0.5 h-4 w-4 rounded-full bg-[#09090B] transition-transform ${
                  settings.keepScreenOn ? 'translate-x-5' : ''
                }`}
              />
            </button>
          </div>

          {/* Haptic Snap di Titik 0 */}
          <div className="flex items-center justify-between pt-3 border-t border-[#27272A]/70">
            <div className="flex items-start gap-2.5">
              <Vibrate className="w-4 h-4 text-[#22D3EE] mt-0.5 shrink-0" />
              <div>
                <div className="text-[13px] font-medium text-[#F4F4F5]">Haptic Snap di Titik 0</div>
                <div className="text-[11px] text-[#A1A1AA]">
                  Getar halus saat slider melewati nilai netral
                </div>
              </div>
            </div>
            <button
              type="button"
              role="switch"
              aria-checked={settings.hapticSnap}
              onClick={() => onChange({ ...settings, hapticSnap: !settings.hapticSnap })}
              className={`relative w-10 h-5 rounded-full transition-colors shrink-0 ${
                settings.hapticSnap ? 'bg-[#22D3EE]' : 'bg-[#27272A]'
              }`}
            >
              <span
                className={`absolute top-0.5 left-0.5 h-4 w-4 rounded-full bg-[#09090B] transition-transform ${
                  settings.hapticSnap ? 'translate-x-5' : ''
                }`}
              />
            </button>
          </div>

          {/* Status Model Offline ONNX */}
          <div className="space-y-2.5 pt-3 border-t border-[#27272A]/70">
            <div className="flex items-center gap-2 text-[12.5px] font-medium text-[#F4F4F5]">
              <Cpu className="w-4 h-4 text-[#22D3EE]" />
              <span>Engine AI &amp; Model Offline (APK Android)</span>
            </div>
            <div className="space-y-1.5 text-[11.5px]">
              <div className="flex items-center justify-between px-3 py-2 rounded-lg bg-[#121215] border border-[#27272A]">
                <span className="font-mono text-[#F4F4F5]">lama_fp32.onnx</span>
                <span className="text-[#22D3EE]">Auto-fallback Telea</span>
              </div>
              <div className="flex items-center justify-between px-3 py-2 rounded-lg bg-[#121215] border border-[#27272A]">
                <span className="font-mono text-[#F4F4F5]">yolov8n-seg.onnx</span>
                <span className="text-[#22D3EE]">Auto-fallback Cerdas</span>
              </div>
              <div className="flex items-center justify-between px-3 py-2 rounded-lg bg-[#121215] border border-[#27272A]">
                <span className="text-[#F4F4F5] flex items-center gap-1.5">
                  <Sparkles className="w-3.5 h-3.5 text-[#22D3EE]" />
                  LUT 3D (.cube) Aktif
                </span>
                <span className="text-[#A1A1AA] font-mono truncate max-w-[140px]">
                  {activeLutName ?? 'Belum dimuat'}
                </span>
              </div>
            </div>
          </div>

          {/* Cadangkan & Pulihkan Preset + Draft */}
          {(onBackupAll || onRestoreBackup) && (
            <div className="pt-3 border-t border-[#27272A]/70 space-y-2">
              <div className="text-[12.5px] font-medium text-[#F4F4F5]">Cadangan Preset &amp; Draft (JSON)</div>
              <div className="grid grid-cols-2 gap-2">
                {onBackupAll && (
                  <button
                    type="button"
                    onClick={onBackupAll}
                    className="flex items-center justify-center gap-1.5 py-2 rounded-lg border border-[#27272A] bg-[#121215] hover:border-[#22D3EE] text-[11.5px] font-medium text-[#F4F4F5] transition-colors"
                  >
                    <Download className="w-3.5 h-3.5 text-[#22D3EE]" />
                    Cadangkan
                  </button>
                )}
                {onRestoreBackup && (
                  <button
                    type="button"
                    onClick={onRestoreBackup}
                    className="flex items-center justify-center gap-1.5 py-2 rounded-lg border border-[#27272A] bg-[#121215] hover:border-[#22D3EE] text-[11.5px] font-medium text-[#F4F4F5] transition-colors"
                  >
                    <Upload className="w-3.5 h-3.5 text-[#22D3EE]" />
                    Pulihkan
                  </button>
                )}
              </div>
            </div>
          )}

          {/* Bersihkan Cache Thumbnail */}
          <div className="pt-3 border-t border-[#27272A]/70 flex items-center justify-between gap-3">
            <div className="flex items-center gap-2 text-[12px] text-[#A1A1AA]">
              <HardDrive className="w-4 h-4 text-[#A1A1AA]" />
              <span>Kosongkan cache pratinjau lokal</span>
            </div>
            <button
              type="button"
              onClick={onClearCache}
              className="px-3 py-1.5 rounded-lg border border-[#27272A] bg-[#121215] hover:border-[#22D3EE] text-[11.5px] font-medium text-[#F4F4F5] transition-colors whitespace-nowrap"
            >
              Bersihkan Cache
            </button>
          </div>
        </div>
      </div>
    </div>
  );
};
