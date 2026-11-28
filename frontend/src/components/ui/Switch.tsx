import * as RadixSwitch from '@radix-ui/react-switch';
import { useId } from 'react';
import { cn } from '@/lib/cn';

interface SwitchProps {
  checked: boolean;
  onCheckedChange: (checked: boolean) => void;
  label?: string;
  description?: string;
  disabled?: boolean;
  className?: string;
}

export function Switch({
  checked,
  onCheckedChange,
  label,
  description,
  disabled = false,
  className,
}: SwitchProps) {
  const id = useId();

  return (
    <div className={cn('flex min-h-[44px] items-center justify-between gap-3', className)}>
      {(label || description) && (
        <label htmlFor={id} className="cursor-pointer select-none">
          {label && <span className="block text-sm font-medium text-text">{label}</span>}
          {description && (
            <span className="block text-xs text-text-muted">{description}</span>
          )}
        </label>
      )}
      <RadixSwitch.Root
        id={id}
        checked={checked}
        onCheckedChange={onCheckedChange}
        disabled={disabled}
        className={cn(
          'relative inline-flex h-7 w-12 shrink-0 cursor-pointer items-center rounded-full border-2 border-transparent',
          'transition-colors duration-fast focus-visible:outline-none',
          'disabled:cursor-not-allowed disabled:opacity-50',
          checked ? 'bg-primary' : 'bg-border',
        )}
      >
        <RadixSwitch.Thumb
          className={cn(
            'pointer-events-none block h-6 w-6 rounded-full bg-white shadow-card',
            'transition-transform duration-fast ease-spring',
            checked ? 'translate-x-5' : 'translate-x-0',
          )}
        />
      </RadixSwitch.Root>
    </div>
  );
}
