import { render, screen } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import { beforeEach, describe, expect, it } from 'vitest';
import { setAppLanguage } from '@/i18n';
import { useAuthStore, type UserProfile } from '@/stores/authStore';
import { AppShell } from './AppShell';

function makeCustomer(): UserProfile {
  return {
    id: 'u-1',
    phone: '+919876543210',
    name: 'Karthik',
    role: 'CUSTOMER',
    language: 'en',
    active: true,
    vendorId: null,
    vendorStatus: null,
    deliveryPartnerId: null,
    deliveryPartnerStatus: null,
  };
}

describe('AppShell customer & guest layout', () => {
  beforeEach(() => {
    localStorage.clear();
    localStorage.setItem('nearbite.language', 'en');
    setAppLanguage('en');
    useAuthStore.getState().clearSession();
  });

  it('shows customer links and Partner with Nearbite footer link for guests', () => {
    render(
      <MemoryRouter>
        <AppShell>
          <div>Content</div>
        </AppShell>
      </MemoryRouter>,
    );

    expect(screen.getAllByText('Home').length).toBeGreaterThan(0);
    expect(screen.getAllByText('Orders').length).toBeGreaterThan(0);
    expect(screen.getAllByText('Cart').length).toBeGreaterThan(0);
    expect(screen.getAllByText('Profile').length).toBeGreaterThan(0);
    expect(screen.getByRole('link', { name: /Partner with Nearbite/i })).toHaveAttribute('href', '/partner');

    expect(screen.queryByText(/Hotel/i)).not.toBeInTheDocument();
    expect(screen.queryByText(/Delivery/i)).not.toBeInTheDocument();
    expect(screen.queryByText(/Admin/i)).not.toBeInTheDocument();
  });

  it('shows customer nav, role label + name, and hides Partner with Nearbite for logged-in CUSTOMER', () => {
    useAuthStore.getState().setSession({
      accessToken: 'jwt',
      refreshToken: 'ref',
      user: makeCustomer(),
    });

    render(
      <MemoryRouter>
        <AppShell>
          <div>Content</div>
        </AppShell>
      </MemoryRouter>,
    );

    expect(screen.getAllByText('Orders').length).toBeGreaterThan(0);
    expect(screen.getByText('Customer')).toBeInTheDocument();
    expect(screen.getByText('Karthik')).toBeInTheDocument();
    expect(screen.queryByRole('link', { name: /Partner with Nearbite/i })).not.toBeInTheDocument();
    expect(screen.queryByText(/Hotel Dashboard/i)).not.toBeInTheDocument();
    expect(screen.queryByText(/Delivery App/i)).not.toBeInTheDocument();
    expect(screen.queryByText(/Admin/i)).not.toBeInTheDocument();
  });
});
