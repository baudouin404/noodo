/**
 * Garde de route verifiant l'authentification.
 * Redirige vers la connexion, impose le changement de mot de passe provisoire et restreint la navigation en mode hors ligne.
 * Proprietes / signaux utilises : `auth`, `router`.
 */

import { inject } from '@angular/core';
import { CanActivateFn, Router } from '@angular/router';
import { AuthStore } from './auth.store';

export const authGuard: CanActivateFn = (_route, state) => {
  const auth = inject(AuthStore);
  const router = inject(Router);
  if (!auth.estConnectee()) return router.createUrlTree(['/acces/connexion']);
  const utilisateur = auth.utilisateur();
  if (state.url === '/acces/mot-de-passe'
      && utilisateur && ['ADMIN', 'SUPPORT'].includes(utilisateur.role)) {
    return router.createUrlTree(['/admin']);
  }
  if (utilisateur?.mdpProvisoire && ['PROPRIETAIRE', 'EMPLOYE'].includes(utilisateur.role)
      && state.url !== '/acces/mot-de-passe') {
    return router.createUrlTree(['/acces/mot-de-passe']);
  }
  if (auth.modeHorsLigne() && state.url !== '/operations') return router.createUrlTree(['/operations']);
  return true;
};
