/**
 * Page du journal des operations.
 * Charge et filtre les operations, permet la saisie en ligne ou hors ligne (file de synchronisation), la correction et la resolution des conflits.
 * Proprietes / signaux utilises : `api`, `router`, `auth`, `network`, `sync`, `conflicts`, `operations`, `categories`, `operationEnCorrection`, `chargement`, `enCours`, `erreur`, `confirmation`.
 */

import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { Router, RouterLink } from '@angular/router';
import { Observable } from 'rxjs';
import { ApiClient } from '../../core/http/api';
import { formatDateFr, formatFcfa, uuidv7 } from '../../core/i18n/format';
import { AuthStore } from '../../core/auth/auth.store';
import { ConflictService } from '../../core/offline/conflict.service';
import { NetworkService } from '../../core/offline/network.service';
import { SyncEngine } from '../../core/offline/sync-engine';
import { CreationHorsLigne } from '../../core/offline/offline.models';
import { CategorieDto, CorrectionOperationCmd, CorrectionOperationResultat, ErreurApi, OperationCreation, OperationDto, PageReponse } from '../../shared/models/dto';

type SensOperation = 'RECETTE' | 'DEPENSE';
type DestinationOperation = 'ACTIVITE' | 'FOYER';

@Component({
  selector: 'noodo-operations-page',
  standalone: true,
  imports: [FormsModule, RouterLink],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div class="app-shell">
      <header class="hdr">
        <div class="row sp">
          <div>
            <p class="sub">Suivi de votre trésorerie</p>
            <h1 class="ttl">Opérations</h1>
          </div>
          <a class="ibtn" routerLink="/accueil" aria-label="Retour à l’accueil">⌂</a>
        </div>
      </header>
      <main class="body">
        @if (erreur()) { <p class="banner e lift" role="alert">{{ erreur() }}</p> }
        @if (confirmation()) { <p class="banner i lift" role="status">{{ confirmation() }}</p> }
        @if (auth.modeHorsLigne()) {
          <section class="card offline-session lift">
            <p class="sm">Session locale déverrouillée. Seules les saisies chiffrées de cet appareil sont accessibles.</p>
            <button class="btn o" type="button" (click)="seReconnecter()">Se reconnecter pour synchroniser</button>
          </section>
        }
        @if (!network.online()) {
          <p class="banner w lift" role="status">Mode hors ligne : les ventes et dépenses confirmées seront mises en attente sur cet appareil.</p>
        }
        @if (sync.erreur()) { <p class="banner w lift" role="status">{{ sync.erreur() }}</p> }

        @if (!sync.pret()) {
          <section class="card vault-card lift">
            <h2 class="h2">Protéger la saisie hors ligne</h2>
            <p class="sm mut">Déverrouillez le stockage local avec votre mot de passe. Les données en attente sont chiffrées sur cet appareil.</p>
            <div class="fld">
              <label for="motDePasseLocal">Mot de passe du compte</label>
              <div class="inp"><input id="motDePasseLocal" name="motDePasseLocal" [(ngModel)]="motDePasseLocal" type="password" autocomplete="current-password" /></div>
            </div>
            <button class="btn o" type="button" [disabled]="!motDePasseLocal || enCours()" (click)="preparerStockageLocal()">Déverrouiller le stockage</button>
          </section>
        }

        <section class="card operation-form lift">
          <h2 class="h2">{{ operationEnCorrection() ? 'Corriger une opération' : 'Ajouter une opération' }}</h2>
          <p class="sm mut form-intro">Les montants sont saisis en FCFA, sans décimales.</p>
          <form (ngSubmit)="soumettre()" #formulaire="ngForm">
            @if (!operationEnCorrection()) {
              <div class="seg sens">
                <button type="button" [class.on]="type === 'RECETTE'" (click)="choisirType('RECETTE')">Vente / recette</button>
                <button type="button" [class.on]="type === 'DEPENSE'" (click)="choisirType('DEPENSE')">Dépense</button>
              </div>
            }
            <div class="fld">
              <label for="libelle">Libellé</label>
              <div class="inp"><input id="libelle" name="libelle" [(ngModel)]="libelle" maxlength="80" placeholder="Ex. Vente de légumes" /></div>
            </div>
            <div class="fld">
              <label for="montant">Montant</label>
              <div class="inp"><input id="montant" name="montant" [(ngModel)]="montantSaisi" required type="number" min="1" max="2000000" step="1" inputmode="numeric" /><span class="sfx">FCFA</span></div>
              <p class="hlp">Montant entier, de 1 à 2 000 000 FCFA.</p>
            </div>
            <div class="fld">
              <label for="destination">Destination</label>
              <div class="inp">
                <select id="destination" name="destination" [(ngModel)]="destination">
                  <option value="ACTIVITE">Activité</option>
                  <option value="FOYER">Foyer</option>
                </select>
              </div>
              <p class="hlp">Ce choix sépare les rapports professionnels du bilan du foyer.</p>
            </div>
            <div class="fld">
              <label for="categorie">Catégorie</label>
              <div class="inp">
                <select id="categorie" name="categorie" [(ngModel)]="categorieId" required>
                  <option value="" disabled>Choisir une catégorie</option>
                  @for (categorie of categoriesPourType(); track categorie.id) {
                    <option [value]="categorie.id">{{ categorie.nom }}</option>
                  }
                </select>
              </div>
              @if (categoriesPourType().length === 0 && !chargement()) {
                <p class="hlp e">Aucune catégorie disponible pour ce type d’opération.</p>
              }
            </div>
            <div class="fld">
              <label for="moyen">Moyen de paiement</label>
              <div class="inp">
                <select id="moyen" name="moyen" [(ngModel)]="moyen">
                  <option value="ESPECES">Espèces</option>
                  <option value="MOBILE_MONEY">Mobile Money (déclaré)</option>
                  <option value="AUTRE">Autre</option>
                </select>
              </div>
            </div>
            <div class="fld">
              <label for="dateOperation">Date</label>
              <div class="inp"><input id="dateOperation" name="dateOperation" [(ngModel)]="dateOperation" required type="date" /></div>
            </div>
            @if (operationEnCorrection()) {
              <div class="fld">
                <label for="motif">Motif de la correction</label>
                <div class="inp"><input id="motif" name="motif" [(ngModel)]="motif" required minlength="3" maxlength="200" /></div>
                <p class="hlp">La correction conserve l’historique et annule l’écriture précédente.</p>
              </div>
            }
            <div class="form-actions">
              @if (operationEnCorrection()) {
                <button class="btn o" type="button" (click)="annulerCorrection()">Annuler</button>
              }
              <button class="btn p" type="submit" [disabled]="!formulaire.valid || enCours() || categoriesPourType().length === 0">
                {{ enCours() ? 'Enregistrement…' : (operationEnCorrection() ? 'Enregistrer la correction' : 'Confirmer l’opération') }}
              </button>
            </div>
          </form>
        </section>

        @if (conflicts.conflits().length > 0) {
          <div class="sec"><h2 class="h2">Conflits à examiner</h2></div>
          @for (conflit of conflicts.conflits(); track conflit.id) {
            @if (conflit.serveur) {
              <section class="card conflict-card lift" aria-label="Conflit de synchronisation">
                <h3 class="h3">Deux versions de la même opération</h3>
                <div class="conflict-versions">
                  <div>
                    <p class="sm mut">Votre version</p>
                    <p class="t">{{ conflit.commande.charge.libelle || 'Opération' }} · {{ montant(conflit.commande.charge.montant) }}</p>
                    <p class="s">{{ date(conflit.commande.charge.dateOperation) }} · {{ conflit.commande.charge.type === 'RECETTE' ? 'Recette' : 'Dépense' }}</p>
                  </div>
                  <div>
                    <p class="sm mut">Version reçue du serveur</p>
                    <p class="t">{{ conflit.serveur.libelle || 'Opération' }} · {{ montant(conflit.serveur.montant) }}</p>
                    <p class="s">{{ date(conflit.serveur.dateOperation) }} · {{ conflit.serveur.type === 'RECETTE' ? 'Recette' : 'Dépense' }} · v{{ conflit.serveur.version }}</p>
                  </div>
                </div>
                <div class="form-actions">
                  <button class="btn o" type="button" (click)="resoudreConflit(conflit.id, 'SERVEUR')">Garder la version serveur</button>
                  @if (conflit.serveur.statut === 'CONFIRMEE'
                    && (auth.utilisateur()?.role === 'PROPRIETAIRE' || auth.utilisateur()?.id === conflit.serveur.saisiPar)) {
                    <button class="btn p" type="button" (click)="resoudreConflit(conflit.id, 'LOCAL')">Appliquer ma version</button>
                  } @else {
                    <p class="hlp">La version reçue ne peut pas être remplacée avec cet accès. Gardez-la ou demandez à la propriétaire de réexaminer le conflit.</p>
                  }
                </div>
              </section>
            }
          }
        }

        @if (sync.file().length > conflicts.conflits().length) {
          <div class="sec"><h2 class="h2">Envois en attente</h2></div>
          <section class="card">
            @for (element of sync.file(); track element.id) {
              @if (element.etat !== 'CONFLIT') {
                <article class="item">
                  <div class="op-detail">
                    <p class="t">{{ element.commande.charge.libelle || (element.commande.charge.type === 'RECETTE' ? 'Recette' : 'Dépense') }} · {{ montant(element.commande.charge.montant) }}</p>
                    <p class="s">{{ date(element.commande.charge.dateOperation) }} · {{ element.etat === 'EN_ATTENTE' ? 'En attente de synchronisation' : 'Envoi refusé · ' + (element.code || 'erreur') }}</p>
                  </div>
                  @if (element.etat === 'ERREUR') {
                    <button class="text-action" type="button" (click)="reessayer(element.id)">Réessayer</button>
                  }
                </article>
              }
            }
          </section>
        }

        <div class="sec"><h2 class="h2">Historique récent</h2></div>
        <section class="card">
          @if (chargement()) {
            <p class="sm mut">Chargement de vos opérations…</p>
          } @else if (operations().length === 0) {
            <div class="empty"><h3 class="h3">Aucune opération enregistrée</h3><p class="sm mut">Les opérations ajoutées apparaîtront ici.</p></div>
          } @else {
            @for (operation of operations(); track operation.id) {
              <article class="item">
                <div class="av" [class.b]="operation.statut !== 'ANNULEE' && !operation.estAnnulation && operation.type === 'RECETTE'" [class.o]="operation.statut !== 'ANNULEE' && !operation.estAnnulation && operation.type === 'DEPENSE'" [class.n]="operation.statut === 'ANNULEE' || operation.estAnnulation">{{ operation.estAnnulation ? '↩' : (operation.statut === 'ANNULEE' ? '×' : (operation.type === 'RECETTE' ? '+' : '−')) }}</div>
                <div class="op-detail">
                  <p class="t">{{ operation.estAnnulation ? 'Annulation · ' : (operation.statut === 'ANNULEE' ? 'Annulée · ' : '') }}{{ operation.libelle || operation.categorie?.nom || 'Opération' }}</p>
                  <p class="s">{{ operation.estAnnulation ? 'Écriture de contrepassation' : (operation.statut === 'ANNULEE' ? 'Opération annulée' : (operation.categorie?.nom || 'Sans catégorie')) }} · {{ operation.destination === 'FOYER' ? 'Foyer' : 'Activité' }} · {{ date(operation.dateOperation) }} · {{ operation.moyen }}</p>
                  @if (operation.statut === 'ANNULEE') { <span class="chip c-ann">Annulée</span> }
                </div>
                <div class="op-amount">
                  <p class="amt" [class.in]="operation.statut !== 'ANNULEE' && !operation.estAnnulation && operation.type === 'RECETTE'" [class.out]="operation.statut !== 'ANNULEE' && !operation.estAnnulation && operation.type === 'DEPENSE'" [class.neutral]="operation.statut === 'ANNULEE' || operation.estAnnulation">{{ operation.estAnnulation ? 'Annulation ' : (operation.statut === 'ANNULEE' ? 'Annulée ' : '') }}{{ montant(operation.montant) }}</p>
                  @if (operation.statut === 'CONFIRMEE' && !operation.estAnnulation) {
                    <button class="text-action" type="button" (click)="preparerCorrection(operation)">Corriger</button>
                  }
                </div>
              </article>
            }
          }
        </section>
        <nav class="tab dense" aria-label="Navigation principale">
          <a routerLink="/accueil"><span>⌂</span>Accueil</a>
          <a class="on" routerLink="/operations" aria-current="page"><span>＋</span>Opérations</a>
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
    .operation-form { margin-top: -20px; }
    .form-intro { margin: 6px 0 18px; }
    .sens { margin-bottom: 16px; }
    .form-actions { display: flex; gap: 10px; }
    .form-actions .btn { flex: 1; }
    .vault-card { margin-bottom: 16px; }
    .offline-session { display: flex; align-items: center; justify-content: space-between; gap: 12px; margin-bottom: 16px; }
    .conflict-versions { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 14px; margin: 14px 0; }
    .conflict-versions > div { min-width: 0; padding: 12px; border-radius: 12px; background: var(--surface-2, #f3f5f7); }
    .conflict-card .form-actions { align-items: center; flex-wrap: wrap; }
    .op-detail { min-width: 0; }
    .op-amount { margin-left: auto; flex: none; text-align: right; }
    .op-amount .amt { font-size: 14px; white-space: nowrap; }
    .op-amount .amt.neutral { color: var(--muted); }
    .text-action { margin-top: 6px; border: 0; background: transparent; color: var(--wax); font-size: 13px; font-weight: 700; }
    @media (max-width: 420px) {
      .form-actions { flex-direction: column; }
      .item { gap: 8px; }
    }
  `],
})
export class OperationsPageComponent {
  private readonly api = inject(ApiClient);
  private readonly router = inject(Router);
  readonly auth = inject(AuthStore);
  readonly network = inject(NetworkService);
  readonly sync = inject(SyncEngine);
  readonly conflicts = inject(ConflictService);
  readonly operations = signal<OperationDto[]>([]);
  readonly categories = signal<CategorieDto[]>([]);
  readonly operationEnCorrection = signal<string | null>(null);
  readonly chargement = signal(true);
  readonly enCours = signal(false);
  readonly erreur = signal('');
  readonly confirmation = signal('');
  motDePasseLocal = '';
  private versionBaseCorrection = 1;
  private idBrouillonEnCours: string | null = null;

  type: SensOperation = 'RECETTE';
  montantSaisi: number | null = null;
  categorieId = '';
  moyen = 'ESPECES';
  destination: DestinationOperation = 'ACTIVITE';
  dateOperation = this.dateLocale();
  libelle = '';
  motif = '';

  constructor() {
    this.charger();
  }

  categoriesPourType(): CategorieDto[] {
    return this.categories().filter((categorie) => categorie.type === this.type && categorie.active);
  }

  choisirType(type: SensOperation): void {
    this.type = type;
    this.categorieId = this.categoriesPourType()[0]?.id ?? '';
  }

  preparerCorrection(operation: OperationDto): void {
    this.operationEnCorrection.set(operation.id);
    this.versionBaseCorrection = operation.version;
    this.type = operation.type === 'DEPENSE' ? 'DEPENSE' : 'RECETTE';
    this.destination = operation.destination;
    this.montantSaisi = operation.montant;
    this.categorieId = operation.categorie?.id ?? this.categoriesPourType()[0]?.id ?? '';
    this.moyen = operation.moyen;
    this.dateOperation = operation.dateOperation;
    this.libelle = operation.libelle ?? '';
    this.motif = '';
    this.erreur.set('');
    this.confirmation.set('');
    window.scrollTo({ top: 0, behavior: 'smooth' });
  }

  annulerCorrection(): void {
    this.operationEnCorrection.set(null);
    this.versionBaseCorrection = 1;
    this.reinitialiserFormulaire();
  }

  soumettre(): void {
    const montant = Number(this.montantSaisi);
    if (!Number.isInteger(montant) || montant < 1 || montant > 2_000_000 || !this.categorieId) {
      this.erreur.set('Choisissez une catégorie et saisissez un montant entier entre 1 et 2 000 000 FCFA.');
      return;
    }
    this.enCours.set(true);
    this.erreur.set('');
    this.confirmation.set('');
    const id = this.operationEnCorrection();
    const payload: OperationCreation = {
      id: id ? uuidv7() : (this.idBrouillonEnCours ?? uuidv7()),
      type: this.type,
      destination: this.destination,
      montant,
      categorieId: this.categorieId,
      moyen: this.moyen,
      dateOperation: this.dateOperation,
      libelle: this.libelle.trim() || undefined,
    };
    if (!this.network.online() && id) {
      this.enCours.set(false);
      this.erreur.set('Une correction nécessite une connexion. Vos données originales restent inchangées; réessayez quand le réseau sera revenu.');
      return;
    }
    if (!this.network.online()) {
      this.idBrouillonEnCours = payload.id;
      void this.enregistrerHorsLigne({ type: 'OPERATION', charge: payload });
      return;
    }
    const requete: Observable<unknown> = id
      ? this.api.post<CorrectionOperationResultat>(`/operations/${id}/correction`, {
          type: payload.type,
          destination: payload.destination,
          montant: payload.montant,
          categorieId: payload.categorieId,
          moyen: payload.moyen,
          dateOperation: payload.dateOperation,
          libelle: payload.libelle,
          motif: this.motif.trim(),
          nouvelleId: payload.id,
          versionBase: this.versionBaseCorrection,
        } satisfies CorrectionOperationCmd)
      : this.api.post<OperationDto>('/operations', payload, payload.id);

    requete.subscribe({
      next: () => {
        this.enCours.set(false);
        this.idBrouillonEnCours = null;
        this.confirmation.set(id ? 'La correction a été enregistrée. L’écriture précédente est conservée dans l’historique.' : 'Opération enregistrée.');
        this.operationEnCorrection.set(null);
        this.reinitialiserFormulaire();
        this.chargerOperations();
      },
      error: (cause: ErreurApi) => {
        if (!id && (cause.statut === 0 || cause.code === 'RESEAU_INDISPONIBLE')) {
          this.idBrouillonEnCours = payload.id;
          void this.enregistrerHorsLigne({ type: 'OPERATION', charge: payload });
          return;
        }
        this.enCours.set(false);
        this.erreur.set(id && (cause.statut === 0 || cause.code === 'RESEAU_INDISPONIBLE')
          ? 'La connexion a été interrompue pendant la correction. Rechargez l’historique avant de réessayer pour éviter un doublon.'
          : cause.message);
      },
    });
  }

  async preparerStockageLocal(): Promise<void> {
    const utilisateurId = this.auth.utilisateur()?.id;
    if (!utilisateurId) {
      this.erreur.set('L’utilisateur connecté ne fournit pas son identifiant. Le stockage hors ligne ne peut pas être ouvert.');
      return;
    }
    this.enCours.set(true);
    try {
      await this.sync.preparer(utilisateurId, this.motDePasseLocal);
      this.motDePasseLocal = '';
      this.erreur.set('');
      if (!this.network.online()) await this.chargerCategoriesLocales();
    } catch (cause) {
      this.erreur.set(cause instanceof Error ? cause.message : 'Le stockage hors ligne ne peut pas être déverrouillé.');
    } finally {
      this.enCours.set(false);
    }
  }

  async resoudreConflit(id: string, choix: 'SERVEUR' | 'LOCAL'): Promise<void> {
    try {
      await this.conflicts.resoudre(id, choix);
      this.confirmation.set(choix === 'SERVEUR'
        ? 'La version du serveur a été conservée.'
        : 'Votre version a été remise en file comme correction, avec contrôle de version.');
      this.erreur.set('');
      if (this.network.online()) this.chargerOperations();
    } catch (cause) {
      this.erreur.set(cause instanceof Error ? cause.message : 'Le conflit n’a pas pu être résolu.');
    }
  }

  async reessayer(id: string): Promise<void> {
    try {
      await this.sync.reessayer(id);
      this.erreur.set('');
    } catch (cause) {
      this.erreur.set(cause instanceof Error ? cause.message : 'L’opération ne peut pas être remise en file.');
    }
  }

  seReconnecter(): void {
    this.auth.logoutLocal();
    void this.router.navigate(['/acces/connexion']);
  }

  montant(value: number): string { return formatFcfa(value); }
  date(value: string): string { return formatDateFr(value); }

  private charger(): void {
    if (this.sync.pret()) void this.sync.actualiserFile().catch((cause: unknown) => this.erreur.set(this.message(cause)));
    this.chargerCategories();
    this.chargerOperations();
  }

  private chargerCategories(): void {
    this.api.get<CategorieDto[]>('/categories').subscribe({
      next: (categories) => {
        this.appliquerCategories(categories);
        if (this.sync.pret()) {
          void this.sync.memoriserCategories(categories).catch((cause: unknown) => this.erreur.set(this.message(cause)));
        }
      },
      error: (cause: ErreurApi) => {
        if (!this.network.online() || cause.code === 'RESEAU_INDISPONIBLE') {
          void this.chargerCategoriesLocales();
        } else {
          this.erreur.set(cause.message);
        }
      },
    });
  }

  private async chargerCategoriesLocales(): Promise<void> {
    try {
      const categories = await this.sync.chargerCategories();
      if (!categories) {
        this.erreur.set('Aucune catégorie n’a encore été enregistrée pour la saisie hors ligne.');
        return;
      }
      this.appliquerCategories(categories);
    } catch (cause) {
      this.erreur.set(this.message(cause));
    }
  }

  private appliquerCategories(categories: CategorieDto[]): void {
    this.categories.set(categories);
    this.categorieId = this.categoriesPourType()[0]?.id ?? '';
  }

  private async enregistrerHorsLigne(commande: CreationHorsLigne): Promise<void> {
    try {
      await this.sync.mettreEnFile(commande);
      this.idBrouillonEnCours = null;
      this.confirmation.set('Opération enregistrée sur cet appareil. Elle sera envoyée sans doublon au retour du réseau.');
      this.erreur.set('');
      this.operationEnCorrection.set(null);
      this.reinitialiserFormulaire();
    } catch (cause) {
      this.erreur.set(this.message(cause));
    } finally {
      this.enCours.set(false);
    }
  }

  private chargerOperations(): void {
    this.api.get<PageReponse<OperationDto>>('/operations', { page: 0, taille: 100 }).subscribe({
      next: (page) => {
        this.operations.set(page.contenu);
        this.chargement.set(false);
      },
      error: (cause: ErreurApi) => {
        if (!this.auth.modeHorsLigne()) this.erreur.set(cause.message);
        this.chargement.set(false);
      },
    });
  }

  private reinitialiserFormulaire(): void {
    this.idBrouillonEnCours = null;
    this.type = 'RECETTE';
    this.montantSaisi = null;
    this.categorieId = this.categoriesPourType()[0]?.id ?? '';
    this.moyen = 'ESPECES';
    this.destination = 'ACTIVITE';
    this.dateOperation = this.dateLocale();
    this.libelle = '';
    this.motif = '';
  }

  private dateLocale(): string {
    const maintenant = new Date();
    return `${maintenant.getFullYear()}-${String(maintenant.getMonth() + 1).padStart(2, '0')}-${String(maintenant.getDate()).padStart(2, '0')}`;
  }

  private message(cause: unknown): string {
    return cause instanceof Error ? cause.message : 'Une erreur empêche l’accès aux données hors ligne.';
  }
}
