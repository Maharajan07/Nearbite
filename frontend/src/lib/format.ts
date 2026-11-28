/**
 * Formats integer paise to INR currency string without floating-point drift.
 */
export function formatPaise(paise: number): string {
  const safe = Math.round(paise);
  const sign = safe < 0 ? '-' : '';
  const abs = Math.abs(safe);
  const rupees = Math.floor(abs / 100);
  const rem = abs % 100;
  if (rem === 0) {
    return `${sign}₹${rupees.toLocaleString('en-IN')}`;
  }
  return `${sign}₹${rupees.toLocaleString('en-IN')}.${rem.toString().padStart(2, '0')}`;
}
