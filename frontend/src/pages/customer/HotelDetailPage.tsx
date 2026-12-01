import { useQuery } from '@tanstack/react-query';
import { ArrowLeft, Clock, MapPin, ShoppingBag } from 'lucide-react';
import { useEffect, useMemo, useRef, useState } from 'react';
import { useTranslation } from 'react-i18next';
import { Link, useNavigate, useParams } from 'react-router-dom';
import {
  Button,
  Card,
  EmptyState,
  Modal,
  PriceTag,
  Skeleton,
  SmartImage,
  Stepper,
} from '@/components/ui';
import { useMotionPreference } from '@/hooks/useMotionPreference';
import { fetchHotelDetail, resolveMediaUrl, type MenuItemView } from '@/lib/api';
import { cn } from '@/lib/cn';
import {
  selectCartCount,
  selectCartSubtotalPaise,
  useCartStore,
} from '@/stores/cartStore';

function VegIndicator({ isVeg }: { isVeg: boolean }) {
  return (
    <span
      aria-label={isVeg ? 'Vegetarian' : 'Non-Vegetarian'}
      className={cn(
        'inline-flex h-4 w-4 shrink-0 items-center justify-center rounded-[4px] border',
        isVeg ? 'border-success' : 'border-error',
      )}
    >
      <span
        className={cn(
          'h-2 w-2 rounded-full',
          isVeg ? 'bg-success' : 'bg-error',
        )}
      />
    </span>
  );
}

