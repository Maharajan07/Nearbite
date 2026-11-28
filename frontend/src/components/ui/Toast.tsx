import * as RadixToast from '@radix-ui/react-toast';
import { X } from 'lucide-react';
import { create } from 'zustand';
import { cn } from '@/lib/cn';

export type ToastTone = 'default' | 'success' | 'warning' | 'error';

export interface ToastItem {
  id: string;
  title: string;
  description?: string;
  tone?: ToastTone;
  actionLabel?: string;
  onAction?: () => void;
}

interface ToastStore {
  toasts: ToastItem[];
  push: (toast: Omit<ToastItem, 'id'>) => string;
  dismiss: (id: string) => void;
}

export const useToastStore = create<ToastStore>((set) => ({
  toasts: [],
  push: (toast) => {
    const id = `${Date.now()}-${Math.random().toString(36).slice(2, 7)}`;
    set((state) => ({
      toasts: [...state.toasts.slice(-2), { ...toast, id }],
    }));
    return id;
  },
  dismiss: (id) =>
    set((state) => ({
      toasts: state.toasts.filter((t) => t.id !== id),
    })),
}));

export function toast(input: Omit<ToastItem, 'id'>): string {
  return useToastStore.getState().push(input);
}

const toneBorder: Record<ToastTone, string> = {
  default: 'border-border',
  success: 'border-success/40',
  warning: 'border-warning/40',
  error: 'border-error/40',
};

export function ToastViewport() {
  const toasts = useToastStore((s) => s.toasts);
  const dismiss = useToastStore((s) => s.dismiss);

  return (
    <RadixToast.Provider swipeDirection="right" duration={4000}>
      {toasts.map((item) => (
        <RadixToast.Root
          key={item.id}
          open
          onOpenChange={(open) => {
            if (!open) dismiss(item.id);
          }}
          className={cn(
            'flex items-center justify-between gap-3 rounded-card border bg-surface px-4 py-3 shadow-float',
            toneBorder[item.tone ?? 'default'],
          )}
        >
          <div className="min-w-0">
            <RadixToast.Title className="text-sm font-semibold text-text">
              {item.title}
            </RadixToast.Title>
            {item.description && (
              <RadixToast.Description className="mt-0.5 text-xs text-text-muted">
                {item.description}
              </RadixToast.Description>
            )}
          </div>
          <div className="flex items-center gap-1 shrink-0">
            {item.actionLabel && item.onAction && (
              <RadixToast.Action
                altText={item.actionLabel}
                onClick={item.onAction}
                className="min-h-[36px] rounded-control bg-primary-soft px-3 text-xs font-bold text-primary hover:opacity-90"
              >
                {item.actionLabel}
              </RadixToast.Action>
            )}
            <RadixToast.Close
              aria-label="Close notification"
              className="flex h-9 w-9 items-center justify-center rounded-full text-text-muted hover:bg-surface-muted"
            >
              <X className="h-4 w-4" />
            </RadixToast.Close>
          </div>
        </RadixToast.Root>
      ))}
      <RadixToast.Viewport className="fixed bottom-20 right-4 z-toast flex w-[calc(100%-2rem)] max-w-sm flex-col gap-2 md:bottom-6" />
    </RadixToast.Provider>
  );
}
