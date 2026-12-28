/**
 * Utilitaires de formatage et de generation d'identifiants (UUIDv7, montants FCFA, dates).
 */

export const MONTANT_MAX_FCFA = 2_000_000;

/**
 * Formate un montant entier FCFA avec espace fine insécable et symbole « F » (D-20, 6.3).
 */
export function formatFcfa(n: number): string {
  return new Intl.NumberFormat('fr-FR').format(Math.trunc(n)).replace(/\u202f|\u00a0/g, '\u202f') + ' F';
}

export function isValidMontantFcfa(n: number): boolean {
  return Number.isInteger(n) && n >= 1 && n <= MONTANT_MAX_FCFA;
}

export function formatDateFr(isoDate: string): string {
  const [y, m, d] = isoDate.split('-').map(Number);
  const date = new Date(Date.UTC(y, (m || 1) - 1, d || 1));
  return new Intl.DateTimeFormat('fr-FR', {
    day: '2-digit',
    month: 'short',
    year: 'numeric',
    timeZone: 'Africa/Ouagadougou',
  }).format(date);
}

/**
 * Génère un UUID v7 conforme à la RFC 9562 via Web Crypto (D-04).
 */
export function uuidv7(): string {
  const bytes = new Uint8Array(16);
  crypto.getRandomValues(bytes);
  const now = BigInt(Date.now());
  bytes[0] = Number((now >> 40n) & 0xffn);
  bytes[1] = Number((now >> 32n) & 0xffn);
  bytes[2] = Number((now >> 24n) & 0xffn);
  bytes[3] = Number((now >> 16n) & 0xffn);
  bytes[4] = Number((now >> 8n) & 0xffn);
  bytes[5] = Number(now & 0xffn);
  bytes[6] = (bytes[6] & 0x0f) | 0x70;
  bytes[8] = (bytes[8] & 0x3f) | 0x80;
  const hex = Array.from(bytes, (b) => b.toString(16).padStart(2, '0')).join('');
  return `${hex.slice(0, 8)}-${hex.slice(8, 12)}-${hex.slice(12, 16)}-${hex.slice(16, 20)}-${hex.slice(20)}`;
}
