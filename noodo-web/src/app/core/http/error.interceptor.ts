import { HttpErrorResponse, HttpInterceptorFn } from '@angular/common/http';
import { catchError, throwError } from 'rxjs';
import { ErreurApi } from '../../shared/models/dto';
import { FR } from '../i18n/fr';

export const errorInterceptor: HttpInterceptorFn = (req, next) =>
  next(req).pipe(
    catchError((err: unknown) => {
      if (err instanceof HttpErrorResponse) {
        if (err.status === 0) {
          const networkErr: ErreurApi = {
            code: 'RESEAU_INDISPONIBLE',
            message: FR.erreurReseau,
            statut: 0,
            correlationId: '',
          };
          return throwError(() => networkErr);
        }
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
      const fallback: ErreurApi = {
        code: 'ERREUR_INTERNE',
        message: FR.erreurGenerique,
        statut: 500,
        correlationId: '',
      };
      return throwError(() => fallback);
    })
  );
