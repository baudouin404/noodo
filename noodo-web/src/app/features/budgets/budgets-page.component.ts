/**
 * Page de gestion des budgets mensuels par categorie.
 * Charge budgets/categories/notifications, cree et modifie les plafonds, marque les notifications lues et affiche l'etat premium.
 * Proprietes / signaux utilises : `api`, `budgets`, `categories`, `notifications`, `chargement`, `enCours`, `premiumRequis`, `accesRefuse`, `erreur`, `confirmation`, `budgetModifieId`, `suppressionConfirmeeId`.
 */

import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { forkJoin } from 'rxjs';
import { ApiClient } from '../../core/http/api';
import { formatFcfa } from '../../core/i18n/format';
import {
  BudgetDto,
  CategorieDto,
  CreationBudget,
  ErreurApi,
  ModificationBudget,
  NotificationDto,
} from '../../shared/models/dto';

@Component({
  selector: 'noodo-budgets-page',
  standalone: true,
  imports: [FormsModule, RouterLink],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div class="app-shell">
      <header class="hdr">
        <div class="row sp">
          <div>
            <p class="sub">Limites de dépenses par catégorie</p>
            <h1 class="ttl">Budgets</h1>
          </div>
          <a class="ibtn" routerLink="/accueil" aria-label="Retour à l’accueil">⌂</a>
        </div>
      </header>
      <main class="body">
        @if (erreur()) { <p class="banner e lift" role="alert">{{ erreur() }}</p> }
        @if (confirmation()) { <p class="banner i lift" role="status">{{ confirmation() }}</p> }

        @if (premiumRequis()) {
          <section class="card premium-card lift" aria-labelledby="premium-title">
            <p class="premium-icon" aria-hidden="true">✦</p>
            <h2 class="h2" id="premium-title">Budgets réservés à Premium</h2>
            <p class="sm mut">Les plafonds par catégorie et leurs alertes sont inclus dans l’offre Premium. Vos opérations restent accessibles depuis le journal.</p>
            <a class="btn o" routerLink="/accueil">Retour à l’accueil</a>
          </section>
        } @else if (accesRefuse()) {
          <section class="card premium-card lift" aria-labelledby="access-title">
            <h2 class="h2" id="access-title">Accès réservé à la propriétaire</h2>
            <p class="sm mut">Seule la propriétaire du compte peut gérer les budgets et consulter leurs alertes.</p>
            <a class="btn o" routerLink="/accueil">Retour à l’accueil</a>
          </section>
        } @else {
          <section class="card form-card lift">
            <div class="row sp form-heading">
              <h2 class="h2">{{ budgetModifieId() ? 'Modifier le budget' : 'Créer un budget' }}</h2>
              <label class="period-field" for="periode">Mois</label>
            </div>
            <div class="inp period-input">
              <input id="periode" name="periode" type="month" [(ngModel)]="periode" (change)="changerPeriode()" />
            </div>
            <form (ngSubmit)="enregistrerBudget()" #formBudget="ngForm">
              <div class="fld">
                <label for="categorieBudget">Catégorie de dépense</label>
                <div class="inp">
                  <select id="categorieBudget" name="categorieBudget" [(ngModel)]="categorieId" required [disabled]="!!budgetModifieId()">
                    <option value="" disabled>Choisir une catégorie</option>
                    @for (categorie of categoriesDepense(); track categorie.id) {
                      <option [value]="categorie.id">{{ categorie.nom }}</option>
                    }
                  </select>
                </div>
                @if (categoriesDepense().length === 0 && !chargement()) {
                  <p class="hlp">Ajoutez d’abord une catégorie de dépense dans les opérations.</p>
                }
              </div>
              <div class="fld">
                <label for="plafond">Plafond mensuel</label>
                <div class="inp"><input id="plafond" name="plafond" [(ngModel)]="plafond" type="number" min="1" step="1" required /><span class="sfx">FCFA</span></div>
              </div>
              <div class="fld">
                <label for="seuilPct">Alerter à partir de</label>
                <div class="inp"><input id="seuilPct" name="seuilPct" [(ngModel)]="seuilPct" type="number" min="50" max="99" step="1" required /><span class="sfx">%</span></div>
                <p class="hlp">Seuil par défaut : 80 %. Une alerte distincte signale le plafond atteint.</p>
              </div>
              <div class="form-actions">
                @if (budgetModifieId()) {
                  <button class="btn o" type="button" (click)="annulerModification()">Annuler</button>
                }
                <button class="btn p" type="submit" [disabled]="!formBudget.valid || enCours() || !valeursBudgetValides() || (!budgetModifieId() && categoriesDepense().length === 0)">
                  {{ enCours() ? 'Enregistrement…' : (budgetModifieId() ? 'Enregistrer les changements' : 'Créer le budget') }}
                </button>
              </div>
            </form>
          </section>

          <div class="sec">
            <h2 class="h2">Suivi du mois</h2>
            <span class="sm mut">{{ periode }}</span>
          </div>
          <section class="card">
            @if (chargement()) {
              <p class="sm mut">Chargement de vos budgets…</p>
            } @else if (budgets().length === 0) {
              <div class="empty">
                <h3 class="h3">Aucun budget pour ce mois</h3>
                <p class="sm mut">Créez un plafond pour suivre vos dépenses confirmées par catégorie.</p>
              </div>
            } @else {
              @for (budget of budgets(); track budget.id) {
                <article class="budget-item">
                  <div class="budget-heading">
                    <div>
                      <h3 class="h3">{{ budget.categorie.nom }}</h3>
                      <p class="s">{{ montant(budget.consomme) }} dépensés sur {{ montant(budget.plafond) }}</p>
                    </div>
                    <strong class="pct" [class.over]="budget.pct >= 100">{{ pourcentage(budget.pct) }} %</strong>
                  </div>
                  <div class="meter" role="progressbar" [attr.aria-label]="'Consommation du budget ' + budget.categorie.nom"
                       aria-valuemin="0" aria-valuemax="100" [attr.aria-valuenow]="progression(budget.pct)">
                    <span [class.over]="budget.pct >= 100" [style.width.%]="progression(budget.pct)"></span>
                  </div>
                  <p class="s threshold">Alerte réglée à {{ budget.seuilPct }} %</p>
                  <div class="budget-actions">
                    <button class="text-action" type="button" (click)="modifier(budget)">Modifier</button>
                    @if (suppressionConfirmeeId() === budget.id) {
                      <button class="text-action danger-action" type="button" (click)="supprimer(budget)">Confirmer la suppression</button>
                      <button class="text-action muted-action" type="button" (click)="annulerSuppression()">Garder</button>
                    } @else {
                      <button class="text-action muted-action" type="button" (click)="confirmerSuppression(budget)">Supprimer</button>
                    }
                  </div>
                </article>
              }
            }
          </section>

          <div class="sec">
            <h2 class="h2">Alertes</h2>
            @if (notifications().length > 0) { <span class="count">{{ notifications().length }}</span> }
          </div>
          <section class="card">
            @if (notifications().length === 0) {
              <p class="sm mut">Aucune nouvelle alerte de budget.</p>
            } @else {
              @for (notification of notifications(); track notification.id) {
                <article class="notice">
                  <div class="notice-mark" aria-hidden="true">{{ notification.type === 'BUDGET_100' ? '!' : '↗' }}</div>
                  <div class="notice-copy">
                    <h3 class="h3">{{ notification.titre }}</h3>
                    <p class="sm mut">{{ notification.corps }}</p>
                  </div>
                  <button class="text-action" type="button" (click)="marquerLue(notification)">Lu</button>
                </article>
              }
            }
          </section>
        }

        <nav class="tab dense" aria-label="Navigation principale">
          <a routerLink="/accueil"><span>⌂</span>Accueil</a>
          <a routerLink="/operations"><span>＋</span>Opérations</a>
          <a routerLink="/tiers"><span>♧</span>Tiers</a>
          <a routerLink="/factures"><span>▤</span>Factures</a>
          <a class="on" routerLink="/budgets" aria-current="page"><span>◉</span>Budgets</a>
          <a routerLink="/epargne"><span>◎</span>Épargne</a>
          <a routerLink="/rapports"><span>▥</span>Rapports</a>
        </nav>
      </main>
    </div>
  `,
  styles: [`
    .form-card { margin-top: -20px; }
    .form-heading { align-items: center; }
    .form-heading .h2 { margin: 0; }
    .period-field { color: var(--muted); font-size: 12px; }
    .period-input { margin-top: 8px; }
    .form-actions { display: flex; gap: 8px; }
    .form-actions .btn { flex: 1; }
    .budget-item { padding: 14px 0; border-bottom: 1px solid var(--line); }
    .budget-item:first-child { padding-top: 0; }
    .budget-item:last-child { padding-bottom: 0; border-bottom: 0; }
    .budget-heading { display: flex; align-items: flex-start; justify-content: space-between; gap: 10px; }
    .budget-heading .h3 { margin-bottom: 4px; }
    .budget-heading .s { margin: 0; }
    .pct { color: var(--wax); white-space: nowrap; }
    .pct.over { color: var(--err); }
    .meter { height: 9px; margin: 12px 0 6px; border-radius: 999px; overflow: hidden; background: var(--canvas); }
    .meter span { display: block; height: 100%; border-radius: inherit; background: var(--wax); transition: width .2s ease; }
    .meter span.over { background: var(--err); }
    .threshold { margin: 0; }
    .budget-actions { display: flex; justify-content: flex-end; gap: 14px; margin-top: 8px; }
    .text-action { border: 0; padding: 4px 0; background: transparent; color: var(--wax); font-size: 12px; font-weight: 700; }
    .muted-action { color: var(--muted); }
    .danger-action { color: var(--err); }
    .notice { display: flex; align-items: flex-start; gap: 10px; padding: 12px 0; border-bottom: 1px solid var(--line); }
    .notice:first-child { padding-top: 0; }
    .notice:last-child { padding-bottom: 0; border: 0; }
    .notice-mark { display: grid; flex: none; width: 30px; height: 30px; place-items: center; border-radius: 50%; background: var(--wax-100); color: var(--wax); font-weight: 700; }
    .notice-copy { flex: 1; min-width: 0; }
    .notice-copy .h3 { margin: 0 0 4px; }
    .notice-copy p { margin: 0; }
    .count { color: var(--muted); font-size: 12px; }
    .premium-card { margin-top: -20px; text-align: center; }
    .premium-icon { color: var(--wax); font-size: 30px; }
    .premium-card .sm { margin: 10px 0 18px; }
  `],
})
export class BudgetsPageComponent {
  private readonly api = inject(ApiClient);
  readonly budgets = signal<BudgetDto[]>([]);
  readonly categories = signal<CategorieDto[]>([]);
  readonly notifications = signal<NotificationDto[]>([]);
  readonly chargement = signal(true);
  readonly enCours = signal(false);
  readonly premiumRequis = signal(false);
  readonly accesRefuse = signal(false);
  readonly erreur = signal('');
  readonly confirmation = signal('');
  readonly budgetModifieId = signal<string | null>(null);
  readonly suppressionConfirmeeId = signal<string | null>(null);

  periode = this.periodeLocale();
  categorieId = '';
  plafond: number | null = null;
  seuilPct = 80;

  constructor() {
    this.charger();
  }

  categoriesDepense(): CategorieDto[] {
    return this.categories().filter((categorie) => categorie.active && categorie.type === 'DEPENSE');
  }

  valeursBudgetValides(): boolean {
    return Number.isSafeInteger(Number(this.plafond)) && Number(this.plafond) > 0
      && Number.isInteger(Number(this.seuilPct)) && Number(this.seuilPct) >= 50 && Number(this.seuilPct) <= 99;
  }

  charger(): void {
    this.chargement.set(true);
    this.erreur.set('');
    this.premiumRequis.set(false);
    this.accesRefuse.set(false);
    this.api.get<BudgetDto[]>('/budgets', { periode: this.periode }).subscribe({
      next: (budgets) => {
        this.budgets.set(budgets);
        forkJoin({
          categories: this.api.get<CategorieDto[]>('/categories', { type: 'DEPENSE' }),
          notifications: this.api.get<NotificationDto[]>('/notifications', { nonLuesSeules: true }),
        }).subscribe({
          next: (resultat) => {
            this.categories.set(resultat.categories);
            this.notifications.set(resultat.notifications);
            this.chargement.set(false);
          },
          error: (cause: ErreurApi) => {
            this.erreur.set(cause.message);
            this.chargement.set(false);
          },
        });
      },
      error: (cause: ErreurApi) => {
        if (cause.code === 'PREMIUM_REQUIS') {
          this.premiumRequis.set(true);
        } else if (cause.code === 'INTERDIT') {
          this.accesRefuse.set(true);
        } else {
          this.erreur.set(cause.message);
        }
        this.chargement.set(false);
      },
    });
  }

  changerPeriode(): void {
    this.annulerModification();
    this.charger();
  }

  enregistrerBudget(): void {
    if (!this.valeursBudgetValides() || (!this.budgetModifieId() && !this.categorieId)) {
      this.erreur.set('Vérifiez la catégorie, le plafond et le seuil du budget.');
      return;
    }
    this.enCours.set(true);
    this.erreur.set('');
    const id = this.budgetModifieId();
    if (id) {
      const payload: ModificationBudget = { plafond: Number(this.plafond), seuilPct: Number(this.seuilPct) };
      this.api.put<BudgetDto>(`/budgets/${id}`, payload).subscribe({
        next: (budget) => {
          this.budgets.update((items) => items.map((item) => item.id === budget.id ? budget : item));
          this.apresEnregistrement('Budget modifié.');
        },
        error: (cause: ErreurApi) => this.echec(cause),
      });
      return;
    }
    const payload: CreationBudget = {
      categorieId: this.categorieId,
      periode: this.periode,
      plafond: Number(this.plafond),
      seuilPct: Number(this.seuilPct),
    };
    this.api.post<BudgetDto>('/budgets', payload).subscribe({
      next: (budget) => {
        this.budgets.update((items) => [...items, budget].sort((a, b) => a.categorie.nom.localeCompare(b.categorie.nom)));
        this.apresEnregistrement('Budget créé.');
      },
      error: (cause: ErreurApi) => this.echec(cause),
    });
  }

  modifier(budget: BudgetDto): void {
    this.budgetModifieId.set(budget.id);
    this.categorieId = budget.categorie.id;
    this.plafond = budget.plafond;
    this.seuilPct = budget.seuilPct;
    this.erreur.set('');
    this.confirmation.set('');
  }

  annulerModification(): void {
    this.budgetModifieId.set(null);
    this.categorieId = '';
    this.plafond = null;
    this.seuilPct = 80;
  }

  confirmerSuppression(budget: BudgetDto): void {
    this.suppressionConfirmeeId.set(budget.id);
    this.confirmation.set('');
  }

  annulerSuppression(): void {
    this.suppressionConfirmeeId.set(null);
  }

  supprimer(budget: BudgetDto): void {
    this.enCours.set(true);
    this.api.delete<void>(`/budgets/${budget.id}`).subscribe({
      next: () => {
        this.budgets.update((items) => items.filter((item) => item.id !== budget.id));
        this.suppressionConfirmeeId.set(null);
        if (this.budgetModifieId() === budget.id) this.annulerModification();
        this.enCours.set(false);
        this.confirmation.set('Budget supprimé.');
      },
      error: (cause: ErreurApi) => this.echec(cause),
    });
  }

  marquerLue(notification: NotificationDto): void {
    this.api.post<NotificationDto>(`/notifications/${notification.id}/lecture`, {}).subscribe({
      next: () => this.notifications.update((items) => items.filter((item) => item.id !== notification.id)),
      error: (cause: ErreurApi) => this.erreur.set(cause.message),
    });
  }

  progression(pct: number): number { return Math.min(100, Math.max(0, pct)); }
  pourcentage(pct: number): string { return new Intl.NumberFormat('fr-FR', { maximumFractionDigits: 1 }).format(pct); }
  montant(value: number): string { return formatFcfa(value); }

  private apresEnregistrement(message: string): void {
    this.enCours.set(false);
    this.budgetModifieId.set(null);
    this.categorieId = '';
    this.plafond = null;
    this.seuilPct = 80;
    this.confirmation.set(message);
    this.api.get<NotificationDto[]>('/notifications', { nonLuesSeules: true }).subscribe({
      next: (items) => this.notifications.set(items),
      error: (cause: ErreurApi) => this.erreur.set(cause.message),
    });
  }

  private echec(cause: ErreurApi): void {
    this.enCours.set(false);
    this.erreur.set(cause.message);
  }

  private periodeLocale(): string {
    const aujourdHui = new Date();
    return `${aujourdHui.getFullYear()}-${String(aujourdHui.getMonth() + 1).padStart(2, '0')}`;
  }
}
