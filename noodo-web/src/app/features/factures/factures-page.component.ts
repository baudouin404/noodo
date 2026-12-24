import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { forkJoin, Observable } from 'rxjs';
import { AuthStore } from '../../core/auth/auth.store';
import { ApiClient } from '../../core/http/api';
import { formatDateFr, formatFcfa } from '../../core/i18n/format';
import {
  AnnulationReglement,
  CategorieDto,
  CreationFacture,
  CreationReglement,
  ErreurApi,
  FactureDto,
  ReglementDto,
  TiersDto,
} from '../../shared/models/dto';

type SensFacture = 'VENTE' | 'ACHAT';

@Component({
  selector: 'noodo-factures-page',
  standalone: true,
  imports: [FormsModule, RouterLink],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div class="app-shell">
      <header class="hdr">
        <div class="row sp">
          <div>
            <p class="sub">Créances et dettes déclaratives</p>
            <h1 class="ttl">Factures</h1>
          </div>
          <a class="ibtn" routerLink="/tiers" aria-label="Retour aux clients et fournisseurs">♧</a>
        </div>
      </header>
      <main class="body">
        @if (erreur()) { <p class="banner e lift" role="alert">{{ erreur() }}</p> }
        @if (confirmation()) { <p class="banner i lift" role="status">{{ confirmation() }}</p> }

        <section class="card form-card lift">
          <h2 class="h2">Enregistrer une facture</h2>
          <p class="sm mut intro">NOODO suit les montants déclarés. Ce n’est pas une comptabilité certifiée.</p>
          <div class="seg sens-switch">
            <button type="button" [class.on]="sens === 'VENTE'" (click)="choisirSens('VENTE')">Vente · créance</button>
            <button type="button" [class.on]="sens === 'ACHAT'" (click)="choisirSens('ACHAT')">Achat · dette</button>
          </div>
          <form (ngSubmit)="creerFacture()" #formFacture="ngForm">
            <div class="fld">
              <label for="reference">Référence de facture</label>
              <div class="inp"><input id="reference" name="reference" [(ngModel)]="numero" required minlength="1" maxlength="60" /></div>
            </div>
            <div class="fld">
              <label for="tiersFacture">{{ sens === 'VENTE' ? 'Client' : 'Fournisseur' }}</label>
              <div class="inp">
                <select id="tiersFacture" name="tiersFacture" [(ngModel)]="tiersId" required>
                  <option value="" disabled>Choisir un contact</option>
                  @for (tiers of tiersPourFacture(); track tiers.id) {
                    <option [value]="tiers.id">{{ tiers.nom }}</option>
                  }
                </select>
              </div>
              @if (tiersPourFacture().length === 0 && !chargement()) {
                <p class="hlp">Ajoutez d’abord un {{ sens === 'VENTE' ? 'client' : 'fournisseur' }} dans le répertoire.</p>
              }
            </div>
            <div class="date-grid">
              <div class="fld">
                <label for="dateEmission">Date d’émission</label>
                <div class="inp"><input id="dateEmission" name="dateEmission" [(ngModel)]="dateEmission" type="date" required /></div>
              </div>
              <div class="fld">
                <label for="dateEcheance">Date limite</label>
                <div class="inp"><input id="dateEcheance" name="dateEcheance" [(ngModel)]="dateEcheance" type="date" [min]="dateEmission" required /></div>
              </div>
            </div>
            <div class="fld">
              <label for="ligneLibelle">Détail de la facture</label>
              <div class="inp"><input id="ligneLibelle" name="ligneLibelle" [(ngModel)]="ligneLibelle" required minlength="2" maxlength="80" placeholder="Ex. Repas servis" /></div>
            </div>
            <div class="date-grid">
              <div class="fld">
                <label for="quantite">Quantité</label>
                <div class="inp"><input id="quantite" name="quantite" [(ngModel)]="quantite" type="number" min="1" step="1" required /></div>
              </div>
              <div class="fld">
                <label for="prixUnitaire">Prix unitaire</label>
                <div class="inp"><input id="prixUnitaire" name="prixUnitaire" [(ngModel)]="prixUnitaire" type="number" min="1" step="1" required /><span class="sfx">FCFA</span></div>
              </div>
            </div>
            <p class="total-preview">Total calculé <strong>{{ montant(totalSaisi()) }}</strong></p>
            <button class="btn p" type="submit" [disabled]="!formFacture.valid || enCours() || tiersPourFacture().length === 0">
              {{ enCours() ? 'Enregistrement…' : 'Enregistrer la facture' }}
            </button>
          </form>
        </section>

        <div class="sec list-heading">
          <h2 class="h2">{{ sens === 'VENTE' ? 'Factures clients' : 'Factures fournisseurs' }}</h2>
          <a routerLink="/tiers">Contacts</a>
        </div>
        <div class="seg filter-switch" aria-label="Filtrer les factures">
          <button type="button" [class.on]="sens === 'VENTE'" (click)="choisirSens('VENTE')">Clients</button>
          <button type="button" [class.on]="sens === 'ACHAT'" (click)="choisirSens('ACHAT')">Fournisseurs</button>
        </div>
        <section class="card">
          @if (chargement()) {
            <p class="sm mut">Chargement de vos factures…</p>
          } @else if (facturesVisibles().length === 0) {
            <div class="empty">
              <h3 class="h3">Aucune facture</h3>
              <p class="sm mut">Les factures enregistrées pour vos {{ sens === 'VENTE' ? 'clients' : 'fournisseurs' }} apparaîtront ici.</p>
            </div>
          } @else {
            @for (facture of facturesVisibles(); track facture.id) {
              <article class="invoice">
                <div class="invoice-head">
                  <div>
                    <p class="t">{{ facture.numero }} · {{ facture.tiers.nom }}</p>
                    <p class="s">{{ facture.sens === 'VENTE' ? 'Créance client' : 'Dette fournisseur' }} · Émise le {{ date(facture.dateEmission) }}</p>
                    <p class="s">Échéance : {{ date(facture.dateEcheance) }}</p>
                  </div>
                  <span class="state" [class.overdue]="facture.etat === 'EN_RETARD'" [class.cancelled]="facture.etat === 'ANNULEE'">{{ etatLabel(facture.etat) }}</span>
                </div>
                <div class="amounts">
                  <p><span>Total</span><strong>{{ montant(facture.total) }}</strong></p>
                  <p><span>Réglé</span><strong>{{ montant(facture.regle) }}</strong></p>
                  <p class="remaining"><span>{{ facture.sens === 'VENTE' ? 'Reste à recevoir' : 'Reste à payer' }}</span><strong>{{ montant(facture.reste) }}</strong></p>
                </div>
                <div class="invoice-actions">
                  @if (proprietaire()) {
                    @if (facture.reste > 0 && facture.etat !== 'ANNULEE') {
                      <button class="text-action" type="button" (click)="ouvrirReglement(facture)">Ajouter un règlement</button>
                    }
                  }
                  @if (facture.etat !== 'ANNULEE' && !aReglementActif(facture)) {
                    <button class="text-action muted-action" type="button" (click)="annulerFacture(facture)">Annuler la facture</button>
                  }
                </div>
                @if (facture.reglements?.length) {
                  <div class="payments">
                    <h3 class="h3">Règlements enregistrés</h3>
                    @for (reglement of facture.reglements ?? []; track reglement.id) {
                      <div class="payment" [class.cancelled-payment]="reglement.annule">
                        <p>{{ montant(reglement.montant) }} · {{ date(reglement.dateReglement) }} · {{ moyenLabel(reglement.moyen) }}</p>
                        @if (reglement.annule) {
                          <span class="s">Annulé par contrepassation</span>
                        } @else if (proprietaire()) {
                          <button class="text-action muted-action" type="button" (click)="ouvrirAnnulation(reglement)">Annuler le règlement</button>
                        }
                      </div>
                      @if (proprietaire() && reglementEnAnnulation() === reglement.id) {
                        <form class="inline-form" (ngSubmit)="confirmerAnnulation(facture, reglement)" #formAnnulation="ngForm">
                          <label for="motifAnnulation-{{ reglement.id }}">Motif de l’annulation</label>
                          <div class="inp"><input id="motifAnnulation-{{ reglement.id }}" name="motifAnnulation" [(ngModel)]="motifAnnulation" required minlength="3" maxlength="200" /></div>
                          <button class="btn o" type="submit" [disabled]="!formAnnulation.valid || enCours()">Confirmer l’annulation</button>
                        </form>
                      }
                    }
                  </div>
                }
                @if (proprietaire() && facturePourReglement() === facture.id) {
                  <form class="inline-form" (ngSubmit)="enregistrerReglement(facture)" #formReglement="ngForm">
                    <h3 class="h3">Nouveau règlement</h3>
                    <p class="sm mut">Reste dû : {{ montant(facture.reste) }}. Paiement limité à 2 000 000 FCFA par opération ; au-delà, enregistrez plusieurs règlements.</p>
                    <div class="fld">
                      <label for="montantReglement">Montant</label>
                      <div class="inp"><input id="montantReglement" name="montantReglement" [(ngModel)]="montantReglement" type="number" min="1" [max]="limiteReglement(facture)" step="1" required /><span class="sfx">FCFA</span></div>
                    </div>
                    <div class="fld">
                      <label for="categorieReglement">Catégorie {{ facture.sens === 'VENTE' ? 'de recette' : 'de dépense' }}</label>
                      <div class="inp">
                        <select id="categorieReglement" name="categorieReglement" [(ngModel)]="categorieId" required>
                          <option value="" disabled>Choisir une catégorie</option>
                          @for (categorie of categoriesPourReglement(facture); track categorie.id) {
                            <option [value]="categorie.id">{{ categorie.nom }}</option>
                          }
                        </select>
                      </div>
                    </div>
                    <div class="date-grid">
                      <div class="fld">
                        <label for="moyenReglement">Moyen</label>
                        <div class="inp"><select id="moyenReglement" name="moyenReglement" [(ngModel)]="moyenReglement"><option value="ESPECES">Espèces</option><option value="MOBILE_MONEY">Mobile Money</option><option value="AUTRE">Autre</option></select></div>
                      </div>
                      <div class="fld">
                        <label for="dateReglement">Date</label>
                        <div class="inp"><input id="dateReglement" name="dateReglement" [(ngModel)]="dateReglement" type="date" required /></div>
                      </div>
                    </div>
                    <div class="form-actions">
                      <button class="btn o" type="button" (click)="fermerReglement()">Fermer</button>
                      <button class="btn p" type="submit" [disabled]="!formReglement.valid || enCours() || categoriesPourReglement(facture).length === 0 || !montantReglementValide(facture)">
                        {{ enCours() ? 'Enregistrement…' : 'Enregistrer le règlement' }}
                      </button>
                    </div>
                  </form>
                }
              </article>
            }
          }
        </section>
        <nav class="tab dense" aria-label="Navigation principale">
          <a routerLink="/accueil"><span>⌂</span>Accueil</a>
          <a routerLink="/operations"><span>＋</span>Opérations</a>
          <a routerLink="/tiers"><span>♧</span>Tiers</a>
          <a class="on" routerLink="/factures" aria-current="page"><span>▤</span>Factures</a>
          <a routerLink="/budgets"><span>◉</span>Budgets</a>
          <a routerLink="/epargne"><span>◎</span>Épargne</a>
          <a routerLink="/rapports"><span>▥</span>Rapports</a>
        </nav>
      </main>
    </div>
  `,
  styles: [`
    .form-card { margin-top: -20px; }
    .intro { margin: 6px 0 14px; }
    .sens-switch, .filter-switch { margin: 14px 0; }
    .date-grid { display: grid; grid-template-columns: 1fr 1fr; gap: 10px; }
    .total-preview { display: flex; justify-content: space-between; padding: 12px 0; color: var(--muted); }
    .total-preview strong { color: var(--marine); }
    .form-card form > .btn { width: 100%; }
    .list-heading { align-items: center; }
    .invoice { padding: 16px 0; border-bottom: 1px solid var(--line); }
    .invoice:last-child { border-bottom: 0; padding-bottom: 0; }
    .invoice-head { display: flex; justify-content: space-between; align-items: flex-start; gap: 10px; }
    .invoice-head > div { min-width: 0; }
    .invoice-head .t { overflow-wrap: anywhere; }
    .state { flex: none; border-radius: 999px; padding: 5px 9px; background: var(--wax-100); color: var(--wax); font-size: 11px; font-weight: 700; }
    .state.overdue { background: var(--err-100); color: var(--err); }
    .state.cancelled { background: var(--marine-100); color: var(--muted); }
    .amounts { display: grid; grid-template-columns: repeat(3, 1fr); gap: 6px; margin: 14px 0 8px; }
    .amounts p { display: flex; flex-direction: column; gap: 4px; font-size: 11px; color: var(--muted); }
    .amounts strong { color: var(--ink); font-size: 13px; white-space: nowrap; }
    .amounts .remaining strong { color: var(--orange-txt); }
    .invoice-actions { display: flex; justify-content: space-between; gap: 8px; }
    .payments { margin-top: 12px; padding-top: 12px; border-top: 1px solid var(--line); }
    .payments .h3 { margin-bottom: 6px; }
    .payment { display: flex; justify-content: space-between; align-items: center; gap: 8px; padding: 7px 0; font-size: 12px; }
    .payment p { overflow-wrap: anywhere; }
    .cancelled-payment { opacity: .65; }
    .text-action { border: 0; background: transparent; color: var(--wax); font-size: 12px; font-weight: 700; text-align: right; }
    .muted-action { color: var(--muted); }
    .inline-form { margin-top: 12px; padding: 14px; border-radius: 16px; background: var(--canvas); }
    .inline-form .h3 { margin-bottom: 8px; }
    .inline-form .sm { margin-bottom: 10px; }
    .form-actions { display: flex; gap: 8px; }
    .form-actions .btn { flex: 1; }
    @media (max-width: 420px) {
      .date-grid { gap: 6px; }
      .amounts { gap: 2px; }
      .amounts strong { font-size: 12px; }
      .invoice-actions { flex-direction: column; align-items: flex-start; }
    }
  `],
})
export class FacturesPageComponent {
  private readonly auth = inject(AuthStore);
  private readonly api = inject(ApiClient);
  readonly factures = signal<FactureDto[]>([]);
  readonly tiers = signal<TiersDto[]>([]);
  readonly categories = signal<CategorieDto[]>([]);
  readonly facturePourReglement = signal<string | null>(null);
  readonly reglementEnAnnulation = signal<string | null>(null);
  readonly chargement = signal(true);
  readonly enCours = signal(false);
  readonly erreur = signal('');
  readonly confirmation = signal('');
  readonly proprietaire = computed(() => this.auth.utilisateur()?.role === 'PROPRIETAIRE');

  sens: SensFacture = 'VENTE';
  numero = '';
  tiersId = '';
  dateEmission = this.dateLocale();
  dateEcheance = this.dateLocale();
  ligneLibelle = '';
  quantite = 1;
  prixUnitaire: number | null = null;
  montantReglement: number | null = null;
  categorieId = '';
  moyenReglement: CreationReglement['moyen'] = 'ESPECES';
  dateReglement = this.dateLocale();
  motifAnnulation = '';

  constructor() {
    this.charger();
  }

  facturesVisibles(): FactureDto[] {
    return this.factures().filter((facture) => facture.sens === this.sens);
  }

  tiersPourFacture(): TiersDto[] {
    return this.tiers().filter((tiers) => !tiers.archive
      && tiers.type === (this.sens === 'VENTE' ? 'CLIENT' : 'FOURNISSEUR'));
  }

  categoriesPourReglement(facture: FactureDto): CategorieDto[] {
    const type = facture.sens === 'VENTE' ? 'RECETTE' : 'DEPENSE';
    return this.categories().filter((categorie) => categorie.active && categorie.type === type);
  }

  choisirSens(sens: SensFacture): void {
    this.sens = sens;
    this.tiersId = '';
    this.erreur.set('');
    this.confirmation.set('');
  }

  totalSaisi(): number {
    const total = Number(this.quantite) * Number(this.prixUnitaire);
    return Number.isSafeInteger(total) && total > 0 ? total : 0;
  }

  montantReglementValide(facture: FactureDto): boolean {
    const montant = Number(this.montantReglement);
    return Number.isSafeInteger(montant) && montant > 0 && montant <= facture.reste && montant <= 2_000_000;
  }

  limiteReglement(facture: FactureDto): number {
    return Math.min(facture.reste, 2_000_000);
  }

  creerFacture(): void {
    if (!this.tiersId || !this.ligneLibelle.trim() || this.totalSaisi() <= 0
        || this.dateEcheance < this.dateEmission) {
      this.erreur.set('Vérifiez le contact, les dates et le montant de la facture.');
      return;
    }
    const payload: CreationFacture = {
      sens: this.sens,
      numero: this.numero.trim(),
      tiersId: this.tiersId,
      dateEmission: this.dateEmission,
      dateEcheance: this.dateEcheance,
      lignes: [{ libelle: this.ligneLibelle.trim(), quantite: Number(this.quantite), prixUnitaire: Number(this.prixUnitaire) }],
    };
    this.envoyer(this.api.post<FactureDto>('/factures', payload), 'Facture enregistrée.', (facture) => {
      this.factures.update((items) => [facture, ...items]);
      this.viderFacture();
    });
  }

  ouvrirReglement(facture: FactureDto): void {
    this.facturePourReglement.set(facture.id);
    this.reglementEnAnnulation.set(null);
    this.montantReglement = facture.reste;
    this.categorieId = this.categoriesPourReglement(facture)[0]?.id ?? '';
    this.moyenReglement = 'ESPECES';
    this.dateReglement = this.dateLocale();
  }

  fermerReglement(): void {
    this.facturePourReglement.set(null);
    this.montantReglement = null;
    this.categorieId = '';
  }

  enregistrerReglement(facture: FactureDto): void {
    if (!this.montantReglementValide(facture) || !this.categorieId) {
      this.erreur.set('Le montant doit être entier, positif et inférieur ou égal au reste dû.');
      return;
    }
    const payload: CreationReglement = {
      montant: Number(this.montantReglement),
      categorieId: this.categorieId,
      moyen: this.moyenReglement,
      dateReglement: this.dateReglement,
    };
    this.envoyer(this.api.post<FactureDto>(`/factures/${facture.id}/reglements`, payload),
      'Règlement enregistré et ajouté au journal des opérations.', (updated) => {
        this.remplacerFacture(updated);
        this.fermerReglement();
      });
  }

  ouvrirAnnulation(reglement: ReglementDto): void {
    this.facturePourReglement.set(null);
    this.reglementEnAnnulation.set(reglement.id);
    this.motifAnnulation = '';
    this.confirmation.set('');
    this.erreur.set('');
  }

  confirmerAnnulation(facture: FactureDto, reglement: ReglementDto): void {
    const payload: AnnulationReglement = { motif: this.motifAnnulation.trim() };
    this.envoyer(this.api.post<FactureDto>(
      `/factures/${facture.id}/reglements/${reglement.id}/annulation`, payload),
    'Règlement annulé par contrepassation. Vous pouvez saisir un nouveau règlement.', (updated) => {
      this.remplacerFacture(updated);
      this.reglementEnAnnulation.set(null);
      this.motifAnnulation = '';
    });
  }

  annulerFacture(facture: FactureDto): void {
    if (!window.confirm(`Annuler la facture ${facture.numero} ? Cette action sera conservée dans son historique.`)) {
      return;
    }
    this.envoyer(this.api.post<FactureDto>(`/factures/${facture.id}/annulation`, {}),
      'Facture annulée.', (updated) => this.remplacerFacture(updated));
  }

  montant(value: number): string { return formatFcfa(value); }
  date(value: string): string { return formatDateFr(value); }
  etatLabel(etat: FactureDto['etat']): string {
    return {
      BROUILLON: 'Brouillon',
      A_PAYER: 'À régler',
      EN_RETARD: 'En retard',
      PARTIELLEMENT_PAYEE: 'Partielle',
      SOLDEE: 'Soldée',
      ANNULEE: 'Annulée',
    }[etat];
  }
  moyenLabel(moyen: string): string {
    return moyen === 'MOBILE_MONEY' ? 'Mobile Money' : moyen === 'ESPECES' ? 'Espèces' : 'Autre';
  }
  aReglementActif(facture: FactureDto): boolean {
    return (facture.reglements ?? []).some((reglement) => !reglement.annule);
  }

  private charger(): void {
    forkJoin({
      factures: this.api.get<FactureDto[]>('/factures'),
      tiers: this.api.get<TiersDto[]>('/tiers'),
      recettes: this.api.get<CategorieDto[]>('/categories', { type: 'RECETTE' }),
      depenses: this.api.get<CategorieDto[]>('/categories', { type: 'DEPENSE' }),
    }).subscribe({
      next: (donnees) => {
        this.factures.set(donnees.factures);
        this.tiers.set(donnees.tiers);
        this.categories.set([...donnees.recettes, ...donnees.depenses]);
        this.chargement.set(false);
      },
      error: (cause: ErreurApi) => {
        this.erreur.set(cause.message);
        this.chargement.set(false);
      },
    });
  }

  private envoyer(
    requete: Observable<FactureDto>,
    message: string,
    succes: (facture: FactureDto) => void,
  ): void {
    this.enCours.set(true);
    this.erreur.set('');
    this.confirmation.set('');
    requete.subscribe({
      next: (facture) => {
        succes(facture);
        this.confirmation.set(message);
        this.enCours.set(false);
      },
      error: (cause: ErreurApi) => {
        this.erreur.set(cause.message);
        this.enCours.set(false);
      },
    });
  }

  private remplacerFacture(facture: FactureDto): void {
    this.factures.update((items) => items.map((item) => item.id === facture.id ? facture : item));
  }

  private viderFacture(): void {
    this.numero = '';
    this.tiersId = '';
    this.dateEmission = this.dateLocale();
    this.dateEcheance = this.dateLocale();
    this.ligneLibelle = '';
    this.quantite = 1;
    this.prixUnitaire = null;
  }

  private dateLocale(): string {
    const parts = new Intl.DateTimeFormat('en-CA', {
      timeZone: 'Africa/Ouagadougou',
      year: 'numeric',
      month: '2-digit',
      day: '2-digit',
    }).formatToParts(new Date());
    const value = (type: string) => parts.find((part) => part.type === type)?.value ?? '';
    return `${value('year')}-${value('month')}-${value('day')}`;
  }
}
