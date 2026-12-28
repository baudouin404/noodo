/**
 * Page de facturation : factures de vente/achat, brouillons, emission, reglements, annulations, synthese, pieces jointes PDF et abonnements metier.
 * Proprietes / signaux utilises : `auth`, `api`, `factures`, `synthese`, `abonnements`, `tiers`, `categories`, `facturePourReglement`, `reglementEnAnnulation`, `chargement`, `enCours`, `erreur`, `confirmation`, `proprietaire`.
 */

import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { forkJoin, Observable } from 'rxjs';
import { AuthStore } from '../../core/auth/auth.store';
import { ApiClient } from '../../core/http/api';
import { formatDateFr, formatFcfa } from '../../core/i18n/format';
import {
  AbonnementMetierDto,
  AnnulationReglement,
  CategorieDto,
  CreationAbonnementMetier,
  CreationFacture,
  CreationReglement,
  ErreurApi,
  FactureDto,
  FactureSyntheseDto,
  PieceJointeDto,
  ReglementDto,
  TiersDto,
} from '../../shared/models/dto';

type SensFacture = 'VENTE' | 'ACHAT';
const PDF_MAX_OCTETS = 3 * 1024 * 1024;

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
            <p class="sub">Créances, dettes et récurrents</p>
            <h1 class="ttl">Factures</h1>
          </div>
          <a class="ibtn" routerLink="/tiers" aria-label="Retour aux clients et fournisseurs">♧</a>
        </div>
      </header>
      <main class="body">
        @if (erreur()) { <p class="banner e lift" role="alert">{{ erreur() }}</p> }
        @if (confirmation()) { <p class="banner i lift" role="status">{{ confirmation() }}</p> }

        @if (synthese()) {
          <section class="card synthese-card lift">
            <h2 class="h2">Synthèse créances et dettes</h2>
            <div class="synthese-grid">
              <div>
                <span class="lbl">À recevoir (clients)</span>
                <strong class="amt in">{{ montant(synthese()!.creancesClients) }}</strong>
                @if (synthese()!.nbFacturesVenteEnRetard > 0) {
                  <span class="retard-note">{{ synthese()!.nbFacturesVenteEnRetard }} en retard ({{ montant(synthese()!.creancesEnRetard) }})</span>
                }
              </div>
              <div>
                <span class="lbl">À payer (fournisseurs)</span>
                <strong class="amt out">{{ montant(synthese()!.dettesFournisseurs) }}</strong>
                @if (synthese()!.nbFacturesAchatEnRetard > 0) {
                  <span class="retard-note">{{ synthese()!.nbFacturesAchatEnRetard }} en retard ({{ montant(synthese()!.dettesEnRetard) }})</span>
                }
              </div>
            </div>
          </section>
        }

        <section class="card form-card">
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
            <label class="draft-check">
              <input type="checkbox" name="enBrouillon" [(ngModel)]="enBrouillon" />
              <span>Enregistrer en brouillon (modifiable avant émission)</span>
            </label>
            <p class="total-preview">Total calculé <strong>{{ montant(totalSaisi()) }}</strong></p>
            <button class="btn p" type="submit" [disabled]="!formFacture.valid || enCours() || tiersPourFacture().length === 0">
              {{ enCours() ? 'Enregistrement…' : (enBrouillon ? 'Enregistrer le brouillon' : 'Enregistrer la facture') }}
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
        <div class="fld state-filter">
          <label for="filtreEtat">Filtrer par état</label>
          <div class="inp">
            <select id="filtreEtat" name="filtreEtat" [(ngModel)]="filtreEtat">
              <option value="">Tous les états</option>
              <option value="BROUILLON">Brouillon</option>
              <option value="A_PAYER">À régler</option>
              <option value="EN_RETARD">En retard</option>
              <option value="PARTIELLEMENT_PAYEE">Partielle</option>
              <option value="SOLDEE">Soldée</option>
              <option value="ANNULEE">Annulée</option>
            </select>
          </div>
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
                  @if (facture.etat === 'BROUILLON') {
                    <button class="text-action" type="button" (click)="emettreFacture(facture)">Émettre la facture</button>
                  } @else if (proprietaire() && facture.reste > 0 && facture.etat !== 'ANNULEE') {
                    <button class="text-action" type="button" (click)="ouvrirReglement(facture)">Ajouter un règlement</button>
                  }
                  @if (facture.etat !== 'ANNULEE' && !aReglementActif(facture)) {
                    <button class="text-action muted-action" type="button" (click)="annulerFacture(facture)">Annuler la facture</button>
                  }
                </div>

                <div class="attachments">
                  <div class="attachments-head">
                    <h3 class="h3">Pièces jointes PDF (max 3 Mo)</h3>
                    @if ((facture.pieces?.length ?? 0) < 3) {
                      <label class="text-action upload-label">
                        Joindre PDF
                        <input type="file" accept="application/pdf,.pdf" hidden (change)="televerserPdf(facture, $event)" />
                      </label>
                    }
                  </div>
                  @if (facture.pieces?.length) {
                    @for (piece of facture.pieces ?? []; track piece.id) {
                      <div class="payment">
                        <p>PDF · {{ tailleLisible(piece.tailleOctets) }}</p>
                        <div class="piece-actions">
                          <button class="text-action" type="button" (click)="telechargerPdf(piece)">Télécharger</button>
                          @if (proprietaire()) {
                            <button class="text-action muted-action" type="button" (click)="supprimerPdf(facture, piece)">Supprimer</button>
                          }
                        </div>
                      </div>
                    }
                  } @else {
                    <p class="s mut">Aucun PDF joint.</p>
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

        @if (proprietaire()) {
          <div class="sec"><h2 class="h2">Prestations récurrentes (F19)</h2></div>
          <section class="card">
            <p class="sm mut intro">Enregistrez vos prestations régulières pour recevoir un rappel mensuel. Les factures restent créées manuellement.</p>
            <form (ngSubmit)="creerAbonnement()" #formAbo="ngForm" class="abo-form">
              <div class="fld">
                <label for="aboClient">Client</label>
                <div class="inp">
                  <select id="aboClient" name="aboClient" [(ngModel)]="aboTiersId" required>
                    <option value="" disabled>Choisir un client</option>
                    @for (client of clientsActifs(); track client.id) {
                      <option [value]="client.id">{{ client.nom }}</option>
                    }
                  </select>
                </div>
              </div>
              <div class="fld">
                <label for="aboPrestation">Prestation</label>
                <div class="inp"><input id="aboPrestation" name="aboPrestation" [(ngModel)]="aboPrestation" required minlength="2" maxlength="80" placeholder="Ex. Livraison hebdomadaire" /></div>
              </div>
              <div class="date-grid">
                <div class="fld">
                  <label for="aboMontant">Montant</label>
                  <div class="inp"><input id="aboMontant" name="aboMontant" [(ngModel)]="aboMontant" type="number" min="1" step="1" required /><span class="sfx">FCFA</span></div>
                </div>
                <div class="fld">
                  <label for="aboJour">Jour du mois (1–28)</label>
                  <div class="inp"><input id="aboJour" name="aboJour" [(ngModel)]="aboJour" type="number" min="1" max="28" step="1" required /></div>
                </div>
              </div>
              <button class="btn o" type="submit" [disabled]="!formAbo.valid || enCours() || clientsActifs().length === 0">Ajouter la prestation</button>
            </form>

            @if (abonnements().length > 0) {
              <div class="abo-list">
                @for (abo of abonnements(); track abo.id) {
                  <article class="invoice">
                    <div class="invoice-head">
                      <div>
                        <p class="t">{{ abo.prestation }} · {{ abo.tiers.nom }}</p>
                        <p class="s">{{ montant(abo.montant) }} · Le {{ abo.jourFacturation }} du mois</p>
                      </div>
                      <span class="state" [class.overdue]="abo.rappelDu" [class.cancelled]="abo.statut !== 'ACTIF'">
                        {{ abo.rappelDu ? 'À facturer' : abo.statut }}
                      </span>
                    </div>
                    <div class="invoice-actions">
                      <button class="text-action" type="button" (click)="preparerFactureManuelle(abo)">Créer la facture</button>
                      @if (abo.rappelDu) {
                        <button class="text-action" type="button" (click)="marquerRappel(abo)">Marquer rappelé</button>
                      }
                      @if (abo.statut === 'ACTIF') {
                        <button class="text-action muted-action" type="button" (click)="changerStatutAbo(abo, 'PAUSE')">Mettre en pause</button>
                      } @else if (abo.statut === 'PAUSE') {
                        <button class="text-action muted-action" type="button" (click)="changerStatutAbo(abo, 'ACTIF')">Reprendre</button>
                      }
                    </div>
                  </article>
                }
              </div>
            }
          </section>
        }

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
    .synthese-card { margin-top: -20px; margin-bottom: 12px; }
    .synthese-grid { display: grid; grid-template-columns: 1fr 1fr; gap: 12px; margin-top: 10px; }
    .synthese-grid > div { display: grid; gap: 4px; }
    .retard-note { color: var(--err); font-size: 11px; font-weight: 600; }
    .intro { margin: 6px 0 14px; }
    .sens-switch, .filter-switch { margin: 14px 0; }
    .state-filter { margin-bottom: 10px; }
    .date-grid { display: grid; grid-template-columns: 1fr 1fr; gap: 10px; }
    .draft-check { display: flex; align-items: center; gap: 8px; margin: 10px 0 4px; font-size: 12px; color: var(--muted); }
    .total-preview { display: flex; justify-content: space-between; padding: 12px 0; color: var(--muted); }
    .total-preview strong { color: var(--marine); }
    .form-card form > .btn, .abo-form > .btn { width: 100%; }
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
    .invoice-actions { display: flex; flex-wrap: wrap; justify-content: space-between; gap: 8px; margin-top: 6px; }
    .attachments, .payments { margin-top: 12px; padding-top: 12px; border-top: 1px solid var(--line); }
    .attachments-head { display: flex; justify-content: space-between; align-items: center; margin-bottom: 6px; }
    .upload-label { cursor: pointer; }
    .piece-actions { display: flex; gap: 10px; }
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
    .abo-list { margin-top: 12px; border-top: 1px solid var(--line); }
    @media (max-width: 420px) {
      .date-grid, .synthese-grid { gap: 6px; }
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
  readonly synthese = signal<FactureSyntheseDto | null>(null);
  readonly abonnements = signal<AbonnementMetierDto[]>([]);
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
  filtreEtat = '';
  numero = '';
  tiersId = '';
  dateEmission = this.dateLocale();
  dateEcheance = this.dateLocale();
  ligneLibelle = '';
  quantite = 1;
  prixUnitaire: number | null = null;
  enBrouillon = false;
  montantReglement: number | null = null;
  categorieId = '';
  moyenReglement: CreationReglement['moyen'] = 'ESPECES';
  dateReglement = this.dateLocale();
  motifAnnulation = '';

  aboTiersId = '';
  aboPrestation = '';
  aboMontant: number | null = null;
  aboJour = 1;

  constructor() {
    this.charger();
  }

  facturesVisibles(): FactureDto[] {
    return this.factures().filter((facture) =>
      facture.sens === this.sens && (!this.filtreEtat || facture.etat === this.filtreEtat));
  }

  tiersPourFacture(): TiersDto[] {
    return this.tiers().filter((tiers) => !tiers.archive
      && tiers.type === (this.sens === 'VENTE' ? 'CLIENT' : 'FOURNISSEUR'));
  }

  clientsActifs(): TiersDto[] {
    return this.tiers().filter((tiers) => !tiers.archive && tiers.type === 'CLIENT');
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
    const payload: CreationFacture & { brouillon?: boolean } = {
      sens: this.sens,
      numero: this.numero.trim(),
      tiersId: this.tiersId,
      dateEmission: this.dateEmission,
      dateEcheance: this.dateEcheance,
      lignes: [{ libelle: this.ligneLibelle.trim(), quantite: Number(this.quantite), prixUnitaire: Number(this.prixUnitaire) }],
      brouillon: this.enBrouillon,
    };
    this.envoyer(this.api.post<FactureDto>('/factures', payload),
      this.enBrouillon ? 'Brouillon enregistré.' : 'Facture enregistrée.', (facture) => {
        this.factures.update((items) => [facture, ...items]);
        this.viderFacture();
        this.rechargerSynthese();
      });
  }

  emettreFacture(facture: FactureDto): void {
    this.envoyer(this.api.post<FactureDto>(`/factures/${facture.id}/emission`, {}),
      'Facture émise.', (updated) => {
        this.remplacerFacture(updated);
        this.rechargerSynthese();
      });
  }

  televerserPdf(facture: FactureDto, event: Event): void {
    const input = event.target as HTMLInputElement;
    const fichier = input.files?.[0];
    input.value = '';
    if (!fichier) return;
    if (fichier.type !== 'application/pdf' && !fichier.name.toLowerCase().endsWith('.pdf')) {
      this.erreur.set('Seuls les fichiers PDF sont acceptés.');
      return;
    }
    if (fichier.size > PDF_MAX_OCTETS) {
      this.erreur.set('Le fichier PDF dépasse la limite de 3 Mo.');
      return;
    }
    const formData = new FormData();
    formData.append('fichier', fichier);
    this.enCours.set(true);
    this.erreur.set('');
    this.api.postForm<PieceJointeDto>(`/factures/${facture.id}/pieces`, formData).subscribe({
      next: (piece) => {
        this.factures.update((items) => items.map((item) =>
          item.id === facture.id ? { ...item, pieces: [...(item.pieces ?? []), piece] } : item));
        this.confirmation.set('PDF ajouté à la facture.');
        this.enCours.set(false);
      },
      error: (cause: ErreurApi) => {
        this.erreur.set(cause.message);
        this.enCours.set(false);
      },
    });
  }

  telechargerPdf(piece: PieceJointeDto): void {
    this.api.getBlob(`/pieces/${piece.id}/contenu`).subscribe({
      next: (blob) => {
        const url = URL.createObjectURL(blob);
        const a = document.createElement('a');
        a.href = url;
        a.download = `facture-${piece.id}.pdf`;
        a.click();
        URL.revokeObjectURL(url);
      },
      error: (cause: ErreurApi) => this.erreur.set(cause.message),
    });
  }

  supprimerPdf(facture: FactureDto, piece: PieceJointeDto): void {
    this.api.delete<void>(`/pieces/${piece.id}`).subscribe({
      next: () => {
        this.factures.update((items) => items.map((item) =>
          item.id === facture.id
            ? { ...item, pieces: (item.pieces ?? []).filter((p) => p.id !== piece.id) }
            : item));
        this.confirmation.set('Pièce jointe supprimée.');
      },
      error: (cause: ErreurApi) => this.erreur.set(cause.message),
    });
  }

  creerAbonnement(): void {
    if (!this.aboTiersId || !this.aboPrestation.trim() || !this.aboMontant) return;
    const payload: CreationAbonnementMetier = {
      tiersId: this.aboTiersId,
      prestation: this.aboPrestation.trim(),
      montant: Number(this.aboMontant),
      dateDebut: this.dateLocale(),
      jourFacturation: Number(this.aboJour),
    };
    this.enCours.set(true);
    this.api.post<AbonnementMetierDto>('/abonnements-metier', payload).subscribe({
      next: (abo) => {
        this.abonnements.update((items) => [...items, abo]);
        this.aboTiersId = '';
        this.aboPrestation = '';
        this.aboMontant = null;
        this.aboJour = 1;
        this.confirmation.set('Prestation récurrente enregistrée.');
        this.enCours.set(false);
      },
      error: (cause: ErreurApi) => {
        this.erreur.set(cause.message);
        this.enCours.set(false);
      },
    });
  }

  marquerRappel(abo: AbonnementMetierDto): void {
    this.api.post<AbonnementMetierDto>(`/abonnements-metier/${abo.id}/rappel`, {}).subscribe({
      next: (maj) => {
        this.abonnements.update((items) => items.map((i) => i.id === maj.id ? maj : i));
        this.confirmation.set('Rappel enregistré (créez la facture manuellement).');
      },
      error: (cause: ErreurApi) => this.erreur.set(cause.message),
    });
  }

  changerStatutAbo(abo: AbonnementMetierDto, statut: 'ACTIF' | 'PAUSE' | 'TERMINE'): void {
    this.api.post<AbonnementMetierDto>(`/abonnements-metier/${abo.id}/statut`, { statut }).subscribe({
      next: (maj) => {
        this.abonnements.update((items) => items.map((i) => i.id === maj.id ? maj : i));
      },
      error: (cause: ErreurApi) => this.erreur.set(cause.message),
    });
  }

  preparerFactureManuelle(abo: AbonnementMetierDto): void {
    this.sens = 'VENTE';
    this.tiersId = abo.tiers.id;
    this.ligneLibelle = abo.prestation;
    this.quantite = 1;
    this.prixUnitaire = abo.montant;
    this.confirmation.set('Formulaire pré-rempli depuis la prestation récurrente. Vérifiez puis enregistrez.');
    window.scrollTo({ top: 0, behavior: 'smooth' });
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
        this.rechargerSynthese();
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
      this.rechargerSynthese();
    });
  }

  annulerFacture(facture: FactureDto): void {
    if (!window.confirm(`Annuler la facture ${facture.numero} ? Cette action sera conservée dans son historique.`)) {
      return;
    }
    this.envoyer(this.api.post<FactureDto>(`/factures/${facture.id}/annulation`, {}),
      'Facture annulée.', (updated) => {
        this.remplacerFacture(updated);
        this.rechargerSynthese();
      });
  }

  tailleLisible(octets: number): string {
    return octets >= 1024 * 1024
      ? `${(octets / (1024 * 1024)).toFixed(1)} Mo`
      : `${Math.max(1, Math.round(octets / 1024))} Ko`;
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
      synthese: this.api.get<FactureSyntheseDto>('/factures/synthese'),
      tiers: this.api.get<TiersDto[]>('/tiers'),
      recettes: this.api.get<CategorieDto[]>('/categories', { type: 'RECETTE' }),
      depenses: this.api.get<CategorieDto[]>('/categories', { type: 'DEPENSE' }),
    }).subscribe({
      next: (donnees) => {
        this.factures.set(donnees.factures);
        this.synthese.set(donnees.synthese);
        this.tiers.set(donnees.tiers);
        this.categories.set([...donnees.recettes, ...donnees.depenses]);
        this.chargement.set(false);
        if (this.proprietaire()) {
          this.api.get<AbonnementMetierDto[]>('/abonnements-metier').subscribe({
            next: (abos) => this.abonnements.set(abos),
            error: () => {},
          });
        }
      },
      error: (cause: ErreurApi) => {
        this.erreur.set(cause.message);
        this.chargement.set(false);
      },
    });
  }

  private rechargerSynthese(): void {
    this.api.get<FactureSyntheseDto>('/factures/synthese').subscribe({
      next: (s) => this.synthese.set(s),
      error: () => {},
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
    this.enBrouillon = false;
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
