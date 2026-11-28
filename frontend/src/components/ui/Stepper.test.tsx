import { fireEvent, render, screen } from '@testing-library/react';
import { describe, expect, it, vi } from 'vitest';
import { Stepper } from './Stepper';

describe('Stepper', () => {
  it('shows Add button when quantity is zero and increments on click', () => {
    const onChange = vi.fn();
    render(<Stepper value={0} onChange={onChange} addLabel="Add" />);
    fireEvent.click(screen.getByRole('button', { name: /add/i }));
    expect(onChange).toHaveBeenCalledWith(1);
  });

  it('increments and decrements when quantity is positive', () => {
    const onChange = vi.fn();
    render(<Stepper value={2} onChange={onChange} />);
    fireEvent.click(screen.getByRole('button', { name: /increase quantity/i }));
    expect(onChange).toHaveBeenCalledWith(3);
    fireEvent.click(screen.getByRole('button', { name: /decrease quantity/i }));
    expect(onChange).toHaveBeenCalledWith(1);
  });
});
