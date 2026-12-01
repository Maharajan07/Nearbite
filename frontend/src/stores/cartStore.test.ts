import { beforeEach, describe, expect, it } from 'vitest';
import { selectCartCount, selectCartSubtotalPaise, useCartStore } from './cartStore';

const HOTEL_A = {
  vendorId: 'vendor-a',
  vendorName: 'Annapoorna Mess',
  lat: 13.042,
  lng: 80.2345,
  minOrderAmountPaise: 10000,
};

const HOTEL_B = {
  vendorId: 'vendor-b',
  vendorName: 'Madurai Vilas',
  lat: 13.05,
  lng: 80.24,
  minOrderAmountPaise: 15000,
};

describe('cartStore', () => {
  beforeEach(() => {
    localStorage.clear();
    useCartStore.getState().clearCart();
  });

  it('persists single-vendor cart items and computes subtotal in paise', () => {
    const res = useCartStore.getState().setItemQuantity(
      HOTEL_A,
      { menuItemId: 'item-1', name: 'Ghee Roast', pricePaise: 12000, isVeg: true },
      2,
    );

    expect(res).toBe('OK');
    const state = useCartStore.getState();
    expect(selectCartCount(state.items)).toBe(2);
    expect(selectCartSubtotalPaise(state.items)).toBe(24000);
    expect(localStorage.getItem('nearbite.cart.v1')).toContain('Ghee Roast');
  });

  it('prompts conflict when adding from a second hotel and replaces cart on confirm', () => {
    useCartStore.getState().setItemQuantity(
      HOTEL_A,
      { menuItemId: 'item-1', name: 'Idli', pricePaise: 4000, isVeg: true },
      1,
    );

    const outcome = useCartStore.getState().setItemQuantity(
      HOTEL_B,
      { menuItemId: 'item-2', name: 'Parotta', pricePaise: 7000, isVeg: true },
      2,
    );

    expect(outcome).toBe('CONFLICT');
    expect(useCartStore.getState().vendorId).toBe('vendor-a');
    expect(useCartStore.getState().pendingConflict?.hotel.vendorId).toBe('vendor-b');

    useCartStore.getState().confirmReplaceCart();
    const after = useCartStore.getState();
    expect(after.vendorId).toBe('vendor-b');
    expect(after.items).toHaveLength(1);
    expect(after.items[0].name).toBe('Parotta');
    expect(after.pendingConflict).toBeNull();
  });

  it('restores last removed item with hotel metadata for Undo toast', () => {
    useCartStore.getState().setItemQuantity(
      HOTEL_A,
      { menuItemId: 'item-1', name: 'Pongal', pricePaise: 8500, isVeg: true },
      1,
    );

    const removed = useCartStore.getState().removeItem('item-1');
    expect(removed).not.toBeNull();
    expect(useCartStore.getState().items).toHaveLength(0);
    expect(useCartStore.getState().vendorId).toBeNull();

    useCartStore.getState().restoreItem(removed!);
    expect(useCartStore.getState().items).toHaveLength(1);
    expect(useCartStore.getState().vendorId).toBe('vendor-a');
  });

  it('applies server quote updates removing unavailable items and updating changed prices', () => {
    useCartStore.getState().setItemQuantity(
      HOTEL_A,
      { menuItemId: 'item-1', name: 'Dosa', pricePaise: 9000, isVeg: true },
      2,
    );
    useCartStore.getState().setItemQuantity(
      HOTEL_A,
      { menuItemId: 'item-2', name: 'Vada', pricePaise: 3000, isVeg: true },
      1,
    );

    useCartStore.getState().applyQuoteUpdates({
      vendorId: 'vendor-a',
      vendorName: 'Annapoorna Mess',
      hotelOpen: true,
      withinRadius: true,
      distanceKm: 1.2,
      maxRadiusKm: 7,
      minOrderAmountPaise: 10000,
      minOrderMet: true,
      subtotalPaise: 22000,
      deliveryFeePaise: 2000,
      totalPaise: 24000,
      hasChanges: true,
      items: [
        {
          menuItemId: 'item-1',
          name: 'Dosa',
          currentPricePaise: 11000,
          quantity: 2,
          lineTotalPaise: 22000,
          available: true,
          priceChanged: true,
          isVeg: true,
          imageThumbUrl: null,
        },
        {
          menuItemId: 'item-2',
          name: 'Vada',
          currentPricePaise: 3000,
          quantity: 1,
          lineTotalPaise: 0,
          available: false,
          priceChanged: false,
          isVeg: true,
          imageThumbUrl: null,
        },
      ],
    });

    const items = useCartStore.getState().items;
    expect(items).toHaveLength(1);
    expect(items[0].pricePaise).toBe(11000);
  });
});
