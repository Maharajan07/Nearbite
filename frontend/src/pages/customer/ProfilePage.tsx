import { User } from 'lucide-react';
import { useTranslation } from 'react-i18next';
import { Card, EmptyState } from '@/components/ui';
import { useAuthStore } from '@/stores/authStore';

export default function ProfilePage() {
  const { t } = useTranslation();
  const user = useAuthStore((s) => s.user);

  return (
    <div className="space-y-4">
      {user && (
        <Card className="space-y-1">
          <p className="text-base font-bold text-text">{user.name}</p>
          <p className="text-sm text-text-muted">{user.phone}</p>
        </Card>
      )}
      <EmptyState
        icon={<User className="h-7 w-7" />}
        title={t('customer.profileTitle')}
        description={t('customer.profileDesc')}
      />
    </div>
  );
}
