import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { lazy, Suspense, useEffect } from 'react';
import { BrowserRouter, Outlet, Route, Routes } from 'react-router-dom';
import {
  CustomerHomeGuard,
  CustomerRouteGuard,
  GuestOnlyRoute,
  RequireAuth,
  SessionRestoreSkeleton,
} from '@/components/auth/RequireAuth';
import { AdminLayout } from '@/components/layout/AdminLayout';
import { AppShell } from '@/components/layout/AppShell';
import { HotelLayout } from '@/components/layout/HotelLayout';
import { RiderLayout } from '@/components/layout/RiderLayout';
import { MotionRoot } from '@/components/MotionRoot';
import { BrandLoader } from '@/components/ui';
import { refreshSessionSilently } from '@/lib/api';
import { useAuthStore } from '@/stores/authStore';

const HomePage = lazy(() => import('@/pages/customer/HomePage'));
const HotelDetailPage = lazy(() => import('@/pages/customer/HotelDetailPage'));
const OrdersPage = lazy(() => import('@/pages/customer/OrdersPage'));
const OrderDetailPage = lazy(() => import('@/pages/customer/OrderDetailPage'));
const CartPage = lazy(() => import('@/pages/customer/CartPage'));
const CheckoutPage = lazy(() => import('@/pages/customer/CheckoutPage'));
const ProfilePage = lazy(() => import('@/pages/customer/ProfilePage'));
const LoginPage = lazy(() => import('@/pages/auth/LoginPage'));
const PartnerAuthPage = lazy(() => import('@/pages/auth/PartnerAuthPage'));
const HotelDashboardPage = lazy(() => import('@/pages/hotel/HotelDashboardPage'));
const HotelMenuPage = lazy(() => import('@/pages/hotel/HotelMenuPage'));
const RiderDashboardPage = lazy(() => import('@/pages/rider/RiderDashboardPage'));
const RiderEarningsPage = lazy(() => import('@/pages/rider/RiderEarningsPage'));
const AdminDashboardPage = lazy(() => import('@/pages/admin/AdminDashboardPage'));
const AdminOrdersPage = lazy(() => import('@/pages/admin/AdminOrdersPage'));
const AdminSettingsPage = lazy(() => import('@/pages/admin/AdminSettingsPage'));
const DesignPreviewPage = lazy(() => import('@/pages/design/DesignPreviewPage'));
const LegalPage = lazy(() => import('@/pages/legal/LegalPage'));
const NotFoundPage = lazy(() => import('@/pages/legal/NotFoundPage'));

const queryClient = new QueryClient({
  defaultOptions: {
    queries: {
      staleTime: 60_000,
      gcTime: 10 * 60_000,
      refetchOnWindowFocus: false,
    },
  },
});

function CustomerLayoutRoute() {
  return (
    <AppShell>
      <Outlet />
    </AppShell>
  );
}

export function AppRoutes() {
  const isRestoring = useAuthStore((s) => s.isRestoring);

  useEffect(() => {
    void refreshSessionSilently();
  }, []);

  if (isRestoring) {
    return (
      <AppShell>
        <SessionRestoreSkeleton />
      </AppShell>
    );
  }

  return (
    <Suspense fallback={<BrandLoader />}>
      <Routes>
        {/* Customer & Guest Routes */}
        <Route element={<CustomerLayoutRoute />}>
          <Route
            path="/"
            element={
              <CustomerHomeGuard>
                <HomePage />
              </CustomerHomeGuard>
            }
          />
          <Route
            path="/hotels/:id"
            element={
              <CustomerRouteGuard>
                <HotelDetailPage />
              </CustomerRouteGuard>
            }
          />
          <Route
            path="/orders"
            element={
              <CustomerRouteGuard requireAuth>
                <OrdersPage />
              </CustomerRouteGuard>
            }
          />
          <Route
            path="/orders/:id"
            element={
              <CustomerRouteGuard requireAuth>
                <OrderDetailPage />
              </CustomerRouteGuard>
            }
          />
          <Route
            path="/cart"
            element={
              <CustomerRouteGuard>
                <CartPage />
              </CustomerRouteGuard>
            }
          />
          <Route
            path="/checkout"
            element={
              <CustomerRouteGuard requireAuth>
                <CheckoutPage />
              </CustomerRouteGuard>
            }
          />
          <Route
            path="/profile"
            element={
              <CustomerRouteGuard requireAuth>
                <ProfilePage />
              </CustomerRouteGuard>
            }
          />
          <Route
            path="/login"
            element={
              <GuestOnlyRoute>
                <LoginPage />
              </GuestOnlyRoute>
            }
          />
          <Route
            path="/partner"
            element={
              <GuestOnlyRoute>
                <PartnerAuthPage />
              </GuestOnlyRoute>
            }
          />
          <Route path="/design" element={<DesignPreviewPage />} />
          <Route path="/terms" element={<LegalPage kind="terms" />} />
          <Route path="/privacy" element={<LegalPage kind="privacy" />} />
          <Route path="*" element={<NotFoundPage />} />
        </Route>

        {/* Hotel Owner Workspace */}
        <Route
          path="/hotel/*"
          element={
            <RequireAuth allowedRoles={['HOTEL_OWNER']}>
              <HotelLayout>
                <Routes>
                  <Route index element={<HotelDashboardPage />} />
                  <Route path="menu" element={<HotelMenuPage />} />
                  <Route path="*" element={<NotFoundPage />} />
                </Routes>
              </HotelLayout>
            </RequireAuth>
          }
        />

        {/* Delivery Partner Workspace */}
        <Route
          path="/rider/*"
          element={
            <RequireAuth allowedRoles={['DELIVERY_PARTNER']}>
              <RiderLayout>
                <Routes>
                  <Route index element={<RiderDashboardPage />} />
                  <Route path="earnings" element={<RiderEarningsPage />} />
                  <Route path="*" element={<NotFoundPage />} />
                </Routes>
              </RiderLayout>
            </RequireAuth>
          }
        />

        {/* Admin Workspace (No public nav links; reached via /admin) */}
        <Route
          path="/admin/*"
          element={
            <RequireAuth allowedRoles={['ADMIN']}>
              <AdminLayout>
                <Routes>
                  <Route index element={<AdminDashboardPage />} />
                  <Route path="orders" element={<AdminOrdersPage />} />
                  <Route path="settings" element={<AdminSettingsPage />} />
                  <Route path="*" element={<NotFoundPage />} />
                </Routes>
              </AdminLayout>
            </RequireAuth>
          }
        />
      </Routes>
    </Suspense>
  );
}

export function App() {
  return (
    <QueryClientProvider client={queryClient}>
      <MotionRoot>
        <BrowserRouter>
          <AppRoutes />
        </BrowserRouter>
      </MotionRoot>
    </QueryClientProvider>
  );
}

export default App;
