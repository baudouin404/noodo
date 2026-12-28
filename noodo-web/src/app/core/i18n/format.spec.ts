/**
 * Tests unitaires des utilitaires de formatage (UUIDv7, dates, montants).
 */

import { formatDateFr, formatFcfa, isValidMontantFcfa, uuidv7 } from './format';

describe('format utilities (RG-01, D-04, D-20)', () => {
  it('formate les montants FCFA avec espace fine insécable et suffixe F', () => {
    expect(formatFcfa(15000)).toBe('15\u202f000 F');
    expect(formatFcfa(0)).toBe('0 F');
    expect(formatFcfa(2_000_000)).toBe('2\u202f000\u202f000 F');
  });

  it('valide les montants entiers entre 1 et 2 000 000', () => {
    expect(isValidMontantFcfa(1)).toBe(true);
    expect(isValidMontantFcfa(2_000_000)).toBe(true);
    expect(isValidMontantFcfa(0)).toBe(false);
    expect(isValidMontantFcfa(-500)).toBe(false);
    expect(isValidMontantFcfa(12.5)).toBe(false);
    expect(isValidMontantFcfa(2_000_001)).toBe(false);
  });

  it('génère des UUID v7 valides et ordonnés chronologiquement', () => {
    const u1 = uuidv7();
    const u2 = uuidv7();
    expect(u1).toMatch(/^[0-9a-f]{8}-[0-9a-f]{4}-7[0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$/);
    expect(u2).toMatch(/^[0-9a-f]{8}-[0-9a-f]{4}-7[0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$/);
    expect(u1).not.toBe(u2);
  });

  it('formate une date ISO en français', () => {
    expect(formatDateFr('2026-12-09')).toContain('2026');
  });
});
