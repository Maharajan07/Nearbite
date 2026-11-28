import { beforeEach, describe, expect, it } from 'vitest';
import { useAuthStore } from './authStore';

describe('authStore', () => {
  beforeEach(() => {
    localStorage.clear();
    useAuthStore.getState().clearSession();
  });

  it('persists session and clears cleanly on logout', () => {
    useAuthStore.getState().setSession({
      accessToken: 'jwt-abc',
      refreshToken: 'ref-xyz',
      user: {
        id: 'u1',
        phone: '+919876543210',
        name: 'Karthik',
        role: 'CUSTOMER',
        language: 'ta',
        active: true,
        vendorId: null,
        vendorStatus: null,
        deliveryPartnerId: null,
        deliveryPartnerStatus: null,
      },
    });

    expect(useAuthStore.getState().accessToken).toBe('jwt-abc');
    expect(localStorage.getItem('nearbite.auth')).toContain('ref-xyz');

    useAuthStore.getState().clearSession();
    expect(useAuthStore.getState().user).toBeNull();
    expect(localStorage.getItem('nearbite.auth')).toBeNull();
  });
});
