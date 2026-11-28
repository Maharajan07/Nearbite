import { render, screen } from '@testing-library/react';
import { MemoryRouter, Route, Routes } from 'react-router-dom';
import { beforeEach, describe, expect, it } from 'vitest';
import { setAppLanguage } from '@/i18n';
import { useAuthStore, type UserProfile } from '@/stores/authStore';
import { CustomerRouteGuard, RequireAuth } from './RequireAuth';

function makeUser(overrides: Partial<UserProfile> = {}): UserProfile {
  return {
    id: 'u-1',
    phone: '+919876543210',
    name: 'Test User',
    role: 'CUSTOMER',
    language: 'en',
    active: true,
    vendorId: null,
    vendorStatus: null,
    deliveryPartnerId: null,
    deliveryPartnerStatus: null,
    ...overrides,
  };
}

describe('RequireAuth & CustomerRouteGuard', () => {
  beforeEach(() => {
    localStorage.clear();
    localStorage.setItem('nearbite.language', 'en');
    setAppLanguage('en');
    useAuthStore.getState().clearSession();
  });

  it('redirects guests to /login with next parameter', () => {
    render(
      <MemoryRouter initialEntries={['/orders']}>
        <Routes>
          <Route
            path="/orders"
            element={
              <RequireAuth allowedRoles={['CUSTOMER']}>
                <div>Secret Orders</div>
              </RequireAuth>
            }
          />
          <Route path="/login" element={<div>Login Page</div>} />
        </Routes>
      </MemoryRouter>,
    );

    expect(screen.getByText('Login Page')).toBeInTheDocument();
  });

  it('shows normal Page not found screen for wrong role', () => {
    useAuthStore.getState().setSession({
      accessToken: 'jwt',
      refreshToken: 'ref',
      user: makeUser({ role: 'CUSTOMER' }),
    });

    render(
      <MemoryRouter initialEntries={['/admin']}>
        <Routes>
          <Route
            path="/admin"
            element={
              <RequireAuth allowedRoles={['ADMIN']}>
                <div>Admin Console</div>
              </RequireAuth>
            }
          />
        </Routes>
      </MemoryRouter>,
    );

    expect(screen.getByText('Page not found')).toBeInTheDocument();
    expect(screen.queryByText(/Role Access Required/i)).not.toBeInTheDocument();
  });

  it('redirects ADMIN opening customer routes to /admin', () => {
    useAuthStore.getState().setSession({
      accessToken: 'jwt',
      refreshToken: 'ref',
      user: makeUser({ role: 'ADMIN' }),
    });

    render(
      <MemoryRouter initialEntries={['/cart']}>
        <Routes>
          <Route
            path="/cart"
            element={
              <CustomerRouteGuard>
                <div>Customer Cart</div>
              </CustomerRouteGuard>
            }
          />
          <Route path="/admin" element={<div>Admin Home</div>} />
        </Routes>
      </MemoryRouter>,
    );

    expect(screen.getByText('Admin Home')).toBeInTheDocument();
    expect(screen.queryByText('Customer Cart')).not.toBeInTheDocument();
  });

  it('shows friendly pending screen for PENDING hotel owner', () => {
    useAuthStore.getState().setSession({
      accessToken: 'jwt',
      refreshToken: 'ref',
      user: makeUser({
        role: 'HOTEL_OWNER',
        vendorId: 'v-1',
        vendorStatus: 'PENDING',
      }),
    });

    render(
      <MemoryRouter initialEntries={['/hotel']}>
        <RequireAuth allowedRoles={['HOTEL_OWNER']}>
          <div>Hotel Board</div>
        </RequireAuth>
      </MemoryRouter>,
    );

    expect(screen.getByText('Account Pending Admin Approval')).toBeInTheDocument();
    expect(screen.queryByText('Hotel Board')).not.toBeInTheDocument();
  });

  it('shows session restore skeleton while restoring', () => {
    useAuthStore.setState({ isRestoring: true });

    render(
      <MemoryRouter initialEntries={['/orders']}>
        <RequireAuth allowedRoles={['CUSTOMER']}>
          <div>Orders</div>
        </RequireAuth>
      </MemoryRouter>,
    );

    expect(screen.getByLabelText('Restoring session')).toBeInTheDocument();
  });
});
