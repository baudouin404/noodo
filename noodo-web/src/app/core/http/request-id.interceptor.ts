/**
 * Intercepteur ajoutant un identifiant X-Request-Id (UUIDv7) pour la correlation des logs serveur.
 */

import { HttpInterceptorFn } from '@angular/common/http';
import { uuidv7 } from '../i18n/format';

export const requestIdInterceptor: HttpInterceptorFn = (req, next) => {
  // Conserve l'identifiant s'il est deja fourni ; sinon genere un UUIDv7 pour correler requete, logs serveur et erreurs.
  if (req.headers.has('X-Request-Id')) {
    return next(req);
  }
  return next(req.clone({ setHeaders: { 'X-Request-Id': uuidv7() } }));
};
