import React from 'react';
import { Download, FolderOutput, Image as ImageIcon, Pause, Play, Thermometer, X } from 'lucide-react';
import {
  ExportFormat,
  ExportSettings,
  ExportSizePreset,
  WatermarkMode,
  WatermarkPosition,
} from '../types/editor';
import { PrecisionSlider } from './PrecisionSlider';

interface ExportModalProps {
  open: boolean;
  isBatchMode: boolean;
  batchLabel?: string;
  photoCount: number;
  settings: ExportSettings;
  isExporting: boolean;
  isPaused?: boolean;
  progressText: string;
  onChange: (next: ExportSettings) => void;
  onStartExport: () => void;
  onTogglePause?: () => void;
  onCancelExport?: () => void;
  onClose: () => void;
}

const GRID_POSITIONS: Array<{ id: WatermarkPosition; label: string }> = [
  { id: 'top-left', label: 'KA' },
  { id: 'top-center', label: 'TA' },
  { id: 'top-right', label: 'KN' },
  { id: 'center-left', label: 'KT' },
  { id: 'center', label: 'T' },
  { id: 'center-right', label: 'KNT' },
  { id: 'bottom-left', label: 'KB' },
  { id: 'bottom-center', label: 'TB' },
  { id: 'bottom-right', label: 'KNB' },
];

