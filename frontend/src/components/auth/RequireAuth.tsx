import { ShieldAlert } from 'lucide-react';
import type { ReactNode } from 'react';
import { useTranslation } from 'react-i18next';
import { Navigate, useLocation, useNavigate } from 'react-router-dom';
import { AppShell } from '@/components/layout/AppShell';
import { Button, EmptyState, Skeleton } from '@/components/ui';
import { logoutApi } from '@/lib/api';
import { getDefaultRouteForRole } from '@/lib/authRedirect';
import NotFoundPage from '@/pages/legal/NotFoundPage';
import { useAuthStore, type UserRole } from '@/stores/authStore';

interface RequireAuthProps {
  allowedRoles: UserRole[];
  children: ReactNode;
}

export function SessionRestoreSkeleton() {
  return (
    <div className="space-y-4 py-4" aria-label="Restoring session" role="status">
      <Skeleton className="h-8 w-48" />
      <Skeleton className="h-32 w-full rounded-card" />
      <div className="grid gap-3 md:grid-cols-2">
        <Skeleton className="h-28 w-full rounded-card" />
        <Skeleton className="h-28 w-full rounded-card" />
      </div>
    </div>
  );
}

export function RequireAuth({ allowedRoles, children }: RequireAuthProps) {
  const { t } = useTranslation();
  const location = useLocation();
  const navigate = useNavigate();
  const user = useAuthStore((s) => s.user);
  const accessToken = useAuthStore((s) => s.accessToken);
  const refreshToken = useAuthStore((s) => s.refreshToken);
  const isRestoring = useAuthStore((s) => s.isRestoring);
  const clearSession = useAuthStore((s) => s.clearSession);

  if (isRestoring) {
    return (
      <AppShell>
        <SessionRestoreSkeleton />
      </AppShell>
    );
  }

  if (!user || (!accessToken && !refreshToken)) {
    const target = `${location.pathname}${location.search}`;
    return <Navigate to={`/login?next=${encodeURIComponent(target)}`} replace />;
  }

  if (!allowedRoles.includes(user.role)) {
    return (
      <AppShell>
        <NotFoundPage />
      </AppShell>
    );
  }

  const partnerStatus =
    user.role === 'HOTEL_OWNER'
      ? user.vendorStatus
      : user.role === 'DELIVERY_PARTNER'
        ? user.deliveryPartnerStatus
        : 'APPROVED';

  const handleSignOut = async () => {
    try {
      await logoutApi(refreshToken);
    } catch {
      // Ignore offline errors on sign out
    }
    clearSession();
    navigate('/', { replace: true });
  };

  if (partnerStatus === 'PENDING') {
    return (
      <div className="mx-auto max-w-md space-y-4 px-4 py-10">
        <EmptyState
          icon={<ShieldAlert className="h-7 w-7" />}
          title={t('auth.pendingApprovalTitle')}
          description={t('auth.pendingApprovalDesc')}
        />
        <div className="flex justify-center">
          <Button variant="outline" onClick={() => void handleSignOut()}>
            {t('common.signOut')}
          </Button>
        </div>
      </div>
    );
  }

  if (partnerStatus === 'SUSPENDED') {
    return (
      <div className="mx-auto max-w-md space-y-4 px-4 py-10">
        <EmptyState
          icon={<ShieldAlert className="h-7 w-7 text-error" />}
          title={t('auth.suspendedTitle')}
          description={t('auth.suspendedDesc')}
        />
        <div className="flex justify-center">
          <Button variant="outline" onClick={() => void handleSignOut()}>
            {t('common.signOut')}
          </Button>
        </div>
      </div>
    );
  }

  return <>{children}</>;
}

/**
 * Redirects logged-in non-customers opening "/" straight to their role workspace using replace
 * so browser Back never creates a redirect loop.
 */
export function CustomerHomeGuard({ children }: { children: ReactNode }) {
  const user = useAuthStore((s) => s.user);
  const accessToken = useAuthStore((s) => s.accessToken);
  const refreshToken = useAuthStore((s) => s.refreshToken);
  const isAuthenticated = Boolean(user && (accessToken || refreshToken));

  if (isAuthenticated && user && user.role !== 'CUSTOMER') {
    return <Navigate to={getDefaultRouteForRole(user.role)} replace />;
  }

  return <>{children}</>;
}

/**
 * Guards customer routes (/orders, /cart, /profile):
 * - ADMIN is redirected to /admin (replace)
 * - Unauthenticated guests on protected routes redirect to /login?next=...
 * - HOTEL_OWNER / DELIVERY_PARTNER see NotFoundPage
 */
export function CustomerRouteGuard({
  requireAuth = false,
  children,
}: {
  requireAuth?: boolean;
  children: ReactNode;
}) {
  const location = useLocation();
  const user = useAuthStore((s) => s.user);
  const accessToken = useAuthStore((s) => s.accessToken);
  const refreshToken = useAuthStore((s) => s.refreshToken);
  const isAuthenticated = Boolean(user && (accessToken || refreshToken));

  if (isAuthenticated && user?.role === 'ADMIN') {
    return <Navigate to="/admin" replace />;
  }

  if (requireAuth && !isAuthenticated) {
    const target = `${location.pathname}${location.search}`;
    return <Navigate to={`/login?next=${encodeURIComponent(target)}`} replace />;
  }

  if (isAuthenticated && user && user.role !== 'CUSTOMER') {
    return <NotFoundPage />;
  }

  return <>{children}</>;
}

/**
 * Prevents authenticated users from landing on /login or /partner and getting caught in Back-button loops.
 */
export function GuestOnlyRoute({ children }: { children: ReactNode }) {
  const user = useAuthStore((s) => s.user);
  const accessToken = useAuthStore((s) => s.accessToken);
  const refreshToken = useAuthStore((s) => s.refreshToken);
  const isAuthenticated = Boolean(user && (accessToken || refreshToken));

  if (isAuthenticated && user) {
    return <Navigate to={getDefaultRouteForRole(user.role)} replace />;
  }

  return <>{children}</>;
}
