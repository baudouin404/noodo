// Initialisation de l'environnement de test Jest pour Angular :
// zone Angular, matchers jest-dom et polyfills WebCrypto/TextEncoder/TextDecoder
// necessaires aux tests du chiffrement local (crypto.ts).
import { setupZoneTestEnv } from 'jest-preset-angular/setup-env/zone';
import '@testing-library/jest-dom';
import { webcrypto } from 'node:crypto';
import { TextEncoder, TextDecoder } from 'node:util';

setupZoneTestEnv();

// Polyfill Web Crypto (utilise par crypto.subtle) si absent de l'environnement Node.
if (!globalThis.crypto?.subtle) {
  Object.defineProperty(globalThis, 'crypto', { value: webcrypto });
}
// Polyfills TextEncoder/TextDecoder pour le chiffrement/dechiffrement des charges.
if (!globalThis.TextEncoder) {
  Object.defineProperty(globalThis, 'TextEncoder', { value: TextEncoder });
}
if (!globalThis.TextDecoder) {
  Object.defineProperty(globalThis, 'TextDecoder', { value: TextDecoder });
}
