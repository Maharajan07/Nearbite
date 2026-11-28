import { Globe } from 'lucide-react';
import { useTranslation } from 'react-i18next';
import { setAppLanguage, type AppLanguage } from '@/i18n';
import { updateMyLanguage } from '@/lib/api';
import { cn } from '@/lib/cn';
import { useAuthStore } from '@/stores/authStore';

export function LanguageSwitcher({ className }: { className?: string }) {
  const { i18n } = useTranslation();
  const user = useAuthStore((s) => s.user);
  const setUser = useAuthStore((s) => s.setUser);
  const current: AppLanguage = i18n.language === 'ta' ? 'ta' : 'en';
  const next: AppLanguage = current === 'ta' ? 'en' : 'ta';

  const handleToggle = () => {
    setAppLanguage(next);
    if (user) {
      setUser({ ...user, language: next });
      void updateMyLanguage(next).catch(() => {
        // Keep local language change even when offline
      });
    }
  };

  return (
    <button
      type="button"
      onClick={handleToggle}
      aria-label="Switch language"
      className={cn(
        'inline-flex min-h-[44px] items-center gap-1.5 rounded-full border border-border bg-surface px-3 text-xs font-semibold text-text',
        'transition-colors duration-fast hover:bg-surface-muted',
        className,
      )}
    >
      <Globe className="h-4 w-4 text-primary" aria-hidden="true" />
      <span>{current === 'ta' ? 'தமிழ் / EN' : 'EN / தமிழ்'}</span>
    </button>
  );
}
