import { fireEvent, render, screen } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import { beforeEach, describe, expect, it } from 'vitest';
import { FirstLaunchLanguageModal } from './FirstLaunchLanguageModal';
import '@/i18n';

describe('FirstLaunchLanguageModal', () => {
  beforeEach(() => {
    localStorage.clear();
  });

  it('prompts first-time users to pick Tamil or English and persists selection', () => {
    render(
      <MemoryRouter initialEntries={['/']}>
        <FirstLaunchLanguageModal />
      </MemoryRouter>,
    );

    expect(screen.getByText(/Choose your language/i)).toBeInTheDocument();
    expect(screen.getByRole('button', { name: /தமிழ்/i })).toBeInTheDocument();
    expect(screen.getByRole('button', { name: /English/i })).toBeInTheDocument();

    fireEvent.click(screen.getByRole('button', { name: /English/i }));
    expect(localStorage.getItem('nearbite.language')).toBe('en');
    expect(screen.queryByText(/Choose your language/i)).not.toBeInTheDocument();
  });

  it('does not render when language was already chosen', () => {
    localStorage.setItem('nearbite.language', 'ta');
    render(
      <MemoryRouter initialEntries={['/']}>
        <FirstLaunchLanguageModal />
      </MemoryRouter>,
    );

    expect(screen.queryByText(/Choose your language/i)).not.toBeInTheDocument();
  });
});
