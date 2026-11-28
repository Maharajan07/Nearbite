import { Compass } from 'lucide-react';
import { useTranslation } from 'react-i18next';
import { useNavigate } from 'react-router-dom';
import { EmptyState } from '@/components/ui';

export default function NotFoundPage() {
  const { t } = useTranslation();
  const navigate = useNavigate();

  return (
    <div className="mx-auto max-w-md py-10">
      <EmptyState
        icon={<Compass className="h-7 w-7" />}
        title={t('notFound.title')}
        description={t('notFound.description')}
        actionLabel={t('notFound.backHome')}
        onAction={() => navigate('/', { replace: true })}
      />
    </div>
  );
}
