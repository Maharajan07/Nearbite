import { useQuery } from '@tanstack/react-query';
import { ArrowRight, CheckCircle2, Clock, MapPin, Palette, Sparkles } from 'lucide-react';
import { useState } from 'react';
import { useTranslation } from 'react-i18next';
import { Link } from 'react-router-dom';
import {
  Button,
  Card,
  Chip,
  PriceTag,
  Rating,
  Stepper,
  toast,
} from '@/components/ui';
import { fetchHealth } from '@/lib/api';

export default function HomePage() {
  const { t } = useTranslation();
  const [sampleQty, setSampleQty] = useState(0);

  const healthQuery = useQuery({
    queryKey: ['health'],
    queryFn: ({ signal }) => fetchHealth(signal),
    retry: 0,
    staleTime: 30_000,
  });

  return (
    <div className="space-y-6">

      <section className="grid gap-6 lg:grid-cols-[1.2fr_0.8fr] lg:items-center">
        <div className="space-y-4">
          <div className="inline-flex items-center gap-2 rounded-full bg-primary-soft px-3.5 py-1.5 text-xs font-bold text-primary">
            <Sparkles className="h-3.5 w-3.5" aria-hidden="true" />
            <span>{t('home.heroBadge')}</span>
          </div>

          <h1 className="text-[28px] font-bold leading-tight tracking-tight text-text sm:text-4xl">
            {t('home.heroTitle')}
          </h1>

          <p className="max-w-xl text-[15px] leading-relaxed text-text-muted">
            {t('home.heroSubtitle')}
          </p>

          <div className="flex flex-wrap items-center gap-3 pt-1">
            <Link to="/design">
              <Button leftIcon={<Palette className="h-4 w-4" />} rightIcon={<ArrowRight className="h-4 w-4" />}>
                {t('home.exploreDesign')}
              </Button>
            </Link>

            <div className="inline-flex min-h-[44px] items-center gap-2 rounded-full border border-border bg-surface px-4 text-xs font-medium">
              <span
                className={
                  healthQuery.isSuccess
                    ? 'h-2.5 w-2.5 rounded-full bg-success'
                    : 'h-2.5 w-2.5 rounded-full bg-warning'
                }
              />
              <span>
                {healthQuery.isSuccess
                  ? `${t('common.backendHealthy')} (${healthQuery.data.database})`
                  : t('common.backendOffline')}
              </span>
            </div>
          </div>
        </div>

        <Card interactive className="overflow-hidden p-0">
          <div className="relative h-40 bg-gradient-to-br from-primary/20 via-primary-soft to-surface-muted p-4">
            <div className="flex items-center justify-between">
              <Chip active className="min-h-[32px] px-3 text-xs">
                {t('home.openNow')}
              </Chip>
              <Rating value={4.6} count={128} />
            </div>
            <div className="mt-8 flex items-center gap-2 text-xs font-medium text-text-muted">
              <MapPin className="h-4 w-4 text-primary" aria-hidden="true" />
              <span>{t('home.sampleHotelMeta')}</span>
            </div>
          </div>
          <div className="space-y-3 p-4">
            <div className="flex items-start justify-between gap-2">
              <div>
                <h2 className="text-base font-bold text-text">{t('home.sampleHotelName')}</h2>
                <p className="mt-0.5 text-sm text-text-muted">{t('home.sampleDishName')}</p>
              </div>
              <PriceTag paise={11500} />
            </div>

            <div className="flex items-center justify-between border-t border-border pt-3">
              <span className="inline-flex items-center gap-1.5 text-xs text-text-muted">
                <Clock className="h-3.5 w-3.5" aria-hidden="true" />
                20 min
              </span>
              <Stepper
                value={sampleQty}
                addLabel={t('home.add')}
                onChange={(next) => {
                  setSampleQty(next);
                  if (next === 1) {
                    toast({
                      title: t('home.sampleDishName'),
                      description: 'Added to preview cart',
                      tone: 'success',
                    });
                  }
                }}
              />
            </div>
          </div>
        </Card>
      </section>

      <Card className="flex items-start gap-3">
        <CheckCircle2 className="mt-0.5 h-5 w-5 shrink-0 text-success" aria-hidden="true" />
        <div>
          <h3 className="text-sm font-bold text-text">{t('home.phaseStatusTitle')}</h3>
          <p className="mt-0.5 text-sm text-text-muted">{t('home.phaseStatusDesc')}</p>
        </div>
      </Card>
    </div>
  );
}
