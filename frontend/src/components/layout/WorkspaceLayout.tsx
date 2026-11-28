import { LogOut, type LucideIcon } from 'lucide-react';
import type { ReactNode } from 'react';
import { useTranslation } from 'react-i18next';
import { NavLink, useNavigate } from 'react-router-dom';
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

export interface WorkspaceNavItem {
  to: string;
  labelKey: string;
  icon: LucideIcon;
  end?: boolean;
}

interface WorkspaceLayoutProps {
  workspaceLabelKey: string;
  navItems: WorkspaceNavItem[];
  children: ReactNode;
}

export function WorkspaceLayout({
  workspaceLabelKey,
  navItems,
  children,
}: WorkspaceLayoutProps) {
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
    navigate('/login', { replace: true });
  };

  const identityText = user?.name?.trim() || user?.phone || '';
  const roleLabel = user ? t(`roleLabels.${user.role}`) : t(workspaceLabelKey);

  return (
    <div className="flex min-h-screen flex-col bg-bg text-text">
      <OfflineBanner />

      <div className="flex flex-1">
        {/* Desktop Sidebar */}
        <aside
          aria-label="Workspace navigation"
          className="hidden w-60 shrink-0 flex-col justify-between border-r border-border bg-surface p-4 md:flex"
        >
          <div className="space-y-6">
            <div className="flex items-center justify-between px-2">
              <BrandLogo size="sm" />
              <span className="rounded-full bg-primary-soft px-2.5 py-0.5 text-[11px] font-bold text-primary">
                {roleLabel}
              </span>
            </div>

            <nav className="space-y-1">
              {navItems.map(({ to, labelKey, icon: Icon, end }) => (
                <NavLink
                  key={to}
                  to={to}
                  end={end}
                  className={({ isActive }) =>
                    cn(
                      'flex min-h-[44px] items-center gap-3 rounded-control px-3.5 text-sm font-semibold transition-colors duration-fast',
                      isActive
                        ? 'bg-primary-soft text-primary'
                        : 'text-text-muted hover:bg-surface-muted hover:text-text',
                    )
                  }
                >
                  <Icon className="h-4 w-4 shrink-0" aria-hidden="true" />
                  <span>{t(labelKey)}</span>
                </NavLink>
              ))}
            </nav>
          </div>

          <button
            type="button"
            onClick={() => void handleLogout()}
            className="flex min-h-[44px] w-full items-center gap-3 rounded-control border border-border px-3.5 text-sm font-semibold text-text hover:bg-surface-muted"
          >
            <LogOut className="h-4 w-4 text-primary shrink-0" aria-hidden="true" />
            <span>{t('common.signOut')}</span>
          </button>
        </aside>

        {/* Main Workspace Column */}
        <div className="flex min-w-0 flex-1 flex-col">
          <header className="sticky top-0 z-nav border-b border-border bg-surface/95 backdrop-blur-md">
            <div className="mx-auto flex h-16 max-w-6xl items-center justify-between gap-2 px-4">
              <div className="flex items-center gap-2 min-w-0 md:hidden">
                <BrandLogo size="sm" showName={false} />
                <span className="rounded-full bg-primary-soft px-2.5 py-0.5 text-[11px] font-bold text-primary shrink-0">
                  {roleLabel}
                </span>
              </div>

              <div className="hidden items-center gap-2 md:flex">
                <span className="rounded-full bg-primary-soft px-3 py-1 text-xs font-bold text-primary">
                  {roleLabel}
                </span>
                {identityText && (
                  <span className="text-sm font-semibold text-text">{identityText}</span>
                )}
              </div>

              <div className="flex items-center gap-2">
                {identityText && (
                  <span className="max-w-[96px] truncate text-xs font-semibold text-text md:hidden">
                    {identityText}
                  </span>
                )}
                <LanguageSwitcher />
                <ThemeToggle />
                <button
                  type="button"
                  onClick={() => void handleLogout()}
                  aria-label={t('common.signOut')}
                  className="inline-flex min-h-[44px] items-center gap-1.5 rounded-full border border-border bg-surface px-3 text-xs font-semibold text-text hover:bg-surface-muted md:hidden"
                >
                  <LogOut className="h-3.5 w-3.5 text-primary" aria-hidden="true" />
                  <span>{t('common.signOut')}</span>
                </button>
              </div>
            </div>

            {/* Compact Mobile Menu */}
            <nav
              aria-label="Mobile workspace navigation"
              className="no-scrollbar flex gap-2 overflow-x-auto border-t border-border bg-surface px-4 py-2 md:hidden"
            >
              {navItems.map(({ to, labelKey, icon: Icon, end }) => (
                <NavLink
                  key={to}
                  to={to}
                  end={end}
                  className={({ isActive }) =>
                    cn(
                      'inline-flex min-h-[40px] shrink-0 items-center gap-1.5 rounded-full px-3.5 text-xs font-semibold transition-colors',
                      isActive
                        ? 'bg-primary text-primary-foreground'
                        : 'border border-border bg-surface text-text-muted',
                    )
                  }
                >
                  <Icon className="h-3.5 w-3.5" aria-hidden="true" />
                  <span>{t(labelKey)}</span>
                </NavLink>
              ))}
            </nav>
          </header>

          <main className="mx-auto w-full max-w-6xl flex-1 px-4 py-6">{children}</main>
        </div>
      </div>

      <ToastViewport />
    </div>
  );
}
