/**
 * Page imposant le changement du mot de passe provisoire avant l'acces aux fonctionnalites.
 * Proprietes / signaux utilises : `api`, `router`, `sync`, `auth`, `erreur`, `enCours`.
 */

import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { Router } from '@angular/router';
import { finalize, firstValueFrom } from 'rxjs';
import { AuthStore } from '../../core/auth/auth.store';
import { ApiClient } from '../../core/http/api';
import { SyncEngine } from '../../core/offline/sync-engine';
import { CategorieDto, TokenPair } from '../../shared/models/dto';

@Component({
  selector: 'noodo-mot-de-passe-provisoire',
  standalone: true,
  imports: [FormsModule],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div class="app-shell">
      <header class="hdr">
        <p class="sub">Sécurisation de votre compte</p>
        <h1 class="ttl">Choisissez un nouveau mot de passe</h1>
      </header>
      <main class="body">
        <section class="card">
          <p>Votre mot de passe provisoire ne peut servir qu’à cette étape. Définissez-en un nouveau d’au moins 12 caractères.</p>
          <form (ngSubmit)="changer()" #form="ngForm">
            <div class="fld">
              <label for="motDePasseActuel">Mot de passe provisoire</label>
              <div class="inp"><input id="motDePasseActuel" name="motDePasseActuel" type="password"
                [(ngModel)]="motDePasseActuel" required autocomplete="current-password" /></div>
            </div>
            <div class="fld">
              <label for="nouveauMotDePasse">Nouveau mot de passe</label>
              <div class="inp"><input id="nouveauMotDePasse" name="nouveauMotDePasse" type="password"
                [(ngModel)]="nouveauMotDePasse" required minlength="12" autocomplete="new-password" /></div>
            </div>
            <div class="fld">
              <label for="confirmation">Confirmer le nouveau mot de passe</label>
              <div class="inp"><input id="confirmation" name="confirmation" type="password"
                [(ngModel)]="confirmation" required minlength="12" autocomplete="new-password" /></div>
            </div>
            @if (erreur()) { <p class="banner e" role="alert">{{ erreur() }}</p> }
            <button class="btn p" type="submit" [disabled]="!form.valid || enCours()">
              {{ enCours() ? 'Mise à jour…' : 'Enregistrer et continuer' }}
            </button>
          </form>
        </section>
      </main>
    </div>
  `,
})
export class MotDePasseProvisoireComponent {
  private readonly api = inject(ApiClient);
  private readonly router = inject(Router);
  private readonly sync = inject(SyncEngine);
  private readonly auth = inject(AuthStore);

  readonly erreur = signal('');
  readonly enCours = signal(false);
  motDePasseActuel = '';
  nouveauMotDePasse = '';
  confirmation = '';

  changer(): void {
    this.erreur.set('');
    if (this.nouveauMotDePasse !== this.confirmation) {
      this.erreur.set('Les deux nouveaux mots de passe ne correspondent pas.');
      return;
    }
    this.enCours.set(true);
    const nouveauMotDePasse = this.nouveauMotDePasse;
    this.api.put<TokenPair>('/auth/mot-de-passe', {
      motDePasseActuel: this.motDePasseActuel,
      nouveauMotDePasse,
    }).pipe(finalize(() => this.enCours.set(false))).subscribe({
      next: (session) => {
        this.auth.setSession(session);
        void this.finaliserChangement(session, nouveauMotDePasse);
      },
      error: (cause: unknown) => this.erreur.set(this.messageErreur(cause)),
    });
  }

  private async finaliserChangement(session: TokenPair, motDePasse: string): Promise<void> {
    try {
      await this.sync.preparer(session.utilisateur.id, motDePasse);
      await this.sync.memoriserSessionHorsLigne(session.utilisateur);
      const categories = await firstValueFrom(this.api.get<CategorieDto[]>('/categories'));
      await this.sync.memoriserCategories(categories);
    } catch (cause) {
      this.sync.erreur.set(cause instanceof Error
        ? cause.message
        : 'Le stockage hors ligne protégé n’a pas pu être préparé.');
    }
    this.motDePasseActuel = '';
    this.nouveauMotDePasse = '';
    this.confirmation = '';
    await this.router.navigate(['/accueil']);
  }

  private messageErreur(cause: unknown): string {
    if (typeof cause === 'object' && cause !== null && 'message' in cause && typeof cause.message === 'string') {
      return cause.message;
    }
    return 'Le changement de mot de passe a échoué. Vérifiez le mot de passe provisoire puis réessayez.';
  }
}
