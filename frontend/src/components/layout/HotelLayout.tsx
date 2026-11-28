import { ClipboardCheck, UtensilsCrossed } from 'lucide-react';
import type { ReactNode } from 'react';
import { WorkspaceLayout, type WorkspaceNavItem } from './WorkspaceLayout';

const HOTEL_NAV: WorkspaceNavItem[] = [
  { to: '/hotel', labelKey: 'roles.hotelNavOrders', icon: ClipboardCheck, end: true },
  { to: '/hotel/menu', labelKey: 'roles.hotelNavMenu', icon: UtensilsCrossed },
];

export function HotelLayout({ children }: { children: ReactNode }) {
  return (
    <WorkspaceLayout workspaceLabelKey="roleLabels.HOTEL_OWNER" navItems={HOTEL_NAV}>
      {children}
    </WorkspaceLayout>
  );
}
