import { create } from 'zustand';
import { createJSONStorage, persist } from 'zustand/middleware';
import type { OrderQuoteResponse } from '@/lib/api';

export interface CartHotelMeta {
  vendorId: string;
  vendorName: string;
  lat: number;
  lng: number;
  minOrderAmountPaise: number;
}

export interface CartItem {
  menuItemId: string;
  name: string;
  pricePaise: number;
  quantity: number;
  isVeg: boolean;
  imageThumbUrl?: string | null;
}

export type CartItemInput = Omit<CartItem, 'quantity'>;

export interface CartConflict {
  hotel: CartHotelMeta;
  item: CartItemInput;
  quantity: number;
}

interface CartState {
  vendorId: string | null;
  vendorName: string | null;
  hotelLat: number | null;
  hotelLng: number | null;
  minOrderAmountPaise: number;
  items: CartItem[];
  idempotencyKey: string;
  pendingConflict: CartConflict | null;
  setItemQuantity: (
    hotel: CartHotelMeta,
    item: CartItemInput,
    quantity: number,
  ) => 'OK' | 'CONFLICT';
  updateExistingQuantity: (menuItemId: string, quantity: number) => void;
  removeItem: (menuItemId: string) => { item: CartItem; hotel: CartHotelMeta | null } | null;
  restoreItem: (snapshot: { item: CartItem; hotel: CartHotelMeta | null }) => void;
  confirmReplaceCart: () => void;
  dismissConflict: () => void;
  applyQuoteUpdates: (quote: OrderQuoteResponse) => void;
  loadFromQuote: (quote: OrderQuoteResponse, hotelMeta?: Partial<CartHotelMeta>) => void;
  clearCart: () => void;
}

function createIdempotencyKey(): string {
  if (typeof crypto !== 'undefined' && typeof crypto.randomUUID === 'function') {
    return crypto.randomUUID();
  }
  return `nb-${Date.now()}-${Math.random().toString(36).slice(2, 10)}`;
}

