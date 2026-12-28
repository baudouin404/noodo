/**
 * Page d'epargne regroupant les noeuds (objectifs), les versements, les defis, les badges et les tontines avec leurs cotisations.
 * Proprietes / signaux utilises : `api`, `noeuds`, `defis`, `tontines`, `badges`, `categories`, `chargement`, `enCours`, `accesRefuse`, `erreur`, `confirmation`, `noeudEnEditionId`, `versementOuvertId`, `historiqueOuvertId`, `noeudClotureId`, `tontineCotisationId`.
 */

import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { forkJoin } from 'rxjs';
import { ApiClient } from '../../core/http/api';
import { formatDateFr, formatFcfa } from '../../core/i18n/format';
import {
  BadgeDto,
  CategorieDto,
  DefiDto,
  ErreurApi,
  NoeudCreation,
  NoeudDto,
  NoeudModification,
  TontineDto,
  VersementCreation,
  VersementDto,
} from '../../shared/models/dto';

type MoyenVersement = VersementCreation['moyen'];

@Component({
  selector: 'noodo-epargne-page',
  standalone: true,
  imports: [FormsModule, RouterLink],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div class="app-shell">
      <header class="hdr">
        <div class="row sp">
          <div>
            <p class="sub">Objectifs, défis, badges et tontines</p>
            <h1 class="ttl">Épargne</h1>
          </div>
          <a class="ibtn" routerLink="/accueil" aria-label="Retour à l’accueil">⌂</a>
        </div>
      </header>
      <main class="body">
        @if (erreur()) { <p class="banner e lift" role="alert">{{ erreur() }}</p> }
        @if (confirmation()) { <p class="banner i lift" role="status">{{ confirmation() }}</p> }

        @if (!accesRefuse()) {
          @if (badges().length > 0) {
            <section class="card badges-card lift">
              <h2 class="h2">Mes badges</h2>
              <div class="badges-grid">
                @for (badge of badges(); track badge.code) {
                  <span class="badge-pill" [class.obtenu]="badge.obtenu" [title]="badge.description">
                    {{ badge.obtenu ? '★' : '○' }} {{ badge.titre }}
                  </span>
                }
              </div>
            </section>
          }

          <section class="card form-card">
            <h2 class="h2">{{ noeudEnEditionId() ? 'Modifier l’objectif' : 'Créer un objectif' }}</h2>
            <p class="sm mut intro">Un Nœud est une enveloppe de suivi. NOODO ne détient pas l’argent et aucun transfert n’est effectué.</p>
            <form (ngSubmit)="enregistrerNoeud()" #formNoeud="ngForm">
              <div class="fld">
                <label for="nomNoeud">Nom de l’objectif</label>
                <div class="inp"><input id="nomNoeud" name="nomNoeud" [(ngModel)]="nom" maxlength="60" required /></div>
              </div>
              <div class="fld">
                <label for="cibleNoeud">Montant à atteindre</label>
                <div class="inp"><input id="cibleNoeud" name="cibleNoeud" [(ngModel)]="cible" type="number" min="1" step="1" required /><span class="sfx">FCFA</span></div>
              </div>
              <div class="fld">
                <label for="dateCible">Échéance souhaitée</label>
                <div class="inp"><input id="dateCible" name="dateCible" [(ngModel)]="dateCible" type="date" required /></div>
              </div>
              <p class="hlp">Offre gratuite : 2 objectifs actifs. Premium : nombre illimité.</p>
              <div class="form-actions">
                @if (noeudEnEditionId()) {
                  <button class="btn o" type="button" (click)="annulerEdition()">Annuler</button>
                }
                <button class="btn p" type="submit" [disabled]="!formNoeud.valid || enCours() || !valeursNoeudValides()">
                  {{ enCours() ? 'Enregistrement…' : (noeudEnEditionId() ? 'Enregistrer' : 'Créer l’objectif') }}
                </button>
              </div>
            </form>
          </section>

          <div class="sec">
            <h2 class="h2">Mes objectifs</h2>
            @if (!chargement()) { <span class="sm mut">{{ noeuds().length }} objectif(s)</span> }
          </div>
          <section class="card">
            @if (chargement()) {
              <p class="sm mut">Chargement de vos objectifs…</p>
            } @else if (noeuds().length === 0) {
              <div class="empty">
                <h3 class="h3">Aucun objectif pour le moment</h3>
                <p class="sm mut">Créez un Nœud pour suivre une somme que vous souhaitez mettre de côté.</p>
              </div>
            } @else {
              @for (noeud of noeuds(); track noeud.id) {
                <article class="goal-item">
                  <div class="goal-heading">
                    <div class="goal-copy">
                      <h3 class="h3">{{ noeud.nom }}</h3>
                      <p class="sm mut">Échéance : {{ date(noeud.dateCible) }}</p>
                    </div>
                    <span class="state" [class.complete]="noeud.statut === 'ATTEINT'" [class.closed]="noeud.statut === 'CLOS' || noeud.statut === 'SUSPENDU_OFFRE'">
                      {{ libelleStatut(noeud.statut) }}
                    </span>
                  </div>
                  <div class="amount-row">
                    <strong>{{ montant(noeud.epargne) }}</strong>
                    <span>sur {{ montant(noeud.cible) }}</span>
                    <strong class="pct" [class.complete]="noeud.statut === 'ATTEINT'">{{ pourcentage(noeud.pct) }} %</strong>
                  </div>
                  <div class="meter" role="progressbar" [attr.aria-label]="'Avancement de ' + noeud.nom"
                       aria-valuemin="0" aria-valuemax="100" [attr.aria-valuenow]="progression(noeud.pct)">
                    <span [class.complete]="noeud.statut === 'ATTEINT'" [style.width.%]="progression(noeud.pct)"></span>
                  </div>
                  <div class="goal-actions">
                    @if (noeud.statut !== 'CLOS' && noeud.statut !== 'SUSPENDU_OFFRE') {
                      <button class="text-action" type="button" (click)="ouvrirVersement(noeud)">Ajouter un versement</button>
                    }
                    @if (noeud.statut === 'EN_COURS' || noeud.statut === 'ATTEINT') {
                      <button class="text-action muted-action" type="button" (click)="modifier(noeud)">Modifier</button>
                    }
                    @if (noeud.statut === 'EN_COURS' || noeud.statut === 'ATTEINT') {
                      @if (noeudClotureId() === noeud.id) {
                        <button class="text-action danger-action" type="button" (click)="cloturer(noeud)">Confirmer la clôture</button>
                        <button class="text-action muted-action" type="button" (click)="annulerCloture()">Garder ouvert</button>
                      } @else {
                        <button class="text-action muted-action" type="button" (click)="confirmerCloture(noeud)">Clore</button>
                      }
                    }
                  </div>

                  @if (versementOuvertId() === noeud.id) {
                    <form class="contribution-form" (ngSubmit)="verser(noeud)" #formVersement="ngForm">
                      <h4 class="h3">Déclarer un versement</h4>
                      <div class="fld">
                        <label [for]="'montantVersement-' + noeud.id">Montant</label>
                        <div class="inp"><input [id]="'montantVersement-' + noeud.id" [name]="'montantVersement-' + noeud.id" [(ngModel)]="montantVersement" type="number" min="1" max="2000000" step="1" required /><span class="sfx">FCFA</span></div>
                      </div>
                      <div class="fld">
                        <label [for]="'moyenVersement-' + noeud.id">Moyen</label>
                        <div class="inp">
                          <select [id]="'moyenVersement-' + noeud.id" [name]="'moyenVersement-' + noeud.id" [(ngModel)]="moyenVersement" required>
                            <option value="ESPECES">Espèces</option>
                            <option value="MOBILE_MONEY">Mobile money</option>
                            <option value="AUTRE">Autre</option>
                          </select>
                        </div>
                      </div>
                      <div class="fld">
                        <label [for]="'dateVersement-' + noeud.id">Date du versement</label>
                        <div class="inp"><input [id]="'dateVersement-' + noeud.id" [name]="'dateVersement-' + noeud.id" [(ngModel)]="dateVersement" type="date" required /></div>
                      </div>
                      <div class="form-actions">
                        <button class="btn o" type="button" (click)="fermerVersement()">Annuler</button>
                        <button class="btn p" type="submit" [disabled]="!formVersement.valid || enCours() || !valeursVersementValides()">
                          {{ enCours() ? 'Enregistrement…' : 'Enregistrer le versement' }}
                        </button>
                      </div>
                    </form>
                  }

                  <div class="history-toggle">
                    <button class="text-action muted-action" type="button" (click)="basculerHistorique(noeud)">
                      {{ historiqueOuvertId() === noeud.id ? 'Masquer les versements' : 'Voir les versements' }}
                    </button>
                  </div>
                  @if (historiqueOuvertId() === noeud.id) {
                    <div class="history">
                      @if (historiqueEnCours()[noeud.id]) {
                        <p class="sm mut">Chargement des versements…</p>
                      } @else if ((historiques()[noeud.id]?.length ?? 0) === 0) {
                        <p class="sm mut">Aucun versement déclaré.</p>
                      } @else {
                        @for (versement of historiques()[noeud.id] ?? []; track versement.id) {
                          <div class="history-row">
                            <span>{{ date(versement.dateVersement) }} · {{ libelleMoyen(versement.moyen) }}</span>
                            <strong>{{ montant(versement.montant) }}</strong>
                          </div>
                        }
                      }
                    </div>
                  }
                  @if (noeud.statut === 'SUSPENDU_OFFRE') {
                    <p class="hlp">Cet objectif est en lecture seule. Passez à Premium pour le modifier.</p>
                  }
                </article>
              }
            }
          </section>

          <div class="sec"><h2 class="h2">Défis de la semaine (F12)</h2></div>
          <section class="card">
            <form (ngSubmit)="creerDefi()" #formDefi="ngForm">
              <div class="grid-2">
                <div class="fld">
                  <label for="defiType">Objectif</label>
                  <div class="inp">
                    <select id="defiType" name="defiType" [(ngModel)]="defiType">
                      <option value="VENTES_MIN">Ventes minimales</option>
                      <option value="DEPENSES_MAX">Dépenses maximales</option>
                    </select>
                  </div>
                </div>
                <div class="fld">
                  <label for="defiCible">Cible (FCFA)</label>
                  <div class="inp"><input id="defiCible" name="defiCible" [(ngModel)]="defiCible" type="number" min="1" step="1" required /></div>
                </div>
              </div>
              <button class="btn o full" type="submit" [disabled]="!formDefi.valid || enCours()">Lancer le défi de la semaine</button>
            </form>
            @if (defis().length > 0) {
              <div class="sub-list">
                @for (defi of defis(); track defi.id) {
                  <article class="goal-item">
                    <div class="goal-heading">
                      <div class="goal-copy">
                        <h3 class="h3">{{ defi.type === 'VENTES_MIN' ? 'Ventes min.' : 'Dépenses max.' }}</h3>
                        <p class="sm mut">Semaine du {{ date(defi.semaineDebut) }}</p>
                      </div>
                      <span class="state" [class.complete]="defi.statut === 'ATTEINT'" [class.closed]="defi.statut === 'ANNULE'">{{ defi.statut }}</span>
                    </div>
                    <div class="amount-row">
                      <strong>{{ montant(defi.realise) }}</strong>
                      <span>sur {{ montant(defi.cible) }}</span>
                      <strong class="pct">{{ defi.pct }} %</strong>
                    </div>
                    <div class="meter"><span [class.complete]="defi.statut === 'ATTEINT'" [style.width.%]="progression(defi.pct)"></span></div>
                    @if (defi.statut === 'ACTIF') {
                      <div class="goal-actions">
                        <button class="text-action muted-action" type="button" (click)="annulerDefi(defi)">Annuler</button>
                      </div>
                    }
                  </article>
                }
              </div>
            }
          </section>

          <div class="sec"><h2 class="h2">Tontines (F14)</h2></div>
          <section class="card">
            <form (ngSubmit)="creerTontine()" #formTontine="ngForm">
              <div class="fld">
                <label for="tontineNom">Nom de la tontine</label>
                <div class="inp"><input id="tontineNom" name="tontineNom" [(ngModel)]="tontineNom" required minlength="2" maxlength="80" /></div>
              </div>
              <div class="grid-2">
                <div class="fld">
                  <label for="tontineMontant">Cotisation (FCFA)</label>
                  <div class="inp"><input id="tontineMontant" name="tontineMontant" [(ngModel)]="tontineMontant" type="number" min="1" step="1" required /></div>
                </div>
                <div class="fld">
                  <label for="tontineFreq">Fréquence</label>
                  <div class="inp">
                    <select id="tontineFreq" name="tontineFreq" [(ngModel)]="tontineFrequence">
                      <option value="MENSUELLE">Mensuelle</option>
                      <option value="HEBDOMADAIRE">Hebdomadaire</option>
                    </select>
                  </div>
                </div>
              </div>
              <div class="grid-2">
                <div class="fld">
                  <label for="tontineMembres">Nb membres</label>
                  <div class="inp"><input id="tontineMembres" name="tontineMembres" [(ngModel)]="tontineNbMembres" type="number" min="2" max="50" required /></div>
                </div>
                <div class="fld">
                  <label for="tontineRang">Mon rang</label>
                  <div class="inp"><input id="tontineRang" name="tontineRang" [(ngModel)]="tontineMonRang" type="number" min="1" [max]="tontineNbMembres" required /></div>
                </div>
              </div>
              <button class="btn o full" type="submit" [disabled]="!formTontine.valid || enCours()">Créer la tontine</button>
            </form>

            @if (tontines().length > 0) {
              <div class="sub-list">
                @for (t of tontines(); track t.id) {
                  <article class="goal-item">
                    <div class="goal-heading">
                      <div class="goal-copy">
                        <h3 class="h3">{{ t.nom }}</h3>
                        <p class="sm mut">{{ montant(t.montantCotisation) }} · {{ t.frequence }} · Rang {{ t.monRang }}/{{ t.nbMembres }}</p>
                      </div>
                      <span class="state" [class.closed]="t.statut === 'TERMINEE'">{{ t.statut }}</span>
                    </div>
                    <div class="amount-row">
                      <span>Versé : <strong>{{ montant(t.cumulVerse) }}</strong></span>
                      <span>Reçu : <strong>{{ montant(t.cumulRecu) }}</strong></span>
                      <span class="pct">Tour {{ t.tourCourant }}/{{ t.nbMembres }}</span>
                    </div>
                    @if (t.statut === 'ACTIVE') {
                      <div class="goal-actions">
                        <button class="text-action" type="button" (click)="ouvrirCotisation(t)">Enregistrer une cotisation</button>
                        <button class="text-action muted-action" type="button" (click)="cloturerTontine(t)">Clôturer</button>
                      </div>
                    }
                    @if (tontineCotisationId() === t.id) {
                      <form class="contribution-form" (ngSubmit)="cotiser(t)" #formCot="ngForm">
                        <div class="grid-2">
                          <div class="fld">
                            <label [for]="'cotTour-' + t.id">Tour</label>
                            <div class="inp"><input [id]="'cotTour-' + t.id" name="cotTour" [(ngModel)]="cotTour" type="number" min="1" [max]="t.nbMembres" required /></div>
                          </div>
                          <div class="fld">
                            <label [for]="'cotSens-' + t.id">Sens</label>
                            <div class="inp">
                              <select [id]="'cotSens-' + t.id" name="cotSens" [(ngModel)]="cotSens">
                                <option value="VERSEE">Versée (dépense)</option>
                                <option value="RECUE">Reçue (recette)</option>
                              </select>
                            </div>
                          </div>
                        </div>
                        <div class="fld">
                          <label [for]="'cotCat-' + t.id">Catégorie</label>
                          <div class="inp">
                            <select [id]="'cotCat-' + t.id" name="cotCat" [(ngModel)]="cotCategorieId" required>
                              <option value="" disabled>Choisir une catégorie</option>
                              @for (c of categoriesPourCotisation(); track c.id) {
                                <option [value]="c.id">{{ c.nom }}</option>
                              }
                            </select>
                          </div>
                        </div>
                        <div class="form-actions">
                          <button class="btn o" type="button" (click)="tontineCotisationId.set(null)">Annuler</button>
                          <button class="btn p" type="submit" [disabled]="!formCot.valid || enCours()">Enregistrer</button>
                        </div>
                      </form>
                    }
                  </article>
                }
              </div>
            }
          </section>
        } @else {
          <section class="card premium-card lift" aria-labelledby="access-title">
            <h2 class="h2" id="access-title">Accès réservé à la propriétaire</h2>
            <p class="sm mut">Seule la propriétaire du compte peut gérer les objectifs d’épargne, défis et tontines.</p>
            <a class="btn o" routerLink="/accueil">Retour à l’accueil</a>
          </section>
        }

        <nav class="tab dense" aria-label="Navigation principale">
          <a routerLink="/accueil"><span>⌂</span>Accueil</a>
          <a routerLink="/operations"><span>＋</span>Opérations</a>
          <a routerLink="/tiers"><span>♧</span>Tiers</a>
          <a routerLink="/factures"><span>▤</span>Factures</a>
          <a routerLink="/budgets"><span>◉</span>Budgets</a>
          <a class="on" routerLink="/epargne" aria-current="page"><span>◎</span>Épargne</a>
          <a routerLink="/rapports"><span>▥</span>Rapports</a>
        </nav>
      </main>
    </div>
  `,
  styles: [`
    .badges-card { margin-top: -20px; margin-bottom: 12px; }
    .badges-grid { display: flex; flex-wrap: wrap; gap: 6px; margin-top: 10px; }
    .badge-pill { padding: 5px 10px; border-radius: 999px; background: var(--canvas); color: var(--muted); font-size: 11px; font-weight: 700; }
    .badge-pill.obtenu { background: var(--wax-100); color: var(--wax); }
    .intro { margin: 8px 0 16px; }
    .form-actions { display: flex; gap: 8px; }
    .form-actions .btn { flex: 1; }
    .full { width: 100%; }
    .grid-2 { display: grid; grid-template-columns: 1fr 1fr; gap: 10px; }
    .sub-list { margin-top: 12px; border-top: 1px solid var(--line); }
    .goal-item { padding: 14px 0; border-bottom: 1px solid var(--line); }
    .goal-item:first-child { padding-top: 10px; }
    .goal-item:last-child { padding-bottom: 0; border: 0; }
    .goal-heading { display: flex; align-items: flex-start; justify-content: space-between; gap: 10px; }
    .goal-copy { min-width: 0; }
    .goal-copy .h3 { margin: 0 0 4px; }
    .goal-copy p { margin: 0; }
    .state { flex: none; border-radius: 999px; padding: 5px 9px; background: var(--wax-100); color: var(--wax); font-size: 11px; font-weight: 700; }
    .state.complete { background: var(--marine-100); color: var(--marine); }
    .state.closed { background: var(--canvas); color: var(--muted); }
    .amount-row { display: flex; align-items: baseline; gap: 8px; margin-top: 14px; font-size: 12px; color: var(--muted); }
    .amount-row strong { color: var(--ink); font-size: 13px; white-space: nowrap; }
    .amount-row .pct { margin-left: auto; color: var(--wax); }
    .amount-row .pct.complete { color: var(--marine); }
    .meter { height: 9px; margin: 10px 0 8px; border-radius: 999px; overflow: hidden; background: var(--canvas); }
    .meter span { display: block; height: 100%; border-radius: inherit; background: var(--wax); transition: width .2s ease; }
    .meter span.complete { background: var(--marine); }
    .goal-actions { display: flex; flex-wrap: wrap; justify-content: flex-end; gap: 8px 14px; }
    .text-action { border: 0; padding: 4px 0; background: transparent; color: var(--wax); font-size: 12px; font-weight: 700; }
    .muted-action { color: var(--muted); }
    .danger-action { color: var(--err); }
    .contribution-form { margin-top: 12px; padding: 14px; border-radius: 16px; background: var(--canvas); }
    .contribution-form .h3 { margin: 0 0 10px; }
    .history-toggle { display: flex; justify-content: flex-end; margin-top: 6px; }
    .history { margin-top: 8px; padding-top: 8px; border-top: 1px solid var(--line); }
    .history-row { display: flex; justify-content: space-between; gap: 12px; padding: 7px 0; font-size: 12px; color: var(--muted); }
    .history-row strong { color: var(--ink); white-space: nowrap; }
    .premium-card { text-align: center; }
    .premium-card .sm { margin: 10px 0 18px; }
  `],
})
export class EpargnePageComponent {
  private readonly api = inject(ApiClient);
  readonly noeuds = signal<NoeudDto[]>([]);
  readonly defis = signal<DefiDto[]>([]);
  readonly tontines = signal<TontineDto[]>([]);
  readonly badges = signal<BadgeDto[]>([]);
  readonly categories = signal<CategorieDto[]>([]);
  readonly historiques = signal<Record<string, VersementDto[] | undefined>>({});
  readonly historiqueEnCours = signal<Record<string, boolean | undefined>>({});
  readonly chargement = signal(true);
  readonly enCours = signal(false);
  readonly accesRefuse = signal(false);
  readonly erreur = signal('');
  readonly confirmation = signal('');
  readonly noeudEnEditionId = signal<string | null>(null);
  readonly versementOuvertId = signal<string | null>(null);
  readonly historiqueOuvertId = signal<string | null>(null);
  readonly noeudClotureId = signal<string | null>(null);
  readonly tontineCotisationId = signal<string | null>(null);

  nom = '';
  cible: number | null = null;
  dateCible = this.dateLocale();
  montantVersement: number | null = null;
  moyenVersement: MoyenVersement = 'ESPECES';
  dateVersement = this.dateLocale();

  defiType: 'VENTES_MIN' | 'DEPENSES_MAX' = 'VENTES_MIN';
  defiCible: number | null = null;

  tontineNom = '';
  tontineMontant: number | null = null;
  tontineFrequence: 'MENSUELLE' | 'HEBDOMADAIRE' = 'MENSUELLE';
  tontineNbMembres = 5;
  tontineMonRang = 1;

  cotTour = 1;
  cotSens: 'VERSEE' | 'RECUE' = 'VERSEE';
  cotCategorieId = '';

  constructor() {
    this.charger();
  }

  valeursNoeudValides(): boolean {
    const longueur = Array.from(this.nom.trim()).length;
    return longueur >= 2 && longueur <= 60
      && Number.isSafeInteger(Number(this.cible)) && Number(this.cible) > 0
      && Boolean(this.dateCible);
  }

  valeursVersementValides(): boolean {
    return Number.isSafeInteger(Number(this.montantVersement))
      && Number(this.montantVersement) >= 1
      && Number(this.montantVersement) <= 2_000_000
      && Boolean(this.dateVersement);
  }

  categoriesPourCotisation(): CategorieDto[] {
    const type = this.cotSens === 'VERSEE' ? 'DEPENSE' : 'RECETTE';
    return this.categories().filter((c) => c.active && c.type === type);
  }

  charger(): void {
    this.chargement.set(true);
    this.erreur.set('');
    this.accesRefuse.set(false);
    forkJoin({
      noeuds: this.api.get<NoeudDto[]>('/noeuds'),
      defis: this.api.get<DefiDto[]>('/defis'),
      tontines: this.api.get<TontineDto[]>('/tontines'),
      badges: this.api.get<BadgeDto[]>('/epargne/badges'),
      recettes: this.api.get<CategorieDto[]>('/categories', { type: 'RECETTE' }),
      depenses: this.api.get<CategorieDto[]>('/categories', { type: 'DEPENSE' }),
    }).subscribe({
      next: (d) => {
        this.noeuds.set(d.noeuds);
        this.defis.set(d.defis);
        this.tontines.set(d.tontines);
        this.badges.set(d.badges);
        this.categories.set([...d.recettes, ...d.depenses]);
        this.chargement.set(false);
      },
      error: (cause: ErreurApi) => {
        if (cause.code === 'INTERDIT') this.accesRefuse.set(true);
        else this.erreur.set(cause.message);
        this.chargement.set(false);
      },
    });
  }

  enregistrerNoeud(): void {
    if (!this.valeursNoeudValides()) {
      this.erreur.set('Vérifiez le nom, le montant cible et l’échéance.');
      return;
    }
    const payload: NoeudCreation = {
      nom: this.nom.trim(),
      cible: Number(this.cible),
      dateCible: this.dateCible,
    };
    const id = this.noeudEnEditionId();
    const requete = id
      ? this.api.put<NoeudDto>(`/noeuds/${id}`, payload satisfies NoeudModification)
      : this.api.post<NoeudDto>('/noeuds', payload);
    this.enCours.set(true);
    this.erreur.set('');
    this.confirmation.set('');
    requete.subscribe({
      next: (noeud) => {
        this.noeuds.update((items) => id
          ? items.map((item) => item.id === noeud.id ? noeud : item)
          : [noeud, ...items]);
        this.reinitialiserFormulaire();
        this.enCours.set(false);
        this.confirmation.set(id ? 'Objectif modifié.' : 'Objectif créé.');
      },
      error: (cause: ErreurApi) => this.echec(cause),
    });
  }

  creerDefi(): void {
    if (!this.defiCible) return;
    this.enCours.set(true);
    this.erreur.set('');
    this.api.post<DefiDto>('/defis', { type: this.defiType, cible: Number(this.defiCible) }).subscribe({
      next: (defi) => {
        this.defis.update((items) => [defi, ...items]);
        this.defiCible = null;
        this.confirmation.set('Défi lancé pour la semaine.');
        this.enCours.set(false);
      },
      error: (cause: ErreurApi) => this.echec(cause),
    });
  }

  annulerDefi(defi: DefiDto): void {
    this.api.post<DefiDto>(`/defis/${defi.id}/annulation`, {}).subscribe({
      next: (maj) => {
        this.defis.update((items) => items.map((i) => i.id === maj.id ? maj : i));
        this.confirmation.set('Défi annulé.');
      },
      error: (cause: ErreurApi) => this.echec(cause),
    });
  }

  creerTontine(): void {
    if (!this.tontineNom.trim() || !this.tontineMontant) return;
    this.enCours.set(true);
    this.erreur.set('');
    this.api.post<TontineDto>('/tontines', {
      nom: this.tontineNom.trim(),
      montantCotisation: Number(this.tontineMontant),
      frequence: this.tontineFrequence,
      nbMembres: Number(this.tontineNbMembres),
      monRang: Number(this.tontineMonRang),
      dateDebut: this.dateLocale(),
    }).subscribe({
      next: (t) => {
        this.tontines.update((items) => [t, ...items]);
        this.tontineNom = '';
        this.tontineMontant = null;
        this.confirmation.set('Tontine créée.');
        this.enCours.set(false);
      },
      error: (cause: ErreurApi) => this.echec(cause),
    });
  }

  ouvrirCotisation(t: TontineDto): void {
    this.tontineCotisationId.set(t.id);
    this.cotTour = Math.min(t.nbMembres, t.tourCourant + 1);
    this.cotSens = 'VERSEE';
    this.cotCategorieId = this.categoriesPourCotisation()[0]?.id ?? '';
  }

  cotiser(t: TontineDto): void {
    if (!this.cotCategorieId) return;
    this.enCours.set(true);
    this.erreur.set('');
    this.api.post(`/tontines/${t.id}/cotisations`, {
      tour: Number(this.cotTour),
      sens: this.cotSens,
      montant: t.montantCotisation,
      moyen: 'ESPECES',
      categorieId: this.cotCategorieId,
      dateOperation: this.dateLocale(),
    }).subscribe({
      next: () => {
        this.tontineCotisationId.set(null);
        this.confirmation.set('Cotisation enregistrée.');
        this.enCours.set(false);
        this.charger();
      },
      error: (cause: ErreurApi) => this.echec(cause),
    });
  }

  cloturerTontine(t: TontineDto): void {
    this.api.post<TontineDto>(`/tontines/${t.id}/cloture`, {}).subscribe({
      next: (maj) => {
        this.tontines.update((items) => items.map((i) => i.id === maj.id ? maj : i));
        this.confirmation.set('Tontine clôturée.');
      },
      error: (cause: ErreurApi) => this.echec(cause),
    });
  }

  modifier(noeud: NoeudDto): void {
    this.noeudEnEditionId.set(noeud.id);
    this.nom = noeud.nom;
    this.cible = noeud.cible;
    this.dateCible = noeud.dateCible;
    this.erreur.set('');
    this.confirmation.set('');
  }

  annulerEdition(): void {
    this.reinitialiserFormulaire();
  }

  ouvrirVersement(noeud: NoeudDto): void {
    this.versementOuvertId.set(noeud.id);
    this.montantVersement = null;
    this.moyenVersement = 'ESPECES';
    this.dateVersement = this.dateLocale();
    this.erreur.set('');
    this.confirmation.set('');
  }

  fermerVersement(): void {
    this.versementOuvertId.set(null);
    this.montantVersement = null;
  }

  verser(noeud: NoeudDto): void {
    if (!this.valeursVersementValides()) {
      this.erreur.set('Le versement doit être un montant entier entre 1 et 2 000 000 F.');
      return;
    }
    const payload: VersementCreation = {
      montant: Number(this.montantVersement),
      moyen: this.moyenVersement,
      dateVersement: this.dateVersement,
    };
    this.enCours.set(true);
    this.erreur.set('');
    this.confirmation.set('');
    this.api.post<VersementDto>(`/noeuds/${noeud.id}/versements`, payload).subscribe({
      next: () => {
        this.fermerVersement();
        this.historiques.update((items) => {
          const next = { ...items };
          delete next[noeud.id];
          return next;
        });
        this.enCours.set(false);
        this.confirmation.set('Versement déclaré.');
        this.charger();
      },
      error: (cause: ErreurApi) => this.echec(cause),
    });
  }

  basculerHistorique(noeud: NoeudDto): void {
    if (this.historiqueOuvertId() === noeud.id) {
      this.historiqueOuvertId.set(null);
      return;
    }
    this.historiqueOuvertId.set(noeud.id);
    if (this.historiques()[noeud.id] || this.historiqueEnCours()[noeud.id]) return;
    this.historiqueEnCours.update((items) => ({ ...items, [noeud.id]: true }));
    this.api.get<VersementDto[]>(`/noeuds/${noeud.id}/versements`).subscribe({
      next: (versements) => {
        this.historiques.update((items) => ({ ...items, [noeud.id]: versements }));
        this.historiqueEnCours.update((items) => ({ ...items, [noeud.id]: false }));
      },
      error: (cause: ErreurApi) => {
        this.historiqueEnCours.update((items) => ({ ...items, [noeud.id]: false }));
        this.erreur.set(cause.message);
      },
    });
  }

  confirmerCloture(noeud: NoeudDto): void {
    this.noeudClotureId.set(noeud.id);
    this.confirmation.set('');
  }

  annulerCloture(): void {
    this.noeudClotureId.set(null);
  }

  cloturer(noeud: NoeudDto): void {
    this.enCours.set(true);
    this.erreur.set('');
    this.api.post<NoeudDto>(`/noeuds/${noeud.id}/cloture`, {}).subscribe({
      next: (ferme) => {
        this.noeuds.update((items) => items.map((item) => item.id === ferme.id ? ferme : item));
        this.noeudClotureId.set(null);
        if (this.noeudEnEditionId() === ferme.id) this.reinitialiserFormulaire();
        this.enCours.set(false);
        this.confirmation.set('Objectif clôturé.');
      },
      error: (cause: ErreurApi) => this.echec(cause),
    });
  }

  progression(pct: number): number { return Math.min(100, Math.max(0, pct)); }
  pourcentage(pct: number): string { return new Intl.NumberFormat('fr-FR', { maximumFractionDigits: 0 }).format(pct); }
  montant(value: number): string { return formatFcfa(value); }
  date(value: string): string { return formatDateFr(value); }

  libelleStatut(statut: NoeudDto['statut']): string {
    return {
      EN_COURS: 'En cours',
      ATTEINT: 'Objectif atteint',
      CLOS: 'Clôturé',
      SUSPENDU_OFFRE: 'En pause',
    }[statut];
  }

  libelleMoyen(moyen: string): string {
    const libelles: Record<string, string> = {
      ESPECES: 'Espèces',
      MOBILE_MONEY: 'Mobile money',
      AUTRE: 'Autre',
    };
    return libelles[moyen] ?? moyen;
  }

  private reinitialiserFormulaire(): void {
    this.noeudEnEditionId.set(null);
    this.nom = '';
    this.cible = null;
    this.dateCible = this.dateLocale();
  }

  private echec(cause: ErreurApi): void {
    this.enCours.set(false);
    this.erreur.set(cause.message);
  }

  private dateLocale(): string {
    const aujourdHui = new Date();
    return `${aujourdHui.getFullYear()}-${String(aujourdHui.getMonth() + 1).padStart(2, '0')}-${String(aujourdHui.getDate()).padStart(2, '0')}`;
  }
}
