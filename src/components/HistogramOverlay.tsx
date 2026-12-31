import React from 'react';
import { HistogramData } from '../utils/imageEngine';

interface HistogramOverlayProps {
  histogram: HistogramData | null;
  showShadowClip: boolean;
  showHighlightClip: boolean;
  onToggleShadowClip: () => void;
  onToggleHighlightClip: () => void;
}

function buildArea(bins: Float32Array): string {
  const len = bins.length;
  let d = `M 0 100`;
  for (let i = 0; i < len; i++) {
    const x = (i / (len - 1)) * 100;
    const y = (1 - Math.min(1, bins[i])) * 100;
    d += ` L ${x.toFixed(1)} ${y.toFixed(1)}`;
  }
  d += ` L 100 100 Z`;
  return d;
}

export const HistogramOverlay: React.FC<HistogramOverlayProps> = ({
  histogram,
  showShadowClip,
  showHighlightClip,
  onToggleShadowClip,
  onToggleHighlightClip,
}) => {
  if (!histogram) return null;

  return (
    <div className="w-[148px] h-[60px] rounded-lg bg-[#09090B]/80 border border-[#27272A]/85 backdrop-blur-sm p-1.5 relative">
      <svg viewBox="0 0 100 100" preserveAspectRatio="none" className="w-full h-full pointer-events-none">
        <path d={buildArea(histogram.r)} fill="rgba(239, 68, 68, 0.36)" />
        <path d={buildArea(histogram.g)} fill="rgba(34, 197, 94, 0.34)" />
        <path d={buildArea(histogram.b)} fill="rgba(56, 189, 248, 0.40)" />
        <path d={buildArea(histogram.l)} fill="rgba(255, 255, 255, 0.24)" />
      </svg>

      {/* Segitiga Peringatan Clipping Bayangan (Kiri) */}
      <button
        type="button"
        onClick={onToggleShadowClip}
        title="Tampilkan peringatan clipping Bayangan"
        className={`absolute top-1 left-1.5 text-[10px] leading-none transition-colors ${
          showShadowClip
            ? 'text-[#22D3EE]'
            : histogram.clipLow
              ? 'text-[#67E8F9]/90 hover:text-[#22D3EE]'
              : 'text-[#52525B] hover:text-[#A1A1AA]'
        }`}
      >
        ▲
      </button>

      {/* Segitiga Peringatan Clipping Sorotan (Kanan) */}
      <button
        type="button"
        onClick={onToggleHighlightClip}
        title="Tampilkan peringatan clipping Sorotan"
        className={`absolute top-1 right-1.5 text-[10px] leading-none transition-colors ${
          showHighlightClip
            ? 'text-[#EF4444]'
            : histogram.clipHigh
              ? 'text-[#F87171]/90 hover:text-[#EF4444]'
              : 'text-[#52525B] hover:text-[#A1A1AA]'
        }`}
      >
        ▲
      </button>
    </div>
  );
};
