import React, { useRef } from 'react';
import { ColorWheel } from '../types/editor';

interface ColorWheelControlProps {
  label: string;
  wheel: ColorWheel;
  onChange: (next: ColorWheel) => void;
  onCommit: () => void;
}

export const ColorWheelControl: React.FC<ColorWheelControlProps> = ({
  label,
  wheel,
  onChange,
  onCommit,
}) => {
  const wheelRef = useRef<HTMLDivElement | null>(null);

  const updateFromPointer = (e: React.PointerEvent<HTMLDivElement>) => {
    const rect = wheelRef.current!.getBoundingClientRect();
    const cx = rect.width / 2;
    const cy = rect.height / 2;
    const maxR = cx - 4;
    const dx = e.clientX - rect.left - cx;
    const dy = e.clientY - rect.top - cy;
    const sat = Math.min(1, Math.hypot(dx, dy) / maxR) * 100;
    const hue = ((Math.atan2(dy, dx) * 180) / Math.PI + 360) % 360;
    onChange({ ...wheel, hue, saturation: sat });
  };

  const rad = (wheel.hue * Math.PI) / 180;
  const dist = (wheel.saturation / 100) * 34;
  const dotX = 40 + Math.cos(rad) * dist;
  const dotY = 40 + Math.sin(rad) * dist;

  return (
    <div className="flex flex-col items-center gap-1.5 select-none">
      <div className="flex items-center justify-between w-full px-1">
        <span className="text-[11px] font-medium text-[#A1A1AA]">{label}</span>
        {(wheel.saturation > 1 || Math.abs(wheel.luminance) > 0.5) && (
          <button
            type="button"
            onClick={() => {
              onChange({ hue: 0, saturation: 0, luminance: 0 });
              onCommit();
            }}
            className="text-[10px] text-[#22D3EE] hover:underline"
          >
            0
          </button>
        )}
      </div>
      <div
        ref={wheelRef}
        className="relative w-20 h-20 rounded-full border border-[#27272A] cursor-crosshair touch-none"
        style={{
          background:
            'radial-gradient(circle, #18181B 0%, rgba(24,24,27,0.18) 68%, transparent 100%), conic-gradient(from 90deg, #ef4444, #eab308, #22c55e, #06b6d4, #3b82f6, #a855f7, #ec4899, #ef4444)',
        }}
        onPointerDown={(e) => {
          e.currentTarget.setPointerCapture(e.pointerId);
          updateFromPointer(e);
        }}
        onPointerMove={(e) => {
          if (e.buttons === 1) updateFromPointer(e);
        }}
        onPointerUp={() => onCommit()}
      >
        <div
          className="absolute w-3 h-3 rounded-full bg-white border-2 border-[#09090B] -translate-x-1/2 -translate-y-1/2 pointer-events-none"
          style={{ left: `${dotX}px`, top: `${dotY}px` }}
        />
      </div>
      <input
        type="range"
        min={-100}
        max={100}
        value={wheel.luminance}
        onChange={(e) => onChange({ ...wheel, luminance: parseFloat(e.target.value) })}
        onMouseUp={() => onCommit()}
        aria-label={`${label} luminance`}
        className="br-slider w-20"
      />
    </div>
  );
};
