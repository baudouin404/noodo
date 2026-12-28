/**
 * Tests unitaires du chiffrement local AES-GCM/PBKDF2 (scellement, ouverture, verrouillage).
 */

import { lock, open, seal, unlock } from './crypto';

describe('crypto AES-GCM 256 (D-10, T-SEC-09)', () => {
  afterEach(() => {
    lock();
  });

  it('chiffre puis déchiffre une charge utile avec la même clé enveloppée', async () => {
    const salt = crypto.getRandomValues(new Uint8Array(16));
    const wrapped = await unlock('MonMotDePasse1', salt);

    const payload = { id: 'op-1', montant: 25000, libelle: 'Vente pagnes' };
    const sealed = await seal(payload);

    // Chiffré illisible en clair
    expect(new TextDecoder().decode(sealed.payload)).not.toContain('Vente pagnes');

    // Déverrouillage ultérieur avec la clé enveloppée
    lock();
    await unlock('MonMotDePasse1', salt, wrapped);
    const decoded = await open<typeof payload>(sealed);
    expect(decoded).toEqual(payload);
  });

  it('échoue après lock() ou avec un mauvais mot de passe', async () => {
    const salt = crypto.getRandomValues(new Uint8Array(16));
    const wrapped = await unlock('BonMotDePasse1', salt);
    const sealed = await seal({ ok: true });

    lock();
    await expect(open(sealed)).rejects.toThrow();
    await expect(unlock('MauvaisMotDePasse1', salt, wrapped)).rejects.toThrow();
  });
});
