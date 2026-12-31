import React from 'react';

interface PrecisionSliderProps {
  label: string;
  value: number;
  min: number;
  max: number;
  step?: number;
  defaultValue?: number;
  unit?: string;
  decimals?: number;
  hapticSnap?: boolean;
  onChange: (value: number) => void;
  onCommit?: () => void;
}

export const PrecisionSlider: React.FC<PrecisionSliderProps> = ({
  label,
  value,
  min,
  max,
  step = 1,
  defaultValue = 0,
  unit = '',
  decimals = 0,
  hapticSnap = true,
  onChange,
  onCommit,
}) => {
  const isModified = Math.abs(value - defaultValue) > 0.001;
  const displayVal =
    decimals > 0 ? value.toFixed(decimals) : Math.round(value).toString();
  const formatted =
    value > 0 && defaultValue === 0 ? `+${displayVal}${unit}` : `${displayVal}${unit}`;

  const pct = ((value - min) / (max - min)) * 100;
  const zeroPct = ((defaultValue - min) / (max - min)) * 100;
  const fillLeft = Math.min(pct, zeroPct);
  const fillWidth = Math.abs(pct - zeroPct);

  const handleChange = (nextVal: number) => {
    if (hapticSnap) {
      const crossedZero =
        (value < defaultValue && nextVal >= defaultValue) ||
        (value > defaultValue && nextVal <= defaultValue) ||
        (Math.abs(nextVal - defaultValue) < 0.001 && Math.abs(value - defaultValue) >= 0.001);
      if (crossedZero && typeof navigator !== 'undefined' && typeof navigator.vibrate === 'function') {
        navigator.vibrate(8);
      }
    }
    onChange(nextVal);
  };

  return (
    <div
      className="select-none group"
      onDoubleClick={() => {
        onChange(defaultValue);
        onCommit?.();
      }}
      title="Klik ganda untuk reset ke nilai awal"
    >
      <div className="flex items-center justify-between mb-1">
        <span className="text-[12px] font-medium text-[#A1A1AA] group-hover:text-[#F4F4F5] transition-colors">
          {label}
        </span>
        <span
          className={`text-[12px] font-mono tabular-nums ${
            isModified ? 'text-[#22D3EE]' : 'text-[#F4F4F5]'
          }`}
        >
          {formatted}
        </span>
      </div>
      <div className="relative flex items-center h-[22px]">
        <div className="pointer-events-none absolute inset-x-0 h-[3px] rounded-full bg-[#27272A]" />
        <div
          className="pointer-events-none absolute h-[3px] rounded-full bg-[#22D3EE]"
          style={{ left: `${fillLeft}%`, width: `${fillWidth}%` }}
        />
        <input
          type="range"
          min={min}
          max={max}
          step={step}
          value={value}
          onChange={(e) => handleChange(parseFloat(e.target.value))}
          onMouseUp={() => onCommit?.()}
          onTouchEnd={() => onCommit?.()}
          className="br-slider relative z-10"
        />
      </div>
    </div>
  );
};
