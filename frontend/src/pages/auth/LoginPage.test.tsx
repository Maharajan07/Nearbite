import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import * as api from '@/lib/api';
import { setAppLanguage } from '@/i18n';
import { useAuthStore } from '@/stores/authStore';
import LoginPage from './LoginPage';

describe('LoginPage', () => {
  beforeEach(() => {
    setAppLanguage('en');
    useAuthStore.getState().clearSession();
    vi.restoreAllMocks();
  });

  it('requests OTP and transitions to 6-digit verification step', async () => {
    const reqSpy = vi.spyOn(api, 'requestOtp').mockResolvedValue({
      message: 'OTP sent',
      expiresInSeconds: 300,
    });

    render(
      <MemoryRouter>
        <LoginPage />
      </MemoryRouter>,
    );

    const phoneInput = screen.getByLabelText(/Mobile Number/i);
    fireEvent.change(phoneInput, { target: { value: '9876543210' } });
    fireEvent.click(screen.getByRole('button', { name: /Send 6-Digit OTP/i }));

    await waitFor(() => {
      expect(reqSpy).toHaveBeenCalledWith('9876543210');
      expect(screen.getByLabelText(/Enter 6-digit OTP/i)).toBeInTheDocument();
    });
  });
});
