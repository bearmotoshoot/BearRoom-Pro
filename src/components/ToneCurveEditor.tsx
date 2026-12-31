import React, { useRef, useState } from 'react';
import { CurvePoint, DEFAULT_CURVE, ToneCurveState } from '../types/editor';
import { sampleCubicSplineLut } from '../utils/imageEngine';
import { PrecisionSlider } from './PrecisionSlider';

interface ToneCurveEditorProps {
  toneCurve: ToneCurveState;
  onChange: (next: ToneCurveState) => void;
  onCommit: () => void;
}

type Channel = 'master' | 'red' | 'green' | 'blue';

const CHANNEL_META: Record<Channel, { label: string; color: string }> = {
  master: { label: 'RGB', color: '#22D3EE' },
  red: { label: 'Merah', color: '#EF4444' },
  green: { label: 'Hijau', color: '#22C55E' },
  blue: { label: 'Biru', color: '#3B82F6' },
};

function buildSplinePath(pts: CurvePoint[]): string {
  const lut = sampleCubicSplineLut(pts);
  let d = '';
  for (let i = 0; i < 256; i += 2) {
    const x = (i / 255) * 100;
    const y = (1 - lut[i]) * 100;
    d += i === 0 ? `M ${x.toFixed(2)} ${y.toFixed(2)}` : ` L ${x.toFixed(2)} ${y.toFixed(2)}`;
  }
  return d;
}