export const useCartStore = create<CartState>()(
  persist(
    (set, get) => ({
      vendorId: null,
      vendorName: null,
      hotelLat: null,
      hotelLng: null,
      minOrderAmountPaise: 0,
      items: [],
      idempotencyKey: createIdempotencyKey(),
      pendingConflict: null,

      setItemQuantity: (hotel, item, quantity) => {
        const state = get();
        const clamped = Math.max(0, Math.min(50, quantity));

        if (state.items.length > 0 && state.vendorId && state.vendorId !== hotel.vendorId) {
          if (clamped > 0) {
            set({ pendingConflict: { hotel, item, quantity: clamped } });
          }
          return 'CONFLICT';
        }

        if (clamped === 0) {
          const remaining = state.items.filter((i) => i.menuItemId !== item.menuItemId);
          set({
            items: remaining,
            vendorId: remaining.length > 0 ? hotel.vendorId : null,
            vendorName: remaining.length > 0 ? hotel.vendorName : null,
            hotelLat: remaining.length > 0 ? hotel.lat : null,
            hotelLng: remaining.length > 0 ? hotel.lng : null,
            minOrderAmountPaise: remaining.length > 0 ? hotel.minOrderAmountPaise : 0,
            idempotencyKey: createIdempotencyKey(),
          });
          return 'OK';
        }

        const existingIndex = state.items.findIndex((i) => i.menuItemId === item.menuItemId);
        const nextItems =
          existingIndex >= 0
            ? state.items.map((existing, idx) =>
                idx === existingIndex
                  ? { ...existing, ...item, quantity: clamped }
                  : existing,
              )
            : [...state.items, { ...item, quantity: clamped }];

        set({
          vendorId: hotel.vendorId,
          vendorName: hotel.vendorName,
          hotelLat: hotel.lat,
          hotelLng: hotel.lng,
          minOrderAmountPaise: hotel.minOrderAmountPaise,
          items: nextItems,
          pendingConflict: null,
          idempotencyKey: createIdempotencyKey(),
        });
        return 'OK';
      },

      updateExistingQuantity: (menuItemId, quantity) => {
        const state = get();
        const clamped = Math.max(0, Math.min(50, quantity));
        const nextItems =
          clamped === 0
            ? state.items.filter((i) => i.menuItemId !== menuItemId)
            : state.items.map((i) => (i.menuItemId === menuItemId ? { ...i, quantity: clamped } : i));

        set({
          items: nextItems,
          vendorId: nextItems.length > 0 ? state.vendorId : null,
          vendorName: nextItems.length > 0 ? state.vendorName : null,
          hotelLat: nextItems.length > 0 ? state.hotelLat : null,
          hotelLng: nextItems.length > 0 ? state.hotelLng : null,
          minOrderAmountPaise: nextItems.length > 0 ? state.minOrderAmountPaise : 0,
          idempotencyKey: createIdempotencyKey(),
        });
      },

      removeItem: (menuItemId) => {
        const state = get();
        const removed = state.items.find((i) => i.menuItemId === menuItemId) ?? null;
        if (!removed) return null;
        const hotelSnapshot: CartHotelMeta | null = state.vendorId
          ? {
              vendorId: state.vendorId,
              vendorName: state.vendorName ?? 'Hotel',
              lat: state.hotelLat ?? 13.0418,
              lng: state.hotelLng ?? 80.2341,
              minOrderAmountPaise: state.minOrderAmountPaise,
            }
          : null;
        const remaining = state.items.filter((i) => i.menuItemId !== menuItemId);
        set({
          items: remaining,
          vendorId: remaining.length > 0 ? state.vendorId : null,
          vendorName: remaining.length > 0 ? state.vendorName : null,
          hotelLat: remaining.length > 0 ? state.hotelLat : null,
          hotelLng: remaining.length > 0 ? state.hotelLng : null,
          minOrderAmountPaise: remaining.length > 0 ? state.minOrderAmountPaise : 0,
          idempotencyKey: createIdempotencyKey(),
        });
        return { item: removed, hotel: hotelSnapshot };
      },

      restoreItem: (snapshot) => {
        const state = get();
        const { item, hotel } = snapshot;
        const exists = state.items.some((i) => i.menuItemId === item.menuItemId);
        const nextItems = exists
          ? state.items.map((i) => (i.menuItemId === item.menuItemId ? item : i))
          : [...state.items, item];
        set({
          items: nextItems,
          vendorId: state.vendorId ?? hotel?.vendorId ?? null,
          vendorName: state.vendorName ?? hotel?.vendorName ?? null,
          hotelLat: state.hotelLat ?? hotel?.lat ?? null,
          hotelLng: state.hotelLng ?? hotel?.lng ?? null,
          minOrderAmountPaise: state.minOrderAmountPaise || hotel?.minOrderAmountPaise || 0,
          idempotencyKey: createIdempotencyKey(),
        });
      },

      confirmReplaceCart: () => {
        const conflict = get().pendingConflict;
        if (!conflict) return;
        set({
          vendorId: conflict.hotel.vendorId,
          vendorName: conflict.hotel.vendorName,
          hotelLat: conflict.hotel.lat,
          hotelLng: conflict.hotel.lng,
          minOrderAmountPaise: conflict.hotel.minOrderAmountPaise,
          items: [{ ...conflict.item, quantity: conflict.quantity }],
          pendingConflict: null,
          idempotencyKey: createIdempotencyKey(),
        });
      },

      dismissConflict: () => set({ pendingConflict: null }),

      applyQuoteUpdates: (quote) => {
        const state = get();
        const availableItems: CartItem[] = quote.items
          .filter((q) => q.available && q.quantity > 0)
          .map((q) => ({
            menuItemId: q.menuItemId,
            name: q.name,
            pricePaise: q.currentPricePaise,
            quantity: q.quantity,
            isVeg: q.isVeg,
            imageThumbUrl: q.imageThumbUrl,
          }));
        set({
          vendorId: availableItems.length > 0 ? quote.vendorId : null,
          vendorName: availableItems.length > 0 ? quote.vendorName : null,
          minOrderAmountPaise: availableItems.length > 0 ? quote.minOrderAmountPaise : 0,
          hotelLat: availableItems.length > 0 ? state.hotelLat : null,
          hotelLng: availableItems.length > 0 ? state.hotelLng : null,
          items: availableItems,
          idempotencyKey: createIdempotencyKey(),
        });
      },

      loadFromQuote: (quote, hotelMeta) => {
        const availableItems: CartItem[] = quote.items
          .filter((q) => q.available && q.quantity > 0)
          .map((q) => ({
            menuItemId: q.menuItemId,
            name: q.name,
            pricePaise: q.currentPricePaise,
            quantity: q.quantity,
            isVeg: q.isVeg,
            imageThumbUrl: q.imageThumbUrl,
          }));
        set({
          vendorId: availableItems.length > 0 ? quote.vendorId : null,
          vendorName: availableItems.length > 0 ? quote.vendorName : null,
          hotelLat: hotelMeta?.lat ?? null,
          hotelLng: hotelMeta?.lng ?? null,
          minOrderAmountPaise: availableItems.length > 0 ? quote.minOrderAmountPaise : 0,
          items: availableItems,
          pendingConflict: null,
          idempotencyKey: createIdempotencyKey(),
        });
      },

      clearCart: () =>
        set({
          vendorId: null,
          vendorName: null,
          hotelLat: null,
          hotelLng: null,
          minOrderAmountPaise: 0,
          items: [],
          pendingConflict: null,
          idempotencyKey: createIdempotencyKey(),
        }),
    }),
    {
      name: 'nearbite.cart.v1',
      storage: createJSONStorage(() => localStorage),
      partialize: (state) => ({
        vendorId: state.vendorId,
        vendorName: state.vendorName,
        hotelLat: state.hotelLat,
        hotelLng: state.hotelLng,
        minOrderAmountPaise: state.minOrderAmountPaise,
        items: state.items,
      }),
    },
  ),
);

export function selectCartCount(items: CartItem[]): number {
  return items.reduce((sum, item) => sum + item.quantity, 0);
}

export function selectCartSubtotalPaise(items: CartItem[]): number {
  return items.reduce((sum, item) => sum + item.pricePaise * item.quantity, 0);
}
