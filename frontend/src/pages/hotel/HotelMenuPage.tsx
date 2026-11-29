import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { ImagePlus, Pencil, Plus, Trash2, UtensilsCrossed } from 'lucide-react';
import { useState, type ChangeEvent, type FormEvent } from 'react';
import { useTranslation } from 'react-i18next';
import {
  Button,
  Card,
  EmptyState,
  Input,
  PriceTag,
  Sheet,
  Skeleton,
  SmartImage,
  Switch,
  toast,
} from '@/components/ui';
import {
  ApiClientError,
  createCategory,
  createMenuItem,
  deleteCategory,
  deleteMenuItem,
  fetchMyHotel,
  resolveMediaUrl,
  toggleMenuItemAvailability,
  updateMenuItem,
  uploadHotelImage,
  type HotelOwnerProfileView,
  type MenuItemView,
} from '@/lib/api';

export default function HotelMenuPage() {
  const { t } = useTranslation();
  const queryClient = useQueryClient();

  const hotelQuery = useQuery({
    queryKey: ['hotel', 'me'],
    queryFn: fetchMyHotel,
  });

  const [newCategoryName, setNewCategoryName] = useState('');
  const [sheetOpen, setSheetOpen] = useState(false);
  const [editingItem, setEditingItem] = useState<MenuItemView | null>(null);
  const [categoryId, setCategoryId] = useState<string>('');
  const [itemName, setItemName] = useState('');
  const [itemDesc, setItemDesc] = useState('');
  const [priceRupees, setPriceRupees] = useState('');
  const [isVeg, setIsVeg] = useState(true);
  const [isAvailable, setIsAvailable] = useState(true);
  const [imageUrl, setImageUrl] = useState<string | null>(null);
  const [imageThumbUrl, setImageThumbUrl] = useState<string | null>(null);
  const [imageBlurDataUrl, setImageBlurDataUrl] = useState<string | null>(null);
  const [uploadingPhoto, setUploadingPhoto] = useState(false);

  const addCategoryMutation = useMutation({
    mutationFn: (name: string) =>
      createCategory({ name, sortOrder: (hotelQuery.data?.categories.length ?? 0) + 1 }),
    onSuccess: () => {
      setNewCategoryName('');
      void queryClient.invalidateQueries({ queryKey: ['hotel', 'me'] });
    },
    onError: (err) =>
      toast({ title: err instanceof ApiClientError ? err.message : t('common.retry'), tone: 'error' }),
  });

  const removeCategoryMutation = useMutation({
    mutationFn: deleteCategory,
    onSuccess: () => void queryClient.invalidateQueries({ queryKey: ['hotel', 'me'] }),
  });

  const availabilityMutation = useMutation({
    mutationFn: ({ id, next }: { id: string; next: boolean }) =>
      toggleMenuItemAvailability(id, next),
    onMutate: async ({ id, next }) => {
      await queryClient.cancelQueries({ queryKey: ['hotel', 'me'] });
      const prev = queryClient.getQueryData<HotelOwnerProfileView>(['hotel', 'me']);
      if (prev) {
        queryClient.setQueryData<HotelOwnerProfileView>(['hotel', 'me'], {
          ...prev,
          categories: prev.categories.map((cat) => ({
            ...cat,
            items: cat.items.map((item) =>
              item.id === id ? { ...item, isAvailable: next } : item,
            ),
          })),
        });
      }
      return { prev };
    },
    onError: (_err, _vars, ctx) => {
      if (ctx?.prev) queryClient.setQueryData(['hotel', 'me'], ctx.prev);
      toast({ title: t('common.retry'), tone: 'error' });
    },
    onSuccess: () => {
      toast({ title: t('hotelManage.availabilityUpdated'), tone: 'success' });
      void queryClient.invalidateQueries({ queryKey: ['hotel', 'me'] });
    },
  });

  const saveItemMutation = useMutation({
    mutationFn: (payload: Parameters<typeof createMenuItem>[0]) =>
      editingItem ? updateMenuItem(editingItem.id, payload) : createMenuItem(payload),
    onSuccess: () => {
      setSheetOpen(false);
      toast({ title: t('hotelManage.itemSavedToast'), tone: 'success' });
      void queryClient.invalidateQueries({ queryKey: ['hotel', 'me'] });
    },
    onError: (err) =>
      toast({ title: err instanceof ApiClientError ? err.message : t('common.retry'), tone: 'error' }),
  });

  const deleteItemMutation = useMutation({
    mutationFn: deleteMenuItem,
    onSuccess: () => void queryClient.invalidateQueries({ queryKey: ['hotel', 'me'] }),
  });

  const openNewItemSheet = (defaultCatId?: string | null) => {
    setEditingItem(null);
    setCategoryId(defaultCatId ?? hotelQuery.data?.categories.find((c) => c.id)?.id ?? '');
    setItemName('');
    setItemDesc('');
    setPriceRupees('');
    setIsVeg(true);
    setIsAvailable(true);
    setImageUrl(null);
    setImageThumbUrl(null);
    setImageBlurDataUrl(null);
    setSheetOpen(true);
  };

  const openEditItemSheet = (item: MenuItemView) => {
    setEditingItem(item);
    setCategoryId(item.categoryId ?? '');
    setItemName(item.name);
    setItemDesc(item.description ?? '');
    setPriceRupees(String(item.pricePaise / 100));
    setIsVeg(item.isVeg);
    setIsAvailable(item.isAvailable);
    setImageUrl(item.imageUrl);
    setImageThumbUrl(item.imageThumbUrl);
    setImageBlurDataUrl(item.imageBlurDataUrl);
    setSheetOpen(true);
  };

  const handlePhotoUpload = async (e: ChangeEvent<HTMLInputElement>) => {
    const file = e.target.files?.[0];
    if (!file) return;
    setUploadingPhoto(true);
    try {
      const stored = await uploadHotelImage(file);
      setImageUrl(stored.url);
      setImageThumbUrl(stored.thumbUrl);
      setImageBlurDataUrl(stored.blurDataUrl);
    } catch (err) {
      toast({ title: err instanceof ApiClientError ? err.message : t('common.retry'), tone: 'error' });
    } finally {
      setUploadingPhoto(false);
    }
  };

  const handleSaveItem = (e: FormEvent) => {
    e.preventDefault();
    const paise = Math.max(0, Math.round((Number(priceRupees) || 0) * 100));
    saveItemMutation.mutate({
      categoryId: categoryId || null,
      name: itemName,
      description: itemDesc || null,
      pricePaise: paise,
      imageUrl,
      imageThumbUrl,
      imageBlurDataUrl,
      isVeg,
      isAvailable,
      sortOrder: editingItem?.sortOrder ?? 1,
    });
  };

  if (hotelQuery.isLoading) {
    return (
      <div className="space-y-3">
        <Skeleton className="h-16 w-full rounded-card" />
        <Skeleton className="h-32 w-full rounded-card" />
      </div>
    );
  }

  const categories = hotelQuery.data?.categories ?? [];
  const realCategories = categories.filter((c) => Boolean(c.id));

  return (
    <div className="space-y-5">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div className="flex items-center gap-2">
          <UtensilsCrossed className="h-5 w-5 text-primary" aria-hidden="true" />
          <h1 className="text-2xl font-bold text-text">{t('roles.hotelMenuPlaceholderTitle')}</h1>
        </div>
        <Button leftIcon={<Plus className="h-4 w-4" />} onClick={() => openNewItemSheet()}>
          {t('hotelManage.addItem')}
        </Button>
      </div>

      {/* Add Category Bar */}
      <Card>
        <form
          onSubmit={(e) => {
            e.preventDefault();
            if (newCategoryName.trim()) addCategoryMutation.mutate(newCategoryName.trim());
          }}
          className="flex flex-col gap-2 sm:flex-row"
        >
          <Input
            placeholder={t('hotelManage.categoryPlaceholder')}
            value={newCategoryName}
            onChange={(e) => setNewCategoryName(e.target.value)}
            maxLength={120}
          />
          <Button type="submit" variant="outline" loading={addCategoryMutation.isPending} className="shrink-0">
            {t('hotelManage.addCategory')}
          </Button>
        </form>
      </Card>

      {categories.length === 0 ? (
        <EmptyState
          title={t('roles.hotelMenuPlaceholderTitle')}
          description={t('hotelManage.noItemsYet')}
          actionLabel={t('hotelManage.addItem')}
          onAction={() => openNewItemSheet()}
        />
      ) : (
        <div className="space-y-5">
          {categories.map((cat) => (
            <section key={cat.id ?? 'uncategorized'} className="space-y-3">
              <div className="flex items-center justify-between gap-2">
                <h2 className="text-lg font-bold text-text">
                  {cat.name} ({cat.items.length})
                </h2>
                {cat.id && (
                  <button
                    type="button"
                    aria-label={`Delete ${cat.name}`}
                    onClick={() => removeCategoryMutation.mutate(cat.id!)}
                    className="flex h-10 w-10 items-center justify-center rounded-full text-text-muted hover:bg-error-soft hover:text-error"
                  >
                    <Trash2 className="h-4 w-4" />
                  </button>
                )}
              </div>

              <div className="grid gap-3 md:grid-cols-2">
                {cat.items.map((item) => (
                  <Card key={item.id} className="flex items-center justify-between gap-3">
                    <div className="flex min-w-0 items-center gap-3">
                      <SmartImage
                        src={resolveMediaUrl(item.imageThumbUrl ?? item.imageUrl)}
                        blurDataUrl={item.imageBlurDataUrl}
                        alt={item.name}
                        width={72}
                        height={72}
                        className="h-16 w-16 shrink-0 rounded-control"
                      />
                      <div className="min-w-0">
                        <h3 className="truncate text-sm font-bold text-text">{item.name}</h3>
                        <PriceTag paise={item.pricePaise} size="sm" />
                      </div>
                    </div>

                    <div className="flex shrink-0 items-center gap-2">
                      <Switch
                        checked={item.isAvailable}
                        onCheckedChange={(next) =>
                          availabilityMutation.mutate({ id: item.id, next })
                        }
                        aria-label={`Toggle ${item.name}`}
                      />
                      <button
                        type="button"
                        aria-label={`Edit ${item.name}`}
                        onClick={() => openEditItemSheet(item)}
                        className="flex h-11 w-11 items-center justify-center rounded-full hover:bg-surface-muted text-text-muted hover:text-text"
                      >
                        <Pencil className="h-4 w-4" />
                      </button>
                      <button
                        type="button"
                        aria-label={`Delete ${item.name}`}
                        onClick={() => deleteItemMutation.mutate(item.id)}
                        className="flex h-11 w-11 items-center justify-center rounded-full hover:bg-error-soft text-text-muted hover:text-error"
                      >
                        <Trash2 className="h-4 w-4" />
                      </button>
                    </div>
                  </Card>
                ))}
              </div>
            </section>
          ))}
        </div>
      )}

      <Sheet
        open={sheetOpen}
        onOpenChange={setSheetOpen}
        title={editingItem ? t('hotelManage.editItem') : t('hotelManage.addItem')}
      >
        <form onSubmit={handleSaveItem} className="space-y-4">
          <div className="flex items-center gap-3">
            <SmartImage
              src={resolveMediaUrl(imageThumbUrl ?? imageUrl)}
              blurDataUrl={imageBlurDataUrl}
              alt={itemName || 'Dish'}
              width={80}
              height={80}
              className="h-16 w-16 shrink-0 rounded-control"
            />
            <label className="inline-flex min-h-[44px] cursor-pointer items-center gap-2 rounded-control border border-border bg-surface px-4 text-sm font-semibold text-text hover:bg-surface-muted">
              <ImagePlus className="h-4 w-4 text-primary" aria-hidden="true" />
              <span>{uploadingPhoto ? t('hotelManage.uploading') : t('hotelManage.uploadDishPhoto')}</span>
              <input
                type="file"
                accept="image/jpeg,image/png,image/webp"
                onChange={(e) => void handlePhotoUpload(e)}
                className="sr-only"
              />
            </label>
          </div>

          {realCategories.length > 0 && (
            <div className="space-y-1.5">
              <label className="block text-sm font-medium text-text">
                {t('hotelManage.itemCategory')}
              </label>
              <select
                value={categoryId}
                onChange={(e) => setCategoryId(e.target.value)}
                className="min-h-[44px] w-full rounded-control border border-border bg-surface px-3 text-sm text-text"
              >
                <option value="">Uncategorized</option>
                {realCategories.map((c) => (
                  <option key={c.id!} value={c.id!}>
                    {c.name}
                  </option>
                ))}
              </select>
            </div>
          )}

          <Input
            label={t('hotelManage.itemName')}
            value={itemName}
            onChange={(e) => setItemName(e.target.value)}
            maxLength={160}
            required
          />
          <Input
            label={t('hotelManage.itemDesc')}
            value={itemDesc}
            onChange={(e) => setItemDesc(e.target.value)}
            maxLength={500}
          />
          <Input
            label={t('hotelManage.itemPriceRupees')}
            type="number"
            min={0}
            step="0.5"
            value={priceRupees}
            onChange={(e) => setPriceRupees(e.target.value)}
            required
          />

          <Switch checked={isVeg} onCheckedChange={setIsVeg} label={t('hotelManage.itemPureVeg')} />
          <Switch
            checked={isAvailable}
            onCheckedChange={setIsAvailable}
            label={t('hotelManage.itemAvailable')}
          />

          <Button type="submit" fullWidth loading={saveItemMutation.isPending}>
            {t('common.save')}
          </Button>
        </form>
      </Sheet>
    </div>
  );
}
