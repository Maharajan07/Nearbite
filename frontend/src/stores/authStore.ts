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

interface AuthState {
  accessToken: string | null;
  refreshToken: string | null;
  user: UserProfile | null;
  setSession: (payload: {
    accessToken: string;
    refreshToken: string;
    user: UserProfile;
  }) => void;
  setUser: (user: UserProfile) => void;
  clearSession: () => void;
}

const AUTH_STORAGE_KEY = 'nearbite.auth';

function loadInitialSession(): Pick<AuthState, 'accessToken' | 'refreshToken' | 'user'> {
  try {
    const raw = localStorage.getItem(AUTH_STORAGE_KEY);
    if (!raw) return { accessToken: null, refreshToken: null, user: null };
    const parsed = JSON.parse(raw) as Partial<AuthState>;
    return {
      accessToken: parsed.accessToken ?? null,
      refreshToken: parsed.refreshToken ?? null,
      user: parsed.user ?? null,
    };
  } catch {
    return { accessToken: null, refreshToken: null, user: null };
  }
}

function persistSession(data: Pick<AuthState, 'accessToken' | 'refreshToken' | 'user'>): void {
  try {
    if (!data.accessToken && !data.refreshToken && !data.user) {
      localStorage.removeItem(AUTH_STORAGE_KEY);
    } else {
      localStorage.setItem(AUTH_STORAGE_KEY, JSON.stringify(data));
    }
  } catch {
    // Ignore storage errors
  }
}

const initial = loadInitialSession();

export const useAuthStore = create<AuthState>((set, get) => ({
  accessToken: initial.accessToken,
  refreshToken: initial.refreshToken,
  user: initial.user,
  setSession: (payload) => {
    persistSession(payload);
    set(payload);
  },
  setUser: (user) => {
    const { accessToken, refreshToken } = get();
    persistSession({ accessToken, refreshToken, user });
    set({ user });
  },
  clearSession: () => {
    const empty = { accessToken: null, refreshToken: null, user: null };
    persistSession(empty);
    set(empty);
  },
}));
