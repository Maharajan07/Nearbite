import { useTranslation } from 'react-i18next';
import { Card } from '@/components/ui';

export default function LegalPage({ kind }: { kind: 'terms' | 'privacy' }) {
  const { t } = useTranslation();
  const title = kind === 'terms' ? t('legal.termsTitle') : t('legal.privacyTitle');

  return (
    <Card className="mx-auto max-w-2xl space-y-3 p-6">
      <h1 className="text-2xl font-bold text-text">{title}</h1>
      <p className="text-sm leading-relaxed text-text-muted">{t('legal.placeholderNotice')}</p>
    </Card>
  );
}
