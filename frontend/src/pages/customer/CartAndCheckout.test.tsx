import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import { MemoryRouter, Route, Routes } from 'react-router-dom';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { ToastViewport } from '@/components/ui';
import { setAppLanguage } from '@/i18n';
import * as api from '@/lib/api';
import { useAuthStore } from '@/stores/authStore';
import { useCartStore } from '@/stores/cartStore';
import CartPage from './CartPage';
import CheckoutPage from './CheckoutPage';
import HotelDetailPage from './HotelDetailPage';
import OrdersPage from './OrdersPage';

function makeQueryClient() {
  return new QueryClient({
    defaultOptions: { queries: { retry: false }, mutations: { retry: false } },
  });
}

function setCustomerSession() {
  useAuthStore.getState().setSession({
    accessToken: 'cust-jwt',
    refreshToken: 'cust-ref',
    user: {
      id: 'cust-1',
      phone: '+919000000101',
      name: 'Karthik',
      role: 'CUSTOMER',
      language: 'en',
      active: true,
      vendorId: null,
      vendorStatus: null,
      deliveryPartnerId: null,
      deliveryPartnerStatus: null,
    },
  });
}

describe('Phase 3 Cart, Checkout & Reorder flows', () => {
  beforeEach(() => {
    localStorage.clear();
    localStorage.setItem('nearbite.language', 'en');
    setAppLanguage('en');
    useAuthStore.getState().clearSession();
    useCartStore.getState().clearCart();
    vi.restoreAllMocks();
  });

  it('adds items to cart on HotelDetailPage and prompts to clear cart when switching hotels', async () => {
    useCartStore.getState().setItemQuantity(
      {
        vendorId: 'hotel-old',
        vendorName: 'Old Mess',
        lat: 13.04,
        lng: 80.23,
        minOrderAmountPaise: 5000,
      },
      { menuItemId: 'old-1', name: 'Old Idli', pricePaise: 4000, isVeg: true },
      1,
    );

    vi.spyOn(api, 'fetchHotelDetail').mockResolvedValue({
      id: 'hotel-new',
      name: 'Karpagam Bhavan',
      description: 'Pure veg',
      phone: '+919000000203',
      addressText: 'T. Nagar',
      lat: 13.042,
      lng: 80.235,
      logoUrl: null,
      logoBlurDataUrl: null,
      coverUrl: null,
      coverBlurDataUrl: null,
      isOpen: true,
      avgPrepMinutes: 15,
      minOrderAmountPaise: 10000,
      distanceKm: 0.5,
      categories: [
        {
          id: 'cat-1',
          name: 'Tiffin',
          sortOrder: 1,
          items: [
            {
              id: 'item-dosa',
              categoryId: 'cat-1',
              name: 'Masala Dosa',
              description: 'Crisp dosa',
              pricePaise: 11000,
              imageUrl: null,
              imageThumbUrl: null,
              imageBlurDataUrl: null,
              isVeg: true,
              isAvailable: true,
              sortOrder: 1,
            },
          ],
        },
      ],
    });

    render(
      <QueryClientProvider client={makeQueryClient()}>
        <MemoryRouter initialEntries={['/hotels/hotel-new']}>
          <Routes>
            <Route path="/hotels/:id" element={<HotelDetailPage />} />
          </Routes>
        </MemoryRouter>
      </QueryClientProvider>,
    );

    await waitFor(() => {
      expect(screen.getByText('Masala Dosa')).toBeInTheDocument();
    });

    fireEvent.click(screen.getByRole('button', { name: /Add/i }));

    expect(screen.getByText(/Replace cart items\?/i)).toBeInTheDocument();
    fireEvent.click(screen.getByRole('button', { name: /Clear & Add/i }));

    await waitFor(() => {
      expect(useCartStore.getState().vendorId).toBe('hotel-new');
      expect(screen.getByText(/Karpagam Bhavan · 1 item/i)).toBeInTheDocument();
    });
  });

  it('shows price review banner in CartPage when server detects menu price change', async () => {
    setCustomerSession();
    useCartStore.getState().setItemQuantity(
      {
        vendorId: 'v-1',
        vendorName: 'Annapoorna Mess',
        lat: 13.042,
        lng: 80.235,
        minOrderAmountPaise: 10000,
      },
      { menuItemId: 'm-1', name: 'Ghee Roast', pricePaise: 10000, isVeg: true },
      2,
    );

    vi.spyOn(api, 'quoteOrder').mockResolvedValue({
      vendorId: 'v-1',
      vendorName: 'Annapoorna Mess',
      hotelOpen: true,
      withinRadius: true,
      distanceKm: 1.0,
      maxRadiusKm: 7.0,
      minOrderAmountPaise: 10000,
      minOrderMet: true,
      subtotalPaise: 24000,
      deliveryFeePaise: 2000,
      totalPaise: 26000,
      hasChanges: true,
      items: [
        {
          menuItemId: 'm-1',
          name: 'Ghee Roast',
          currentPricePaise: 12000,
          quantity: 2,
          lineTotalPaise: 24000,
          available: true,
          priceChanged: true,
          isVeg: true,
          imageThumbUrl: null,
        },
      ],
    });

    render(
      <QueryClientProvider client={makeQueryClient()}>
        <MemoryRouter>
          <CartPage />
          <ToastViewport />
        </MemoryRouter>
      </QueryClientProvider>,
    );

    await waitFor(() => {
      expect(screen.getByText(/Prices or availability updated — please review/i)).toBeInTheDocument();
    });

    fireEvent.click(screen.getByRole('button', { name: /Accept Updated Prices/i }));
    expect(useCartStore.getState().items[0].pricePaise).toBe(12000);
  });

  it('places COD order on CheckoutPage and shows confirmation with order number and 4-digit delivery code', async () => {
    setCustomerSession();
    useCartStore.getState().setItemQuantity(
      {
        vendorId: 'v-1',
        vendorName: 'Annapoorna Mess',
        lat: 13.042,
        lng: 80.235,
        minOrderAmountPaise: 10000,
      },
      { menuItemId: 'm-1', name: 'Ghee Roast', pricePaise: 12000, isVeg: true },
      2,
    );

    vi.spyOn(api, 'fetchAddresses').mockResolvedValue([
      {
        id: 'addr-1',
        label: 'Home',
        lat: 13.045,
        lng: 80.236,
        landmarkText: 'Near Temple Arch',
        fullText: '12 Main St',
        isDefault: true,
        createdAt: '2026-11-29T00:00:00Z',
      },
    ]);

    vi.spyOn(api, 'quoteOrder').mockResolvedValue({
      vendorId: 'v-1',
      vendorName: 'Annapoorna Mess',
      hotelOpen: true,
      withinRadius: true,
      distanceKm: 1.4,
      maxRadiusKm: 7.0,
      minOrderAmountPaise: 10000,
      minOrderMet: true,
      subtotalPaise: 24000,
      deliveryFeePaise: 2000,
      totalPaise: 26000,
      hasChanges: false,
      items: [
        {
          menuItemId: 'm-1',
          name: 'Ghee Roast',
          currentPricePaise: 12000,
          quantity: 2,
          lineTotalPaise: 24000,
          available: true,
          priceChanged: false,
          isVeg: true,
          imageThumbUrl: null,
        },
      ],
    });

    const placeSpy = vi.spyOn(api, 'placeOrder').mockResolvedValue({
      id: 'ord-1',
      orderNumber: 'NB-1001',
      customerId: 'cust-1',
      vendorId: 'v-1',
      vendorName: 'Annapoorna Mess',
      deliveryAddress: {
        label: 'Home',
        lat: 13.045,
        lng: 80.236,
        landmarkText: 'Near Temple Arch',
        fullText: '12 Main St',
      },
      status: 'PLACED',
      paymentMethod: 'COD',
      paymentStatus: 'PENDING',
      subtotalPaise: 24000,
      deliveryFeePaise: 2000,
      totalPaise: 26000,
      deliveryCode: '4829',
      placedAt: '2026-11-29T09:00:00Z',
      acceptedAt: null,
      readyAt: null,
      pickedUpAt: null,
      deliveredAt: null,
      cancelledReason: null,
      etaMinutes: 30,
      deliveryCodeLocked: false,
      assignedRider: null,
      currentLocation: null,
      items: [
        {
          id: 'oi-1',
          menuItemId: 'm-1',
          nameSnapshot: 'Ghee Roast',
          unitPricePaiseSnapshot: 12000,
          quantity: 2,
          lineTotalPaise: 24000,
        },
      ],
      history: [{ fromStatus: null, toStatus: 'PLACED', changedAt: '2026-11-29T09:00:00Z', note: 'Order placed' }],
    });

    render(
      <QueryClientProvider client={makeQueryClient()}>
        <MemoryRouter>
          <CheckoutPage />
        </MemoryRouter>
      </QueryClientProvider>,
    );

    await waitFor(() => {
      expect(screen.getByText('₹260')).toBeInTheDocument();
    });

    fireEvent.click(screen.getByRole('button', { name: /Place Order/i }));

    await waitFor(() => {
      expect(placeSpy).toHaveBeenCalledTimes(1);
      expect(screen.getByText(/Order Placed!/i)).toBeInTheDocument();
      expect(screen.getByTestId('delivery-code')).toHaveTextContent('4829');
      expect(screen.getByText(/NB-1001/)).toBeInTheDocument();
      expect(useCartStore.getState().items).toHaveLength(0);
    });
  });

  it('supports 1-tap Reorder on OrdersPage', async () => {
    setCustomerSession();
    vi.spyOn(api, 'fetchOrders').mockResolvedValue([
      {
        id: 'ord-9',
        orderNumber: 'NB-1009',
        customerId: 'cust-1',
        vendorId: 'v-1',
        vendorName: 'Annapoorna Mess',
        deliveryAddress: {
          label: 'Home',
          lat: 13.045,
          lng: 80.236,
          landmarkText: 'Near Temple',
          fullText: null,
        },
        status: 'DELIVERED',
        paymentMethod: 'COD',
        paymentStatus: 'PAID',
        subtotalPaise: 12000,
        deliveryFeePaise: 2000,
        totalPaise: 14000,
        deliveryCode: '1234',
        placedAt: '2026-11-28T09:00:00Z',
        acceptedAt: null,
        readyAt: null,
        pickedUpAt: null,
        deliveredAt: null,
        cancelledReason: null,
        etaMinutes: 0,
        deliveryCodeLocked: false,
        assignedRider: null,
        currentLocation: null,
        items: [
          {
            id: 'oi-9',
            menuItemId: 'm-1',
            nameSnapshot: 'Ghee Roast',
            unitPricePaiseSnapshot: 12000,
            quantity: 1,
            lineTotalPaise: 12000,
          },
        ],
        history: [],
      },
    ]);

    vi.spyOn(api, 'reorderPreview').mockResolvedValue({
      vendorId: 'v-1',
      vendorName: 'Annapoorna Mess',
      hotelOpen: true,
      withinRadius: true,
      distanceKm: 1.0,
      maxRadiusKm: 7.0,
      minOrderAmountPaise: 10000,
      minOrderMet: true,
      subtotalPaise: 12500,
      deliveryFeePaise: 2000,
      totalPaise: 14500,
      hasChanges: true,
      items: [
        {
          menuItemId: 'm-1',
          name: 'Ghee Roast',
          currentPricePaise: 12500,
          quantity: 1,
          lineTotalPaise: 12500,
          available: true,
          priceChanged: true,
          isVeg: true,
          imageThumbUrl: null,
        },
      ],
    });

    render(
      <QueryClientProvider client={makeQueryClient()}>
        <MemoryRouter initialEntries={['/orders']}>
          <Routes>
            <Route path="/orders" element={<OrdersPage />} />
            <Route path="/cart" element={<div>Cart Destination</div>} />
          </Routes>
          <ToastViewport />
        </MemoryRouter>
      </QueryClientProvider>,
    );

    await waitFor(() => {
      expect(screen.getByText(/NB-1009/)).toBeInTheDocument();
    });

    fireEvent.click(screen.getByRole('button', { name: /Reorder/i }));

    await waitFor(() => {
      expect(screen.getByText('Cart Destination')).toBeInTheDocument();
      expect(useCartStore.getState().items[0].pricePaise).toBe(12500);
    });
  });
});
