import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { setAppLanguage } from '@/i18n';
import * as api from '@/lib/api';
import HotelMenuPage from './HotelMenuPage';

describe('HotelMenuPage', () => {
  beforeEach(() => {
    localStorage.setItem('nearbite.language', 'en');
    setAppLanguage('en');
    vi.restoreAllMocks();
  });

  it('toggles item availability in one tap optimistically', async () => {
    vi.spyOn(api, 'fetchMyHotel').mockResolvedValue({
      id: 'v-1',
      name: 'Annapoorna Mess',
      description: 'South Indian',
      phone: '+919000000201',
      addressText: '22 Pondy Bazaar',
      lat: 13.04,
      lng: 80.23,
      logoUrl: null,
      logoBlurDataUrl: null,
      coverUrl: null,
      coverBlurDataUrl: null,
      isOpen: true,
      status: 'APPROVED',
      avgPrepMinutes: 15,
      minOrderAmountPaise: 10000,
      categories: [
        {
          id: 'cat-1',
          name: 'Tiffin',
          sortOrder: 1,
          items: [
            {
              id: 'item-1',
              categoryId: 'cat-1',
              name: 'Ghee Roast Dosa',
              description: 'Crisp dosa',
              pricePaise: 9500,
              imageUrl: null,
              imageThumbUrl: null,
              imageBlurDataUrl: null,
              isVeg: true,
              isAvailable: true,
              sortOrder: 1,
            },
          ],
        },
      ],
    });

    const toggleSpy = vi.spyOn(api, 'toggleMenuItemAvailability').mockResolvedValue({
      id: 'item-1',
      categoryId: 'cat-1',
      name: 'Ghee Roast Dosa',
      description: 'Crisp dosa',
      pricePaise: 9500,
      imageUrl: null,
      imageThumbUrl: null,
      imageBlurDataUrl: null,
      isVeg: true,
      isAvailable: false,
      sortOrder: 1,
    });

    const queryClient = new QueryClient({ defaultOptions: { queries: { retry: false } } });
    render(
      <QueryClientProvider client={queryClient}>
        <MemoryRouter>
          <HotelMenuPage />
        </MemoryRouter>
      </QueryClientProvider>,
    );

    await waitFor(() => {
      expect(screen.getByText('Ghee Roast Dosa')).toBeInTheDocument();
    });

    const toggle = screen.getByRole('switch');
    expect(toggle).toHaveAttribute('aria-checked', 'true');
    fireEvent.click(toggle);

    await waitFor(() => {
      expect(toggleSpy).toHaveBeenCalledWith('item-1', false);
    });
  });
});
