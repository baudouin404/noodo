/**
 * Page d'acces (connexion ou inscription selon data.mode).
 * Gere le formulaire, la validation, l'appel API, la connexion hors ligne et la redirection apres session.
 * Proprietes / signaux utilises : `api`, `auth`, `sync`, `network`, `router`, `route`, `erreur`, `enCours`.
 */

import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { finalize, firstValueFrom } from 'rxjs';
import { CategorieDto, TokenPair } from '../../shared/models/dto';
import { ApiClient } from '../../core/http/api';
import { AuthStore } from '../../core/auth/auth.store';
import { SyncEngine } from '../../core/offline/sync-engine';
import { NetworkService } from '../../core/offline/network.service';

type AuthMode = 'connexion' | 'inscription';

@Component({
  selector: 'noodo-auth-page',
  standalone: true,
  imports: [FormsModule, RouterLink],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div class="app-shell">
      <header class="hdr">
        <div class="row"><img class="logo" src="/assets/logo/nodo-logo-negatif-noeud-couleur.png" alt="NOODO" /></div>
        <h1 class="ttl" style="margin-top: 24px">{{ mode === 'inscription' ? 'Créer mon compte' : 'Bienvenue' }}</h1>
        <p class="sub">Une gestion simple de votre activité et de votre foyer.</p>
      </header>

      <main class="body auth-body">
        <section class="card auth-card">
          <form (ngSubmit)="soumettre()" #formulaire="ngForm">
            @if (mode === 'inscription') {
              <div class="fld">
                <label for="nom">Nom et prénoms</label>
                <div class="inp"><input id="nom" name="nom" [(ngModel)]="nom" required maxlength="80" autocomplete="name" /></div>
              </div>
              <div class="fld">
                <label for="activite">Activité</label>
                <div class="inp"><input id="activite" name="activite" [(ngModel)]="activite" required maxlength="60" placeholder="Ex. Restauration" /></div>
              </div>
            }
            <div class="fld">
              <label for="telephone">Numéro de téléphone</label>
              <div class="inp"><input id="telephone" name="telephone" [(ngModel)]="telephone" required inputmode="tel" autocomplete="tel" placeholder="+226 70 00 00 00" /></div>
              <p class="hlp">Format Burkina Faso : +226 suivi de 8 chiffres.</p>
            </div>
            <div class="fld">
              <label for="motDePasse">Mot de passe</label>
              <div class="inp"><input id="motDePasse" name="motDePasse" [(ngModel)]="motDePasse" required minlength="8" [attr.autocomplete]="mode === 'inscription' ? 'new-password' : 'current-password'" type="password" /></div>
              @if (mode === 'inscription') {
                <p class="hlp">8 caractères minimum, avec au moins un chiffre.</p>
              }
            </div>
            @if (mode === 'inscription') {
              <label class="consent-row">
                <input type="checkbox" name="consentement" [(ngModel)]="consentementAccepte" required />
                <span>J’accepte le traitement de mes données pour utiliser NOODO.</span>
              </label>
            }
            @if (erreur()) {
              <p class="banner e" role="alert">{{ erreur() }}</p>
            }
            <button class="btn p auth-submit" type="submit" [disabled]="!formulaire.valid || enCours()">
              {{ enCours() ? 'Veuillez patienter…' : (mode === 'inscription' ? 'Créer mon compte' : 'Se connecter') }}
            </button>
            @if ((!network.online() || auth.sessionLocaleDisponible()) && mode === 'connexion') {
              <p class="hlp">Sans réseau, ouvrez uniquement les saisies chiffrées déjà enregistrées sur cet appareil avec votre mot de passe.</p>
              <button class="btn o auth-submit" type="button" [disabled]="!motDePasse || enCours()" (click)="ouvrirSessionLocale()">
                Ouvrir mes saisies hors ligne
              </button>
            }
          </form>

          <p class="auth-switch">
            @if (mode === 'inscription') {
              Vous avez déjà un compte ? <a routerLink="/acces/connexion">Se connecter</a>
            } @else {
              Nouveau sur NOODO ? <a routerLink="/acces/inscription">Créer un compte</a>
              <span class="admin-link"><a routerLink="/admin/connexion">Accès administration</a></span>
            }
          </p>
        </section>
        <p class="auth-note">NOODO suit vos déclarations. L’application ne détient pas votre argent.</p>
      </main>
    </div>
  `,
  styles: [`
    .auth-body { padding-top: 26px; }
    .auth-card { max-width: 500px; margin: 0 auto; padding: 24px; }
    .auth-submit { margin-top: 8px; }
    .auth-switch { margin-top: 20px; text-align: center; color: var(--muted); font-size: 14px; }
    .auth-switch a { font-weight: 700; }
    .auth-note { max-width: 500px; margin: 18px auto; text-align: center; color: var(--muted); font-size: 13px; }
    .consent-row { display: flex; align-items: flex-start; gap: 10px; margin-bottom: 16px; color: var(--muted); font-size: 14px; line-height: 20px; }
    .consent-row input { width: 20px; height: 20px; flex: none; accent-color: var(--marine); }
  `],
})
export class AuthPageComponent {
  private readonly api = inject(ApiClient);
  readonly auth = inject(AuthStore);
  private readonly sync = inject(SyncEngine);
  readonly network = inject(NetworkService);
  private readonly router = inject(Router);
  private readonly route = inject(ActivatedRoute);

  readonly mode = this.route.snapshot.data['mode'] as AuthMode;
  readonly erreur = signal('');
  readonly enCours = signal(false);
  nom = '';
  activite = '';
  telephone = '';
  motDePasse = '';
  consentementAccepte = false;

  soumettre(): void {
    if (this.enCours()) return;
    this.erreur.set('');
    this.enCours.set(true);
    const telephone = this.normaliserTelephone(this.telephone);
    const requete = this.mode === 'inscription'
      ? this.api.post<TokenPair>('/auth/inscription', {
          nom: this.nom.trim(),
          activite: this.activite.trim(),
          telephone,
          motDePasse: this.motDePasse,
          consentements: [{ type: 'TRAITEMENT', accepte: this.consentementAccepte, versionTexte: 'v1' }],
        })
      : this.api.post<TokenPair>('/auth/connexion', { telephone, motDePasse: this.motDePasse });

    requete.pipe(finalize(() => this.enCours.set(false))).subscribe({
      next: (session) => {
        this.auth.setSession(session);
        void this.finaliserConnexion(session);
      },
      error: (cause: unknown) => {
        if (typeof cause === 'object' && cause !== null && 'statut' in cause && cause.statut === 0) {
          this.auth.sessionLocaleDisponible.set(true);
        }
        this.erreur.set(this.messageErreur(cause));
      },
    });
  }

  private async finaliserConnexion(session: TokenPair): Promise<void> {
    if (session.utilisateur.mdpProvisoire) {
      this.motDePasse = '';
      await this.router.navigate(['/acces/mot-de-passe']);
      return;
    }
    const utilisateurId = session.utilisateur.id;
    if (utilisateurId) {
      try {
        await this.sync.preparer(utilisateurId, this.motDePasse);
        await this.sync.memoriserSessionHorsLigne(session.utilisateur);
        try {
          const categories = await firstValueFrom(this.api.get<CategorieDto[]>('/categories'));
          await this.sync.memoriserCategories(categories);
        } catch (cause) {
          this.sync.erreur.set(cause instanceof Error
            ? cause.message
            : 'Les catégories locales n’ont pas pu être mises à jour.');
        }
      } catch (cause) {
        this.sync.erreur.set(cause instanceof Error
          ? cause.message
          : 'Le stockage hors ligne protégé n’a pas pu être préparé.');
      }
    }
    this.motDePasse = '';
    await this.router.navigate(['/accueil']);
  }

  async ouvrirSessionLocale(): Promise<void> {
    if (!this.motDePasse || this.enCours()) return;
    this.enCours.set(true);
    this.erreur.set('');
    try {
      const utilisateur = await this.sync.restaurerSessionHorsLigne(this.motDePasse);
      this.auth.setSessionHorsLigne(utilisateur);
      this.motDePasse = '';
      await this.router.navigate(['/operations']);
    } catch (cause) {
      this.erreur.set(cause instanceof Error ? cause.message : 'Le stockage hors ligne ne peut pas être déverrouillé.');
    } finally {
      this.enCours.set(false);
    }
  }

  private messageErreur(cause: unknown): string {
    if (typeof cause === 'object' && cause !== null && 'message' in cause && typeof cause.message === 'string') {
      return cause.message;
    }
    return 'La connexion au service a échoué. Vérifiez votre réseau puis réessayez.';
  }

  private normaliserTelephone(value: string): string {
    const compact = value.replace(/\s+/g, '');
    return /^\d{8}$/.test(compact) ? `+226${compact}` : compact;
  }
}
