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
  details?: unknown;
}

export class ApiClientError extends Error {
  readonly status: number;
  readonly code: string;
  readonly fieldErrors: Record<string, string>;
  readonly details?: unknown;

  constructor(payload: ApiErrorPayload) {
    super(payload.message);
    this.status = payload.status;
    this.code = payload.code;
    this.fieldErrors = payload.fieldErrors ?? {};
    this.details = payload.details;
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

export interface HotelSummaryView {
  id: string;
  name: string;
  description: string | null;
  addressText: string;
  logoUrl: string | null;
  logoBlurDataUrl: string | null;
  coverUrl: string | null;
  coverBlurDataUrl: string | null;
  isOpen: boolean;
  avgPrepMinutes: number;
  minOrderAmountPaise: number;
  distanceKm: number;
  pureVeg: boolean;
}

export interface MenuItemView {
  id: string;
  categoryId: string | null;
  name: string;
  description: string | null;
  pricePaise: number;
  imageUrl: string | null;
  imageThumbUrl: string | null;
  imageBlurDataUrl: string | null;
  isVeg: boolean;
  isAvailable: boolean;
  sortOrder: number;
}

export interface MenuCategoryWithItemsView {
  id: string | null;
  name: string;
  sortOrder: number;
  items: MenuItemView[];
}

export interface HotelDetailView {
  id: string;
  name: string;
  description: string | null;
  phone: string;
  addressText: string;
  lat: number;
  lng: number;
  logoUrl: string | null;
  logoBlurDataUrl: string | null;
  coverUrl: string | null;
  coverBlurDataUrl: string | null;
  isOpen: boolean;
  avgPrepMinutes: number;
  minOrderAmountPaise: number;
  distanceKm: number;
  categories: MenuCategoryWithItemsView[];
}

export interface HotelOwnerProfileView {
  id: string;
  name: string;
  description: string | null;
  phone: string;
  addressText: string;
  lat: number;
  lng: number;
  logoUrl: string | null;
  logoBlurDataUrl: string | null;
  coverUrl: string | null;
  coverBlurDataUrl: string | null;
  isOpen: boolean;
  status: ApprovalStatus;
  avgPrepMinutes: number;
  minOrderAmountPaise: number;
  categories: MenuCategoryWithItemsView[];
}

export interface StoredImage {
  url: string;
  thumbUrl: string;
  blurDataUrl: string;
  width: number;
  height: number;
  sizeBytes: number;
}

export function resolveMediaUrl(url: string | null | undefined): string | null {
  if (!url) return null;
  if (url.startsWith('http://') || url.startsWith('https://') || url.startsWith('data:')) {
    return url;
  }
  const apiOrigin = env.apiBaseUrl.replace(/\/api\/v1\/?$/, '');
  return `${apiOrigin}${url.startsWith('/') ? '' : '/'}${url}`;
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

export function fetchHotels(params: {
  lat?: number;
  lng?: number;
  search?: string;
  vegOnly?: boolean;
}): Promise<HotelSummaryView[]> {
  const qs = new URLSearchParams();
  if (params.lat !== undefined) qs.set('lat', String(params.lat));
  if (params.lng !== undefined) qs.set('lng', String(params.lng));
  if (params.search?.trim()) qs.set('search', params.search.trim());
  if (params.vegOnly) qs.set('vegOnly', 'true');
  const query = qs.toString();
  return apiFetch(`/hotels${query ? `?${query}` : ''}`, { skipAuth: true });
}

export function fetchHotelDetail(
  id: string,
  params?: { lat?: number; lng?: number },
): Promise<HotelDetailView> {
  const qs = new URLSearchParams();
  if (params?.lat !== undefined) qs.set('lat', String(params.lat));
  if (params?.lng !== undefined) qs.set('lng', String(params.lng));
  const query = qs.toString();
  return apiFetch(`/hotels/${id}${query ? `?${query}` : ''}`, { skipAuth: true });
}

export function fetchMyHotel(): Promise<HotelOwnerProfileView> {
  return apiFetch('/hotel/me');
}

export function updateMyHotel(payload: {
  name: string;
  description?: string | null;
  addressText: string;
  phone: string;
  avgPrepMinutes: number;
  minOrderAmountPaise: number;
  logoUrl?: string | null;
  logoBlurDataUrl?: string | null;
  coverUrl?: string | null;
  coverBlurDataUrl?: string | null;
}): Promise<HotelOwnerProfileView> {
  return apiFetch('/hotel/me', {
    method: 'PUT',
    body: JSON.stringify(payload),
  });
}

export function toggleMyHotelOpen(isOpen: boolean): Promise<HotelOwnerProfileView> {
  return apiFetch('/hotel/me/open', {
    method: 'PATCH',
    body: JSON.stringify({ isOpen }),
  });
}

export async function uploadHotelImage(file: File): Promise<StoredImage> {
  let token = useAuthStore.getState().accessToken;
  if (!token && useAuthStore.getState().refreshToken) {
    token = await refreshSessionSilently();
  }
  const form = new FormData();
  form.append('file', file);

  const res = await fetch(`${env.apiBaseUrl}/hotel/me/images`, {
    method: 'POST',
    headers: token ? { Authorization: `Bearer ${token}` } : undefined,
    body: form,
  });

  if (!res.ok) {
    let payload: ApiErrorPayload = {
      status: res.status,
      code: 'UPLOAD_FAILED',
      message: `Upload failed with ${res.status}`,
    };
    try {
      payload = (await res.json()) as ApiErrorPayload;
    } catch {
      // Ignore parse error
    }
    throw new ApiClientError(payload);
  }
  return (await res.json()) as StoredImage;
}

export function createCategory(payload: { name: string; sortOrder: number }): Promise<MenuCategoryWithItemsView> {
  return apiFetch('/hotel/me/categories', {
    method: 'POST',
    body: JSON.stringify(payload),
  });
}

export function deleteCategory(categoryId: string): Promise<void> {
  return apiFetch(`/hotel/me/categories/${categoryId}`, { method: 'DELETE' });
}

export function createMenuItem(payload: {
  categoryId: string | null;
  name: string;
  description?: string | null;
  pricePaise: number;
  imageUrl?: string | null;
  imageThumbUrl?: string | null;
  imageBlurDataUrl?: string | null;
  isVeg: boolean;
  isAvailable: boolean;
  sortOrder: number;
}): Promise<MenuItemView> {
  return apiFetch('/hotel/me/items', {
    method: 'POST',
    body: JSON.stringify(payload),
  });
}

export function updateMenuItem(
  itemId: string,
  payload: {
    categoryId: string | null;
    name: string;
    description?: string | null;
    pricePaise: number;
    imageUrl?: string | null;
    imageThumbUrl?: string | null;
    imageBlurDataUrl?: string | null;
    isVeg: boolean;
    isAvailable: boolean;
    sortOrder: number;
  },
): Promise<MenuItemView> {
  return apiFetch(`/hotel/me/items/${itemId}`, {
    method: 'PUT',
    body: JSON.stringify(payload),
  });
}

export function toggleMenuItemAvailability(itemId: string, isAvailable: boolean): Promise<MenuItemView> {
  return apiFetch(`/hotel/me/items/${itemId}/availability`, {
    method: 'PATCH',
    body: JSON.stringify({ isAvailable }),
  });
}

export function deleteMenuItem(itemId: string): Promise<void> {
  return apiFetch(`/hotel/me/items/${itemId}`, { method: 'DELETE' });
}

export interface AddressView {
  id: string;
  label: string;
  lat: number;
  lng: number;
  landmarkText: string;
  fullText: string | null;
  isDefault: boolean;
  createdAt: string;
}

export interface AddressPayload {
  label: string;
  lat: number;
  lng: number;
  landmarkText: string;
  fullText?: string | null;
  isDefault?: boolean;
}

export interface DeliveryAddressSnapshot {
  label: string;
  lat: number;
  lng: number;
  landmarkText: string;
  fullText: string | null;
}

export interface OrderLineRequest {
  menuItemId: string;
  quantity: number;
  expectedUnitPricePaise?: number;
}

export interface VerifiedCartItemView {
  menuItemId: string;
  name: string;
  currentPricePaise: number;
  quantity: number;
  lineTotalPaise: number;
  available: boolean;
  priceChanged: boolean;
  isVeg: boolean;
  imageThumbUrl: string | null;
}

export interface OrderQuoteResponse {
  vendorId: string;
  vendorName: string;
  hotelOpen: boolean;
  withinRadius: boolean;
  distanceKm: number;
  maxRadiusKm: number;
  minOrderAmountPaise: number;
  minOrderMet: boolean;
  subtotalPaise: number;
  deliveryFeePaise: number;
  totalPaise: number;
  hasChanges: boolean;
  items: VerifiedCartItemView[];
}

export type OrderStatus =
  | 'PLACED'
  | 'ACCEPTED'
  | 'PREPARING'
  | 'READY'
  | 'PICKED_UP'
  | 'DELIVERED'
  | 'CANCELLED'
  | 'REJECTED';

export interface OrderItemView {
  id: string;
  menuItemId: string | null;
  nameSnapshot: string;
  unitPricePaiseSnapshot: number;
  quantity: number;
  lineTotalPaise: number;
}

export interface OrderStatusHistoryView {
  fromStatus: OrderStatus | null;
  toStatus: OrderStatus;
  changedAt: string;
  note: string | null;
}

export interface AssignedRiderView {
  partnerId: string;
  name: string;
  phone: string | null;
  vehicleType: string;
  vehicleNumber: string;
}

export interface RiderLocationView {
  lat: number;
  lng: number;
  updatedAt: string;
}

export interface OrderResponse {
  id: string;
  orderNumber: string;
  customerId: string;
  vendorId: string;
  vendorName: string;
  deliveryAddress: DeliveryAddressSnapshot;
  status: OrderStatus;
  paymentMethod: 'COD' | 'ONLINE';
  paymentStatus: 'PENDING' | 'PAID' | 'FAILED' | 'REFUNDED';
  subtotalPaise: number;
  deliveryFeePaise: number;
  totalPaise: number;
  deliveryCode: string | null;
  placedAt: string;
  acceptedAt: string | null;
  readyAt: string | null;
  pickedUpAt: string | null;
  deliveredAt: string | null;
  cancelledReason: string | null;
  etaMinutes: number;
  deliveryCodeLocked: boolean;
  assignedRider: AssignedRiderView | null;
  currentLocation: RiderLocationView | null;
  items: OrderItemView[];
  history: OrderStatusHistoryView[];
}

export function fetchAddresses(): Promise<AddressView[]> {
  return apiFetch('/addresses');
}

export function createAddress(payload: AddressPayload): Promise<AddressView> {
  return apiFetch('/addresses', {
    method: 'POST',
    body: JSON.stringify(payload),
  });
}

export function deleteAddress(id: string): Promise<void> {
  return apiFetch(`/addresses/${id}`, { method: 'DELETE' });
}

export function quoteOrder(payload: {
  vendorId: string;
  addressId?: string | null;
  address?: Omit<AddressPayload, 'isDefault'> | null;
  items: OrderLineRequest[];
}): Promise<OrderQuoteResponse> {
  return apiFetch('/orders/quote', {
    method: 'POST',
    body: JSON.stringify(payload),
  });
}

export function placeOrder(
  idempotencyKey: string,
  payload: {
    vendorId: string;
    addressId?: string | null;
    address?: Omit<AddressPayload, 'isDefault'> | null;
    items: OrderLineRequest[];
    paymentMethod: 'COD';
  },
): Promise<OrderResponse> {
  return apiFetch('/orders', {
    method: 'POST',
    headers: { 'Idempotency-Key': idempotencyKey },
    body: JSON.stringify(payload),
  });
}

export function fetchOrders(): Promise<OrderResponse[]> {
  return apiFetch('/orders');
}

export function fetchOrderDetail(id: string): Promise<OrderResponse> {
  return apiFetch(`/orders/${id}`);
}

export function cancelOrder(id: string, reason?: string): Promise<OrderResponse> {
  return apiFetch(`/orders/${id}/cancel`, {
    method: 'POST',
    body: JSON.stringify(reason ? { reason } : {}),
  });
}

export function reorderPreview(id: string): Promise<OrderQuoteResponse> {
  return apiFetch(`/orders/${id}/reorder`, { method: 'POST' });
}

export function fetchHotelOrders(): Promise<OrderResponse[]> {
  return apiFetch('/hotel/me/orders');
}

export function acceptHotelOrder(orderId: string): Promise<OrderResponse> {
  return apiFetch(`/hotel/me/orders/${orderId}/accept`, { method: 'POST' });
}

export function rejectHotelOrder(orderId: string, reason: string): Promise<OrderResponse> {
  return apiFetch(`/hotel/me/orders/${orderId}/reject`, {
    method: 'POST',
    body: JSON.stringify({ reason }),
  });
}

export function markHotelPreparing(orderId: string): Promise<OrderResponse> {
  return apiFetch(`/hotel/me/orders/${orderId}/preparing`, { method: 'POST' });
}

export function markHotelReady(orderId: string): Promise<OrderResponse> {
  return apiFetch(`/hotel/me/orders/${orderId}/ready`, { method: 'POST' });
}

export interface RiderOfferView {
  orderId: string;
  orderNumber: string;
  vendorName: string;
  hotelAddressText: string;
  hotelLat: number;
  hotelLng: number;
  hotelDistanceKm: number;
  dropAreaLabel: string;
  earningsPaise: number;
  itemCount: number;
  readyAt: string | null;
}

export interface RiderDeliveryView {
  deliveryId: string;
  orderId: string;
  orderNumber: string;
  orderStatus: OrderStatus;
  deliveryStatus: 'SEARCHING' | 'ASSIGNED' | 'PICKED_UP' | 'DELIVERED' | 'CANCELLED';
  vendorName: string;
  hotelAddressText: string;
  hotelPhone: string | null;
  hotelLat: number;
  hotelLng: number;
  customerName: string;
  customerPhone: string | null;
  deliveryAddress: DeliveryAddressSnapshot;
  totalPaise: number;
  earningsPaise: number;
  itemCount: number;
  itemSummaries: string[];
  deliveryCodeLocked: boolean;
  assignedAt: string | null;
  pickedUpAt: string | null;
  deliveredAt: string | null;
}

export interface RiderProfileView {
  partnerId: string;
  name: string;
  phone: string;
  vehicleType: string;
  vehicleNumber: string;
  status: ApprovalStatus;
  online: boolean;
  lastLat: number | null;
  lastLng: number | null;
  todayEarningsPaise: number;
  completedTodayCount: number;
  activeDelivery: RiderDeliveryView | null;
}

export function fetchRiderProfile(): Promise<RiderProfileView> {
  return apiFetch('/rider/me');
}

export function toggleRiderOnline(
  online: boolean,
  coords?: { lat: number; lng: number },
): Promise<RiderProfileView> {
  return apiFetch('/rider/me/online', {
    method: 'PATCH',
    body: JSON.stringify({
      online,
      ...(coords ? { lat: coords.lat, lng: coords.lng } : {}),
    }),
  });
}

export function fetchRiderOffers(): Promise<RiderOfferView[]> {
  return apiFetch('/rider/offers');
}

export function acceptRiderOffer(orderId: string): Promise<RiderDeliveryView> {
  return apiFetch(`/rider/offers/${orderId}/accept`, { method: 'POST' });
}

export function markRiderPickedUp(orderId: string): Promise<RiderDeliveryView> {
  return apiFetch(`/rider/deliveries/${orderId}/pickup`, { method: 'POST' });
}

export function markRiderDelivered(orderId: string, deliveryCode: string): Promise<RiderDeliveryView> {
  return apiFetch(`/rider/deliveries/${orderId}/deliver`, {
    method: 'POST',
    body: JSON.stringify({ deliveryCode }),
  });
}

export function uploadRiderLocationBatch(
  orderId: string,
  points: { lat: number; lng: number; recordedAt?: string }[],
): Promise<RiderLocationView> {
  return apiFetch(`/rider/deliveries/${orderId}/location`, {
    method: 'POST',
    body: JSON.stringify({ points }),
  });
}

export interface AdminAlertView {
  id: string;
  alertType: 'HOTEL_ACCEPT_OVERDUE' | 'NO_RIDER_FOR_READY_ORDER' | 'DELIVERY_CODE_LOCKED';
  orderId: string;
  vendorId: string | null;
  message: string;
  acknowledged: boolean;
  createdAt: string;
}

export interface ApprovedRiderSummary {
  partnerId: string;
  name: string;
  phone: string | null;
  vehicleType: string;
  vehicleNumber: string;
  online: boolean;
  busy: boolean;
}

export function fetchAdminOrders(): Promise<OrderResponse[]> {
  return apiFetch('/admin/orders');
}

export function fetchAdminAlerts(): Promise<AdminAlertView[]> {
  return apiFetch('/admin/alerts');
}

export function ackAdminAlert(alertId: string): Promise<AdminAlertView> {
  return apiFetch(`/admin/alerts/${alertId}/ack`, { method: 'POST' });
}

export function fetchApprovedRiders(): Promise<ApprovedRiderSummary[]> {
  return apiFetch('/admin/riders/approved');
}

export function adminAssignRider(orderId: string, partnerId: string): Promise<OrderResponse> {
  return apiFetch(`/admin/orders/${orderId}/assign-rider`, {
    method: 'POST',
    body: JSON.stringify({ partnerId }),
  });
}

export function adminForceCancelOrder(orderId: string, reason?: string): Promise<OrderResponse> {
  return apiFetch(`/admin/orders/${orderId}/cancel`, {
    method: 'POST',
    body: JSON.stringify(reason ? { reason } : {}),
  });
}