export default function HotelDetailPage() {
  const { id } = useParams<{ id: string }>();
  const { t } = useTranslation();
  const navigate = useNavigate();
  const { shouldAnimate } = useMotionPreference();

  const [activeCategoryKey, setActiveCategoryKey] = useState<string>('');
  const [recentAddedId, setRecentAddedId] = useState<string | null>(null);
  const [cartPulse, setCartPulse] = useState(false);
  const sectionRefs = useRef<Record<string, HTMLElement | null>>({});
  const tabRefs = useRef<Record<string, HTMLButtonElement | null>>({});

  const cartVendorId = useCartStore((s) => s.vendorId);
  const cartVendorName = useCartStore((s) => s.vendorName);
  const cartItems = useCartStore((s) => s.items);
  const pendingConflict = useCartStore((s) => s.pendingConflict);
  const setItemQuantity = useCartStore((s) => s.setItemQuantity);
  const confirmReplaceCart = useCartStore((s) => s.confirmReplaceCart);
  const dismissConflict = useCartStore((s) => s.dismissConflict);

  const qtyById = useMemo(() => {
    const map = new Map<string, number>();
    for (const ci of cartItems) {
      map.set(ci.menuItemId, ci.quantity);
    }
    return map;
  }, [cartItems]);

  const totalCount = selectCartCount(cartItems);
  const subtotalPaise = selectCartSubtotalPaise(cartItems);

  const hotelQuery = useQuery({
    queryKey: ['hotel', id],
    queryFn: () => fetchHotelDetail(id!),
    enabled: Boolean(id),
    staleTime: 30_000,
  });

  const categories = hotelQuery.data?.categories ?? [];

  useEffect(() => {
    if (categories.length > 0 && !activeCategoryKey) {
      setActiveCategoryKey(categories[0].id ?? 'menu');
    }
  }, [categories, activeCategoryKey]);

  useEffect(() => {
    if (categories.length === 0) return;

    const handleScroll = () => {
      const offset = 150;
      let currentKey = categories[0]?.id ?? 'menu';
      for (const cat of categories) {
        const key = cat.id ?? 'menu';
        const el = sectionRefs.current[key];
        if (el && el.getBoundingClientRect().top <= offset) {
          currentKey = key;
        }
      }
      setActiveCategoryKey(currentKey);
      tabRefs.current[currentKey]?.scrollIntoView({
        behavior: 'smooth',
        inline: 'center',
        block: 'nearest',
      });
    };

    window.addEventListener('scroll', handleScroll, { passive: true });
    return () => window.removeEventListener('scroll', handleScroll);
  }, [categories]);

  const scrollToCategory = (key: string) => {
    setActiveCategoryKey(key);
    sectionRefs.current[key]?.scrollIntoView({ behavior: 'smooth', block: 'start' });
  };

  if (hotelQuery.isLoading) {
    return (
      <div className="space-y-4">
        <Skeleton className="h-48 w-full rounded-card" />
        <Skeleton className="h-8 w-2/3" />
        <Skeleton className="h-24 w-full rounded-card" />
        <Skeleton className="h-24 w-full rounded-card" />
      </div>
    );
  }

  if (hotelQuery.isError || !hotelQuery.data) {
    return (
      <EmptyState
        title={t('catalog.noHotelsTitle')}
        description={t('catalog.noHotelsDesc')}
        actionLabel={t('catalog.backToHotels')}
        onAction={() => {
          navigate('/');
        }}
      />
    );
  }

  const hotel = hotelQuery.data;

  const handleQtyChange = (item: MenuItemView, nextQty: number) => {
    const prevQty = qtyById.get(item.id) ?? 0;
    const outcome = setItemQuantity(
      {
        vendorId: hotel.id,
        vendorName: hotel.name,
        lat: hotel.lat,
        lng: hotel.lng,
        minOrderAmountPaise: hotel.minOrderAmountPaise,
      },
      {
        menuItemId: item.id,
        name: item.name,
        pricePaise: item.pricePaise,
        isVeg: item.isVeg,
        imageThumbUrl: item.imageThumbUrl ?? item.imageUrl,
      },
      nextQty,
    );

    if (outcome === 'OK' && nextQty > prevQty && shouldAnimate) {
      setRecentAddedId(item.id);
      setCartPulse(true);
      window.setTimeout(() => setRecentAddedId((cur) => (cur === item.id ? null : cur)), 650);
      window.setTimeout(() => setCartPulse(false), 320);
    }
  };

  return (
    <div className={cn('space-y-5', totalCount > 0 && 'pb-24')}>
      <Link
        to="/"
        className="inline-flex min-h-[44px] items-center gap-1.5 text-sm font-semibold text-primary hover:underline"
      >
        <ArrowLeft className="h-4 w-4" aria-hidden="true" />
        <span>{t('catalog.backToHotels')}</span>
      </Link>

      {/* Cover Header */}
      <Card padded={false} className="overflow-hidden">
        <SmartImage
          src={resolveMediaUrl(hotel.coverUrl)}
          blurDataUrl={hotel.coverBlurDataUrl}
          alt={hotel.name}
          width={1280}
          height={480}
          className="h-44 w-full sm:h-56"
        />
        <div className="space-y-2 p-5">
          <div className="flex flex-wrap items-start justify-between gap-2">
            <h1 className="text-2xl font-bold text-text">{hotel.name}</h1>
            <span className="rounded-full bg-success-soft px-3 py-1 text-xs font-bold text-success">
              {t('home.openNow')}
            </span>
          </div>
          {hotel.description && (
            <p className="text-sm text-text-muted">{hotel.description}</p>
          )}
          <div className="flex flex-wrap items-center gap-4 pt-1 text-xs text-text-muted">
            <span className="inline-flex items-center gap-1">
              <MapPin className="h-3.5 w-3.5 text-primary" aria-hidden="true" />
              {t('catalog.kmAway', { km: hotel.distanceKm.toFixed(1) })} · {hotel.addressText}
            </span>
            <span className="inline-flex items-center gap-1">
              <Clock className="h-3.5 w-3.5 text-primary" aria-hidden="true" />
              {t('catalog.prepMins', { mins: hotel.avgPrepMinutes })}
            </span>
            <span className="inline-flex items-center gap-1">
              {t('catalog.minOrder')} <PriceTag paise={hotel.minOrderAmountPaise} size="sm" />
            </span>
          </div>
        </div>
      </Card>

      {cartVendorId && cartVendorId !== hotel.id && totalCount > 0 && (
        <Card className="border-warning/40 bg-warning-soft text-xs font-medium text-text">
          {t('cart.otherHotelBanner', { hotel: cartVendorName ?? 'another hotel' })}
        </Card>
      )}

      {/* Sticky Category Tabs with Scroll-Spy */}
      {categories.length > 0 && (
        <div className="sticky top-16 z-sticky -mx-4 border-b border-border bg-bg/95 px-4 py-2 backdrop-blur-md">
          <div className="no-scrollbar flex gap-2 overflow-x-auto">
            {categories.map((cat) => {
              const key = cat.id ?? 'menu';
              const active = activeCategoryKey === key;
              return (
                <button
                  key={key}
                  ref={(el) => {
                    tabRefs.current[key] = el;
                  }}
                  type="button"
                  onClick={() => scrollToCategory(key)}
                  className={cn(
                    'min-h-[44px] shrink-0 rounded-full px-4 text-sm font-semibold transition-colors',
                    active
                      ? 'bg-primary text-primary-foreground'
                      : 'border border-border bg-surface text-text-muted hover:text-text',
                  )}
                >
                  {cat.name} ({cat.items.length})
                </button>
              );
            })}
          </div>
        </div>
      )}

      {/* Menu Sections */}
      <div className="space-y-6">
        {categories.map((cat) => {
          const key = cat.id ?? 'menu';
          return (
            <section
              key={key}
              ref={(el) => {
                sectionRefs.current[key] = el;
              }}
              className="scroll-mt-32 space-y-3"
            >
              <h2 className="text-lg font-bold text-text">{cat.name}</h2>
              <div className="grid gap-3 md:grid-cols-2">
                {cat.items.map((item) => {
                  const qty = cartVendorId === hotel.id ? qtyById.get(item.id) ?? 0 : 0;
                  return (
                    <Card
                      key={item.id}
                      className={cn(
                        'flex items-center justify-between gap-3',
                        !item.isAvailable && 'opacity-60 grayscale-[35%]',
                      )}
                    >
                      <div className="min-w-0 flex-1 space-y-1.5">
                        <div className="flex items-center gap-2">
                          <VegIndicator isVeg={item.isVeg} />
                          <h3 className="truncate text-base font-bold text-text">{item.name}</h3>
                        </div>
                        <PriceTag paise={item.pricePaise} size="sm" />
                        {item.description && (
                          <p className="line-clamp-2 text-xs text-text-muted">{item.description}</p>
                        )}
                        {!item.isAvailable && (
                          <span className="inline-block rounded-full bg-surface-muted px-2.5 py-0.5 text-[11px] font-semibold text-text-muted">
                            {t('catalog.unavailableHint')}
                          </span>
                        )}
                      </div>

                      <div className="relative flex shrink-0 flex-col items-end gap-2">
                        <SmartImage
                          src={resolveMediaUrl(item.imageThumbUrl ?? item.imageUrl)}
                          blurDataUrl={item.imageBlurDataUrl}
                          alt={item.name}
                          width={96}
                          height={96}
                          className="h-20 w-20 rounded-control"
                        />
                        {recentAddedId === item.id && (
                          <span
                            aria-hidden="true"
                            className="animate-nb-fly-up pointer-events-none absolute -top-1 right-2 rounded-full bg-primary px-2 py-0.5 text-xs font-bold text-primary-foreground shadow-card"
                          >
                            +1
                          </span>
                        )}
                        {item.isAvailable ? (
                          <Stepper
                            value={qty}
                            addLabel={t('cart.addLabel')}
                            onChange={(next) => handleQtyChange(item, next)}
                          />
                        ) : (
                          <span className="rounded-control border border-border bg-surface-muted px-3 py-2 text-xs font-semibold text-text-muted">
                            {t('catalog.unavailableHint')}
                          </span>
                        )}
                      </div>
                    </Card>
                  );
                })}
              </div>
            </section>
          );
        })}
      </div>

      {/* Floating Cart Bar */}
      {totalCount > 0 && (
        <div
          className={cn(
            'fixed inset-x-4 bottom-20 z-sticky mx-auto max-w-2xl md:bottom-6',
            cartPulse && shouldAnimate && 'scale-[1.02] transition-transform duration-fast ease-spring',
          )}
        >
          <div className="flex items-center justify-between gap-3 rounded-card bg-primary px-4 py-3 text-primary-foreground shadow-float">
            <div className="min-w-0">
              <p className="text-xs font-medium opacity-90 truncate">
                {cartVendorName} · {t('cart.itemsCount', { count: totalCount })}
              </p>
              <PriceTag
                paise={subtotalPaise}
                size="md"
                className="[&>span]:text-primary-foreground"
              />
            </div>
            <Link
              to="/cart"
              className="inline-flex min-h-[44px] shrink-0 items-center gap-2 rounded-control bg-surface px-4 text-sm font-bold text-primary shadow-card hover:bg-surface-muted"
            >
              <ShoppingBag className="h-4 w-4" aria-hidden="true" />
              <span>{t('cart.viewCart')}</span>
            </Link>
          </div>
        </div>
      )}

      {/* Hotel Conflict Replacement Modal */}
      <Modal
        open={Boolean(pendingConflict)}
        onOpenChange={(open) => {
          if (!open) dismissConflict();
        }}
        title={t('cart.conflictTitle')}
        description={t('cart.conflictDesc', {
          currentHotel: cartVendorName ?? '',
          newHotel: pendingConflict?.hotel.vendorName ?? '',
        })}
      >
        <div className="flex justify-end gap-2">
          <Button variant="outline" onClick={dismissConflict}>
            {t('common.cancel')}
          </Button>
          <Button
            onClick={() => {
              confirmReplaceCart();
              if (shouldAnimate) {
                setCartPulse(true);
                window.setTimeout(() => setCartPulse(false), 320);
              }
            }}
          >
            {t('cart.conflictConfirm')}
          </Button>
        </div>
      </Modal>
    </div>
  );
}
