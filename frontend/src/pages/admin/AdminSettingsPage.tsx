import { Settings } from 'lucide-react';
import { useTranslation } from 'react-i18next';
import { EmptyState } from '@/components/ui';

export default function AdminSettingsPage() {
  const { t } = useTranslation();

  return (
    <EmptyState
      icon={<Settings className="h-7 w-7" />}
      title={t('admin.settingsPlaceholderTitle')}
      description={t('admin.settingsPlaceholderDesc')}
    />
  );
}
