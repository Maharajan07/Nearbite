import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import { MemoryRouter, Route, Routes } from 'react-router-dom';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { setAppLanguage } from '@/i18n';
import * as api from '@/lib/api';
import { useAuthStore, type UserRole } from '@/stores/authStore';
import LoginPage from './LoginPage';

function makeAuthResponse(role: UserRole) {
  return {
    accessToken: 'jwt-123',
    refreshToken: 'ref-456',
    expiresInSeconds: 900,
    user: {
      id: 'u-1',
      phone: '+919876543210',
      name: 'User',
      role,
      language: 'en' as const,
      active: true,
      vendorId: role === 'HOTEL_OWNER' ? 'v-1' : null,
      vendorStatus: role === 'HOTEL_OWNER' ? ('APPROVED' as const) : null,
      deliveryPartnerId: role === 'DELIVERY_PARTNER' ? 'r-1' : null,
      deliveryPartnerStatus: role === 'DELIVERY_PARTNER' ? ('APPROVED' as const) : null,
    },
  };
}

describe('LoginPage', () => {
  beforeEach(() => {
    localStorage.setItem('nearbite.language', 'en');
    setAppLanguage('en');
    useAuthStore.getState().clearSession();
    vi.restoreAllMocks();
  });

  it('has no role selector or partner fields and returns guest to original next path after login', async () => {
    vi.spyOn(api, 'requestOtp').mockResolvedValue({ message: 'OTP sent', expiresInSeconds: 300 });
    vi.spyOn(api, 'verifyOtp').mockResolvedValue(makeAuthResponse('CUSTOMER'));

    render(
      <MemoryRouter initialEntries={['/login?next=%2Forders']}>
        <Routes>
          <Route path="/login" element={<LoginPage />} />
          <Route path="/orders" element={<div>Orders Destination</div>} />
        </Routes>
      </MemoryRouter>,
    );

    expect(screen.queryByText(/Hotel Owner/i)).not.toBeInTheDocument();
    expect(screen.queryByText(/Delivery Partner/i)).not.toBeInTheDocument();

    fireEvent.change(screen.getByLabelText(/Mobile Number/i), { target: { value: '9876543210' } });
    fireEvent.click(screen.getByRole('button', { name: /Send 6-Digit OTP/i }));

    await waitFor(() => {
      expect(screen.getByLabelText(/Enter 6-digit OTP/i)).toBeInTheDocument();
    });

    fireEvent.change(screen.getByLabelText(/Enter 6-digit OTP/i), { target: { value: '123456' } });
    fireEvent.click(screen.getByRole('button', { name: /Verify & Sign In/i }));

    await waitFor(() => {
      expect(screen.getByText('Orders Destination')).toBeInTheDocument();
    });
  });

  it('redirects by role when no next param is present', async () => {
    vi.spyOn(api, 'requestOtp').mockResolvedValue({ message: 'OTP sent', expiresInSeconds: 300 });
    vi.spyOn(api, 'verifyOtp').mockResolvedValue(makeAuthResponse('ADMIN'));

    render(
      <MemoryRouter initialEntries={['/login']}>
        <Routes>
          <Route path="/login" element={<LoginPage />} />
          <Route path="/admin" element={<div>Admin Destination</div>} />
        </Routes>
      </MemoryRouter>,
    );

    fireEvent.change(screen.getByLabelText(/Mobile Number/i), { target: { value: '9999999999' } });
    fireEvent.click(screen.getByRole('button', { name: /Send 6-Digit OTP/i }));

    await waitFor(() => {
      expect(screen.getByLabelText(/Enter 6-digit OTP/i)).toBeInTheDocument();
    });

    fireEvent.change(screen.getByLabelText(/Enter 6-digit OTP/i), { target: { value: '654321' } });
    fireEvent.click(screen.getByRole('button', { name: /Verify & Sign In/i }));

    await waitFor(() => {
      expect(screen.getByText('Admin Destination')).toBeInTheDocument();
    });
  });
});
