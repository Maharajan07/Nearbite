import { create } from 'zustand';

export type UserRole = 'CUSTOMER' | 'HOTEL_OWNER' | 'DELIVERY_PARTNER' | 'ADMIN';
export type ApprovalStatus = 'PENDING' | 'APPROVED' | 'SUSPENDED';

export interface UserProfile {
  id: string;
  phone: string;
  name: string;
  role: UserRole;
  language: 'ta' | 'en';
  active: boolean;
  vendorId: string | null;
  vendorStatus: ApprovalStatus | null;
  deliveryPartnerId: string | null;
  deliveryPartnerStatus: ApprovalStatus | null;
}

interface PersistedSession {
  refreshToken: string;
  user: UserProfile | null;
}

interface AuthState {
  accessToken: string | null;
  refreshToken: string | null;
  user: UserProfile | null;
  isRestoring: boolean;
  setSession: (payload: {
    accessToken: string;
    refreshToken: string;
    user: UserProfile;
  }) => void;
  setUser: (user: UserProfile) => void;
  setRestoring: (restoring: boolean) => void;
  clearSession: () => void;
  hydrateFromStorage: () => void;
}

export const AUTH_STORAGE_KEY = 'nearbite.auth';

function readPersistedSession(): PersistedSession | null {
  try {
    const raw = localStorage.getItem(AUTH_STORAGE_KEY);
    if (!raw) return null;
    const parsed = JSON.parse(raw) as Partial<PersistedSession>;
    if (!parsed.refreshToken) return null;
    return {
      refreshToken: parsed.refreshToken,
      user: parsed.user ?? null,
    };
  } catch {
    return null;
  }
}

function writePersistedSession(refreshToken: string | null, user: UserProfile | null): void {
  try {
    if (!refreshToken) {
      localStorage.removeItem(AUTH_STORAGE_KEY);
    } else {
      // Keep the short-lived accessToken in memory only; persist refreshToken + user profile for silent startup restore.
      localStorage.setItem(AUTH_STORAGE_KEY, JSON.stringify({ refreshToken, user }));
    }
  } catch {
    // Ignore storage errors
  }
}

const initialPersisted = readPersistedSession();

export const useAuthStore = create<AuthState>((set, get) => ({
  accessToken: null,
  refreshToken: initialPersisted?.refreshToken ?? null,
  user: initialPersisted?.user ?? null,
  isRestoring: Boolean(initialPersisted?.refreshToken),
  setSession: ({ accessToken, refreshToken, user }) => {
    writePersistedSession(refreshToken, user);
    set({ accessToken, refreshToken, user, isRestoring: false });
  },
  setUser: (user) => {
    const { refreshToken } = get();
    writePersistedSession(refreshToken, user);
    set({ user });
  },
  setRestoring: (isRestoring) => set({ isRestoring }),
  clearSession: () => {
    writePersistedSession(null, null);
    set({ accessToken: null, refreshToken: null, user: null, isRestoring: false });
  },
  hydrateFromStorage: () => {
    const persisted = readPersistedSession();
    set({
      accessToken: null,
      refreshToken: persisted?.refreshToken ?? null,
      user: persisted?.user ?? null,
      isRestoring: Boolean(persisted?.refreshToken),
    });
  },
}));
