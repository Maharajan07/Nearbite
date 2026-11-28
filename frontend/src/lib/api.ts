import { env } from '@/config/env';
import {
  useAuthStore,
  type ApprovalStatus,
  type UserProfile,
  type UserRole,
} from '@/stores/authStore';

export interface ApiErrorPayload {
  status: number;
  code: string;
  message: string;
  fieldErrors?: Record<string, string>;
}

export class ApiClientError extends Error {
  readonly status: number;
  readonly code: string;
  readonly fieldErrors: Record<string, string>;

  constructor(payload: ApiErrorPayload) {
    super(payload.message);
    this.status = payload.status;
    this.code = payload.code;
    this.fieldErrors = payload.fieldErrors ?? {};
  }
}

export interface HealthResponse {
  status: string;
  brandName: string;
  tamilName: string;
  tagline: string;
  database: string;
  redis: string;
  timestamp: string;
}

export interface AuthResponse {
  accessToken: string;
  refreshToken: string;
  expiresInSeconds: number;
  user: UserProfile;
}

export interface VendorApprovalView {
  id: string;
  name: string;
  phone: string;
  addressText: string;
  status: ApprovalStatus;
  isOpen: boolean;
  ownerName: string;
  createdAt: string;
}

export interface RiderApprovalView {
  id: string;
  userId: string;
  name: string;
  phone: string;
  vehicleType: string;
  vehicleNumber: string;
  status: ApprovalStatus;
  isOnline: boolean;
  createdAt: string;
}

export interface ApprovalsOverview {
  vendors: VendorApprovalView[];
  riders: RiderApprovalView[];
}

let refreshPromise: Promise<string | null> | null = null;

export async function refreshSessionSilently(): Promise<string | null> {
  if (refreshPromise) return refreshPromise;

  refreshPromise = (async () => {
    const { refreshToken, setSession, setRestoring, clearSession } = useAuthStore.getState();
    if (!refreshToken) {
      setRestoring(false);
      return null;
    }

    try {
      const res = await fetch(`${env.apiBaseUrl}/auth/refresh`, {
        method: 'POST',
        headers: { 'Content-Type': 'application/json', Accept: 'application/json' },
        body: JSON.stringify({ refreshToken }),
      });

      if (res.status === 401 || res.status === 403) {
        // Explicit invalid/expired/reused refresh token -> clear session.
        clearSession();
        return null;
      }

      if (!res.ok) {
        // Transient 5xx -> keep refreshToken, finish restoring state.
        setRestoring(false);
        return null;
      }

      const data = (await res.json()) as AuthResponse;
      setSession({
        accessToken: data.accessToken,
        refreshToken: data.refreshToken,
        user: data.user,
      });
      return data.accessToken;
    } catch {
      // Offline / network error -> preserve refreshToken so session isn't lost on weak networks.
      setRestoring(false);
      return null;
    } finally {
      refreshPromise = null;
    }
  })();

  return refreshPromise;
}

export async function apiFetch<T>(
  path: string,
  options: RequestInit & { skipAuth?: boolean } = {},
): Promise<T> {
  const { skipAuth = false, headers, ...rest } = options;
  let token = skipAuth ? null : useAuthStore.getState().accessToken;

  if (!skipAuth && !token && useAuthStore.getState().refreshToken) {
    token = await refreshSessionSilently();
  }

  const makeRequest = (bearer: string | null) =>
    fetch(`${env.apiBaseUrl}${path}`, {
      ...rest,
      headers: {
        Accept: 'application/json',
        ...(rest.body ? { 'Content-Type': 'application/json' } : {}),
        ...(bearer ? { Authorization: `Bearer ${bearer}` } : {}),
        ...headers,
      },
    });

  let res = await makeRequest(token);

  if (res.status === 401 && !skipAuth && useAuthStore.getState().refreshToken) {
    const nextToken = await refreshSessionSilently();
    if (nextToken) {
      res = await makeRequest(nextToken);
    }
  }

  if (!res.ok) {
    let payload: ApiErrorPayload = {
      status: res.status,
      code: 'REQUEST_FAILED',
      message: `Request failed with ${res.status}`,
    };
    try {
      payload = (await res.json()) as ApiErrorPayload;
    } catch {
      // Non-JSON error body
    }
    throw new ApiClientError(payload);
  }

  if (res.status === 204) {
    return undefined as T;
  }

  return (await res.json()) as T;
}

export function fetchHealth(signal?: AbortSignal): Promise<HealthResponse> {
  return apiFetch<HealthResponse>('/health', { signal, skipAuth: true });
}

export function requestOtp(phone: string): Promise<{ message: string; expiresInSeconds: number }> {
  return apiFetch('/auth/otp/request', {
    method: 'POST',
    skipAuth: true,
    body: JSON.stringify({ phone }),
  });
}

export function verifyOtp(payload: {
  phone: string;
  otp: string;
  name?: string;
  language?: 'ta' | 'en';
  role?: UserRole;
  hotelName?: string;
  hotelAddress?: string;
  vehicleType?: string;
  vehicleNumber?: string;
}): Promise<AuthResponse> {
  return apiFetch('/auth/otp/verify', {
    method: 'POST',
    skipAuth: true,
    body: JSON.stringify(payload),
  });
}

export function fetchMe(): Promise<UserProfile> {
  return apiFetch('/auth/me');
}

export function logoutApi(refreshToken: string | null): Promise<void> {
  return apiFetch('/auth/logout', {
    method: 'POST',
    skipAuth: true,
    body: JSON.stringify({ refreshToken }),
  });
}

export function updateMyLanguage(language: 'ta' | 'en'): Promise<{ language: string }> {
  return apiFetch('/users/me/language', {
    method: 'PATCH',
    body: JSON.stringify({ language }),
  });
}

export function fetchApprovals(status?: ApprovalStatus): Promise<ApprovalsOverview> {
  const qs = status ? `?status=${status}` : '';
  return apiFetch(`/admin/approvals${qs}`);
}

export function approveVendor(id: string): Promise<VendorApprovalView> {
  return apiFetch(`/admin/vendors/${id}/approve`, { method: 'POST' });
}

export function suspendVendor(id: string): Promise<VendorApprovalView> {
  return apiFetch(`/admin/vendors/${id}/suspend`, { method: 'POST' });
}

export function approveRider(id: string): Promise<RiderApprovalView> {
  return apiFetch(`/admin/riders/${id}/approve`, { method: 'POST' });
}

export function suspendRider(id: string): Promise<RiderApprovalView> {
  return apiFetch(`/admin/riders/${id}/suspend`, { method: 'POST' });
}
