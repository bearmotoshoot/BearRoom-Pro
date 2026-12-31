import React from 'react';
import { Check, X } from 'lucide-react';
import { SyncSelection } from '../types/editor';

interface SyncModalProps {
  open: boolean;
  mode: 'copy' | 'sync';
  photoCount: number;
  selection: SyncSelection;
  onChange: (next: SyncSelection) => void;
  onConfirm: () => void;
  onClose: () => void;
}

const ITEMS: Array<{ key: keyof SyncSelection; title: string; desc: string }> = [
  { key: 'light', title: 'Cahaya', desc: 'Pencahayaan, Kontras, Sorotan, Bayangan, Putih, Hitam' },
  { key: 'toneCurve', title: 'Kurva Nada', desc: 'RGB (Master), Merah, Hijau, Biru & Parametrik' },
  { key: 'color', title: 'Warna', desc: 'Suhu, Corak, Getaran, Saturasi' },
  { key: 'colorMixerAndGrading', title: 'Pencampur Warna (HSL) & Roda Gradasi', desc: '8 kanal HSL + Bayangan, Midtone, Sorotan' },
  { key: 'effects', title: 'Efek', desc: 'Tekstur, Kejernihan, Kabut, Vinyet, Butiran' },
  { key: 'detail', title: 'Detail', desc: 'Penajaman & Pengurangan Noise' },
  { key: 'masking', title: 'Masking', desc: 'Layer Kuas, Radial, Linear, & Deteksi Objek' },
  { key: 'lensBlur', title: 'Blur Lensa', desc: 'Bokeh & Titik Fokus' },
  { key: 'opticsAndCrop', title: 'Optik & Potong', desc: 'Distorsi, Rotasi, Rasio Aspek' },
];

export const SyncModal: React.FC<SyncModalProps> = ({
  open,
  mode,
  photoCount,
  selection,
  onChange,
  onConfirm,
  onClose,
}) => {
  if (!open) return null;

  const setAll = (val: boolean) =>
    onChange({
      light: val,
      toneCurve: val,
      color: val,
      colorMixerAndGrading: val,
      effects: val,
      detail: val,
      masking: val,
      lensBlur: val,
      opticsAndCrop: val,
    });

  return (
    <div className="fixed inset-0 z-50 flex items-center justify-center bg-black/75 p-4">
      <div className="w-full max-w-md rounded-xl bg-[#18181B] border border-[#27272A] shadow-2xl overflow-hidden">
        <div className="flex items-center justify-between px-5 py-4 border-b border-[#27272A]">
          <div>
            <h2 className="text-[15px] font-semibold text-[#F4F4F5]">
              {mode === 'copy' ? 'Salin Setelan' : `Sinkronkan (${photoCount} foto)`}
            </h2>
            <p className="text-[12px] text-[#A1A1AA] mt-0.5">
              Pilih kategori yang ingin disalin secara selektif.
            </p>
          </div>
          <button
            type="button"
            onClick={onClose}
            className="p-1.5 text-[#A1A1AA] hover:text-[#F4F4F5] transition-colors"
            aria-label="Tutup dialog"
          >
            <X className="w-4 h-4" />
          </button>
        </div>

        <div className="flex items-center justify-end gap-4 px-5 py-2.5 border-b border-[#27272A]/70 text-[12px]">
          <button
            type="button"
            onClick={() => setAll(true)}
            className="font-medium text-[#22D3EE] hover:text-[#67E8F9]"
          >
            Pilih Semua
          </button>
          <button
            type="button"
            onClick={() => setAll(false)}
            className="font-medium text-[#A1A1AA] hover:text-[#F4F4F5]"
          >
            Nihil
          </button>
        </div>

        <div className="max-h-[55vh] overflow-y-auto br-scroll divide-y divide-[#27272A]/60">
          {ITEMS.map((item) => {
            const checked = selection[item.key];
            return (
              <button
                key={item.key}
                type="button"
                onClick={() => onChange({ ...selection, [item.key]: !checked })}
                className="w-full flex items-start gap-3 px-5 py-3 text-left hover:bg-[#121215] transition-colors"
              >
                <div
                  className={`mt-0.5 flex h-4 w-4 shrink-0 items-center justify-center rounded border transition-colors ${
                    checked
                      ? 'bg-[#22D3EE] border-[#22D3EE] text-[#09090B]'
                      : 'border-[#3F3F46] bg-transparent'
                  }`}
                >
                  {checked && <Check className="w-3 h-3 stroke-[3]" />}
                </div>
                <div className="min-w-0">
                  <div className="text-[13px] font-medium text-[#F4F4F5]">{item.title}</div>
                  <div className="text-[11px] text-[#A1A1AA]">{item.desc}</div>
                </div>
              </button>
            );
          })}
        </div>

        <div className="flex items-center justify-end gap-2 px-5 py-3.5 border-t border-[#27272A] bg-[#121215]">
          <button
            type="button"
            onClick={onClose}
            className="px-4 py-2 text-[12px] font-medium text-[#A1A1AA] hover:text-[#F4F4F5] rounded-lg transition-colors whitespace-nowrap"
          >
            Batal
          </button>
          <button
            type="button"
            onClick={onConfirm}
            className="px-4 py-2 text-[12px] font-semibold bg-[#22D3EE] hover:bg-[#67E8F9] text-[#09090B] rounded-lg transition-colors whitespace-nowrap"
          >
            {mode === 'copy' ? 'Salin Setelan' : 'Terapkan Sinkronisasi'}
          </button>
        </div>
      </div>
    </div>
  );
};
