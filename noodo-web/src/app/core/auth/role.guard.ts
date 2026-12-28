/**
 * Fabrique de garde verifiant que le role de l'utilisateur fait partie des roles autorises.
 * Proprietes / signaux utilises : `auth`, `router`.
 */

import { inject } from '@angular/core';
import { CanActivateFn, Router } from '@angular/router';
import { UtilisateurDto } from '../../shared/models/dto';
import { AuthStore } from './auth.store';

export function roleGuard(...roles: UtilisateurDto['role'][]): CanActivateFn {
  return () => {
    const auth = inject(AuthStore);
    const router = inject(Router);
    const user = auth.utilisateur();
    if (!user) {
      return router.createUrlTree(['/acces/connexion']);
    }
    return roles.includes(user.role) ? true : router.createUrlTree(['/accueil/accueil']);
  };
}
