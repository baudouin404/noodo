/**
 * Store de session base sur les signals Angular.
 * Conserve le jeton d'acces en memoire, l'utilisateur, le compte, les droits et les indicateurs hors ligne.
 * Expose estConnectee/estPremium et orchestre refreshOnce() (mutualise) et logoutLocal().
 * Proprietes / signaux utilises : `api`, `token`, `utilisateur`, `compte`, `droits`, `modeHorsLigne`, `sessionLocaleDisponible`, `estConnectee`, `estPremium`.
 */

import { Injectable, computed, inject, signal } from '@angular/core';
import { Observable, catchError, finalize, map, of, shareReplay, tap, throwError } from 'rxjs';
import { CompteDto, DroitsDto, TokenPair, UtilisateurDto } from '../../shared/models/dto';
import { ApiClient } from '../http/api';
import { lock } from '../offline/crypto';

@Injectable({ providedIn: 'root' })
export class AuthStore {
  private readonly api = inject(ApiClient);
  private refreshInFlight$: Observable<string> | null = null;

  // Le jeton d'acces reste uniquement en memoire (jamais dans localStorage) ; le refresh est un cookie HttpOnly.
  readonly token = signal<string | null>(null);
  readonly utilisateur = signal<UtilisateurDto | null>(null);
  readonly compte = signal<CompteDto | null>(null);
  readonly droits = signal<DroitsDto | null>(null);
  readonly modeHorsLigne = signal(false);
  readonly sessionLocaleDisponible = signal(false);

  readonly estConnectee = computed(() => this.utilisateur() !== null && (this.token() !== null || this.modeHorsLigne()));
  readonly estPremium = computed(() => this.compte()?.offre === 'PREMIUM');

  // Au demarrage : tente un refresh silencieux ; en cas d'erreur reseau (statut 0), signale qu'une session locale hors ligne existe.
  restaurerSession(): Observable<string | null> {
    return this.refreshOnce().pipe(
      catchError((cause: unknown) => {
        this.logoutLocal();
        if (typeof cause === 'object' && cause !== null && 'statut' in cause && cause.statut === 0) {
          this.sessionLocaleDisponible.set(true);
        }
        return of(null);
      })
    );
  }

  setSession(pair: TokenPair): void {
    this.token.set(pair.accessToken);
    this.utilisateur.set(pair.utilisateur);
    this.modeHorsLigne.set(false);
    this.sessionLocaleDisponible.set(false);
  }

  setSessionHorsLigne(utilisateur: UtilisateurDto): void {
    this.token.set(null);
    this.utilisateur.set(utilisateur);
    this.compte.set(null);
    this.droits.set(null);
    this.modeHorsLigne.set(true);
    this.sessionLocaleDisponible.set(false);
  }

  // Mutualise les appels concurrents de refresh : un seul POST /auth/rafraichir en vol, partage via shareReplay(1).
  refreshOnce(): Observable<string> {
    if (!this.refreshInFlight$) {
      this.refreshInFlight$ = this.api.post<TokenPair>('/auth/rafraichir', {}).pipe(
        tap((pair) => this.setSession(pair)),
        map((pair) => pair.accessToken),
        catchError((err) => {
          this.logoutLocal();
          return throwError(() => err);
        }),
        finalize(() => {
          this.refreshInFlight$ = null;
        }),
        shareReplay(1)
      );
    }
    return this.refreshInFlight$;
  }

  // Deconnexion locale : purge les signaux de session et verrouille le coffre chiffre en memoire.
  logoutLocal(): void {
    this.token.set(null);
    this.utilisateur.set(null);
    this.compte.set(null);
    this.droits.set(null);
    this.modeHorsLigne.set(false);
    this.sessionLocaleDisponible.set(false);
    lock();
  }
}
