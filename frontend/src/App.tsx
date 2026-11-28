import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { lazy, Suspense } from 'react';
import { BrowserRouter, Navigate, Route, Routes } from 'react-router-dom';
import { RequireAuth } from '@/components/auth/RequireAuth';
import { AppShell } from '@/components/layout/AppShell';
import { MotionRoot } from '@/components/MotionRoot';
import { BrandLoader } from '@/components/ui';

const HomePage = lazy(() => import('@/pages/customer/HomePage'));
const LoginPage = lazy(() => import('@/pages/auth/LoginPage'));
const HotelDashboardPage = lazy(() => import('@/pages/hotel/HotelDashboardPage'));
const RiderDashboardPage = lazy(() => import('@/pages/rider/RiderDashboardPage'));
const AdminDashboardPage = lazy(() => import('@/pages/admin/AdminDashboardPage'));
const DesignPreviewPage = lazy(() => import('@/pages/design/DesignPreviewPage'));
const LegalPage = lazy(() => import('@/pages/legal/LegalPage'));

const queryClient = new QueryClient({
  defaultOptions: {
    queries: {
      staleTime: 60_000,
      gcTime: 10 * 60_000,
      refetchOnWindowFocus: false,
    },
  },
});

export function App() {
  return (
    <QueryClientProvider client={queryClient}>
      <MotionRoot>
        <BrowserRouter>
          <AppShell>
            <Suspense fallback={<BrandLoader />}>
              <Routes>
                <Route path="/" element={<HomePage />} />
                <Route path="/login" element={<LoginPage />} />
                <Route
                  path="/hotel/*"
                  element={
                    <RequireAuth allowedRoles={['HOTEL_OWNER']}>
                      <HotelDashboardPage />
                    </RequireAuth>
                  }
                />
                <Route
                  path="/rider/*"
                  element={
                    <RequireAuth allowedRoles={['DELIVERY_PARTNER']}>
                      <RiderDashboardPage />
                    </RequireAuth>
                  }
                />
                <Route
                  path="/admin/*"
                  element={
                    <RequireAuth allowedRoles={['ADMIN']}>
                      <AdminDashboardPage />
                    </RequireAuth>
                  }
                />
                <Route path="/design" element={<DesignPreviewPage />} />
                <Route path="/terms" element={<LegalPage kind="terms" />} />
                <Route path="/privacy" element={<LegalPage kind="privacy" />} />
                <Route path="*" element={<Navigate to="/" replace />} />
              </Routes>
            </Suspense>
          </AppShell>
        </BrowserRouter>
      </MotionRoot>
    </QueryClientProvider>
  );
}

export default App;