export const ToneCurveEditor: React.FC<ToneCurveEditorProps> = ({
  toneCurve,
  onChange,
  onCommit,
}) => {
  const [channel, setChannel] = useState<Channel>('master');
  const [dragging, setDragging] = useState<number | null>(null);
  const svgRef = useRef<SVGSVGElement | null>(null);
  const points = [...toneCurve[channel]].sort((a, b) => a.x - b.x);
  const meta = CHANNEL_META[channel];

  const getNorm = (e: React.PointerEvent<SVGSVGElement> | React.MouseEvent<SVGSVGElement>) => {
    const rect = svgRef.current!.getBoundingClientRect();
    const x = Math.max(0, Math.min(1, (e.clientX - rect.left) / rect.width));
    const y = Math.max(0, Math.min(1, 1 - (e.clientY - rect.top) / rect.height));
    return { x, y };
  };

  const handlePointerDown = (e: React.PointerEvent<SVGSVGElement>) => {
    e.currentTarget.setPointerCapture(e.pointerId);
    const { x, y } = getNorm(e);
    const hit = points.findIndex((p) => Math.hypot(p.x - x, p.y - y) < 0.08);
    if (hit >= 0) {
      setDragging(hit);
    } else if (points.length < 16) {
      const nextPts = [...points, { x, y }].sort((a, b) => a.x - b.x);
      const nextIdx = nextPts.findIndex((p) => p.x === x && p.y === y);
      onChange({ ...toneCurve, [channel]: nextPts });
      setDragging(nextIdx);
    }
  };

  const handlePointerMove = (e: React.PointerEvent<SVGSVGElement>) => {
    if (dragging === null) return;
    const { x, y } = getNorm(e);
    const nextPts = [...points];
    const minX = dragging === 0 ? 0 : nextPts[dragging - 1].x + 0.025;
    const maxX = dragging === nextPts.length - 1 ? 1 : nextPts[dragging + 1].x - 0.025;
    nextPts[dragging] = { x: Math.max(minX, Math.min(maxX, x)), y };
    onChange({ ...toneCurve, [channel]: nextPts });
  };

  const handlePointerUp = () => {
    if (dragging !== null) {
      setDragging(null);
      onCommit();
    }
  };

  const handleDoubleClick = (e: React.MouseEvent<SVGSVGElement>) => {
    const { x, y } = getNorm(e);
    const hit = points.findIndex((p) => Math.hypot(p.x - x, p.y - y) < 0.08);
    if (hit > 0 && hit < points.length - 1) {
      onChange({
        ...toneCurve,
        [channel]: points.filter((_, idx) => idx !== hit),
      });
      onCommit();
    }
  };

  return (
    <div className="space-y-3">
      <div className="flex items-center justify-between gap-2">
        <div className="flex items-center gap-1 bg-[#09090B] p-0.5 rounded-md border border-[#27272A]">
          <button
            type="button"
            onClick={() => onChange({ ...toneCurve, mode: 'point' })}
            className={`px-2 py-1 text-[11px] font-medium rounded whitespace-nowrap transition-colors ${
              toneCurve.mode === 'point'
                ? 'bg-[#18181B] text-[#22D3EE]'
                : 'text-[#A1A1AA] hover:text-[#F4F4F5]'
            }`}
          >
            Kurva Titik
          </button>
          <button
            type="button"
            onClick={() => onChange({ ...toneCurve, mode: 'parametric' })}
            className={`px-2 py-1 text-[11px] font-medium rounded whitespace-nowrap transition-colors ${
              toneCurve.mode === 'parametric'
                ? 'bg-[#18181B] text-[#22D3EE]'
                : 'text-[#A1A1AA] hover:text-[#F4F4F5]'
            }`}
          >
            Parametrik
          </button>
        </div>

        <button
          type="button"
          onClick={() => {
            if (toneCurve.mode === 'point') {
              onChange({ ...toneCurve, [channel]: DEFAULT_CURVE() });
            } else {
              onChange({
                ...toneCurve,
                parametric: { highlights: 0, lights: 0, darks: 0, shadows: 0 },
              });
            }
            onCommit();
          }}
          className="text-[11px] text-[#22D3EE] hover:text-[#67E8F9] whitespace-nowrap"
        >
          Reset Kurva
        </button>
      </div>

      {toneCurve.mode === 'point' ? (
        <>
          <div className="flex items-center justify-between">
            <div className="flex items-center gap-1 bg-[#09090B] p-0.5 rounded-md border border-[#27272A]">
              {(Object.keys(CHANNEL_META) as Channel[]).map((ch) => (
                <button
                  key={ch}
                  type="button"
                  onClick={() => setChannel(ch)}
                  className={`px-2 py-0.5 text-[11px] font-medium rounded whitespace-nowrap transition-colors ${
                    channel === ch
                      ? 'bg-[#18181B] text-[#F4F4F5]'
                      : 'text-[#A1A1AA] hover:text-[#F4F4F5]'
                  }`}
                >
                  {CHANNEL_META[ch].label}
                </button>
              ))}
            </div>
            <span className="text-[10.5px] font-mono tabular-nums text-[#A1A1AA]">
              {points.length}/16 titik
            </span>
          </div>

          <svg
            ref={svgRef}
            viewBox="0 0 100 100"
            preserveAspectRatio="none"
            className="w-full h-[170px] rounded-lg bg-[#09090B] border border-[#27272A] cursor-crosshair touch-none"
            onPointerDown={handlePointerDown}
            onPointerMove={handlePointerMove}
            onPointerUp={handlePointerUp}
            onDoubleClick={handleDoubleClick}
          >
            {[25, 50, 75].map((pos) => (
              <g key={pos}>
                <line x1={pos} y1={0} x2={pos} y2={100} stroke="#27272A" strokeWidth={0.5} />
                <line x1={0} y1={pos} x2={100} y2={pos} stroke="#27272A" strokeWidth={0.5} />
              </g>
            ))}
            <line
              x1={0}
              y1={100}
              x2={100}
              y2={0}
              stroke="#3F3F46"
              strokeWidth={0.6}
              strokeDasharray="2 2"
            />
            <path d={buildSplinePath(points)} fill="none" stroke={meta.color} strokeWidth={1.9} />
            {points.map((pt, i) => (
              <circle
                key={i}
                cx={pt.x * 100}
                cy={(1 - pt.y) * 100}
                r={2.9}
                fill="#09090B"
                stroke={meta.color}
                strokeWidth={1.3}
              />
            ))}
          </svg>
          <p className="text-[10.5px] text-[#A1A1AA]">
            Ketuk area grafik untuk menambah titik (maks 16). Klik ganda titik tengah untuk menghapus.
          </p>
        </>
      ) : (
        <div className="space-y-3 pt-1">
          <PrecisionSlider
            label="Sorotan"
            value={toneCurve.parametric.highlights}
            min={-100}
            max={100}
            onChange={(v) =>
              onChange({
                ...toneCurve,
                parametric: { ...toneCurve.parametric, highlights: v },
              })
            }
            onCommit={onCommit}
          />
          <PrecisionSlider
            label="Terang"
            value={toneCurve.parametric.lights}
            min={-100}
            max={100}
            onChange={(v) =>
              onChange({
                ...toneCurve,
                parametric: { ...toneCurve.parametric, lights: v },
              })
            }
            onCommit={onCommit}
          />
          <PrecisionSlider
            label="Gelap"
            value={toneCurve.parametric.darks}
            min={-100}
            max={100}
            onChange={(v) =>
              onChange({
                ...toneCurve,
                parametric: { ...toneCurve.parametric, darks: v },
              })
            }
            onCommit={onCommit}
          />
          <PrecisionSlider
            label="Bayangan"
            value={toneCurve.parametric.shadows}
            min={-100}
            max={100}
            onChange={(v) =>
              onChange({
                ...toneCurve,
                parametric: { ...toneCurve.parametric, shadows: v },
              })
            }
            onCommit={onCommit}
          />
        </div>
      )}
    </div>
  );
};
