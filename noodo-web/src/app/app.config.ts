/**
 * Configuration globale Angular standalone : routeur, HttpClient avec intercepteurs (requestId, auth, erreur),
 * restauration de session via APP_INITIALIZER et enregistrement du service worker PWA.
 */

import { provideHttpClient, withInterceptors } from '@angular/common/http';
import { APP_INITIALIZER, ApplicationConfig, isDevMode, provideZoneChangeDetection } from '@angular/core';
import { provideRouter } from '@angular/router';
import { provideServiceWorker } from '@angular/service-worker';
import { authInterceptor } from './core/auth/auth.interceptor';
import { AuthStore } from './core/auth/auth.store';
import { errorInterceptor } from './core/http/error.interceptor';
import { requestIdInterceptor } from './core/http/request-id.interceptor';
import { routes } from './app.routes';

export const appConfig: ApplicationConfig = {
  providers: [
    provideZoneChangeDetection({ eventCoalescing: true }),
    provideRouter(routes),
    // Ordre des intercepteurs : correlation (X-Request-Id) -> jeton/refresh -> normalisation des erreurs.
    provideHttpClient(withInterceptors([requestIdInterceptor, authInterceptor, errorInterceptor])),
    // Restaure la session (refresh silencieux du cookie HttpOnly) avant le demarrage des routes.
    {
      provide: APP_INITIALIZER,
      multi: true,
      deps: [AuthStore],
      useFactory: (auth: AuthStore) => () => auth.restaurerSession(),
    },
    // Service worker Angular (production uniquement) pour le cache applicatif PWA et le mode hors ligne.
    provideServiceWorker('ngsw-worker.js', {
      enabled: !isDevMode(),
      registrationStrategy: 'registerWhenStable:30000',
    }),
  ],
};
