import { Lock, ShieldAlert } from 'lucide-react';
import type { ReactNode } from 'react';
import { useTranslation } from 'react-i18next';
import { Link, Navigate, useLocation } from 'react-router-dom';
import { Button, EmptyState } from '@/components/ui';
import { useAuthStore, type UserRole } from '@/stores/authStore';

interface RequireAuthProps {
  allowedRoles: UserRole[];
  children: ReactNode;
}

export function RequireAuth({ allowedRoles, children }: RequireAuthProps) {
  const { t } = useTranslation();
  const location = useLocation();
  const user = useAuthStore((s) => s.user);

  if (!user) {
    return <Navigate to={`/login?next=${encodeURIComponent(location.pathname)}`} replace />;
  }

  if (!allowedRoles.includes(user.role)) {
    return (
      <EmptyState
        icon={<Lock className="h-7 w-7" />}
        title={t('auth.unauthorizedRoleTitle')}
        description={t('auth.unauthorizedRoleDesc')}
        actionLabel={t('auth.goToLogin')}
        onAction={() => {
          window.location.href = `/login?next=${encodeURIComponent(location.pathname)}`;
        }}
      />
    );
  }

  const partnerStatus =
    user.role === 'HOTEL_OWNER'
      ? user.vendorStatus
      : user.role === 'DELIVERY_PARTNER'
        ? user.deliveryPartnerStatus
        : 'APPROVED';

  if (partnerStatus === 'PENDING') {
    return (
      <div className="space-y-4">
        <EmptyState
          icon={<ShieldAlert className="h-7 w-7" />}
          title={t('auth.pendingApprovalTitle')}
          description={t('auth.pendingApprovalDesc')}
        />
        <div className="flex justify-center">
          <Link to="/">
            <Button variant="outline">{t('nav.home')}</Button>
          </Link>
        </div>
      </div>
    );
  }

  if (partnerStatus === 'SUSPENDED') {
    return (
      <EmptyState
        icon={<ShieldAlert className="h-7 w-7 text-error" />}
        title={t('auth.suspendedTitle')}
        description={t('auth.suspendedDesc')}
      />
    );
  }

  return <>{children}</>;
}