export const ExportModal: React.FC<ExportModalProps> = ({
  open,
  isBatchMode,
  batchLabel = 'Ekspor Terpilih',
  photoCount,
  settings,
  isExporting,
  isPaused = false,
  progressText,
  onChange,
  onStartExport,
  onTogglePause,
  onCancelExport,
  onClose,
}) => {
  if (!open) return null;
  const wm = settings.watermark;

  const useAutoRename = Boolean(settings.useAutoRename);
  const autoRenamePrefix = settings.autoRenamePrefix ?? 'BearRoom';
  const autoRenameStart = Math.max(1, settings.autoRenameStart ?? 1);
  const autoRenamePadding = settings.autoRenamePadding ?? 3;
  const outputSubfolder = settings.outputSubfolder ?? 'BearRoomPro';
  const thermalEnabled = Boolean(settings.thermalCooldownEnabled);
  const thermalEvery = settings.thermalCooldownEvery ?? 25;
  const thermalMs = settings.thermalCooldownMs ?? 350;
  const activePreset: ExportSizePreset = settings.sizePreset ?? (settings.originalResolution ? 'master' : 'custom');

  const todayStamp = (() => {
    const d = new Date();
    return `${d.getFullYear()}${String(d.getMonth() + 1).padStart(2, '0')}${String(d.getDate()).padStart(2, '0')}`;
  })();
  const sampleSeq = String(autoRenameStart).padStart(autoRenamePadding, '0');
  const outExt = settings.format === 'image/png' ? 'png' : settings.format === 'image/webp' ? 'webp' : 'jpg';
  const previewFileName = useAutoRename
    ? `${(autoRenamePrefix.trim() || 'BearRoom').replace(/[^a-zA-Z0-9._-]/g, '_')}_${todayStamp}_${sampleSeq}.${outExt}`
    : `${(settings.filenameTemplate || 'BearRoom_{NAMA}')
        .replace('{NAMA}', 'DSC04812')
        .replace('{URUT}', sampleSeq)
        .replace('{TANGGAL}', todayStamp)}.${outExt}`;

  const handleLogoUpload = (e: React.ChangeEvent<HTMLInputElement>) => {
    const file = e.target.files?.[0];
    if (!file) return;
    const reader = new FileReader();
    reader.onload = () => {
      onChange({
        ...settings,
        watermark: { ...wm, logoDataUrl: reader.result as string },
      });
    };
    reader.readAsDataURL(file);
  };

  const baseMp = settings.originalResolution ? 24 : Math.round(((settings.customLongEdgePx * (settings.customLongEdgePx * 0.667)) / 1_000_000) * 10) / 10;
  const estMbNum = (() => {
    const px = settings.originalResolution
      ? 6000 * 4000
      : settings.customLongEdgePx * Math.round(settings.customLongEdgePx * 0.667);
    const bytesPerPx =
      settings.format === 'image/png'
        ? 1.85
        : settings.format === 'image/webp'
          ? 0.08 + ((settings.quality - 50) / 50) * 0.24
          : 0.14 + ((settings.quality - 50) / 50) * 0.36;
    return (px * bytesPerPx) / (1024 * 1024);
  })();
  const estMb = estMbNum < 1 ? `${Math.round(estMbNum * 1024)} KB` : `${estMbNum.toFixed(1).replace('.', ',')} MB`;
  const totalEstMbNum = estMbNum * Math.max(1, photoCount);
  const totalEstMb = totalEstMbNum >= 1024
    ? `${(totalEstMbNum / 1024).toFixed(2).replace('.', ',')} GB`
    : `${totalEstMbNum.toFixed(1).replace('.', ',')} MB`;
  const outDimText = settings.originalResolution
    ? '6000 × 4000 px'
    : `${settings.customLongEdgePx} × ${Math.round(settings.customLongEdgePx * 0.667)} px`;

  const applyPreset = (preset: ExportSizePreset) => {
    if (preset === 'master') {
      onChange({ ...settings, sizePreset: 'master', originalResolution: true, format: 'image/jpeg', quality: 100 });
    } else if (preset === 'ig_4_5') {
      onChange({ ...settings, sizePreset: 'ig_4_5', originalResolution: false, customLongEdgePx: 1350, format: 'image/jpeg', quality: 92 });
    } else if (preset === 'story_9_16') {
      onChange({ ...settings, sizePreset: 'story_9_16', originalResolution: false, customLongEdgePx: 1920, format: 'image/jpeg', quality: 92 });
    } else if (preset === 'wa_light') {
      onChange({ ...settings, sizePreset: 'wa_light', originalResolution: false, customLongEdgePx: 1600, format: 'image/jpeg', quality: 80 });
    }
  };

  return (
    <div className="fixed inset-0 z-50 flex items-center justify-center bg-black/75 p-4">
      <div className="w-full max-w-lg rounded-xl bg-[#18181B] border border-[#27272A] shadow-2xl overflow-hidden flex flex-col max-h-[90vh]">
        <div className="flex items-center justify-between px-5 py-4 border-b border-[#27272A]">
          <div>
            <h2 className="text-[15px] font-semibold text-[#F4F4F5]">
              {isBatchMode ? `${batchLabel} (${photoCount} Foto)` : 'Ekspor Foto Master (1 Foto)'}
            </h2>
            <p className="text-[12px] text-[#22D3EE] mt-0.5 font-mono tabular-nums">
              ≈ {estMb}/foto · {outDimText} ({baseMp}MP)
              {isBatchMode && photoCount > 1 ? ` · Total ≈ ${totalEstMb}` : ''}
            </p>
            {isBatchMode && totalEstMbNum > 500 && (
              <p className="text-[10.5px] text-amber-400 mt-1">
                Periksa ruang kosong perangkat ({`≥ ${totalEstMb}`}) · file bermasalah akan dilewati otomatis.
              </p>
            )}
          </div>
          <button
            type="button"
            onClick={onClose}
            className="p-1.5 text-[#A1A1AA] hover:text-[#F4F4F5]"
            aria-label="Tutup dialog ekspor"
          >
            <X className="w-4 h-4" />
          </button>
        </div>

        <div className="flex-1 overflow-y-auto br-scroll px-5 py-4 space-y-5">
          {/* Preset Ukuran Cepat */}
          <div className="space-y-2">
            <div className="text-[12px] font-medium text-[#A1A1AA]">Preset Ukuran Cepat</div>
            <div className="grid grid-cols-4 gap-1.5">
              {([
                { id: 'master', label: 'Master 24MP' },
                { id: 'ig_4_5', label: 'IG 4:5' },
                { id: 'story_9_16', label: 'Story 9:16' },
                { id: 'wa_light', label: 'WA Ringan' },
              ] as Array<{ id: ExportSizePreset; label: string }>).map((p) => (
                <button
                  key={p.id}
                  type="button"
                  onClick={() => applyPreset(p.id)}
                  className={`py-1.5 px-1 text-[11px] font-medium rounded-lg border transition-colors whitespace-nowrap ${
                    activePreset === p.id
                      ? 'bg-[#082F38] border-[#22D3EE] text-[#22D3EE]'
                      : 'bg-[#121215] border-[#27272A] text-[#A1A1AA] hover:text-[#F4F4F5]'
                  }`}
                >
                  {p.label}
                </button>
              ))}
            </div>
          </div>

          {/* Resolusi */}
          <div className="space-y-3">
            <div className="flex items-center justify-between">
              <div>
                <div className="text-[13px] font-medium text-[#F4F4F5]">
                  Resolusi Asli Penuh (24MP)
                </div>
                <div className="text-[11px] text-[#A1A1AA]">
                  Tanpa penurunan ukuran (6000×4000px pada APK)
                </div>
              </div>
              <button
                type="button"
                role="switch"
                aria-checked={settings.originalResolution}
                onClick={() =>
                  onChange({
                    ...settings,
                    originalResolution: !settings.originalResolution,
                    sizePreset: !settings.originalResolution ? 'master' : 'custom',
                  })
                }
                className={`relative w-10 h-5 rounded-full transition-colors ${
                  settings.originalResolution ? 'bg-[#22D3EE]' : 'bg-[#27272A]'
                }`}
              >
                <span
                  className={`absolute top-0.5 left-0.5 h-4 w-4 rounded-full bg-[#09090B] transition-transform ${
                    settings.originalResolution ? 'translate-x-5' : ''
                  }`}
                />
              </button>
            </div>
            {!settings.originalResolution && (
              <PrecisionSlider
                label="Sisi Terpanjang Kustom"
                value={settings.customLongEdgePx}
                min={1080}
                max={4096}
                step={64}
                defaultValue={2048}
                unit=" px"
                onChange={(v) => onChange({ ...settings, customLongEdgePx: Math.round(v), sizePreset: 'custom' })}
              />
            )}
          </div>

          {/* Format, Kualitas & Ruang Warna */}
          <div className="space-y-3 pt-2 border-t border-[#27272A]/70">
            <div className="grid grid-cols-3 gap-2">
              {([
                { id: 'image/jpeg', label: 'JPEG' },
                { id: 'image/webp', label: 'WebP' },
                { id: 'image/png', label: 'PNG Lossless' },
              ] as Array<{ id: ExportFormat; label: string }>).map((f) => (
                <button
                  key={f.id}
                  type="button"
                  onClick={() => onChange({ ...settings, format: f.id })}
                  className={`py-2 text-[12px] font-medium rounded-lg border transition-colors whitespace-nowrap ${
                    settings.format === f.id
                      ? 'bg-[#082F38] border-[#22D3EE] text-[#22D3EE]'
                      : 'bg-[#121215] border-[#27272A] text-[#A1A1AA] hover:text-[#F4F4F5]'
                  }`}
                >
                  {f.label}
                </button>
              ))}
            </div>
            {settings.format !== 'image/png' && (
              <PrecisionSlider
                label="Kualitas"
                value={settings.quality}
                min={50}
                max={100}
                defaultValue={100}
                unit="%"
                onChange={(v) => onChange({ ...settings, quality: Math.round(v) })}
              />
            )}
            <div className="grid grid-cols-2 gap-2">
              {(['sRGB', 'Display P3'] as const).map((cs) => (
                <button
                  key={cs}
                  type="button"
                  onClick={() => onChange({ ...settings, colorSpace: cs })}
                  className={`py-1.5 text-[11.5px] font-medium rounded-lg border transition-colors ${
                    settings.colorSpace === cs
                      ? 'bg-[#082F38] border-[#22D3EE] text-[#22D3EE]'
                      : 'bg-[#121215] border-[#27272A] text-[#A1A1AA] hover:text-[#F4F4F5]'
                  }`}
                >
                  Ruang Warna: {cs}
                </button>
              ))}
            </div>

            {/* Auto-Rename Opsional & Kustom */}
            <div className="space-y-2 pt-1">
              <div className="flex items-center justify-between">
                <div>
                  <div className="text-[12.5px] text-[#F4F4F5]">Auto-Rename Kustom (Opsional)</div>
                  <div className="text-[10.5px] text-[#A1A1AA]">
                    Format otomatis prefiks + tanggal + nomor urut
                  </div>
                </div>
                <button
                  type="button"
                  role="switch"
                  aria-checked={useAutoRename}
                  onClick={() => onChange({ ...settings, useAutoRename: !useAutoRename })}
                  className={`relative w-10 h-5 rounded-full transition-colors ${
                    useAutoRename ? 'bg-[#22D3EE]' : 'bg-[#27272A]'
                  }`}
                >
                  <span
                    className={`absolute top-0.5 left-0.5 h-4 w-4 rounded-full bg-[#09090B] transition-transform ${
                      useAutoRename ? 'translate-x-5' : ''
                    }`}
                  />
                </button>
              </div>
              {useAutoRename ? (
                <div className="grid grid-cols-[1fr_92px] gap-2">
                  <div>
                    <label className="block text-[10.5px] text-[#A1A1AA] mb-1">Prefiks</label>
                    <input
                      type="text"
                      value={autoRenamePrefix}
                      onChange={(e) => onChange({ ...settings, autoRenamePrefix: e.target.value })}
                      placeholder="Sunmori"
                      className="w-full px-2.5 py-1.5 text-[12px] font-mono rounded-lg bg-[#121215] border border-[#27272A] text-[#F4F4F5] focus:outline-none focus:border-[#22D3EE]"
                    />
                  </div>
                  <div>
                    <label className="block text-[10.5px] text-[#A1A1AA] mb-1">Mulai Dari</label>
                    <input
                      type="number"
                      min={1}
                      max={99999}
                      value={autoRenameStart}
                      onChange={(e) =>
                        onChange({
                          ...settings,
                          autoRenameStart: Math.max(1, parseInt(e.target.value || '1', 10) || 1),
                        })
                      }
                      className="w-full px-2.5 py-1.5 text-[12px] font-mono rounded-lg bg-[#121215] border border-[#27272A] text-[#F4F4F5] focus:outline-none focus:border-[#22D3EE]"
                    />
                  </div>
                </div>
              ) : (
                <div className="space-y-1">
                  <label className="block text-[11.5px] text-[#A1A1AA]">
                    Template Nama File (<span className="font-mono text-[#F4F4F5]">{'{NAMA}'}</span>,{' '}
                    <span className="font-mono text-[#F4F4F5]">{'{URUT}'}</span>,{' '}
                    <span className="font-mono text-[#F4F4F5]">{'{TANGGAL}'}</span>)
                  </label>
                  <input
                    type="text"
                    value={settings.filenameTemplate}
                    onChange={(e) => onChange({ ...settings, filenameTemplate: e.target.value })}
                    placeholder="BearRoom_{NAMA}"
                    className="w-full px-3 py-1.5 text-[12px] font-mono rounded-lg bg-[#121215] border border-[#27272A] text-[#F4F4F5] focus:outline-none focus:border-[#22D3EE]"
                  />
                </div>
              )}
              <div className="text-[10.5px] font-mono text-[#22D3EE] truncate">
                Contoh: {previewFileName}
              </div>
            </div>

            {/* Folder Output Kustom */}
            <div className="space-y-1">
              <label className="flex items-center gap-1.5 text-[11.5px] text-[#A1A1AA]">
                <FolderOutput className="w-3.5 h-3.5 text-[#22D3EE]" />
                <span>Subfolder Output (Pictures/...) · di Android via SAF</span>
              </label>
              <input
                type="text"
                value={outputSubfolder}
                onChange={(e) => onChange({ ...settings, outputSubfolder: e.target.value })}
                placeholder="BearRoomPro"
                className="w-full px-3 py-1.5 text-[12px] font-mono rounded-lg bg-[#121215] border border-[#27272A] text-[#F4F4F5] focus:outline-none focus:border-[#22D3EE]"
              />
            </div>

            {/* Jeda Dingin Suhu (Thermal Cooldown) */}
            <div className="space-y-2 pt-1">
              <div className="flex items-center justify-between">
                <div className="flex items-center gap-2">
                  <Thermometer className="w-3.5 h-3.5 text-amber-400" />
                  <div>
                    <div className="text-[12.5px] text-[#F4F4F5]">Jeda Dingin Suhu</div>
                    <div className="text-[10.5px] text-[#A1A1AA]">
                      Jeda mikro otomatis saat ekspor batch besar
                    </div>
                  </div>
                </div>
                <button
                  type="button"
                  role="switch"
                  aria-checked={thermalEnabled}
                  onClick={() => onChange({ ...settings, thermalCooldownEnabled: !thermalEnabled })}
                  className={`relative w-10 h-5 rounded-full transition-colors ${
                    thermalEnabled ? 'bg-[#22D3EE]' : 'bg-[#27272A]'
                  }`}
                >
                  <span
                    className={`absolute top-0.5 left-0.5 h-4 w-4 rounded-full bg-[#09090B] transition-transform ${
                      thermalEnabled ? 'translate-x-5' : ''
                    }`}
                  />
                </button>
              </div>
              {thermalEnabled && (
                <div className="space-y-2 pl-5">
                  <PrecisionSlider
                    label="Setiap Berapa Foto"
                    value={thermalEvery}
                    min={5}
                    max={60}
                    step={5}
                    defaultValue={25}
                    unit=" foto"
                    onChange={(v) => onChange({ ...settings, thermalCooldownEvery: Math.round(v) })}
                  />
                  <PrecisionSlider
                    label="Durasi Jeda"
                    value={thermalMs}
                    min={150}
                    max={2000}
                    step={50}
                    defaultValue={350}
                    unit=" ms"
                    onChange={(v) => onChange({ ...settings, thermalCooldownMs: Math.round(v) })}
                  />
                </div>
              )}
            </div>

            <div className="flex items-center justify-between">
              <span className="text-[13px] text-[#F4F4F5]">
                Pertahankan Metadata EXIF Kamera Asli
              </span>
              <button
                type="button"
                role="switch"
                aria-checked={settings.preserveExif}
                onClick={() =>
                  onChange({ ...settings, preserveExif: !settings.preserveExif })
                }
                className={`relative w-10 h-5 rounded-full transition-colors ${
                  settings.preserveExif ? 'bg-[#22D3EE]' : 'bg-[#27272A]'
                }`}
              >
                <span
                  className={`absolute top-0.5 left-0.5 h-4 w-4 rounded-full bg-[#09090B] transition-transform ${
                    settings.preserveExif ? 'translate-x-5' : ''
                  }`}
                />
              </button>
            </div>
          </div>

          {/* Tanda Air (Watermark) */}
          <div className="space-y-3 pt-2 border-t border-[#27272A]/70">
            <div className="text-[13px] font-medium text-[#F4F4F5]">Tanda Air (Watermark)</div>
            <div className="grid grid-cols-4 gap-1.5">
              {([
                { id: 'none', label: 'Tanpa' },
                { id: 'text', label: 'Teks' },
                { id: 'logo', label: 'Logo PNG' },
                { id: 'text_logo', label: 'Teks + Logo' },
              ] as Array<{ id: WatermarkMode; label: string }>).map((m) => (
                <button
                  key={m.id}
                  type="button"
                  onClick={() => onChange({ ...settings, watermark: { ...wm, mode: m.id } })}
                  className={`py-1.5 text-[11px] font-medium rounded-md border transition-colors whitespace-nowrap ${
                    wm.mode === m.id
                      ? 'bg-[#082F38] border-[#22D3EE] text-[#22D3EE]'
                      : 'bg-[#121215] border-[#27272A] text-[#A1A1AA] hover:text-[#F4F4F5]'
                  }`}
                >
                  {m.label}
                </button>
              ))}
            </div>

            {wm.mode !== 'none' && (
              <div className="space-y-3 pt-1">
                {(wm.mode === 'text' || wm.mode === 'text_logo') && (
                  <div className="grid grid-cols-[1fr_auto_auto] gap-2">
                    <input
                      type="text"
                      value={wm.text}
                      onChange={(e) =>
                        onChange({ ...settings, watermark: { ...wm, text: e.target.value } })
                      }
                      placeholder="© Nama Fotografer"
                      className="px-3 py-2 text-[12px] rounded-lg bg-[#121215] border border-[#27272A] text-[#F4F4F5] focus:outline-none focus:border-[#22D3EE]"
                    />
                    <select
                      value={wm.fontFamily}
                      onChange={(e) =>
                        onChange({
                          ...settings,
                          watermark: {
                            ...wm,
                            fontFamily: e.target.value as 'sans' | 'serif' | 'mono',
                          },
                        })
                      }
                      className="px-2 py-2 text-[12px] rounded-lg bg-[#121215] border border-[#27272A] text-[#F4F4F5]"
                    >
                      <option value="sans">Sans</option>
                      <option value="serif">Serif</option>
                      <option value="mono">Mono</option>
                    </select>
                    <input
                      type="color"
                      value={wm.textColor}
                      onChange={(e) =>
                        onChange({
                          ...settings,
                          watermark: { ...wm, textColor: e.target.value },
                        })
                      }
                      className="w-9 h-9 rounded-lg bg-[#121215] border border-[#27272A] cursor-pointer p-1"
                    />
                  </div>
                )}

                {(wm.mode === 'logo' || wm.mode === 'text_logo') && (
                  <label className="flex items-center gap-2 px-3 py-2 rounded-lg border border-dashed border-[#3F3F46] hover:border-[#22D3EE] text-[12px] text-[#A1A1AA] cursor-pointer transition-colors">
                    <ImageIcon className="w-4 h-4 text-[#22D3EE]" />
                    <span className="truncate">
                      {wm.logoDataUrl ? 'Logo PNG aktif — klik untuk ganti' : 'Pilih Logo PNG Transparan'}
                    </span>
                    <input type="file" accept="image/png,image/webp" className="hidden" onChange={handleLogoUpload} />
                  </label>
                )}

                <div className="flex items-start gap-4">
                  <div className="grid grid-cols-3 gap-1 w-28 shrink-0">
                    {GRID_POSITIONS.map((pos) => (
                      <button
                        key={pos.id}
                        type="button"
                        onClick={() =>
                          onChange({ ...settings, watermark: { ...wm, position: pos.id } })
                        }
                        className={`h-7 text-[9.5px] font-mono rounded border transition-colors ${
                          wm.position === pos.id
                            ? 'bg-[#22D3EE] border-[#22D3EE] text-[#09090B] font-semibold'
                            : 'bg-[#121215] border-[#27272A] text-[#A1A1AA]'
                        }`}
                      >
                        {pos.label}
                      </button>
                    ))}
                  </div>
                  <div className="flex-1 space-y-2">
                    <button
                      type="button"
                      onClick={() =>
                        onChange({
                          ...settings,
                          watermark: {
                            ...wm,
                            position:
                              wm.position === 'tile-diagonal' ? 'bottom-right' : 'tile-diagonal',
                          },
                        })
                      }
                      className={`w-full py-1.5 text-[11px] font-medium rounded-md border transition-colors ${
                        wm.position === 'tile-diagonal'
                          ? 'bg-[#082F38] border-[#22D3EE] text-[#22D3EE]'
                          : 'bg-[#121215] border-[#27272A] text-[#A1A1AA]'
                      }`}
                    >
                      Pola Diagonal Berulang
                    </button>
                    <PrecisionSlider
                      label="Ukuran"
                      value={wm.sizePercent}
                      min={5}
                      max={45}
                      defaultValue={16}
                      unit="%"
                      onChange={(v) =>
                        onChange({ ...settings, watermark: { ...wm, sizePercent: v } })
                      }
                    />
                    <PrecisionSlider
                      label="Margin Tepi"
                      value={wm.marginPercent}
                      min={0}
                      max={15}
                      defaultValue={4}
                      unit="%"
                      onChange={(v) =>
                        onChange({ ...settings, watermark: { ...wm, marginPercent: v } })
                      }
                    />
                    <PrecisionSlider
                      label="Opasitas"
                      value={wm.opacityPercent}
                      min={10}
                      max={100}
                      defaultValue={82}
                      unit="%"
                      onChange={(v) =>
                        onChange({ ...settings, watermark: { ...wm, opacityPercent: v } })
                      }
                    />
                  </div>
                </div>
              </div>
            )}
          </div>
        </div>

        <div className="px-5 py-3.5 border-t border-[#27272A] bg-[#121215] flex items-center justify-between gap-2.5">
          <span className="text-[11px] font-mono text-[#A1A1AA] truncate flex-1 min-w-0">
            {isExporting ? (isPaused ? `Dijeda · ${progressText}` : progressText) : isBatchMode ? `Antrean ${photoCount} foto` : '1 foto aktif'}
          </span>
          {isExporting ? (
            <div className="flex items-center gap-1.5 shrink-0">
              {onTogglePause && (
                <button
                  type="button"
                  onClick={onTogglePause}
                  className="flex items-center gap-1 px-3 py-2 rounded-lg border border-[#22D3EE]/50 bg-[#082F38] text-[#22D3EE] text-[12px] font-semibold whitespace-nowrap"
                >
                  {isPaused ? <Play className="w-3.5 h-3.5" /> : <Pause className="w-3.5 h-3.5" />}
                  {isPaused ? 'Lanjut' : 'Jeda'}
                </button>
              )}
              {onCancelExport && (
                <button
                  type="button"
                  onClick={onCancelExport}
                  className="px-3 py-2 rounded-lg border border-[#EF4444]/60 bg-red-950/60 text-[#EF4444] text-[12px] font-semibold whitespace-nowrap"
                >
                  Batal
                </button>
              )}
            </div>
          ) : (
            <button
              type="button"
              onClick={onStartExport}
              className="flex items-center gap-2 px-5 py-2 rounded-lg bg-[#22D3EE] hover:bg-[#67E8F9] text-[#09090B] text-[12px] font-bold transition-colors whitespace-nowrap shrink-0"
            >
              <Download className="w-3.5 h-3.5" />
              {isBatchMode ? `${batchLabel} (${photoCount})` : 'Simpan Foto'}
            </button>
          )}
        </div>
      </div>
    </div>
  );
};
