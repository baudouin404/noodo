/**
 * Page d'accueil tableau de bord.
 * Charge les donnees /tableau-de-bord, affiche les totaux, la courbe, les dernieres operations et les alertes, et propose la deconnexion.
 * Proprietes / signaux utilises : `auth`, `api`, `router`, `donnees`, `chargement`, `erreur`.
 */

import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { Router, RouterLink } from '@angular/router';
import { AuthStore } from '../../core/auth/auth.store';
import { ApiClient } from '../../core/http/api';
import { formatDateFr, formatFcfa } from '../../core/i18n/format';
import { ErreurApi, TableauDeBordDto } from '../../shared/models/dto';

@Component({
  selector: 'noodo-dashboard-page',
  standalone: true,
  imports: [RouterLink],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div class="app-shell">
      <header class="hdr">
        <div class="row sp">
          <div>
            <p class="sub">Bonjour, {{ auth.utilisateur()?.nom }}</p>
            <h1 class="ttl">Votre activité</h1>
          </div>
          <div class="row">
            <a class="ibtn" routerLink="/compte" aria-label="Mon compte">♙</a>
            <button class="ibtn" type="button" aria-label="Se déconnecter" (click)="deconnexion()">↪</button>
          </div>
        </div>
      </header>
      <main class="body">
        @if (erreur()) { <p class="banner e lift" role="alert">{{ erreur() }}</p> }
        <section class="hero lift" aria-label="Résultat net du mois">
          <p class="lbl">Résultat net de trésorerie · {{ donnees()?.periode || 'ce mois' }}</p>
          <p class="big">{{ montant(donnees()?.resultatNet ?? 0) }}</p>
          <p class="sm mut">Recettes encaissées moins dépenses payées</p>
        </section>

        <div class="grid2 metrics">
          <section class="card metric">
            <p class="lbl">Recettes</p>
            <p class="amt in">{{ montant(donnees()?.recettes ?? 0) }}</p>
          </section>
          <section class="card metric">
            <p class="lbl">Dépenses</p>
            <p class="amt out">{{ montant(donnees()?.depenses ?? 0) }}</p>
          </section>
        </div>

        <div class="sec">
          <h2 class="h2">Dernières opérations</h2>
          <a routerLink="/operations">Tout voir</a>
        </div>
        <section class="card">
          @if (chargement()) {
            <p class="sm mut">Chargement de vos données…</p>
          } @else if ((donnees()?.dernieresOperations?.length ?? 0) === 0) {
            <div class="empty">
              <h3 class="h3">Aucune opération pour le moment</h3>
              <p class="sm mut">Ajoutez une vente ou une dépense pour commencer votre suivi.</p>
              <a class="btn p create-link" routerLink="/operations">Ajouter une opération</a>
            </div>
          } @else {
            @for (operation of donnees()?.dernieresOperations ?? []; track operation.id) {
              <article class="item">
                <div class="av" [class.b]="operation.statut !== 'ANNULEE' && !operation.estAnnulation && operation.type === 'RECETTE'" [class.o]="operation.statut !== 'ANNULEE' && !operation.estAnnulation && operation.type === 'DEPENSE'" [class.n]="operation.statut === 'ANNULEE' || operation.estAnnulation">
                  {{ operation.estAnnulation ? '↩' : (operation.statut === 'ANNULEE' ? '×' : (operation.type === 'RECETTE' ? '+' : '−')) }}
                </div>
                <div>
                  <p class="t">{{ operation.estAnnulation ? 'Annulation · ' : (operation.statut === 'ANNULEE' ? 'Annulée · ' : '') }}{{ operation.libelle || operation.categorie?.nom || 'Opération' }}</p>
                  <p class="s">{{ operation.estAnnulation ? 'Écriture de contrepassation' : (operation.statut === 'ANNULEE' ? 'Opération annulée' : (operation.categorie?.nom || 'Sans catégorie')) }} · {{ operation.destination === 'FOYER' ? 'Foyer' : 'Activité' }} · {{ date(operation.dateOperation) }}</p>
                </div>
                <p class="amt" [class.in]="operation.statut !== 'ANNULEE' && !operation.estAnnulation && operation.type === 'RECETTE'" [class.out]="operation.statut !== 'ANNULEE' && !operation.estAnnulation && operation.type === 'DEPENSE'" [class.neutral]="operation.statut === 'ANNULEE' || operation.estAnnulation">
                  {{ operation.estAnnulation ? 'Annulation ' : (operation.statut === 'ANNULEE' ? 'Annulée ' : '') }}{{ montant(operation.montant) }}
                </p>
              </article>
            }
          }
        </section>
        <div class="sec">
          <h2 class="h2">Clients et fournisseurs</h2>
          <a routerLink="/tiers">Gérer</a>
        </div>
        <div class="sec">
          <h2 class="h2">Factures et règlements</h2>
          <a routerLink="/factures">Consulter</a>
        </div>
        <div class="sec">
          <h2 class="h2">Budgets et alertes</h2>
          <a routerLink="/budgets">
            {{ donnees()?.nbNotificationsNonLues ? donnees()?.nbNotificationsNonLues + ' nouvelle(s)' : 'Consulter' }}
          </a>
        </div>
        <div class="sec">
          <h2 class="h2">Objectifs d’épargne</h2>
          <a routerLink="/epargne">Suivre</a>
        </div>
        <div class="sec">
          <h2 class="h2">Rapports et résultats</h2>
          <a routerLink="/rapports">Consulter</a>
        </div>
        <div class="sec">
          <h2 class="h2">Profil et accès</h2>
          <a routerLink="/compte">Gérer mon compte</a>
        </div>
        <nav class="tab dense" aria-label="Navigation principale">
          <a class="on" routerLink="/accueil" aria-current="page"><span>⌂</span>Accueil</a>
          <a routerLink="/operations"><span>＋</span>Opérations</a>
          <a routerLink="/tiers"><span>♧</span>Tiers</a>
          <a routerLink="/factures"><span>▤</span>Factures</a>
          <a routerLink="/budgets"><span>◉</span>Budgets</a>
          <a routerLink="/epargne"><span>◎</span>Épargne</a>
          <a routerLink="/rapports"><span>▥</span>Rapports</a>
        </nav>
      </main>
    </div>
  `,
  styles: [`
    .metrics { margin-top: 14px; }
    .metric { min-width: 0; }
    .metric .amt { margin-top: 8px; font-size: 17px; }
    .create-link { width: auto; margin: 14px auto 0; padding: 0 18px; font-size: 14px; }
    .item .amt { white-space: nowrap; font-size: 14px; }
    .amt.neutral { color: var(--muted); }
  `],
})
export class DashboardPageComponent {
  readonly auth = inject(AuthStore);
  private readonly api = inject(ApiClient);
  private readonly router = inject(Router);
  readonly donnees = signal<TableauDeBordDto | null>(null);
  readonly chargement = signal(true);
  readonly erreur = signal('');

  constructor() {
    this.api.get<TableauDeBordDto>('/tableau-de-bord').subscribe({
      next: (data) => {
        this.donnees.set(data);
        this.chargement.set(false);
      },
      error: (cause: ErreurApi) => {
        this.erreur.set(cause.message);
        this.chargement.set(false);
      },
    });
  }

  montant(value: number): string { return formatFcfa(value); }
  date(value: string): string { return formatDateFr(value); }
  deconnexion(): void {
    this.api.post<void>('/auth/deconnexion', {}).subscribe({
      next: () => {
        this.auth.logoutLocal();
        void this.router.navigate(['/acces/connexion']);
      },
      error: (cause: ErreurApi) => this.erreur.set(cause.message),
    });
  }
}
