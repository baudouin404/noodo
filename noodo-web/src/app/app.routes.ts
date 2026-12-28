/**
 * Table de routage lazy-loaded de NOODO.
 * Protege les pages via authGuard/roleGuard et redirige les chemins inconnus vers /accueil.
 */

import { Routes } from '@angular/router';
import { authGuard } from './core/auth/auth.guard';
import { roleGuard } from './core/auth/role.guard';

export const routes: Routes = [
  // Racine redirigee vers /accueil ; chaque ecran est charge paresseusement (loadComponent) pour reduire le bundle initial.
  {
    path: '',
    pathMatch: 'full',
    redirectTo: 'accueil',
  },
  {
    path: 'admin/connexion',
    loadComponent: () => import('./features/admin/admin-login.component').then((m) => m.AdminLoginComponent),
  },
  // Console d'administration : session valide et role ADMIN ou SUPPORT requis.
  {
    path: 'admin',
    canActivate: [authGuard, roleGuard('ADMIN', 'SUPPORT')],
    loadComponent: () => import('./features/admin/admin-console.component').then((m) => m.AdminConsoleComponent),
  },
  {
    path: 'acces/connexion',
    loadComponent: () => import('./features/acces/auth-page.component').then((m) => m.AuthPageComponent),
    data: { mode: 'connexion' },
  },
  {
    path: 'acces/inscription',
    loadComponent: () => import('./features/acces/auth-page.component').then((m) => m.AuthPageComponent),
    data: { mode: 'inscription' },
  },
  {
    path: 'acces/mot-de-passe',
    canActivate: [authGuard],
    loadComponent: () => import('./features/acces/mot-de-passe-provisoire.component')
      .then((m) => m.MotDePasseProvisoireComponent),
  },
  {
    path: 'accueil',
    canActivate: [authGuard],
    loadComponent: () => import('./features/accueil/dashboard-page.component').then((m) => m.DashboardPageComponent),
  },
  {
    path: 'operations',
    canActivate: [authGuard],
    loadComponent: () => import('./features/operations/operations-page.component').then((m) => m.OperationsPageComponent),
  },
  {
    path: 'tiers',
    canActivate: [authGuard],
    loadComponent: () => import('./features/tiers/tiers-page.component').then((m) => m.TiersPageComponent),
  },
  {
    path: 'factures',
    canActivate: [authGuard],
    loadComponent: () => import('./features/factures/factures-page.component').then((m) => m.FacturesPageComponent),
  },
  {
    path: 'budgets',
    canActivate: [authGuard],
    loadComponent: () => import('./features/budgets/budgets-page.component').then((m) => m.BudgetsPageComponent),
  },
  {
    path: 'epargne',
    canActivate: [authGuard],
    loadComponent: () => import('./features/epargne/epargne-page.component').then((m) => m.EpargnePageComponent),
  },
  {
    path: 'rapports',
    canActivate: [authGuard],
    loadComponent: () => import('./features/rapports/rapports-page.component').then((m) => m.RapportsPageComponent),
  },
  {
    path: 'compte',
    canActivate: [authGuard],
    loadComponent: () => import('./features/compte/compte-page.component').then((m) => m.ComptePageComponent),
  },
  // Route inconnue : retour vers le tableau de bord (authGuard redirigera vers la connexion si necessaire).
  { path: '**', redirectTo: 'accueil' },
];
