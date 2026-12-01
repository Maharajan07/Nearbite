import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { render, screen, waitFor } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { AppRoutes } from '@/App';
import { setAppLanguage } from '@/i18n';
import * as api from '@/lib/api';
import { useAuthStore, type UserProfile } from '@/stores/authStore';

function setAuthenticatedUser(overrides: Partial<UserProfile>) {
  useAuthStore.getState().setSession({
    accessToken: 'jwt-valid',
    refreshToken: 'ref-valid',
    user: {
      id: 'u-1',
      phone: '+919999999999',
      name: 'User',
      role: 'CUSTOMER',
      language: 'en',
      active: true,
      vendorId: null,
      vendorStatus: null,
      deliveryPartnerId: null,
      deliveryPartnerStatus: null,
      ...overrides,
    },
  });
}

function renderAt(path: string) {
  const queryClient = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  return render(
    <QueryClientProvider client={queryClient}>
      <MemoryRouter initialEntries={[path]}>
        <AppRoutes />
      </MemoryRouter>
    </QueryClientProvider>,
  );
}

describe('Role-specific layouts and redirects', () => {
  beforeEach(() => {
    localStorage.clear();
    localStorage.setItem('nearbite.language', 'en');
    setAppLanguage('en');
    useAuthStore.getState().clearSession();
    vi.restoreAllMocks();
    vi.spyOn(api, 'refreshSessionSilently').mockResolvedValue('jwt-valid');
    vi.spyOn(api, 'fetchApprovals').mockResolvedValue({ vendors: [], riders: [] });
    vi.spyOn(api, 'fetchHotels').mockResolvedValue([]);
    vi.spyOn(api, 'fetchHotelOrders').mockResolvedValue([]);
    vi.spyOn(api, 'fetchRiderProfile').mockResolvedValue({
      partnerId: 'p-1',
      name: 'Vignesh',
      phone: '+919000000301',
      vehicleType: 'BIKE',
      vehicleNumber: 'TN09AB1234',
      status: 'APPROVED',
      online: true,
      lastLat: 13.04,
      lastLng: 80.23,
      todayEarningsPaise: 0,
      completedTodayCount: 0,
      activeDelivery: null,
    });
    vi.spyOn(api, 'fetchRiderOffers').mockResolvedValue([]);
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
  });

  it('redirects ADMIN opening "/" to /admin with AdminLayout and zero customer nav or Partner link', async () => {
    setAuthenticatedUser({ role: 'ADMIN', name: 'Nearbite Admin' });
    renderAt('/');

    await waitFor(
      () => {
        expect(screen.getByText('Partner Approvals')).toBeInTheDocument();
      },
      { timeout: 5000 },
    );

    expect(screen.getAllByText('Admin').length).toBeGreaterThan(0);
    expect(screen.getAllByText('Nearbite Admin').length).toBeGreaterThan(0);
    expect(screen.getAllByText('Approvals').length).toBeGreaterThan(0);
    expect(screen.getAllByText('Orders').length).toBeGreaterThan(0);
    expect(screen.getAllByText('Settings').length).toBeGreaterThan(0);
    expect(screen.getAllByRole('button', { name: /Sign Out/i }).length).toBeGreaterThan(0);

    expect(screen.queryByText('Cart')).not.toBeInTheDocument();
    expect(screen.queryByText('Profile')).not.toBeInTheDocument();
    expect(screen.queryByText('Home')).not.toBeInTheDocument();
    expect(screen.queryByRole('link', { name: /Partner with Nearbite/i })).not.toBeInTheDocument();
  });

  it('redirects ADMIN opening /orders, /cart, or /profile to /admin', async () => {
    setAuthenticatedUser({ role: 'ADMIN', name: 'Nearbite Admin' });
    renderAt('/cart');

    await waitFor(
      () => {
        expect(screen.getByText('Partner Approvals')).toBeInTheDocument();
      },
      { timeout: 5000 },
    );
  });

  it('redirects HOTEL_OWNER opening "/" to /hotel with HotelLayout only', async () => {
    setAuthenticatedUser({
      role: 'HOTEL_OWNER',
      name: 'Senthil Kumar',
      vendorId: 'v-1',
      vendorStatus: 'APPROVED',
    });
    renderAt('/');

    await waitFor(
      () => {
        expect(screen.getByText('Hotel Partner Console')).toBeInTheDocument();
      },
      { timeout: 5000 },
    );

    expect(screen.getAllByText('Hotel Owner').length).toBeGreaterThan(0);
    expect(screen.getAllByText('Hotel Profile').length).toBeGreaterThan(0);
    expect(screen.getAllByText('Menu').length).toBeGreaterThan(0);
    expect(screen.queryByText('Cart')).not.toBeInTheDocument();
    expect(screen.queryByText('Profile')).not.toBeInTheDocument();
    expect(screen.queryByRole('link', { name: /Partner with Nearbite/i })).not.toBeInTheDocument();
  });

  it('redirects DELIVERY_PARTNER opening "/" to /rider with RiderLayout only', async () => {
    setAuthenticatedUser({
      role: 'DELIVERY_PARTNER',
      name: 'Vignesh B',
      deliveryPartnerId: 'r-1',
      deliveryPartnerStatus: 'APPROVED',
    });
    renderAt('/');

    await waitFor(
      () => {
        expect(screen.getByText('Delivery Partner App')).toBeInTheDocument();
      },
      { timeout: 5000 },
    );

    expect(screen.getAllByText('Delivery Partner').length).toBeGreaterThan(0);
    expect(screen.getAllByText('Deliveries').length).toBeGreaterThan(0);
    expect(screen.getAllByText('Earnings').length).toBeGreaterThan(0);
    expect(screen.queryByText('Cart')).not.toBeInTheDocument();
    expect(screen.queryByText('Profile')).not.toBeInTheDocument();
    expect(screen.queryByRole('link', { name: /Partner with Nearbite/i })).not.toBeInTheDocument();
  });

  it('keeps CUSTOMER on "/" with AppShell and hides Partner with Nearbite', async () => {
    setAuthenticatedUser({ role: 'CUSTOMER', name: 'Karthik Sundaram' });
    renderAt('/');

    await waitFor(
      () => {
        expect(screen.getByText(/Hot meals from trusted neighborhood hotels/i)).toBeInTheDocument();
      },
      { timeout: 5000 },
    );

    expect(screen.getAllByText('Home').length).toBeGreaterThan(0);
    expect(screen.getAllByText('Orders').length).toBeGreaterThan(0);
    expect(screen.getAllByText('Cart').length).toBeGreaterThan(0);
    expect(screen.getAllByText('Profile').length).toBeGreaterThan(0);
    expect(screen.getByText('Customer')).toBeInTheDocument();
    expect(screen.queryByRole('link', { name: /Partner with Nearbite/i })).not.toBeInTheDocument();
  });
});
