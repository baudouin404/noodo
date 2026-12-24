import { HttpInterceptorFn } from '@angular/common/http';
import { uuidv7 } from '../i18n/format';

export const requestIdInterceptor: HttpInterceptorFn = (req, next) => {
  if (req.headers.has('X-Request-Id')) {
    return next(req);
  }
  return next(req.clone({ setHeaders: { 'X-Request-Id': uuidv7() } }));
};
