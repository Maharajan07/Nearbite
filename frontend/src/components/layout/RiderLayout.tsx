import { Bike, Wallet } from 'lucide-react';
import type { ReactNode } from 'react';
import { WorkspaceLayout, type WorkspaceNavItem } from './WorkspaceLayout';

const RIDER_NAV: WorkspaceNavItem[] = [
  { to: '/rider', labelKey: 'roles.riderNavDeliveries', icon: Bike, end: true },
  { to: '/rider/earnings', labelKey: 'roles.riderNavEarnings', icon: Wallet },
];

export function RiderLayout({ children }: { children: ReactNode }) {
  return (
    <WorkspaceLayout workspaceLabelKey="roleLabels.DELIVERY_PARTNER" navItems={RIDER_NAV}>
      {children}
    </WorkspaceLayout>
  );
}
