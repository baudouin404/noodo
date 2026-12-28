/**
 * Module de chiffrement local des donnees hors ligne.
 * Derive une cle KEK via PBKDF2-SHA256, enveloppe une cle DEK AES-GCM 256 bits et fournit seal()/open() pour IndexedDB.
 */

let dek: CryptoKey | null = null;

/**
 * Chiffrement local AES-GCM 256 bits avec clé enveloppée par PBKDF2 (D-10, 6.3).
 */
// Derive une cle KEK (AES-KW) du mot de passe via PBKDF2-SHA256 (310 000 iterations), puis :
// - sans cle enveloppee : genere une DEK AES-GCM 256 et la retourne enveloppee ;
// - avec cle enveloppee : la depenveloppe pour l'utiliser en memoire (seule la DEK chiffre les donnees IndexedDB).
export async function unlock(password: string, salt: Uint8Array, wrapped?: ArrayBuffer): Promise<ArrayBuffer> {
  const base = await crypto.subtle.importKey('raw', new TextEncoder().encode(password), 'PBKDF2', false, ['deriveKey']);
  const kek = await crypto.subtle.deriveKey(
    { name: 'PBKDF2', salt: salt as BufferSource, iterations: 310_000, hash: 'SHA-256' },
    base,
    { name: 'AES-KW', length: 256 },
    false,
    ['wrapKey', 'unwrapKey']
  );
  if (wrapped) {
    dek = await crypto.subtle.unwrapKey('raw', wrapped, kek, 'AES-KW', 'AES-GCM', false, ['encrypt', 'decrypt']);
    return wrapped;
  }
  dek = await crypto.subtle.generateKey({ name: 'AES-GCM', length: 256 }, true, ['encrypt', 'decrypt']);
  return crypto.subtle.wrapKey('raw', dek, kek, 'AES-KW');
}

// Chiffre un objet JSON avec AES-GCM et un IV aleatoire de 12 octets (jamais reutilise pour une meme DEK).
export async function seal(obj: unknown): Promise<{ payload: ArrayBuffer; iv: Uint8Array }> {
  if (!dek) {
    throw new Error('Clé locale verrouillée');
  }
  const iv = crypto.getRandomValues(new Uint8Array(12));
  const payload = await crypto.subtle.encrypt(
    { name: 'AES-GCM', iv },
    dek,
    new TextEncoder().encode(JSON.stringify(obj))
  );
  return { payload, iv };
}

// Dechiffre puis parse un enregistrement { payload, iv } stocke dans IndexedDB.
export async function open<T>(rec: { payload: ArrayBuffer; iv: Uint8Array }): Promise<T> {
  if (!dek) {
    throw new Error('Clé locale verrouillée');
  }
  const buf = await crypto.subtle.decrypt({ name: 'AES-GCM', iv: rec.iv as BufferSource }, dek, rec.payload);
  return JSON.parse(new TextDecoder().decode(buf)) as T;
}

// Verrouille le coffre local en effacant la DEK de la memoire (les donnees chiffrees restent dans IndexedDB).
export function lock(): void {
  dek = null;
}

export function isUnlocked(): boolean {
  return dek !== null;
}
