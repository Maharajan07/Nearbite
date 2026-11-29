import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { setAppLanguage } from '@/i18n';
import * as api from '@/lib/api';
import HomePage from './HomePage';

describe('HomePage hotel discovery', () => {
  beforeEach(() => {
    localStorage.setItem('nearbite.language', 'en');
    setAppLanguage('en');
    vi.restoreAllMocks();
  });

  it('renders approved open hotels and filters fast prep hotels', async () => {
    vi.spyOn(api, 'fetchHotels').mockResolvedValue([
      {
        id: 'h-1',
        name: 'Annapoorna Mess',
        description: 'Ghee roast and coffee',
        addressText: 'Pondy Bazaar',
        logoUrl: null,
        logoBlurDataUrl: null,
        coverUrl: null,
        coverBlurDataUrl: null,
        isOpen: true,
        avgPrepMinutes: 15,
        minOrderAmountPaise: 10000,
        distanceKm: 0.8,
        pureVeg: true,
      },
      {
        id: 'h-2',
        name: 'Slow Biryani House',
        description: 'Dum biryani',
        addressText: 'Usman Road',
        logoUrl: null,
        logoBlurDataUrl: null,
        coverUrl: null,
        coverBlurDataUrl: null,
        isOpen: true,
        avgPrepMinutes: 35,
        minOrderAmountPaise: 15000,
        distanceKm: 2.1,
        pureVeg: false,
      },
    ]);

    const queryClient = new QueryClient({ defaultOptions: { queries: { retry: false } } });
    render(
      <QueryClientProvider client={queryClient}>
        <MemoryRouter>
          <HomePage />
        </MemoryRouter>
      </QueryClientProvider>,
    );

    await waitFor(() => {
      expect(screen.getByText('Annapoorna Mess')).toBeInTheDocument();
      expect(screen.getByText('Slow Biryani House')).toBeInTheDocument();
    });

    fireEvent.click(screen.getByRole('button', { name: /Under 20 mins/i }));
    expect(screen.getByText('Annapoorna Mess')).toBeInTheDocument();
    expect(screen.queryByText('Slow Biryani House')).not.toBeInTheDocument();
  });
});
