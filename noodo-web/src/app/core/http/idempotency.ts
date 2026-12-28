/**
 * Generateur de cle d'idempotence UUIDv7 et constructeur de l'en-tete Idempotency-Key.
 */

import { HttpHeaders } from '@angular/common/http';
import { uuidv7 } from '../i18n/format';

export function newIdempotencyKey(): string {
  return uuidv7();
}

export function idempotencyHeaders(key: string): HttpHeaders {
  return new HttpHeaders({ 'Idempotency-Key': key });
}
