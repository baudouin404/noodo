import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { ApiClient } from '../../core/http/api';
import { formatDateFr, formatFcfa } from '../../core/i18n/format';
import {
  ErreurApi,
  NoeudCreation,
  NoeudDto,
  NoeudModification,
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
            <p class="sub">Vos réserves et versements déclarés</p>
            <h1 class="ttl">Épargne</h1>
          </div>
          <a class="ibtn" routerLink="/accueil" aria-label="Retour à l’accueil">⌂</a>
        </div>
      </header>
      <main class="body">
        @if (erreur()) { <p class="banner e lift" role="alert">{{ erreur() }}</p> }
        @if (confirmation()) { <p class="banner i lift" role="status">{{ confirmation() }}</p> }

        @if (!accesRefuse()) {
          <section class="card form-card lift">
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
        } @else {
          <section class="card premium-card lift" aria-labelledby="access-title">
            <h2 class="h2" id="access-title">Accès réservé à la propriétaire</h2>
            <p class="sm mut">Seule la propriétaire du compte peut gérer les objectifs d’épargne et leurs versements.</p>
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
    .form-card { margin-top: -20px; }
    .intro { margin: 8px 0 16px; }
    .form-actions { display: flex; gap: 8px; }
    .form-actions .btn { flex: 1; }
    .goal-item { padding: 14px 0; border-bottom: 1px solid var(--line); }
    .goal-item:first-child { padding-top: 0; }
    .goal-item:last-child { padding-bottom: 0; border: 0; }
    .goal-heading { display: flex; align-items: flex-start; justify-content: space-between; gap: 10px; }
    .goal-copy { min-width: 0; }
    .goal-copy .h3 { margin: 0 0 4px; }
    .goal-copy p { margin: 0; }
    .state { flex: none; border-radius: 999px; padding: 5px 9px; background: var(--wax-100); color: var(--wax); font-size: 11px; font-weight: 700; }
    .state.complete { background: var(--marine-100); color: var(--marine); }
    .state.closed { background: var(--canvas); color: var(--muted); }
    .amount-row { display: flex; align-items: baseline; gap: 5px; margin-top: 14px; font-size: 12px; color: var(--muted); }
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

  nom = '';
  cible: number | null = null;
  dateCible = this.dateLocale();
  montantVersement: number | null = null;
  moyenVersement: MoyenVersement = 'ESPECES';
  dateVersement = this.dateLocale();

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

  charger(): void {
    this.chargement.set(true);
    this.erreur.set('');
    this.accesRefuse.set(false);
    this.api.get<NoeudDto[]>('/noeuds').subscribe({
      next: (noeuds) => {
        this.noeuds.set(noeuds);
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
