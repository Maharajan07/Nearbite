import type { UserRole } from '@/stores/authStore';

export function getDefaultRouteForRole(role: UserRole): string {
  switch (role) {
    case 'ADMIN':
      return '/admin';
    case 'HOTEL_OWNER':
      return '/hotel';
    case 'DELIVERY_PARTNER':
      return '/rider';
    case 'CUSTOMER':
    default:
      return '/';
  }
}

export function getPostLoginDestination(role: UserRole, nextParam: string | null): string {
  if (nextParam && nextParam.startsWith('/') && !nextParam.startsWith('//')) {
    return nextParam;
  }
  return getDefaultRouteForRole(role);
}
