import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { ImagePlus, Store } from 'lucide-react';
import { useEffect, useState, type ChangeEvent, type FormEvent } from 'react';
import { useTranslation } from 'react-i18next';
import {
  Button,
  Card,
  Input,
  Skeleton,
  SmartImage,
  Switch,
  toast,
} from '@/components/ui';
import {
  ApiClientError,
  fetchMyHotel,
  resolveMediaUrl,
  toggleMyHotelOpen,
  updateMyHotel,
  uploadHotelImage,
  type HotelOwnerProfileView,
} from '@/lib/api';

export default function HotelDashboardPage() {
  const { t } = useTranslation();
  const queryClient = useQueryClient();

  const hotelQuery = useQuery({
    queryKey: ['hotel', 'me'],
    queryFn: fetchMyHotel,
  });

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
    const h = hotelQuery.data;
    if (!h) return;
    setName(h.name);
    setDescription(h.description ?? '');
    setAddressText(h.addressText);
    setPhone(h.phone);
    setAvgPrepMinutes(String(h.avgPrepMinutes));
    setMinOrderRupees(String(Math.round(h.minOrderAmountPaise / 100)));
    setCoverUrl(h.coverUrl);
    setCoverBlurDataUrl(h.coverBlurDataUrl);
  }, [hotelQuery.data]);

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

  const hotel = hotelQuery.data;

  return (
    <div className="space-y-5">
      <div className="flex items-center gap-2">
        <Store className="h-5 w-5 text-primary" aria-hidden="true" />
        <h1 className="text-2xl font-bold text-text">{t('roles.hotelTitle')}</h1>
      </div>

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
    </div>
  );
}
