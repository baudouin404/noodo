/**
 * Intercepteur transformant toute erreur HTTP ou reseau en contrat uniforme ErreurApi.
 */

import { HttpErrorResponse, HttpInterceptorFn } from '@angular/common/http';
import { catchError, throwError } from 'rxjs';
import { ErreurApi } from '../../shared/models/dto';
import { FR } from '../i18n/fr';

export const errorInterceptor: HttpInterceptorFn = (req, next) =>
  next(req).pipe(
    catchError((err: unknown) => {
      if (err instanceof HttpErrorResponse) {
        // Statut 0 = serveur injoignable ou reseau coupe.
        if (err.status === 0) {
          const networkErr: ErreurApi = {
            code: 'RESEAU_INDISPONIBLE',
            message: FR.erreurReseau,
            statut: 0,
            correlationId: '',
          };
          return throwError(() => networkErr);
        }
        // Le backend renvoie deja le contrat ErreurApi : on le conserve tel quel (code, message, correlationId, details).
        const apiErr = err.error as Partial<ErreurApi> | null;
        if (apiErr && typeof apiErr.code === 'string' && typeof apiErr.message === 'string') {
          const code = apiErr.code;
          const message = apiErr.message;
          return throwError(() => ({
            code,
            message,
            statut: apiErr.statut ?? err.status,
            correlationId: apiErr.correlationId ?? '',
            erreurs: apiErr.erreurs,
            retryApresS: apiErr.retryApresS,
            details: apiErr.details,
          } satisfies ErreurApi));
        }
      }
      // Tout autre format d'erreur (proxy, HTML, parse) est normalise en ERREUR_INTERNE.
      const fallback: ErreurApi = {
        code: 'ERREUR_INTERNE',
        message: FR.erreurGenerique,
        statut: 500,
        correlationId: '',
      };
      return throwError(() => fallback);
    })
  );
