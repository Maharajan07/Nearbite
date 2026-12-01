import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { act, render, screen, waitFor } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { AppRoutes } from './App';
import { setAppLanguage } from './i18n';
import * as api from './lib/api';
import { AUTH_STORAGE_KEY, useAuthStore } from './stores/authStore';

describe('Persistent session silent restore on startup', () => {
  beforeEach(() => {
    localStorage.clear();
    localStorage.setItem('nearbite.language', 'en');
    setAppLanguage('en');
    useAuthStore.getState().clearSession();
    vi.restoreAllMocks();
  });

  it('shows skeleton while restoring and completes silent refresh without OTP prompt', async () => {
    localStorage.setItem(
      AUTH_STORAGE_KEY,
      JSON.stringify({
        refreshToken: 'saved-refresh-token',
        user: {
          id: 'u-1',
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
      }),
    );
    useAuthStore.getState().hydrateFromStorage();

    let resolveRefresh!: (value: string | null) => void;
    vi.spyOn(api, 'fetchOrders').mockResolvedValue([]);
    const refreshSpy = vi.spyOn(api, 'refreshSessionSilently').mockImplementation(
      () =>
        new Promise((resolve) => {
          resolveRefresh = resolve;
        }),
    );

    const queryClient = new QueryClient({ defaultOptions: { queries: { retry: false } } });
    render(
      <QueryClientProvider client={queryClient}>
        <MemoryRouter initialEntries={['/orders']}>
          <AppRoutes />
        </MemoryRouter>
      </QueryClientProvider>,
    );

    // Must show skeleton instead of login screen while restoring
    expect(screen.getByLabelText('Restoring session')).toBeInTheDocument();
    expect(screen.queryByText(/Sign in with your phone/i)).not.toBeInTheDocument();
    expect(refreshSpy).toHaveBeenCalledTimes(1);

    // Complete silent refresh inside act()
    await act(async () => {
      useAuthStore.getState().setSession({
        accessToken: 'fresh-jwt',
        refreshToken: 'rotated-refresh',
        user: {
          id: 'u-1',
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
      resolveRefresh('fresh-jwt');
    });

    await waitFor(
      () => {
        expect(screen.getByText('Your Orders')).toBeInTheDocument();
      },
      { timeout: 5000 },
    );
  });
});
