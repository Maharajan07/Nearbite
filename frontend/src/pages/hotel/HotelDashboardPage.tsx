import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import {
  AlertTriangle,
  Bell,
  BellOff,
  Check,
  ChefHat,
  ImagePlus,
  PackageCheck,
  Store,
  WifiOff,
  XCircle,
} from 'lucide-react';
import { useEffect, useState, type ChangeEvent, type FormEvent } from 'react';
import { useTranslation } from 'react-i18next';
import {
  Button,
  Card,
  EmptyState,
  Input,
  Modal,
  PriceTag,
  Skeleton,
  SmartImage,
  Switch,
  Tabs,
  toast,
} from '@/components/ui';
import { useHotelOrderAlerts } from '@/lib/alerts';
import {
  acceptHotelOrder,
  ApiClientError,
  fetchHotelOrders,
  fetchMyHotel,
  markHotelPreparing,
  markHotelReady,
  rejectHotelOrder,
  resolveMediaUrl,
  toggleMyHotelOpen,
  updateMyHotel,
  uploadHotelImage,
  type HotelOwnerProfileView,
  type OrderResponse,
  type OrderStatus,
} from '@/lib/api';
import { cn } from '@/lib/cn';
import { useStompRealtime } from '@/lib/ws';

export default function HotelDashboardPage() {
  const { t } = useTranslation();
  const queryClient = useQueryClient();
  const [wsConnected, setWsConnected] = useState(false);

  const hotelQuery = useQuery({
    queryKey: ['hotel', 'me'],
    queryFn: fetchMyHotel,
  });

  const ordersQuery = useQuery({
    queryKey: ['hotel', 'orders'],
    queryFn: fetchHotelOrders,
    refetchInterval: wsConnected ? false : 10_000,
  });

  const hotel = hotelQuery.data;
  const orders = ordersQuery.data ?? [];
  const hasPendingOrders = orders.some((o) => o.status === 'PLACED');

  const { alertsEnabled, soundBlocked, wakeLockActive, enableAlerts } =
    useHotelOrderAlerts(hasPendingOrders);

  const { connected } = useStompRealtime({
    enabled: Boolean(hotel?.id),
    topics: hotel?.id
      ? [
          {
            destination: `/topic/hotel/${hotel.id}/orders`,
            onMessage: () => {
              void queryClient.invalidateQueries({ queryKey: ['hotel', 'orders'] });
            },
          },
        ]
      : [],
    onReconnect: () => {
      void queryClient.invalidateQueries({ queryKey: ['hotel', 'orders'] });
    },
  });

  useEffect(() => {
    setWsConnected(connected);
  }, [connected]);

  const [rejectOrderTarget, setRejectOrderTarget] = useState<OrderResponse | null>(null);
  const [rejectReason, setRejectReason] = useState('');

  const [name, setName] = useState('');
  const [description, setDescription] = useState('');
  const [addressText, setAddressText] = useState('');
  const [phone, setPhone] = useState('');
  const [avgPrepMinutes, setAvgPrepMinutes] = useState('20');
  const [minOrderRupees, setMinOrderRupees] = useState('100');
  const [coverUrl, setCoverUrl] = useState<string | null>(null);
  const [coverBlurDataUrl, setCoverBlurDataUrl] = useState<string | null>(null);
  const [uploadingCover, setUploadingCover] = useState(false);

  useEffect(() => {
    if (!hotel) return;
    setName(hotel.name);
    setDescription(hotel.description ?? '');
    setAddressText(hotel.addressText);
    setPhone(hotel.phone);
    setAvgPrepMinutes(String(hotel.avgPrepMinutes));
    setMinOrderRupees(String(Math.round(hotel.minOrderAmountPaise / 100)));
    setCoverUrl(hotel.coverUrl);
    setCoverBlurDataUrl(hotel.coverBlurDataUrl);
  }, [hotel]);

  const optimisticOrderTransition = (
    fn: (orderId: string) => Promise<OrderResponse>,
    nextStatus: OrderStatus,
  ) => ({
    mutationFn: (orderId: string) => fn(orderId),
    onMutate: async (orderId: string) => {
      await queryClient.cancelQueries({ queryKey: ['hotel', 'orders'] });
      const prev = queryClient.getQueryData<OrderResponse[]>(['hotel', 'orders']);
      if (prev) {
        queryClient.setQueryData<OrderResponse[]>(
          ['hotel', 'orders'],
          prev.map((o) => (o.id === orderId ? { ...o, status: nextStatus } : o)),
        );
      }
      return { prev };
    },
    onError: (err: unknown, _id: string, ctx: { prev?: OrderResponse[] } | undefined) => {
      if (ctx?.prev) queryClient.setQueryData(['hotel', 'orders'], ctx.prev);
      toast({
        title: err instanceof ApiClientError ? err.message : t('common.retry'),
        tone: 'error',
      });
    },
    onSettled: () => {
      void queryClient.invalidateQueries({ queryKey: ['hotel', 'orders'] });
    },
  });

  const acceptMutation = useMutation(optimisticOrderTransition(acceptHotelOrder, 'ACCEPTED'));
  const preparingMutation = useMutation(optimisticOrderTransition(markHotelPreparing, 'PREPARING'));
  const readyMutation = useMutation(optimisticOrderTransition(markHotelReady, 'READY'));

  const rejectMutation = useMutation({
    mutationFn: ({ orderId, reason }: { orderId: string; reason: string }) =>
      rejectHotelOrder(orderId, reason),
    onMutate: async ({ orderId }) => {
      await queryClient.cancelQueries({ queryKey: ['hotel', 'orders'] });
      const prev = queryClient.getQueryData<OrderResponse[]>(['hotel', 'orders']);
      if (prev) {
        queryClient.setQueryData<OrderResponse[]>(
          ['hotel', 'orders'],
          prev.map((o) => (o.id === orderId ? { ...o, status: 'REJECTED' } : o)),
        );
      }
      return { prev };
    },
    onSuccess: () => {
      setRejectOrderTarget(null);
      setRejectReason('');
    },
    onError: (err, _vars, ctx) => {
      if (ctx?.prev) queryClient.setQueryData(['hotel', 'orders'], ctx.prev);
      toast({
        title: err instanceof ApiClientError ? err.message : t('common.retry'),
        tone: 'error',
      });
    },
    onSettled: () => {
      void queryClient.invalidateQueries({ queryKey: ['hotel', 'orders'] });
    },
  });

  const openMutation = useMutation({
    mutationFn: (nextOpen: boolean) => toggleMyHotelOpen(nextOpen),
    onMutate: async (nextOpen) => {
      await queryClient.cancelQueries({ queryKey: ['hotel', 'me'] });
      const prev = queryClient.getQueryData<HotelOwnerProfileView>(['hotel', 'me']);
      if (prev) {
        queryClient.setQueryData<HotelOwnerProfileView>(['hotel', 'me'], { ...prev, isOpen: nextOpen });
      }
      return { prev };
    },
    onError: (err, _next, ctx) => {
      if (ctx?.prev) queryClient.setQueryData(['hotel', 'me'], ctx.prev);
      toast({
        title: err instanceof ApiClientError ? err.message : t('common.retry'),
        tone: 'error',
      });
    },
    onSuccess: (updated) => {
      queryClient.setQueryData(['hotel', 'me'], updated);
      toast({
        title: updated.isOpen ? t('hotelManage.openedToast') : t('hotelManage.closedToast'),
        tone: 'success',
      });
    },
  });

  const saveMutation = useMutation({
    mutationFn: updateMyHotel,
    onSuccess: (updated) => {
      queryClient.setQueryData(['hotel', 'me'], updated);
      toast({ title: t('hotelManage.savedToast'), tone: 'success' });
    },
    onError: (err) => {
      toast({
        title: err instanceof ApiClientError ? err.message : t('common.retry'),
        tone: 'error',
      });
    },
  });

  const handleCoverUpload = async (e: ChangeEvent<HTMLInputElement>) => {
    const file = e.target.files?.[0];
    if (!file) return;
    setUploadingCover(true);
    try {
      const stored = await uploadHotelImage(file);
      setCoverUrl(stored.url);
      setCoverBlurDataUrl(stored.blurDataUrl);
    } catch (err) {
      toast({
        title: err instanceof ApiClientError ? err.message : t('common.retry'),
        tone: 'error',
      });
    } finally {
      setUploadingCover(false);
    }
  };

  const handleSave = (e: FormEvent) => {
    e.preventDefault();
    saveMutation.mutate({
      name,
      description,
      addressText,
      phone,
      avgPrepMinutes: Math.max(5, Math.min(120, Number(avgPrepMinutes) || 20)),
      minOrderAmountPaise: Math.max(0, Math.round((Number(minOrderRupees) || 0) * 100)),
      coverUrl,
      coverBlurDataUrl,
    });
  };

  if (hotelQuery.isLoading) {
    return (
      <div className="space-y-4">
        <Skeleton className="h-24 w-full rounded-card" />
        <Skeleton className="h-64 w-full rounded-card" />
      </div>
    );
  }

  return (
    <div className="space-y-5">
      <div className="flex flex-wrap items-center justify-between gap-2">
        <div className="flex items-center gap-2">
          <Store className="h-5 w-5 text-primary" aria-hidden="true" />
          <h1 className="text-2xl font-bold text-text">{t('roles.hotelTitle')}</h1>
        </div>
        <div className="flex flex-wrap items-center gap-2">
          {wakeLockActive && (
            <span className="rounded-full bg-surface-muted px-3 py-1 text-xs font-semibold text-text-muted">
              {t('hotelManage.wakeLockOn')}
            </span>
          )}
          <Button
            size="sm"
            variant={alertsEnabled && !soundBlocked ? 'secondary' : 'primary'}
            leftIcon={alertsEnabled && !soundBlocked ? <Bell className="h-4 w-4" /> : <BellOff className="h-4 w-4" />}
            onClick={() => void enableAlerts()}
          >
            {alertsEnabled && !soundBlocked ? t('hotelManage.alertsActive') : t('hotelManage.enableAlerts')}
          </Button>
        </div>
      </div>

      {soundBlocked && (
        <Card className="border-warning/40 bg-warning-soft flex flex-wrap items-center justify-between gap-3">
          <div className="flex items-center gap-2 text-sm font-semibold text-text">
            <AlertTriangle className="h-4 w-4 text-warning shrink-0" aria-hidden="true" />
            <span>{t('hotelManage.alertsOffWarning')}</span>
          </div>
          <Button size="sm" onClick={() => void enableAlerts()}>
            {t('hotelManage.enableAlerts')}
          </Button>
        </Card>
      )}

      {!connected && (
        <Card className="border-warning/40 bg-warning-soft flex items-center gap-2 text-xs font-semibold text-text">
          <WifiOff className="h-4 w-4 text-warning shrink-0" aria-hidden="true" />
          <span>{t('hotelManage.socketDownWarning')}</span>
        </Card>
      )}

      {hotel && (
        <Card>
          <Switch
            checked={hotel.isOpen}
            onCheckedChange={(checked) => openMutation.mutate(checked)}
            label={t('hotelManage.openSwitchLabel')}
            description={t('hotelManage.openSwitchDesc')}
          />
        </Card>
      )}

      <Tabs
        defaultValue="orders"
        items={[
          {
            value: 'orders',
            label: `${t('hotelManage.liveOrdersTab')} (${orders.filter((o) => o.status === 'PLACED' || o.status === 'ACCEPTED' || o.status === 'PREPARING' || o.status === 'READY').length})`,
            content: (
              <div className="space-y-3">
                {ordersQuery.isLoading ? (
                  <Skeleton className="h-32 w-full rounded-card" />
                ) : orders.length === 0 ? (
                  <EmptyState
                    icon={<Store className="h-7 w-7" />}
                    title={t('hotelManage.liveOrdersTab')}
                    description={t('hotelManage.noOrdersYet')}
                  />
                ) : (
                  orders.map((order) => (
                    <Card
                      key={order.id}
                      className={cn(
                        'space-y-3',
                        order.status === 'PLACED' && 'border-primary bg-primary-soft/30',
                      )}
                    >
                      <div className="flex flex-wrap items-start justify-between gap-2">
                        <div>
                          <p className="text-xs font-bold uppercase tracking-wider text-text-muted">
                            {order.orderNumber} · {new Date(order.placedAt).toLocaleTimeString()}
                          </p>
                          <p className="text-sm font-bold text-text">
                            {order.items.map((i) => `${i.quantity}x ${i.nameSnapshot}`).join(' · ')}
                          </p>
                          <p className="text-xs text-text-muted">
                            {order.deliveryAddress.label}: {order.deliveryAddress.landmarkText}
                          </p>
                        </div>
                        <div className="text-right space-y-1">
                          <span className="inline-block rounded-full bg-surface-muted px-3 py-1 text-xs font-bold text-text">
                            {t(`orders.status.${order.status}`)}
                          </span>
                          <div>
                            <PriceTag paise={order.subtotalPaise} size="sm" />
                          </div>
                        </div>
                      </div>

                      {order.assignedRider && (
                        <p className="text-xs text-success font-semibold">
                          {t('tracking.assignedRider')}: {order.assignedRider.name} ({order.assignedRider.vehicleNumber})
                        </p>
                      )}

                      <div className="flex flex-wrap gap-2">
                        {order.status === 'PLACED' && (
                          <>
                            <Button
                              size="sm"
                              leftIcon={<Check className="h-4 w-4" />}
                              onClick={() => acceptMutation.mutate(order.id)}
                            >
                              {t('hotelManage.acceptOrder')}
                            </Button>
                            <Button
                              size="sm"
                              variant="danger"
                              leftIcon={<XCircle className="h-4 w-4" />}
                              onClick={() => setRejectOrderTarget(order)}
                            >
                              {t('hotelManage.rejectOrder')}
                            </Button>
                          </>
                        )}
                        {order.status === 'ACCEPTED' && (
                          <Button
                            size="sm"
                            leftIcon={<ChefHat className="h-4 w-4" />}
                            onClick={() => preparingMutation.mutate(order.id)}
                          >
                            {t('hotelManage.startPreparing')}
                          </Button>
                        )}
                        {order.status === 'PREPARING' && (
                          <Button
                            size="sm"
                            leftIcon={<PackageCheck className="h-4 w-4" />}
                            onClick={() => readyMutation.mutate(order.id)}
                          >
                            {t('hotelManage.markReady')}
                          </Button>
                        )}
                      </div>
                    </Card>
                  ))
                )}
              </div>
            ),
          },
          {
            value: 'profile',
            label: t('hotelManage.profileTab'),
            content: (
              <Card>
                <form onSubmit={handleSave} className="space-y-4">
                  <div className="space-y-2">
                    <SmartImage
                      src={resolveMediaUrl(coverUrl)}
                      blurDataUrl={coverBlurDataUrl}
                      alt={name || 'Hotel cover'}
                      width={640}
                      height={240}
                      className="h-36 w-full rounded-control"
                    />
                    <label className="inline-flex min-h-[44px] cursor-pointer items-center gap-2 rounded-control border border-border bg-surface px-4 text-sm font-semibold text-text hover:bg-surface-muted">
                      <ImagePlus className="h-4 w-4 text-primary" aria-hidden="true" />
                      <span>{uploadingCover ? t('hotelManage.uploading') : t('hotelManage.uploadCover')}</span>
                      <input
                        type="file"
                        accept="image/jpeg,image/png,image/webp"
                        onChange={(e) => void handleCoverUpload(e)}
                        className="sr-only"
                      />
                    </label>
                  </div>

                  <Input
                    label={t('auth.hotelNameLabel')}
                    value={name}
                    onChange={(e) => setName(e.target.value)}
                    maxLength={160}
                    required
                  />

                  <Input
                    label={t('hotelManage.itemDesc')}
                    value={description}
                    onChange={(e) => setDescription(e.target.value)}
                    maxLength={500}
                  />

                  <Input
                    label={t('auth.hotelAddressLabel')}
                    value={addressText}
                    onChange={(e) => setAddressText(e.target.value)}
                    maxLength={400}
                    required
                  />

                  <div className="grid gap-3 sm:grid-cols-3">
                    <Input
                      label={t('auth.phoneLabel')}
                      value={phone}
                      onChange={(e) => setPhone(e.target.value)}
                      maxLength={20}
                      required
                    />
                    <Input
                      label="Prep Time (mins)"
                      type="number"
                      min={5}
                      max={120}
                      value={avgPrepMinutes}
                      onChange={(e) => setAvgPrepMinutes(e.target.value)}
                    />
                    <Input
                      label="Min Order (₹)"
                      type="number"
                      min={0}
                      max={10000}
                      value={minOrderRupees}
                      onChange={(e) => setMinOrderRupees(e.target.value)}
                    />
                  </div>

                  <Button type="submit" loading={saveMutation.isPending}>
                    {t('hotelManage.saveHotel')}
                  </Button>
                </form>
              </Card>
            ),
          },
        ]}
      />

      <Modal
        open={Boolean(rejectOrderTarget)}
        onOpenChange={(open) => {
          if (!open) setRejectOrderTarget(null);
        }}
        title={t('hotelManage.rejectTitle', { number: rejectOrderTarget?.orderNumber ?? '' })}
      >
        <form
          onSubmit={(e) => {
            e.preventDefault();
            if (!rejectOrderTarget || rejectReason.trim().length < 3) return;
            rejectMutation.mutate({ orderId: rejectOrderTarget.id, reason: rejectReason.trim() });
          }}
          className="space-y-4"
        >
          <Input
            label={t('hotelManage.rejectReasonLabel')}
            placeholder={t('hotelManage.rejectReasonPlaceholder')}
            value={rejectReason}
            onChange={(e) => setRejectReason(e.target.value)}
            minLength={3}
            maxLength={500}
            required
          />
          <div className="flex justify-end gap-2">
            <Button variant="outline" onClick={() => setRejectOrderTarget(null)}>
              {t('common.cancel')}
            </Button>
            <Button type="submit" variant="danger" loading={rejectMutation.isPending}>
              {t('hotelManage.rejectOrder')}
            </Button>
          </div>
        </form>
      </Modal>
    </div>
  );
}
