import { Bike, Home, LogIn, LogOut, ShieldCheck, Store } from 'lucide-react';
import type { ReactNode } from 'react';
import { useTranslation } from 'react-i18next';
import { Link, NavLink, useNavigate } from 'react-router-dom';
import {
  BrandLogo,
  LanguageSwitcher,
  OfflineBanner,
  ThemeToggle,
  ToastViewport,
} from '@/components/ui';
import { logoutApi } from '@/lib/api';
import { cn } from '@/lib/cn';
import { useAuthStore } from '@/stores/authStore';
import { FirstLaunchLanguageModal } from './FirstLaunchLanguageModal';

const NAV_ITEMS = [
  { to: '/', labelKey: 'nav.home', icon: Home },
  { to: '/hotel', labelKey: 'nav.hotel', icon: Store },
  { to: '/rider', labelKey: 'nav.rider', icon: Bike },
  { to: '/admin', labelKey: 'nav.admin', icon: ShieldCheck },
] as const;

export function AppShell({ children }: { children: ReactNode }) {
  const { t } = useTranslation();
  const navigate = useNavigate();
  const user = useAuthStore((s) => s.user);
  const refreshToken = useAuthStore((s) => s.refreshToken);
  const clearSession = useAuthStore((s) => s.clearSession);

  const handleLogout = async () => {
    try {
      await logoutApi(refreshToken);
    } catch {
      // Clear local session regardless of network state
    }
    clearSession();
    navigate('/', { replace: true });
  };

  return (
    <div className="flex min-h-screen flex-col bg-bg text-text">
      <OfflineBanner />

      <header className="sticky top-0 z-nav border-b border-border bg-surface/95 backdrop-blur-md">
        <div className="mx-auto flex h-16 max-w-6xl items-center justify-between gap-2 px-4">
          <Link to="/" className="shrink-0">
            <BrandLogo size="sm" />
          </Link>

          <nav aria-label="Primary" className="hidden items-center gap-1 md:flex">
            {NAV_ITEMS.map(({ to, labelKey, icon: Icon }) => (
              <NavLink
                key={to}
                to={to}
                end={to === '/'}
                className={({ isActive }) =>
                  cn(
                    'inline-flex min-h-[44px] items-center gap-2 rounded-full px-4 text-sm font-semibold transition-colors duration-fast',
                    isActive
                      ? 'bg-primary-soft text-primary'
                      : 'text-text-muted hover:bg-surface-muted hover:text-text',
                  )
                }
              >
                <Icon className="h-4 w-4" aria-hidden="true" />
                <span>{t(labelKey)}</span>
              </NavLink>
            ))}
          </nav>

          <div className="flex items-center gap-2">
            {user ? (
              <button
                type="button"
                onClick={() => void handleLogout()}
                aria-label={t('common.signOut')}
                title={`${user.name} (${user.role})`}
                className="inline-flex min-h-[44px] items-center gap-1.5 rounded-full border border-border bg-surface px-3 text-xs font-semibold text-text hover:bg-surface-muted"
              >
                <span className="max-w-[84px] truncate">{user.name}</span>
                <LogOut className="h-3.5 w-3.5 text-primary shrink-0" aria-hidden="true" />
              </button>
            ) : (
              <Link
                to="/login"
                className="inline-flex min-h-[44px] items-center gap-1.5 rounded-full bg-primary px-3.5 text-xs font-semibold text-primary-foreground hover:bg-primary-hover"
              >
                <LogIn className="h-3.5 w-3.5" aria-hidden="true" />
                <span>{t('common.signIn')}</span>
              </Link>
            )}
            <LanguageSwitcher />
            <ThemeToggle />
          </div>
        </div>
      </header>

      <main className="mx-auto w-full max-w-6xl flex-1 px-4 pb-24 pt-5 md:pb-10">
        {children}
      </main>

      <footer className="mb-16 border-t border-border bg-surface/60 px-4 py-6 text-xs text-text-muted md:mb-0">
        <div className="mx-auto flex max-w-6xl flex-col items-start justify-between gap-3 sm:flex-row sm:items-center">
          <div className="flex items-center gap-2">
            <BrandLogo size="sm" />
            <span>· {t('common.tagline')}</span>
          </div>
          <div className="flex flex-wrap items-center gap-4">
            <Link to="/terms" className="hover:text-text underline-offset-2 hover:underline">
              {t('common.terms')}
            </Link>
            <Link to="/privacy" className="hover:text-text underline-offset-2 hover:underline">
              {t('common.privacy')}
            </Link>
          </div>
        </div>
      </footer>

      <nav
        aria-label="Mobile navigation"
        className="fixed inset-x-0 bottom-0 z-nav grid grid-cols-4 border-t border-border bg-surface/95 backdrop-blur-md md:hidden"
      >
        {NAV_ITEMS.map(({ to, labelKey, icon: Icon }) => (
          <NavLink
            key={to}
            to={to}
            end={to === '/'}
            className={({ isActive }) =>
              cn(
                'flex min-h-[56px] flex-col items-center justify-center gap-0.5 px-1 text-[11px] font-semibold transition-colors',
                isActive ? 'text-primary' : 'text-text-muted',
              )
            }
          >
            <Icon className="h-5 w-5" aria-hidden="true" />
            <span className="truncate max-w-full">{t(labelKey)}</span>
          </NavLink>
        ))}
      </nav>

      <ToastViewport />
      <FirstLaunchLanguageModal />
    </div>
  );
}
