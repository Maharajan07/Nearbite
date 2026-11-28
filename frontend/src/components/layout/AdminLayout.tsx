import { ClipboardList, Settings, ShieldCheck } from 'lucide-react';
import type { ReactNode } from 'react';
import { WorkspaceLayout, type WorkspaceNavItem } from './WorkspaceLayout';

const ADMIN_NAV: WorkspaceNavItem[] = [
  { to: '/admin', labelKey: 'admin.navApprovals', icon: ShieldCheck, end: true },
  { to: '/admin/orders', labelKey: 'admin.navOrders', icon: ClipboardList },
  { to: '/admin/settings', labelKey: 'admin.navSettings', icon: Settings },
];

export function AdminLayout({ children }: { children: ReactNode }) {
  return (
    <WorkspaceLayout workspaceLabelKey="roleLabels.ADMIN" navItems={ADMIN_NAV}>
      {children}
    </WorkspaceLayout>
  );
}
