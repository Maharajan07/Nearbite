import { useQuery } from '@tanstack/react-query';
import { Clock, Flame, Leaf, MapPin, RefreshCw, Search, Sparkles } from 'lucide-react';
import { useEffect, useState } from 'react';
import { useTranslation } from 'react-i18next';
import { useNavigate } from 'react-router-dom';
import {
  Card,
  Chip,
  EmptyState,
  HotelCardSkeleton,
  Input,
  PriceTag,
  SmartImage,
} from '@/components/ui';
import { fetchHotels, resolveMediaUrl } from '@/lib/api';
import { cn } from '@/lib/cn';

type FilterMode = 'all' | 'veg' | 'fast';

export default function HomePage() {
  const { t } = useTranslation();
  const navigate = useNavigate();

  const [search, setSearch] = useState('');
  const [filter, setFilter] = useState<FilterMode>('all');
  const [condensed, setCondensed] = useState(false);
  const [coords, setCoords] = useState<{ lat: number; lng: number } | null>(null);

  useEffect(() => {
    const onScroll = () => {
      setCondensed(window.scrollY > 40);
    };
    window.addEventListener('scroll', onScroll, { passive: true });
    return () => window.removeEventListener('scroll', onScroll);
  }, []);

  const hotelsQuery = useQuery({
    queryKey: ['hotels', coords?.lat ?? 'default', coords?.lng ?? 'default', search, filter === 'veg'],
    queryFn: () =>
      fetchHotels({
        lat: coords?.lat,
        lng: coords?.lng,
        search: search || undefined,
        vegOnly: filter === 'veg',
      }),
    staleTime: 30_000,
  });

  const handleUseGps = () => {
    if (typeof navigator === 'undefined' || !navigator.geolocation) return;
    navigator.geolocation.getCurrentPosition(
      (pos) => {
        setCoords({ lat: pos.coords.latitude, lng: pos.coords.longitude });
      },
      () => {
        // Silently keep default service area center if GPS permission denied
      },
      { timeout: 5000, maximumAge: 60_000 },
    );
  };

  const openHotel = (id: string) => {
    const go = () => navigate(`/hotels/${id}`);
    const doc = document as Document & { startViewTransition?: (cb: () => void) => void };
    if (typeof doc.startViewTransition === 'function') {
      doc.startViewTransition(go);
    } else {
      go();
    }
  };

  const hotels = (hotelsQuery.data ?? []).filter((hotel) =>
    filter === 'fast' ? hotel.avgPrepMinutes <= 20 : true,
  );

  return (
    <div className="space-y-5">
      {/* Hero Banner */}
      <section className="space-y-2">
        <div className="flex flex-wrap items-center justify-between gap-2">
          <div className="inline-flex items-center gap-1.5 rounded-full bg-primary-soft px-3 py-1 text-xs font-bold text-primary">
            <Sparkles className="h-3.5 w-3.5" aria-hidden="true" />
            <span>{t('home.heroBadge')}</span>
          </div>

          <button
            type="button"
            onClick={handleUseGps}
            className="inline-flex min-h-[36px] items-center gap-1.5 rounded-full border border-border bg-surface px-3 text-xs font-semibold text-text hover:bg-surface-muted"
          >
            <MapPin className="h-3.5 w-3.5 text-primary" aria-hidden="true" />
            <span>{coords ? t('catalog.locationGps') : t('catalog.locationDefault')}</span>
          </button>
        </div>

        <h1 className="text-2xl font-bold leading-tight text-text sm:text-3xl">
          {t('home.heroTitle')}
        </h1>
      </section>

      {/* Sticky Condensing Search + Filter Chips */}
      <div
        className={cn(
          'sticky top-16 z-sticky -mx-4 bg-bg/95 px-4 backdrop-blur-md transition-all duration-fast',
          condensed ? 'border-b border-border py-2 shadow-card' : 'py-2',
        )}
      >
        <div className="space-y-2.5">
          <Input
            placeholder={t('catalog.searchPlaceholder')}
            value={search}
            onChange={(e) => setSearch(e.target.value)}
            leftIcon={<Search className="h-4 w-4" />}
            aria-label={t('catalog.searchPlaceholder')}
          />

          <div className="no-scrollbar flex items-center gap-2 overflow-x-auto pb-0.5">
            <Chip active={filter === 'all'} onClick={() => setFilter('all')}>
              {t('catalog.filterAll')}
            </Chip>
            <Chip
              active={filter === 'veg'}
              icon={<Leaf className="h-3.5 w-3.5 text-success" />}
              onClick={() => setFilter('veg')}
            >
              {t('catalog.filterVeg')}
            </Chip>
            <Chip
              active={filter === 'fast'}
              icon={<Flame className="h-3.5 w-3.5 text-primary" />}
              onClick={() => setFilter('fast')}
            >
              {t('catalog.filterFast')}
            </Chip>
            <button
              type="button"
              onClick={() => void hotelsQuery.refetch()}
              aria-label={t('catalog.refresh')}
              className="inline-flex min-h-[44px] shrink-0 items-center gap-1.5 rounded-full border border-border bg-surface px-3.5 text-xs font-semibold text-text-muted hover:text-text"
            >
              <RefreshCw
                className={cn('h-3.5 w-3.5', hotelsQuery.isFetching && 'animate-spin')}
                aria-hidden="true"
              />
              <span>{t('catalog.refresh')}</span>
            </button>
          </div>
        </div>
      </div>

      {/* Nearby Hotels Grid */}
      {hotelsQuery.isLoading ? (
        <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-3">
          <HotelCardSkeleton />
          <HotelCardSkeleton />
          <HotelCardSkeleton />
        </div>
      ) : hotels.length === 0 ? (
        <EmptyState
          title={t('catalog.noHotelsTitle')}
          description={t('catalog.noHotelsDesc')}
          actionLabel={t('catalog.resetFilters')}
          onAction={() => {
            setSearch('');
            setFilter('all');
          }}
        />
      ) : (
        <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-3">
          {hotels.map((hotel) => (
            <Card
              key={hotel.id}
              interactive
              padded={false}
              onClick={() => openHotel(hotel.id)}
              className="overflow-hidden"
            >
              <div className="relative">
                <SmartImage
                  src={resolveMediaUrl(hotel.coverUrl)}
                  blurDataUrl={hotel.coverBlurDataUrl}
                  alt={hotel.name}
                  width={640}
                  height={320}
                  className="h-40 w-full"
                />
                <div className="absolute left-3 top-3 flex gap-1.5">
                  <span className="rounded-full bg-surface/95 px-2.5 py-0.5 text-[11px] font-bold text-success shadow-card">
                    {t('home.openNow')}
                  </span>
                  {hotel.pureVeg && (
                    <span className="rounded-full bg-success px-2.5 py-0.5 text-[11px] font-bold text-white shadow-card">
                      {t('catalog.pureVegBadge')}
                    </span>
                  )}
                </div>
              </div>

              <div className="space-y-2 p-4">
                <div className="flex items-start justify-between gap-2">
                  <h2 className="line-clamp-1 text-base font-bold text-text">{hotel.name}</h2>
                  <span className="shrink-0 text-xs font-semibold text-primary">
                    {t('catalog.kmAway', { km: hotel.distanceKm.toFixed(1) })}
                  </span>
                </div>

                {hotel.description && (
                  <p className="line-clamp-2 text-xs text-text-muted">{hotel.description}</p>
                )}

                <div className="flex items-center justify-between border-t border-border pt-2.5 text-xs text-text-muted">
                  <span className="inline-flex items-center gap-1 font-medium">
                    <Clock className="h-3.5 w-3.5 text-primary" aria-hidden="true" />
                    {t('catalog.prepMins', { mins: hotel.avgPrepMinutes })}
                  </span>
                  <span className="inline-flex items-center gap-1">
                    <span>{t('catalog.minOrder')}</span>
                    <PriceTag paise={hotel.minOrderAmountPaise} size="sm" />
                  </span>
                </div>
              </div>
            </Card>
          ))}
        </div>
      )}
    </div>
  );
}
