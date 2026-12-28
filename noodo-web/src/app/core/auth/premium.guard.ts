/**
 * Garde de route verifiant que l'offre du compte est PREMIUM.
 * Proprietes / signaux utilises : `auth`, `router`.
 */

import { inject } from '@angular/core';
import { CanActivateFn, Router } from '@angular/router';
import { AuthStore } from './auth.store';

export const premiumGuard: CanActivateFn = () => {
  const auth = inject(AuthStore);
  const router = inject(Router);
  return auth.estPremium() ? true : router.createUrlTree(['/premium/premium']);
};
