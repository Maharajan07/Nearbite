import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import { MemoryRouter, Route, Routes } from 'react-router-dom';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { setAppLanguage } from '@/i18n';
import * as api from '@/lib/api';
import { useAuthStore } from '@/stores/authStore';
import PartnerAuthPage from './PartnerAuthPage';

describe('PartnerAuthPage', () => {
  beforeEach(() => {
    localStorage.setItem('nearbite.language', 'en');
    setAppLanguage('en');
    useAuthStore.getState().clearSession();
    vi.restoreAllMocks();
  });

  it('redirects hotel owner to /hotel after OTP verification', async () => {
    vi.spyOn(api, 'requestOtp').mockResolvedValue({ message: 'OTP sent', expiresInSeconds: 300 });
    vi.spyOn(api, 'verifyOtp').mockResolvedValue({
      accessToken: 'jwt-h',
      refreshToken: 'ref-h',
      expiresInSeconds: 900,
      user: {
        id: 'u-h',
        phone: '+919000000201',
        name: 'Senthil',
        role: 'HOTEL_OWNER',
        language: 'en',
        active: true,
        vendorId: 'v-1',
        vendorStatus: 'APPROVED',
        deliveryPartnerId: null,
        deliveryPartnerStatus: null,
      },
    });

    render(
      <MemoryRouter initialEntries={['/partner']}>
        <Routes>
          <Route path="/partner" element={<PartnerAuthPage />} />
          <Route path="/hotel" element={<div>Hotel Console</div>} />
        </Routes>
      </MemoryRouter>,
    );

    fireEvent.change(screen.getByLabelText(/Mobile Number/i), { target: { value: '9000000201' } });
    fireEvent.click(screen.getByRole('button', { name: /Send 6-Digit OTP/i }));

    await waitFor(() => {
      expect(screen.getByLabelText(/Enter 6-digit OTP/i)).toBeInTheDocument();
    });

    fireEvent.change(screen.getByLabelText(/Enter 6-digit OTP/i), { target: { value: '123456' } });
    fireEvent.click(screen.getByRole('button', { name: /Verify & Sign In/i }));

    await waitFor(() => {
      expect(screen.getByText('Hotel Console')).toBeInTheDocument();
    });
  });
});
