export const CURRENCIES = ['USD', 'EUR', 'GBP', 'INR', 'JPY', 'AUD', 'CAD'];

const SYMBOLS = {
  USD: '$',
  EUR: '€',
  GBP: '£',
  INR: '₹',
  JPY: '¥',
  AUD: 'A$',
  CAD: 'C$',
};

export function currencySymbol(code) {
  return SYMBOLS[code] || '';
}

export function formatMoney(amount, code = 'USD') {
  if (amount == null || isNaN(Number(amount))) return '—';
  const sym = currencySymbol(code);
  const fixed = Number(amount).toFixed(2);
  return sym ? `${sym}${fixed} ${code}` : `${fixed} ${code}`;
}
