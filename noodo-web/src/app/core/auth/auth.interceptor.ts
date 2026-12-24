import { HttpErrorResponse, HttpInterceptorFn } from '@angular/common/http';
import { inject } from '@angular/core';
import { Router } from '@angular/router';
import { catchError, switchMap, throwError } from 'rxjs';
import { AuthStore } from './auth.store';
import { ErreurApi } from '../../shared/models/dto';

export const authInterceptor: HttpInterceptorFn = (req, next) => {
  const auth = inject(AuthStore);
  const router = inject(Router);
  if (auth.modeHorsLigne()) {
    const offlineError: ErreurApi = {
      code: 'RESEAU_INDISPONIBLE',
      message: 'Reconnectez-vous à votre compte pour synchroniser les données en attente.',
      statut: 0,
      correlationId: '',
    };
    return throwError(() => offlineError);
  }
  const tok = auth.token();
  const withToken = tok ? req.clone({ setHeaders: { Authorization: `Bearer ${tok}` } }) : req;

  return next(withToken).pipe(
    catchError((err: unknown) => {
      const status = (err as Partial<HttpErrorResponse> & { statut?: number })?.status
        ?? (err as { statut?: number })?.statut;
      if (status !== 401 || req.url.includes('/auth/')) {
        return throwError(() => err);
      }
      return auth.refreshOnce().pipe(
        switchMap((newTok) => next(req.clone({ setHeaders: { Authorization: `Bearer ${newTok}` } }))),
        catchError((refreshErr) => {
          auth.logoutLocal();
          void router.navigate(['/acces/connexion']);
          return throwError(() => refreshErr);
        })
      );
    })
  );
};
