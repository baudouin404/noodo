/**
 * Intercepteur HTTP d'authentification.
 * Ajoute le Bearer token, bloque les appels en mode hors ligne et tente un rafraichissement transparent sur 401.
 * Proprietes / signaux utilises : `auth`, `router`.
 */

import { HttpErrorResponse, HttpInterceptorFn } from '@angular/common/http';
import { inject } from '@angular/core';
import { Router } from '@angular/router';
import { catchError, switchMap, throwError } from 'rxjs';
import { AuthStore } from './auth.store';
import { ErreurApi } from '../../shared/models/dto';

export const authInterceptor: HttpInterceptorFn = (req, next) => {
  const auth = inject(AuthStore);
  const router = inject(Router);
  // En mode hors ligne, toute requete API est rejetee avec une ErreurApi uniforme (statut 0).
  if (auth.modeHorsLigne()) {
    const offlineError: ErreurApi = {
      code: 'RESEAU_INDISPONIBLE',
      message: 'Reconnectez-vous à votre compte pour synchroniser les données en attente.',
      statut: 0,
      correlationId: '',
    };
    return throwError(() => offlineError);
  }
  // Ajoute l'en-tete Authorization quand un jeton d'acces est present en memoire.
  const tok = auth.token();
  const withToken = tok ? req.clone({ setHeaders: { Authorization: `Bearer ${tok}` } }) : req;

  return next(withToken).pipe(
    catchError((err: unknown) => {
      const status = (err as Partial<HttpErrorResponse> & { statut?: number })?.status
        ?? (err as { statut?: number })?.statut;
      // Sur 401 hors endpoints /auth, tente un refresh unique puis rejoue la requete initiale avec le nouveau jeton.
      if (status !== 401 || req.url.includes('/auth/')) {
        return throwError(() => err);
      }
      return auth.refreshOnce().pipe(
        switchMap((newTok) => next(req.clone({ setHeaders: { Authorization: `Bearer ${newTok}` } }))),
        catchError((refreshErr) => {
          // Echec du refresh : purge la session et renvoie vers la page de connexion.
          auth.logoutLocal();
          void router.navigate(['/acces/connexion']);
          return throwError(() => refreshErr);
        })
      );
    })
  );
};
