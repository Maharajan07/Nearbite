import { Flame, Search, Sparkles, Utensils } from 'lucide-react';
import { useState } from 'react';
import {
  BrandLoader,
  BrandLogo,
  Button,
  Card,
  Chip,
  EmptyState,
  HotelCardSkeleton,
  Input,
  LanguageSwitcher,
  Modal,
  OfflineBanner,
  PriceTag,
  Rating,
  Sheet,
  Skeleton,
  Stepper,
  Switch,
  Tabs,
  ThemeToggle,
  toast,
} from '@/components/ui';
import { useMotionPreference } from '@/hooks/useMotionPreference';

export default function DesignPreviewPage() {
  const [chip, setChip] = useState<'all' | 'veg' | 'fast'>('all');
  const [qty, setQty] = useState(1);
  const [openSwitch, setOpenSwitch] = useState(true);
  const [rating, setRating] = useState(4);
  const [sheetOpen, setSheetOpen] = useState(false);
  const [modalOpen, setModalOpen] = useState(false);
  const [showOfflinePreview, setShowOfflinePreview] = useState(false);
  const [searchText, setSearchText] = useState('');
  const motionPref = useMotionPreference();

  return (
    <div className="space-y-8">
      {showOfflinePreview && <OfflineBanner forceVisible />}

      <div className="flex flex-wrap items-center justify-between gap-4 border-b border-border pb-4">
        <div>
          <span className="text-xs font-bold uppercase tracking-wider text-primary">
            Hidden Design System Preview
          </span>
          <h1 className="mt-1 text-2xl font-bold text-text">Component Library & Tokens</h1>
          <p className="text-sm text-text-muted">
            Motion level: <strong>{motionPref.level}</strong> · Low-end device:{' '}
            <strong>{String(motionPref.isLowEndDevice)}</strong>
          </p>
        </div>
        <div className="flex items-center gap-2">
          <LanguageSwitcher />
          <ThemeToggle />
        </div>
      </div>

      {/* Colors & Brand */}
      <section className="space-y-3">
        <h2 className="text-lg font-bold text-text">Brand, Palette & Typography</h2>
        <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-3">
          <Card className="space-y-3">
            <BrandLogo size="lg" />
            <div className="flex flex-wrap gap-2">
              <span className="inline-flex h-9 w-9 rounded-lg bg-primary" title="primary" />
              <span className="inline-flex h-9 w-9 rounded-lg bg-primary-soft border border-border" title="primary-soft" />
              <span className="inline-flex h-9 w-9 rounded-lg bg-bg border border-border" title="bg" />
              <span className="inline-flex h-9 w-9 rounded-lg bg-surface-muted border border-border" title="surface-muted" />
              <span className="inline-flex h-9 w-9 rounded-lg bg-success" title="success" />
              <span className="inline-flex h-9 w-9 rounded-lg bg-warning" title="warning" />
              <span className="inline-flex h-9 w-9 rounded-lg bg-error" title="error" />
            </div>
          </Card>

          <Card className="space-y-1.5 sm:col-span-2">
            <p className="text-[28px] font-bold leading-tight text-text">
              Display · சுவையான உள்ளூர் உணவு
            </p>
            <p className="text-xl font-bold text-text">Title · Fast Hyperlocal Delivery</p>
            <p className="text-[15px] text-text-muted">
              Body · Inter + Noto Sans Tamil (self-hosted, font-display: swap) for crisp
              readability on 360px screens.
            </p>
            <p className="text-xs font-medium text-text-muted">
              Caption · 1.2 km · 20 mins · ₹145
            </p>
          </Card>
        </div>
      </section>

      {/* Buttons & Chips */}
      <section className="space-y-3">
        <h2 className="text-lg font-bold text-text">Buttons & Filter Chips</h2>
        <Card className="space-y-4">
          <div className="flex flex-wrap gap-2.5">
            <Button variant="primary">Primary Action</Button>
            <Button variant="secondary">Secondary</Button>
            <Button variant="outline">Outline</Button>
            <Button variant="ghost">Ghost</Button>
            <Button variant="danger">Reject Order</Button>
            <Button loading>Placing...</Button>
          </div>
          <div className="no-scrollbar flex gap-2 overflow-x-auto pb-1">
            <Chip active={chip === 'all'} icon={<Utensils className="h-4 w-4" />} onClick={() => setChip('all')}>
              All Hotels
            </Chip>
            <Chip active={chip === 'veg'} icon={<Sparkles className="h-4 w-4" />} onClick={() => setChip('veg')}>
              Pure Veg
            </Chip>
            <Chip active={chip === 'fast'} icon={<Flame className="h-4 w-4" />} onClick={() => setChip('fast')}>
              Under 20 mins
            </Chip>
          </div>
        </Card>
      </section>

      {/* Inputs, Switches, Steppers, Rating, PriceTag */}
      <section className="space-y-3">
        <h2 className="text-lg font-bold text-text">Controls & Data Display</h2>
        <div className="grid gap-4 md:grid-cols-2">
          <Card className="space-y-4">
            <Input
              label="Search dishes or hotels"
              placeholder="Dosa, Biryani, Annapoorna..."
              value={searchText}
              onChange={(e) => setSearchText(e.target.value)}
              leftIcon={<Search className="h-4 w-4" />}
              hint="Minimum 44px height with high-contrast focus ring"
            />
            <Input
              label="Landmark Note"
              defaultValue="Near Pillaiyar Kovil"
              error="Please add a door or gate color for faster delivery"
            />
            <Switch
              checked={openSwitch}
              onCheckedChange={setOpenSwitch}
              label="Hotel Open for Orders"
              description="Toggle off to pause incoming orders immediately"
            />
            <Switch
              checked={showOfflinePreview}
              onCheckedChange={setShowOfflinePreview}
              label="Preview Offline Banner"
            />
          </Card>

          <Card className="space-y-4">
            <div className="flex flex-wrap items-center justify-between gap-3">
              <div>
                <p className="text-xs font-medium text-text-muted">PriceTag (paise integer)</p>
                <PriceTag paise={14900} compareAtPaise={18000} size="lg" />
              </div>
              <Stepper value={qty} onChange={setQty} addLabel="Add" />
            </div>

            <div className="flex flex-wrap items-center justify-between gap-3 border-t border-border pt-3">
              <div>
                <p className="text-xs font-medium text-text-muted">Badge Rating</p>
                <Rating value={4.7} count={214} />
              </div>
              <div>
                <p className="text-xs font-medium text-text-muted">Interactive Rating</p>
                <Rating value={rating} interactive onChange={setRating} />
              </div>
            </div>

            <div className="flex flex-wrap gap-2 border-t border-border pt-3">
              <Button size="sm" variant="outline" onClick={() => setSheetOpen(true)}>
                Open Bottom Sheet
              </Button>
              <Button size="sm" variant="outline" onClick={() => setModalOpen(true)}>
                Open Modal
              </Button>
              <Button
                size="sm"
                variant="secondary"
                onClick={() =>
                  toast({
                    title: 'Item removed',
                    description: 'Masala Dosa removed from your cart',
                    actionLabel: 'Undo',
                    onAction: () =>
                      toast({ title: 'Restored', tone: 'success' }),
                  })
                }
              >
                Trigger Undo Toast
              </Button>
            </div>
          </Card>
        </div>
      </section>

      {/* Tabs */}
      <section className="space-y-3">
        <h2 className="text-lg font-bold text-text">Tabs</h2>
        <Card>
          <Tabs
            items={[
              {
                value: 'tiffins',
                label: 'Morning Tiffin',
                content: <p className="text-sm text-text-muted">Idli, Pongal, Vada, Ghee Roast Dosa.</p>,
              },
              {
                value: 'meals',
                label: 'Meals & Biryani',
                content: <p className="text-sm text-text-muted">Full South Indian Meals, Chicken Dum Biryani.</p>,
              },
              {
                value: 'snacks',
                label: 'Tea & Snacks',
                content: <p className="text-sm text-text-muted">Filter Coffee, Onion Bajji, Masala Vada.</p>,
              },
            ]}
          />
        </Card>
      </section>

      {/* Skeletons, BrandLoader & EmptyState */}
      <section className="space-y-3">
        <h2 className="text-lg font-bold text-text">Skeletons, Loader & Empty State</h2>
        <div className="grid gap-4 md:grid-cols-3">
          <HotelCardSkeleton />
          <Card className="flex flex-col justify-center">
            <Skeleton className="mb-3 h-4 w-1/2" />
            <BrandLoader label="Fetching nearby hotels..." />
          </Card>
          <EmptyState
            title="No hotels open right now"
            description="Try expanding your search or checking back in a few minutes."
            actionLabel="Reset filters"
            onAction={() => setChip('all')}
          />
        </div>
      </section>

      <Sheet
        open={sheetOpen}
        onOpenChange={setSheetOpen}
        title="Customize Ghee Roast"
        description="Mobile bottom sheet (drag handle down) · Centered modal on desktop"
      >
        <div className="space-y-4">
          <p className="text-sm text-text-muted">
            Select spice preference and extra sambar/chutney packs before adding to cart.
          </p>
          <Button fullWidth onClick={() => setSheetOpen(false)}>
            Done
          </Button>
        </div>
      </Sheet>

      <Modal
        open={modalOpen}
        onOpenChange={setModalOpen}
        title="Confirm Action"
        description="Centered Radix accessible dialog with focus trap and Esc support."
      >
        <div className="flex justify-end gap-2">
          <Button variant="outline" onClick={() => setModalOpen(false)}>
            Cancel
          </Button>
          <Button onClick={() => setModalOpen(false)}>Confirm</Button>
        </div>
      </Modal>
    </div>
  );
}
