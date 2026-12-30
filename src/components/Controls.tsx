import type { ReactNode } from 'react';
import { ChevronRight } from 'lucide-react';

export function SectionLabel({ children }: { children: ReactNode }) {
  return (
    <h2 className="px-1 pt-7 pb-3 text-[13px] font-bold tracking-wide text-[#FBC02D]">
      {children}
    </h2>
  );
}

export function SettingCard({ children }: { children: ReactNode }) {
  return (
    <div className="rounded-2xl bg-[#000000] border border-[#FFFFFF] divide-y divide-[#FFFFFF]/25 overflow-hidden">
      {children}
    </div>
  );
}

interface ToggleSwitchProps {
  checked: boolean;
  label: string;
  onChange: (next: boolean) => void;
}

export function ToggleSwitch({ checked, label, onChange }: ToggleSwitchProps) {
  return (
    <button
      type="button"
      role="switch"
      aria-checked={checked}
      aria-label={label}
      onClick={() => onChange(!checked)}
      className={`relative inline-flex h-7 w-12 shrink-0 items-center rounded-full border transition-colors duration-150 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-[#1E88E5] focus-visible:ring-offset-2 focus-visible:ring-offset-[#000000] cursor-pointer ${
        checked
          ? 'bg-[#1E88E5] border-[#1E88E5]'
          : 'bg-[#000000] border-[#FFFFFF]'
      }`}
    >
      <span
        className={`inline-block h-5 w-5 rounded-full transition-transform duration-150 ${
          checked
            ? 'translate-x-6 bg-[#FFFFFF]'
            : 'translate-x-1 bg-[#FFFFFF]'
        }`}
      />
    </button>
  );
}

interface ToggleRowProps {
  title: string;
  subtitle?: string;
  icon?: ReactNode;
  checked: boolean;
  onChange: (next: boolean) => void;
}

export function ToggleRow({ title, subtitle, icon, checked, onChange }: ToggleRowProps) {
  return (
    <div className="flex items-center justify-between gap-5 px-5 py-4 min-h-[68px]">
      <div className="flex items-center gap-4 min-w-0">
        {icon && <span className="shrink-0 text-[#1E88E5]">{icon}</span>}
        <div className="min-w-0">
          <div className="text-[15px] font-semibold text-[#FFFFFF] leading-snug">{title}</div>
          {subtitle && (
            <div className="mt-1 text-[13px] text-[#FFFFFF]/75 leading-relaxed">{subtitle}</div>
          )}
        </div>
      </div>
      <ToggleSwitch checked={checked} label={title} onChange={onChange} />
    </div>
  );
}

interface NavRowProps {
  title: string;
  subtitle?: string;
  icon?: ReactNode;
  trailing?: ReactNode;
  onClick: () => void;
}

export function NavRow({ title, subtitle, icon, trailing, onClick }: NavRowProps) {
  return (
    <button
      type="button"
      onClick={onClick}
      className="w-full flex items-center justify-between gap-5 px-5 py-4 min-h-[70px] text-left hover:bg-[#1E88E5]/15 active:bg-[#1E88E5]/25 transition-colors duration-150 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-inset focus-visible:ring-[#1E88E5] cursor-pointer"
    >
      <div className="flex items-center gap-4 min-w-0">
        {icon && <span className="shrink-0 text-[#1E88E5]">{icon}</span>}
        <div className="min-w-0">
          <div className="text-[15px] font-semibold text-[#FFFFFF] leading-snug">{title}</div>
          {subtitle && (
            <div className="mt-1 text-[13px] text-[#FFFFFF]/75 leading-relaxed">{subtitle}</div>
          )}
        </div>
      </div>
      <div className="flex items-center gap-2 shrink-0 text-[#1E88E5]">
        {trailing}
        <ChevronRight className="w-4 h-4" aria-hidden="true" />
      </div>
    </button>
  );
}

interface RadioRowProps {
  title: string;
  subtitle?: string;
  selected: boolean;
  onSelect: () => void;
}

export function RadioRow({ title, subtitle, selected, onSelect }: RadioRowProps) {
  return (
    <button
      type="button"
      role="radio"
      aria-checked={selected}
      onClick={onSelect}
      className="w-full flex items-center justify-between gap-5 px-5 py-4 min-h-[62px] text-left hover:bg-[#1E88E5]/15 transition-colors duration-150 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-inset focus-visible:ring-[#1E88E5] cursor-pointer"
    >
      <div className="min-w-0">
        <div className="text-[15px] font-semibold text-[#FFFFFF]">{title}</div>
        {subtitle && <div className="mt-1 text-[13px] text-[#FFFFFF]/75 leading-relaxed">{subtitle}</div>}
      </div>
      <span
        className={`flex h-5 w-5 shrink-0 items-center justify-center rounded-full border-2 ${
          selected ? 'border-[#1E88E5]' : 'border-[#FFFFFF]'
        }`}
      >
        {selected && <span className="h-2.5 w-2.5 rounded-full bg-[#1E88E5]" />}
      </span>
    </button>
  );
}

interface StepperSliderProps {
  id: string;
  label: string;
  subtitle?: string;
  value: number;
  min: number;
  max: number;
  step?: number;
  unit: string;
  leftIcon: ReactNode;
  rightIcon: ReactNode;
  onChange: (next: number) => void;
}

export function StepperSlider({
  id,
  label,
  subtitle,
  value,
  min,
  max,
  step = 1,
  unit,
  leftIcon,
  rightIcon,
  onChange,
}: StepperSliderProps) {
  const decrement = () => onChange(Math.max(min, value - step));
  const increment = () => onChange(Math.min(max, value + step));

  return (
    <div className="px-5 py-4">
      <div className="flex items-baseline justify-between gap-2 mb-3.5">
        <div>
          <label htmlFor={id} className="text-[14.5px] font-semibold text-[#FFFFFF]">
            {label}
          </label>
          {subtitle && <div className="text-[12.5px] text-[#FFFFFF]/75 mt-1 leading-relaxed">{subtitle}</div>}
        </div>
        <span className="font-mono text-[13px] font-bold text-[#FBC02D] tabular-nums shrink-0">
          {value} {unit}
        </span>
      </div>
      <div className="flex items-center gap-3">
        <button
          type="button"
          onClick={decrement}
          aria-label={`${label} 줄이기`}
          className="flex h-9 w-9 shrink-0 items-center justify-center rounded-full border border-[#FFFFFF] text-[#FFFFFF] hover:bg-[#1E88E5] hover:border-[#1E88E5] transition-colors duration-150 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-[#1E88E5] cursor-pointer"
        >
          {leftIcon}
        </button>
        <input
          id={id}
          type="range"
          min={min}
          max={max}
          step={step}
          value={value}
          onChange={(e) => onChange(Number(e.target.value))}
          className="flat-slider"
        />
        <button
          type="button"
          onClick={increment}
          aria-label={`${label} 늘리기`}
          className="flex h-9 w-9 shrink-0 items-center justify-center rounded-full border border-[#FFFFFF] text-[#FFFFFF] hover:bg-[#1E88E5] hover:border-[#1E88E5] transition-colors duration-150 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-[#1E88E5] cursor-pointer"
        >
          {rightIcon}
        </button>
      </div>
    </div>
  );
}
