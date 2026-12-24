let dek: CryptoKey | null = null;

/**
 * Chiffrement local AES-GCM 256 bits avec clé enveloppée par PBKDF2 (D-10, 6.3).
 */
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

export async function open<T>(rec: { payload: ArrayBuffer; iv: Uint8Array }): Promise<T> {
  if (!dek) {
    throw new Error('Clé locale verrouillée');
  }
  const buf = await crypto.subtle.decrypt({ name: 'AES-GCM', iv: rec.iv as BufferSource }, dek, rec.payload);
  return JSON.parse(new TextDecoder().decode(buf)) as T;
}

export function lock(): void {
  dek = null;
}

export function isUnlocked(): boolean {
  return dek !== null;
}
