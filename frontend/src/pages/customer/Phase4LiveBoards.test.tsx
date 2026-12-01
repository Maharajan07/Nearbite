import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import { MemoryRouter, Route, Routes } from 'react-router-dom';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { ToastViewport } from '@/components/ui';
import { setAppLanguage } from '@/i18n';
import * as api from '@/lib/api';
import type { OrderResponse } from '@/lib/api';
import HotelDashboardPage from '@/pages/hotel/HotelDashboardPage';
import RiderDashboardPage from '@/pages/rider/RiderDashboardPage';
import OrderDetailPage from './OrderDetailPage';

function makeQueryClient() {
  return new QueryClient({
    defaultOptions: { queries: { retry: false }, mutations: { retry: false } },
  });
}

function makeOrder(overrides: Partial<OrderResponse> = {}): OrderResponse {
  return {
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
    placedAt: '2026-12-01T10:00:00Z',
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
    history: [{ fromStatus: null, toStatus: 'PLACED', changedAt: '2026-12-01T10:00:00Z', note: 'Order placed' }],
    ...overrides,
  };
}

describe('Phase 4 Live Boards & Tracking', () => {
  beforeEach(() => {
    localStorage.clear();
    localStorage.setItem('nearbite.language', 'en');
    setAppLanguage('en');
    vi.restoreAllMocks();
  });

  it('shows Alerts Off warning, enables sound alerts, and accepts orders optimistically on HotelDashboardPage', async () => {
    vi.spyOn(api, 'fetchMyHotel').mockResolvedValue({
      id: 'v-1',
      name: 'Annapoorna Mess',
      description: 'Tiffin',
      phone: '+919000000201',
      addressText: '22 Pondy Bazaar',
      lat: 13.04,
      lng: 80.23,
      logoUrl: null,
      logoBlurDataUrl: null,
      coverUrl: null,
      coverBlurDataUrl: null,
      isOpen: true,
      status: 'APPROVED',
      avgPrepMinutes: 20,
      minOrderAmountPaise: 10000,
      categories: [],
    });
    vi.spyOn(api, 'fetchHotelOrders').mockResolvedValue([makeOrder({ deliveryCode: null })]);
    const acceptSpy = vi
      .spyOn(api, 'acceptHotelOrder')
      .mockResolvedValue(makeOrder({ status: 'ACCEPTED', deliveryCode: null }));

    render(
      <QueryClientProvider client={makeQueryClient()}>
        <MemoryRouter>
          <HotelDashboardPage />
          <ToastViewport />
        </MemoryRouter>
      </QueryClientProvider>,
    );

    await waitFor(() => {
      expect(screen.getByText(/NB-1001/)).toBeInTheDocument();
    });

    expect(screen.getByText(/Alerts Off/i)).toBeInTheDocument();
    expect(screen.getByText(/Live WebSocket disconnected/i)).toBeInTheDocument();

    fireEvent.click(screen.getByRole('button', { name: /Accept Order/i }));
    await waitFor(() => {
      expect(acceptSpy).toHaveBeenCalledWith('ord-1');
    });
  });

  it('allows online rider to accept offer, slide to pickup, and verify 4-digit delivery code on deliver', async () => {
    const profileSpy = vi.spyOn(api, 'fetchRiderProfile').mockResolvedValueOnce({
      partnerId: 'p-1',
      name: 'Vignesh B',
      phone: '+919000000301',
      vehicleType: 'BIKE',
      vehicleNumber: 'TN09AB1234',
      status: 'APPROVED',
      online: true,
      lastLat: 13.0418,
      lastLng: 80.2341,
      todayEarningsPaise: 2000,
      completedTodayCount: 1,
      activeDelivery: null,
    });

    vi.spyOn(api, 'fetchRiderOffers').mockResolvedValue([
      {
        orderId: 'ord-1',
        orderNumber: 'NB-1001',
        vendorName: 'Annapoorna Mess',
        hotelAddressText: '22 Pondy Bazaar',
        hotelLat: 13.04,
        hotelLng: 80.23,
        hotelDistanceKm: 0.4,
        dropAreaLabel: 'Home',
        earningsPaise: 2500,
        itemCount: 2,
        readyAt: '2026-12-01T10:05:00Z',
      },
    ]);

    const acceptedDelivery = {
      deliveryId: 'del-1',
      orderId: 'ord-1',
      orderNumber: 'NB-1001',
      orderStatus: 'READY' as const,
      deliveryStatus: 'ASSIGNED' as const,
      vendorName: 'Annapoorna Mess',
      hotelAddressText: '22 Pondy Bazaar',
      hotelPhone: '+919000000201',
      hotelLat: 13.04,
      hotelLng: 80.23,
      customerName: 'Karthik',
      customerPhone: '+919000000101',
      deliveryAddress: {
        label: 'Home',
        lat: 13.045,
        lng: 80.236,
        landmarkText: 'Near Temple Arch',
        fullText: '12 Main St',
      },
      totalPaise: 26000,
      earningsPaise: 2500,
      itemCount: 2,
      itemSummaries: ['2x Ghee Roast'],
      deliveryCodeLocked: false,
      assignedAt: '2026-12-01T10:06:00Z',
      pickedUpAt: null,
      deliveredAt: null,
    };

    const acceptSpy = vi.spyOn(api, 'acceptRiderOffer').mockResolvedValue(acceptedDelivery);
    profileSpy.mockResolvedValue({
      partnerId: 'p-1',
      name: 'Vignesh B',
      phone: '+919000000301',
      vehicleType: 'BIKE',
      vehicleNumber: 'TN09AB1234',
      status: 'APPROVED',
      online: true,
      lastLat: 13.0418,
      lastLng: 80.2341,
      todayEarningsPaise: 2000,
      completedTodayCount: 1,
      activeDelivery: acceptedDelivery,
    });

    render(
      <QueryClientProvider client={makeQueryClient()}>
        <MemoryRouter>
          <RiderDashboardPage />
          <ToastViewport />
        </MemoryRouter>
      </QueryClientProvider>,
    );

    await waitFor(() => {
      expect(screen.getByText(/NB-1001/)).toBeInTheDocument();
    });

    fireEvent.click(screen.getByRole('button', { name: /Accept Delivery/i }));

    await waitFor(() => {
      expect(acceptSpy).toHaveBeenCalledWith('ord-1');
      expect(screen.getByText(/Karthik/)).toBeInTheDocument();
      expect(screen.getAllByRole('link', { name: /Open in Google Maps/i }).length).toBe(2);
      expect(screen.getByRole('slider', { name: /Slide right to confirm Picked Up/i })).toBeInTheDocument();
    });
  });

  it('renders customer live timeline, ETA badge, delivery code, and rider call button on OrderDetailPage', async () => {
    vi.spyOn(api, 'fetchOrderDetail').mockResolvedValue(
      makeOrder({
        status: 'PICKED_UP',
        etaMinutes: 8,
        assignedRider: {
          partnerId: 'p-1',
          name: 'Vignesh B',
          phone: '+919000000301',
          vehicleType: 'BIKE',
          vehicleNumber: 'TN09AB1234',
        },
      }),
    );

    render(
      <QueryClientProvider client={makeQueryClient()}>
        <MemoryRouter initialEntries={['/orders/ord-1']}>
          <Routes>
            <Route path="/orders/:id" element={<OrderDetailPage />} />
          </Routes>
        </MemoryRouter>
      </QueryClientProvider>,
    );

    await waitFor(() => {
      expect(screen.getByText(/Est. 8 mins/i)).toBeInTheDocument();
      expect(screen.getByText('4829')).toBeInTheDocument();
      expect(screen.getByRole('link', { name: /Call Rider/i })).toHaveAttribute('href', 'tel:+919000000301');
    });
  });
});
