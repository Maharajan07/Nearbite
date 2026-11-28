import { beforeEach, describe, expect, it } from 'vitest';
import { AUTH_STORAGE_KEY, useAuthStore } from './authStore';

describe('authStore', () => {
  beforeEach(() => {
    localStorage.clear();
    useAuthStore.getState().clearSession();
  });

  it('persists refreshToken without persisting accessToken and restores on reload', () => {
    useAuthStore.getState().setSession({
      accessToken: 'jwt-secret-in-memory',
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

    expect(useAuthStore.getState().accessToken).toBe('jwt-secret-in-memory');
    const stored = localStorage.getItem(AUTH_STORAGE_KEY);
    expect(stored).toContain('ref-xyz');
    expect(stored).not.toContain('jwt-secret-in-memory');

    // Simulate reload hydration from storage
    useAuthStore.getState().hydrateFromStorage();
    expect(useAuthStore.getState().accessToken).toBeNull();
    expect(useAuthStore.getState().refreshToken).toBe('ref-xyz');
    expect(useAuthStore.getState().isRestoring).toBe(true);

    useAuthStore.getState().clearSession();
    expect(useAuthStore.getState().user).toBeNull();
    expect(localStorage.getItem(AUTH_STORAGE_KEY)).toBeNull();
  });
});
