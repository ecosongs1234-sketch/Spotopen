import type { ReactNode } from 'react';
import { ChevronRight } from 'lucide-react';

export function SectionLabel({ children }: { children: ReactNode }) {
  return (
    <h2 className="px-1 pt-7 pb-2.5 text-[12.5px] font-semibold tracking-wide text-[#A1A1AA]">
      {children}
    </h2>
  );
}

export function SettingCard({ children }: { children: ReactNode }) {
  return (
    <div className="rounded-2xl bg-[#121215] border border-[#2A2A30] divide-y divide-[#222227] overflow-hidden">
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
      className={`relative inline-flex h-7 w-12 shrink-0 items-center rounded-full border transition-colors duration-150 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-[#3B82F6] focus-visible:ring-offset-2 focus-visible:ring-offset-[#121215] cursor-pointer ${
        checked
          ? 'bg-[#3B82F6] border-[#3B82F6]'
          : 'bg-[#1E1E22] border-[#3A3A42]'
      }`}
    >
      <span
        className={`inline-block h-5 w-5 rounded-full bg-[#FFFFFF] transition-transform duration-150 ${
          checked ? 'translate-x-6' : 'translate-x-1'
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
    <div className="flex items-center justify-between gap-5 px-5 py-4 min-h-[66px]">
      <div className="flex items-center gap-4 min-w-0">
        {icon && <span className="shrink-0 text-[#3B82F6]">{icon}</span>}
        <div className="min-w-0">
          <div className="text-[15px] font-medium text-[#FFFFFF] leading-snug">{title}</div>
          {subtitle && (
            <div className="mt-1 text-[13px] text-[#A1A1AA] leading-relaxed">{subtitle}</div>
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
      className="w-full flex items-center justify-between gap-5 px-5 py-4 min-h-[68px] text-left hover:bg-[#1E1E22] active:bg-[#25252B] transition-colors duration-150 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-inset focus-visible:ring-[#3B82F6] cursor-pointer"
    >
      <div className="flex items-center gap-4 min-w-0">
        {icon && <span className="shrink-0 text-[#A1A1AA]">{icon}</span>}
        <div className="min-w-0">
          <div className="text-[15px] font-medium text-[#FFFFFF] leading-snug">{title}</div>
          {subtitle && (
            <div className="mt-1 text-[13px] text-[#A1A1AA] leading-relaxed">{subtitle}</div>
          )}
        </div>
      </div>
      <div className="flex items-center gap-2 shrink-0 text-[#71717A]">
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
      className="w-full flex items-center justify-between gap-5 px-5 py-4 min-h-[60px] text-left hover:bg-[#1E1E22] transition-colors duration-150 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-inset focus-visible:ring-[#3B82F6] cursor-pointer"
    >
      <div className="min-w-0">
        <div className="text-[15px] font-medium text-[#FFFFFF]">{title}</div>
        {subtitle && <div className="mt-1 text-[13px] text-[#A1A1AA] leading-relaxed">{subtitle}</div>}
      </div>
      <span
        className={`flex h-5 w-5 shrink-0 items-center justify-center rounded-full border-2 ${
          selected ? 'border-[#3B82F6]' : 'border-[#52525B]'
        }`}
      >
        {selected && <span className="h-2.5 w-2.5 rounded-full bg-[#3B82F6]" />}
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
          <label htmlFor={id} className="text-[14.5px] font-medium text-[#FFFFFF]">
            {label}
          </label>
          {subtitle && <div className="text-[12.5px] text-[#A1A1AA] mt-1 leading-relaxed">{subtitle}</div>}
        </div>
        <span className="font-mono text-[13px] font-semibold text-[#3B82F6] tabular-nums shrink-0">
          {value} {unit}
        </span>
      </div>
      <div className="flex items-center gap-3">
        <button
          type="button"
          onClick={decrement}
          aria-label={`${label} 줄이기`}
          className="flex h-8 w-8 shrink-0 items-center justify-center rounded-full border border-[#3A3A42] bg-[#1E1E22] text-[#E4E4E7] hover:border-[#3B82F6] hover:text-[#FFFFFF] transition-colors duration-150 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-[#3B82F6] cursor-pointer"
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
          className="flex h-8 w-8 shrink-0 items-center justify-center rounded-full border border-[#3A3A42] bg-[#1E1E22] text-[#E4E4E7] hover:border-[#3B82F6] hover:text-[#FFFFFF] transition-colors duration-150 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-[#3B82F6] cursor-pointer"
        >
          {rightIcon}
        </button>
      </div>
    </div>
  );
}
