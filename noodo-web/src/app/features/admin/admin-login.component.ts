/**
 * Page de connexion administrateur avec telephone, mot de passe et code TOTP.
 * Proprietes / signaux utilises : `api`, `router`, `auth`, `enCours`, `erreur`.
 */

import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { Router } from '@angular/router';
import { finalize } from 'rxjs';
import { AuthStore } from '../../core/auth/auth.store';
import { ApiClient } from '../../core/http/api';
import { TokenPair } from '../../shared/models/dto';

@Component({
  selector: 'noodo-admin-login',
  standalone: true,
  imports: [FormsModule],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <main class="login-shell">
      <section class="login-card">
        <p class="eyebrow">NOODO · ADMINISTRATION</p>
        <h1>Connexion sécurisée</h1>
        <p class="hint">Utilisez votre identifiant, votre mot de passe et le code à 6 chiffres de votre application TOTP.</p>
        <form (ngSubmit)="soumettre()" #form="ngForm">
          <label for="telephone">Téléphone administrateur</label>
          <input id="telephone" name="telephone" [(ngModel)]="telephone" required autocomplete="username"
                 inputmode="tel" placeholder="+226 70 00 00 00" />
          <label for="motDePasse">Mot de passe</label>
          <input id="motDePasse" name="motDePasse" [(ngModel)]="motDePasse" required type="password"
                 autocomplete="current-password" />
          <label for="codeMfa">Code TOTP</label>
          <input id="codeMfa" name="codeMfa" [(ngModel)]="codeMfa" required pattern="[0-9]{6}"
                 inputmode="numeric" autocomplete="one-time-code" maxlength="6" />
          @if (erreur()) { <p class="error" role="alert">{{ erreur() }}</p> }
          <button type="submit" [disabled]="!form.valid || enCours()">
            {{ enCours() ? 'Vérification…' : 'Se connecter' }}
          </button>
        </form>
      </section>
    </main>
  `,
  styles: [`
    .login-shell { min-height: 100dvh; display: grid; place-items: center; padding: 24px; background: #f3f6f7; }
    .login-card { width: min(100%, 440px); background: white; border-radius: 18px; padding: 30px; box-shadow: 0 12px 36px #153b4a1a; }
    .eyebrow { color: #0c6070; font-size: 12px; font-weight: 800; letter-spacing: .12em; }
    h1 { margin: 8px 0; color: #153b4a; }
    .hint { color: #5d6c71; line-height: 1.5; margin-bottom: 24px; }
    label { display: block; font-size: 14px; font-weight: 700; margin: 16px 0 6px; }
    input { box-sizing: border-box; width: 100%; padding: 12px; border: 1px solid #cbd6da; border-radius: 9px; font: inherit; }
    button { width: 100%; margin-top: 22px; padding: 13px; border: 0; border-radius: 9px; background: #0c6070; color: white; font: inherit; font-weight: 700; cursor: pointer; }
    button:disabled { opacity: .55; cursor: not-allowed; }
    .error { padding: 10px; color: #8c2525; background: #fff0ef; border-radius: 8px; }
  `],
})
export class AdminLoginComponent {
  private readonly api = inject(ApiClient);
  private readonly router = inject(Router);
  private readonly auth = inject(AuthStore);

  readonly enCours = signal(false);
  readonly erreur = signal('');
  telephone = '';
  motDePasse = '';
  codeMfa = '';

  soumettre(): void {
    if (this.enCours()) return;
    this.erreur.set('');
    this.enCours.set(true);
    this.api.post<TokenPair>('/admin/auth/connexion', {
      telephone: this.telephone.replace(/\s+/g, ''),
      motDePasse: this.motDePasse,
      codeMfa: this.codeMfa,
    }).pipe(finalize(() => this.enCours.set(false))).subscribe({
      next: (session) => {
        this.motDePasse = '';
        this.codeMfa = '';
        this.auth.setSession(session);
        void this.router.navigate(['/admin']);
      },
      error: (cause: unknown) => {
        this.motDePasse = '';
        this.codeMfa = '';
        const message = cause instanceof Error
          ? cause.message
          : typeof cause === 'object' && cause !== null && 'message' in cause && typeof cause.message === 'string'
            ? cause.message
            : 'Connexion refusée. Vérifiez vos identifiants et le code TOTP.';
        this.erreur.set(message);
      },
    });
  }
}
