/**
 * Console d'administration multi-onglets (tableau de bord, comptes, reglages, categories modeles, unites, journaux, demandes de donnees, abonnements).
 * Pilote les actions ADMIN/SUPPORT via l'API et gere les etats de chargement, d'erreur et de confirmation.
 * Proprietes / signaux utilises : `api`, `auth`, `enCours`, `erreur`, `message`, `tab`, `dashboard`, `comptes`, `compteSelectionne`, `reglages`, `categoriesModeles`, `unites`, `journalAudit`, `journalSecurite`, `demandes`, `abonnements`, `motDePasseTemporaire`.
 */

import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { DatePipe } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { finalize, Observable } from 'rxjs';
import { AuthStore } from '../../core/auth/auth.store';
import { ApiClient } from '../../core/http/api';
import { CompteAdminDto, ReglageDto } from '../../shared/models/dto';

type AdminTab = 'dashboard' | 'comptes' | 'reglages' | 'referentiels' | 'audit' | 'securite' | 'donnees' | 'premium';
interface Dashboard {
  comptesActifs: number;
  comptesSuspendus: number;
  comptesPremium: number;
  demandesDonnees: number;
  abonnementsEnAttente: number;
}
interface ApiPage<T> {
  items: T[];
  page: number;
  size: number;
  total: number;
}
interface CompteDetail {
  id: string;
  nom: string;
  telephoneMasque: string;
  offre: string;
  statut: string;
  creeLe: string;
  derniereConnexion?: string;
  bloque: boolean;
}
interface CategorieModele {
  id: string;
  nom: string;
  type: 'RECETTE' | 'DEPENSE';
  typeActivite: 'VENTE' | 'SERVICE' | 'AUTRE' | 'TOUS';
  active: boolean;
  version: number;
}
interface UniteAdmin {
  id: string;
  libelle: string;
  active: boolean;
  version: number;
}
interface JournalAudit {
  id: number;
  acteurId?: string;
  action: string;
  cibleType?: string;
  cibleId?: string;
  creeLe: string;
}
interface JournalSecurite {
  id: number;
  utilisateurId?: string;
  evenement: string;
  identifiant?: string;
  creeLe: string;
}
interface DemandeAdmin {
  id: string;
  compteId: string;
  nomCompte: string;
  telephoneMasque: string;
  type: string;
  statut: string;
  echeance: string;
  creeLe: string;
  motifTraitement?: string;
}
interface AbonnementAdmin {
  id: string;
  compteId: string;
  nomCompte: string;
  telephoneMasque: string;
  statut: string;
  debut?: string;
  fin?: string;
  prix: number;
  motifRefus?: string;
  creeLe: string;
}

@Component({
  selector: 'noodo-admin-console',
  standalone: true,
  imports: [DatePipe, FormsModule],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div class="admin-shell">
      <header class="topbar">
        <div><p class="eyebrow">NOODO · ADMINISTRATION</p><h1>Console globale</h1></div>
        <div class="top-actions">
          <span>{{ auth.utilisateur()?.nom }} · {{ auth.utilisateur()?.role }}</span>
          <button class="secondary" type="button" (click)="deconnexion()">Déconnexion</button>
        </div>
      </header>

      @if (auth.utilisateur()?.mdpProvisoire) {
        <section class="panel password-panel">
          <h2>Remplacez le mot de passe temporaire</h2>
          <p>Pour protéger le compte administrateur, choisissez un mot de passe personnel d’au moins 12 caractères.</p>
          <form (ngSubmit)="changerMotDePasse()" #passwordForm="ngForm">
            <label>Mot de passe temporaire<input name="current" type="password" [(ngModel)]="motDePasseActuel" required autocomplete="current-password" /></label>
            <label>Nouveau mot de passe<input name="new" type="password" [(ngModel)]="nouveauMotDePasse" required minlength="12" autocomplete="new-password" /></label>
            <label>Confirmer le mot de passe<input name="confirm" type="password" [(ngModel)]="confirmation" required minlength="12" autocomplete="new-password" /></label>
            @if (erreur()) { <p class="error" role="alert">{{ erreur() }}</p> }
            @if (message()) { <p class="success" role="status">{{ message() }}</p> }
            <button type="submit" [disabled]="!passwordForm.valid || enCours()">Mettre à jour</button>
          </form>
        </section>
      } @else {
        <nav class="tabs" aria-label="Rubriques administration">
          @for (item of onglets; track item.id) {
            <button type="button" [class.selected]="tab() === item.id" (click)="changerOnglet(item.id)">{{ item.label }}</button>
          }
        </nav>

        @if (erreur()) { <p class="error global-error" role="alert">{{ erreur() }}</p> }
        @if (message()) { <p class="success global-error" role="status">{{ message() }}</p> }
        @if (enCours()) { <p class="loading" role="status">Chargement…</p> }

        @if (tab() === 'dashboard' && dashboard(); as d) {
          <section class="stats">
            <article class="stat"><span>Comptes actifs</span><strong>{{ d.comptesActifs }}</strong></article>
            <article class="stat"><span>Comptes suspendus</span><strong>{{ d.comptesSuspendus }}</strong></article>
            <article class="stat"><span>Comptes Premium</span><strong>{{ d.comptesPremium }}</strong></article>
            <article class="stat"><span>Demandes de données</span><strong>{{ d.demandesDonnees }}</strong></article>
            <article class="stat"><span>Premium à valider</span><strong>{{ d.abonnementsEnAttente }}</strong></article>
          </section>
          <section class="panel"><h2>Administration sécurisée</h2><p>Les opérations financières restent cloisonnées par compte et ne sont pas exposées dans cette console.</p></section>
        }

        @if (tab() === 'comptes') {
          <section class="panel">
            <h2>Comptes utilisateurs</h2>
            <div class="filters">
              <input aria-label="Rechercher un compte" name="search" [(ngModel)]="recherche" placeholder="Nom ou téléphone" />
              <select aria-label="Filtrer par statut" name="status" [(ngModel)]="statutFiltre">
                <option value="">Tous les statuts</option><option value="ACTIF">Actif</option><option value="SUSPENDU">Suspendu</option>
                <option value="SUPPRESSION_DEMANDEE">Suppression demandée</option><option value="ANONYMISE">Anonymisé</option>
              </select>
              <button type="button" (click)="chargerComptes()">Rechercher</button>
            </div>
            <div class="table-wrap"><table><thead><tr><th>Compte</th><th>Téléphone</th><th>Offre</th><th>Statut</th><th>Dernière connexion</th><th>Action</th></tr></thead>
              <tbody>@for (compte of comptes(); track compte.id) {
                <tr><td>{{ compte.nomMasque || 'Compte' }}</td><td>{{ compte.telephoneMasque }}</td><td>{{ compte.offre }}</td><td>{{ compte.statut }}</td>
                  <td>{{ compte.derniereConnexion ? (compte.derniereConnexion | date:'short') : '—' }}</td>
                  <td><button class="small" type="button" (click)="voirCompte(compte.id)">Détails</button>
                    @if (auth.utilisateur()?.role === 'ADMIN' || auth.utilisateur()?.role === 'SUPPORT') {
                      <button class="small" type="button" (click)="changerSuspension(compte)">{{ compte.statut === 'SUSPENDU' ? 'Réactiver' : 'Suspendre' }}</button>
                    }
                  </td></tr>
              } @empty { <tr><td colspan="6">Aucun compte correspondant.</td></tr> }</tbody>
            </table></div>
            @if (compteSelectionne(); as detail) {
              <div class="detail"><h3>{{ detail.nom }}</h3><p>{{ detail.telephoneMasque }} · {{ detail.offre }} · {{ detail.statut }}</p>
                <p>Créé le {{ detail.creeLe | date:'medium' }} · Dernière connexion {{ detail.derniereConnexion ? (detail.derniereConnexion | date:'medium') : 'inconnue' }}</p>
                @if (detail.bloque) { <p class="warning">Le compte est temporairement bloqué après des tentatives de connexion.</p> }
                @if (detail.statut === 'ACTIF' && auth.utilisateur()?.role === 'ADMIN') {
                  <button class="small" type="button" [disabled]="enCours()" (click)="reinitialiserMotDePasse(detail.id)">
                    Réinitialiser le mot de passe
                  </button>
                }
              </div>
            }
          </section>
          @if (motDePasseTemporaire()) {
            <section class="panel secret-panel" role="status">
              <h2>Mot de passe provisoire — affiché une seule fois</h2>
              <p>Remettez-le manuellement à la personne après vérification de son identité. Elle devra le remplacer à sa prochaine connexion.</p>
              <code>{{ motDePasseTemporaire() }}</code>
              <button type="button" (click)="copierMotDePasseTemporaire()">Copier</button>
              <button class="secondary" type="button" (click)="effacerMotDePasseTemporaire()">Effacer</button>
            </section>
          }
        }

        @if (tab() === 'reglages') {
          <section class="panel"><h2>Paramètres globaux versionnés</h2>
            @for (reglage of reglages(); track reglage.cle) {
              <div class="setting-row"><div><strong>{{ reglage.cle }}</strong><small>{{ reglage.description }} · v{{ reglage.version }}</small></div>
                <input [name]="'setting-' + reglage.cle" [(ngModel)]="reglage.valeur" [readonly]="!reglageEditable(reglage.cle)" />
                @if (reglageEditable(reglage.cle)) {
                  <button class="small" type="button" [disabled]="auth.utilisateur()?.role !== 'ADMIN'" (click)="sauverReglage(reglage)">Enregistrer</button>
                } @else {
                  <small>Lecture seule — fonction non activée</small>
                }
              </div>
            } @empty { <p>Aucun réglage chargé.</p> }
          </section>
        }

        @if (tab() === 'referentiels') {
          <div class="two-col">
            <section class="panel"><h2>Catégories modèles</h2>
              <form class="inline-form" (ngSubmit)="creerCategorieModele()" #categoryForm="ngForm">
                <input name="categoryName" [(ngModel)]="nouvelleCategorie.nom" required minlength="2" maxlength="60" placeholder="Nom" />
                <select name="categoryType" [(ngModel)]="nouvelleCategorie.type"><option value="RECETTE">Recette</option><option value="DEPENSE">Dépense</option></select>
                <select name="categoryActivity" [(ngModel)]="nouvelleCategorie.typeActivite"><option value="TOUS">Toutes activités</option><option value="VENTE">Vente</option><option value="SERVICE">Service</option><option value="AUTRE">Autre</option></select>
                <button type="submit" [disabled]="!categoryForm.valid || auth.utilisateur()?.role !== 'ADMIN'">Ajouter</button>
              </form>
              @for (categorie of categoriesModeles(); track categorie.id) {
                <div class="setting-row"><div><strong>{{ categorie.nom }}</strong><small>{{ categorie.type }} · {{ categorie.typeActivite }} · v{{ categorie.version }}</small></div>
                  <button class="small" type="button" [disabled]="auth.utilisateur()?.role !== 'ADMIN'" (click)="basculerCategorie(categorie)">{{ categorie.active ? 'Désactiver' : 'Activer' }}</button>
                </div>
              } @empty { <p>Aucune catégorie modèle.</p> }
            </section>
            <section class="panel"><h2>Unités globales</h2>
              <form class="inline-form" (ngSubmit)="creerUnite()" #unitForm="ngForm">
                <input name="unitLabel" [(ngModel)]="nouvelleUnite" required maxlength="30" placeholder="Ex. bouteille" />
                <button type="submit" [disabled]="!unitForm.valid || auth.utilisateur()?.role !== 'ADMIN'">Ajouter</button>
              </form>
              @for (unite of unites(); track unite.id) {
                <div class="setting-row"><div><strong>{{ unite.libelle }}</strong><small>Version {{ unite.version }}</small></div>
                  <button class="small" type="button" [disabled]="auth.utilisateur()?.role !== 'ADMIN'" (click)="basculerUnite(unite)">{{ unite.active ? 'Désactiver' : 'Activer' }}</button>
                </div>
              } @empty { <p>Aucune unité globale.</p> }
            </section>
          </div>
        }

        @if (tab() === 'audit' || tab() === 'securite') {
          <section class="panel"><h2>{{ tab() === 'audit' ? 'Journal d’audit' : 'Journal de sécurité' }}</h2>
            <div class="table-wrap">
              @if (tab() === 'audit') {
                <table><thead><tr><th>Date</th><th>Acteur</th><th>Action</th><th>Cible</th></tr></thead><tbody>
                  @for (event of journalAudit(); track event.id) { <tr><td>{{ event.creeLe | date:'medium' }}</td><td>{{ event.acteurId || 'Système' }}</td><td>{{ event.action }}</td><td>{{ event.cibleType }} {{ event.cibleId }}</td> }
                  @empty { <tr><td colspan="4">Aucun événement.</td></tr> }
                </tbody></table>
              } @else {
                <table><thead><tr><th>Date</th><th>Utilisateur</th><th>Événement</th><th>Identifiant masqué</th></tr></thead><tbody>
                  @for (event of journalSecurite(); track event.id) { <tr><td>{{ event.creeLe | date:'medium' }}</td><td>{{ event.utilisateurId || 'Inconnu' }}</td><td>{{ event.evenement }}</td><td>{{ event.identifiant }}</td> }
                  @empty { <tr><td colspan="4">Aucun événement.</td></tr> }
                </tbody></table>
              }
            </div>
          </section>
        }

        @if (tab() === 'donnees') {
          <section class="panel"><h2>Demandes relatives aux données</h2><div class="table-wrap"><table>
            <thead><tr><th>Compte</th><th>Téléphone</th><th>Type</th><th>Statut</th><th>Échéance</th><th>Reçue le</th><th>Traitement</th></tr></thead>
            <tbody>@for (demande of demandes(); track demande.id) {
              <tr><td>{{ demande.nomCompte }}</td><td>{{ demande.telephoneMasque }}</td><td>{{ demande.type }}</td><td>{{ demande.statut }}</td><td>{{ demande.echeance }}</td><td>{{ demande.creeLe | date:'short' }}</td>
                <td>
                  @if (demande.motifTraitement) { {{ demande.motifTraitement }} }
                  @else if (demande.statut === 'RECUE' || demande.statut === 'EN_COURS') {
                    <button class="small" type="button" [disabled]="enCours() || auth.utilisateur()?.role !== 'ADMIN'"
                      (click)="traiterDemandeDonnees(demande)">
                      {{ demande.type === 'EXPORT' ? 'Refuser' : 'Anonymiser et clôturer' }}
                    </button>
                  } @else { — }
                </td>
              </tr>
            } @empty { <tr><td colspan="7">Aucune demande.</td></tr> }</tbody>
          </table></div></section>
        }

        @if (tab() === 'premium') {
          <section class="panel"><h2>Demandes Premium à valider</h2>
            @for (abonnement of abonnements(); track abonnement.id) {
              <article class="premium-row"><div><strong>{{ abonnement.nomCompte }}</strong><p>{{ abonnement.telephoneMasque }} · {{ abonnement.prix }} FCFA · {{ abonnement.statut }} · Reçue le {{ abonnement.creeLe | date:'short' }}</p></div>
                @if (auth.utilisateur()?.role === 'ADMIN') {
                  <button type="button" (click)="deciderPremium(abonnement, true)">Approuver</button>
                  <button class="danger" type="button" (click)="refuserPremium(abonnement)">Refuser</button>
                }
              </article>
            } @empty { <p>Aucune demande en attente.</p> }
          </section>
        }
      }
    </div>
  `,
  styles: [`
    .admin-shell { min-height: 100dvh; padding: 26px clamp(16px,4vw,48px) 48px; background: #f3f6f7; color: #173c4a; }
    .topbar { display:flex; align-items:center; justify-content:space-between; gap:20px; margin:0 auto 24px; max-width:1440px; }
    .eyebrow { margin:0; color:#0d6673; font-size:11px; font-weight:800; letter-spacing:.13em; }
    h1 { margin:5px 0 0; font-size:clamp(24px,3vw,34px); }
    .top-actions { display:flex; align-items:center; gap:14px; color:#52666c; font-size:14px; }
    .tabs { display:flex; gap:7px; flex-wrap:wrap; max-width:1440px; margin:0 auto 18px; }
    button { border:0; border-radius:8px; padding:10px 14px; background:#0b6472; color:white; font:inherit; font-weight:700; cursor:pointer; }
    button:disabled { opacity:.5; cursor:not-allowed; }
    button.secondary,.tabs button { background:white; color:#214b56; border:1px solid #d5e0e3; }
    .tabs button.selected { background:#0b6472; color:white; }
    button.small { padding:7px 9px; margin:2px; font-size:12px; }
    button.danger { background:#a44343; }
    .panel,.stat { background:white; border:1px solid #e0e8ea; border-radius:14px; box-shadow:0 6px 22px #193d4a0b; }
    .panel { max-width:1440px; margin:0 auto 18px; padding:22px; }
    .panel h2 { margin:0 0 18px; font-size:20px; }
    .stats { display:grid; grid-template-columns:repeat(auto-fit,minmax(170px,1fr)); gap:12px; max-width:1440px; margin:0 auto 18px; }
    .stat { display:grid; gap:10px; padding:20px; color:#65777d; }
    .stat strong { color:#153b4a; font-size:30px; }
    .filters,.inline-form { display:flex; flex-wrap:wrap; gap:9px; margin-bottom:16px; }
    input,select { min-width:150px; padding:10px; border:1px solid #ccd8dc; border-radius:8px; font:inherit; background:white; }
    .table-wrap { overflow:auto; }
    table { width:100%; border-collapse:collapse; text-align:left; font-size:14px; }
    th,td { padding:12px 10px; border-bottom:1px solid #e7edef; white-space:nowrap; }
    th { color:#60747a; font-size:12px; text-transform:uppercase; }
    .setting-row,.premium-row { display:flex; align-items:center; justify-content:space-between; gap:14px; padding:12px 0; border-bottom:1px solid #e8edef; }
    .setting-row > div { display:grid; gap:5px; }
    small { color:#718187; }
    .setting-row input { width:min(340px,35vw); }
    .two-col { display:grid; grid-template-columns:repeat(auto-fit,minmax(min(100%,440px),1fr)); gap:16px; max-width:1440px; margin:auto; }
    .two-col .panel { width:auto; margin:0; }
    .detail { margin-top:18px; padding:16px; background:#f4f8f9; border-radius:10px; }
    .detail h3 { margin:0 0 6px; }
    .detail p,.premium-row p { margin:5px 0; color:#65777d; }
    .error,.warning { color:#8c2525; background:#fff0ef; border-radius:8px; padding:10px; }
    .success { color:#176244; background:#e9f7ef; border-radius:8px; padding:10px; }
    .global-error,.loading { max-width:1440px; margin:0 auto 12px; }
    .password-panel { max-width:580px; }
    .password-panel label { display:grid; gap:6px; margin:14px 0; font-weight:700; }
    .password-panel input { box-sizing:border-box; width:100%; }
    .secret-panel code { display:block; margin:12px 0; padding:14px; border-radius:8px; background:#f4f8f9; font-size:18px; overflow-wrap:anywhere; }
    @media (max-width:640px) { .topbar { align-items:flex-start; flex-direction:column; } .top-actions { width:100%; justify-content:space-between; } .setting-row { align-items:flex-start; flex-direction:column; } .setting-row input { width:100%; box-sizing:border-box; } }
  `],
})
export class AdminConsoleComponent {
  private readonly api = inject(ApiClient);
  readonly auth = inject(AuthStore);
  readonly enCours = signal(false);
  readonly erreur = signal('');
  readonly message = signal('');
  readonly tab = signal<AdminTab>('dashboard');
  readonly dashboard = signal<Dashboard | null>(null);
  readonly comptes = signal<CompteAdminDto[]>([]);
  readonly compteSelectionne = signal<CompteDetail | null>(null);
  readonly reglages = signal<ReglageDto[]>([]);
  readonly categoriesModeles = signal<CategorieModele[]>([]);
  readonly unites = signal<UniteAdmin[]>([]);
  readonly journalAudit = signal<JournalAudit[]>([]);
  readonly journalSecurite = signal<JournalSecurite[]>([]);
  readonly demandes = signal<DemandeAdmin[]>([]);
  readonly abonnements = signal<AbonnementAdmin[]>([]);
  readonly motDePasseTemporaire = signal('');
  readonly onglets: { id: AdminTab; label: string }[] = [
    { id: 'dashboard', label: 'Vue générale' },
    { id: 'comptes', label: 'Comptes' },
    { id: 'reglages', label: 'Réglages' },
    { id: 'referentiels', label: 'Catégories & unités' },
    { id: 'audit', label: 'Audit' },
    { id: 'securite', label: 'Sécurité' },
    { id: 'donnees', label: 'Données' },
    { id: 'premium', label: 'Premium' },
  ];

  recherche = '';
  statutFiltre = '';
  motDePasseActuel = '';
  nouveauMotDePasse = '';
  confirmation = '';
  nouvelleUnite = '';
  nouvelleCategorie = { nom: '', type: 'RECETTE' as const, typeActivite: 'TOUS' as const };

  constructor() {
    if (!this.auth.utilisateur()?.mdpProvisoire) this.chargerOnglet('dashboard');
  }

  changerOnglet(tab: AdminTab): void {
    this.effacerMotDePasseTemporaire();
    this.tab.set(tab);
    this.erreur.set('');
    this.message.set('');
    this.chargerOnglet(tab);
  }

  changerMotDePasse(): void {
    if (this.nouveauMotDePasse !== this.confirmation) {
      this.erreur.set('Les deux nouveaux mots de passe ne correspondent pas.');
      return;
    }
    this.enCours.set(true);
    this.erreur.set('');
    this.api.put<void>('/admin/auth/mot-de-passe', {
      motDePasseActuel: this.motDePasseActuel,
      nouveauMotDePasse: this.nouveauMotDePasse,
    }).pipe(finalize(() => this.enCours.set(false))).subscribe({
      next: () => {
        const user = this.auth.utilisateur();
        if (user) this.auth.utilisateur.set({ ...user, mdpProvisoire: false });
        this.motDePasseActuel = '';
        this.nouveauMotDePasse = '';
        this.confirmation = '';
        this.message.set('Mot de passe mis à jour.');
        this.chargerOnglet('dashboard');
      },
      error: (cause: unknown) => this.erreur.set(this.messageErreur(cause)),
    });
  }

  chargerComptes(): void {
    this.executer(this.api.get<ApiPage<CompteAdminDto>>('/admin/comptes', {
      q: this.recherche, statut: this.statutFiltre, page: 0, size: 50,
    }), (page) => this.comptes.set(page.items));
  }

  voirCompte(id: string): void {
    this.executer(this.api.get<CompteDetail>(`/admin/comptes/${id}`), (detail) => this.compteSelectionne.set(detail));
  }

  reinitialiserMotDePasse(compteId: string): void {
    if (!window.confirm('Confirmez-vous avoir vérifié l’identité de la personne avant cette remise manuelle ?')) return;
    const motif = window.prompt('Motif obligatoire de la réinitialisation :');
    if (motif === null) return;
    if (!motif.trim()) {
      this.erreur.set('Le motif est obligatoire.');
      return;
    }
    this.executer(this.api.post<{ motDePasseTemporaire: string }>(
      `/admin/comptes/${compteId}/reinitialisation-mot-de-passe`, { motif: motif.trim() }), (resultat) => {
      this.motDePasseTemporaire.set(resultat.motDePasseTemporaire);
      this.message.set('Mot de passe créé. Il ne sera plus visible après fermeture de cet encart ou changement de rubrique.');
    });
  }

  async copierMotDePasseTemporaire(): Promise<void> {
    try {
      await navigator.clipboard.writeText(this.motDePasseTemporaire());
      this.message.set('Mot de passe copié dans le presse-papiers.');
    } catch {
      this.erreur.set('La copie automatique est indisponible. Sélectionnez le mot de passe affiché.');
    }
  }

  effacerMotDePasseTemporaire(): void {
    this.motDePasseTemporaire.set('');
  }

  traiterDemandeDonnees(demande: DemandeAdmin): void {
    const message = demande.type === 'EXPORT'
      ? 'Confirmez-vous le refus ? Les données personnelles ne sont pas exportables selon EX-31.'
      : 'Confirmez-vous l’anonymisation ? Les informations de compte et de tiers seront anonymisées ; les écritures financières seront conservées.';
    if (!window.confirm(message)) return;
    this.executer(this.api.post<DemandeAdmin>(`/admin/demandes-donnees/${demande.id}/traiter`, {}), (traitee) => {
      this.demandes.update((items) => items.map((item) => item.id === traitee.id ? traitee : item));
      this.message.set(demande.type === 'EXPORT' ? 'Demande d’export refusée.' : 'Compte anonymisé ; historique financier conservé.');
    });
  }

  changerSuspension(compte: CompteAdminDto): void {
    const suspendu = compte.statut !== 'SUSPENDU';
    this.executer(this.api.post<void>(`/admin/comptes/${compte.id}/suspension`, { suspendu }), () => {
      this.message.set(suspendu ? 'Compte suspendu.' : 'Compte réactivé.');
      this.chargerComptes();
    });
  }

  sauverReglage(reglage: ReglageDto): void {
    this.executer(this.api.put<ReglageDto>(`/admin/reglages/${encodeURIComponent(reglage.cle)}`, { valeur: reglage.valeur }), (maj) => {
      this.reglages.update((items) => items.map((item) => item.cle === maj.cle ? maj : item));
      this.message.set(`Réglage enregistré (version ${maj.version}).`);
    });
  }

  creerCategorieModele(): void {
    const payload = { ...this.nouvelleCategorie, active: true };
    this.executer(this.api.post<CategorieModele>('/admin/categories-modeles', payload), (item) => {
      this.categoriesModeles.update((items) => [...items, item]);
      this.nouvelleCategorie = { nom: '', type: 'RECETTE', typeActivite: 'TOUS' };
      this.message.set('Catégorie modèle ajoutée.');
    });
  }

  basculerCategorie(categorie: CategorieModele): void {
    const modifiee = { ...categorie, active: !categorie.active };
    this.executer(this.api.put<CategorieModele>(`/admin/categories-modeles/${categorie.id}`, modifiee), (item) => {
      this.categoriesModeles.update((items) => items.map((entry) => entry.id === item.id ? item : entry));
      this.message.set('Catégorie modèle mise à jour.');
    });
  }

  creerUnite(): void {
    this.executer(this.api.post<UniteAdmin>('/admin/unites', { libelle: this.nouvelleUnite, active: true }), (item) => {
      this.unites.update((items) => [...items, item]);
      this.nouvelleUnite = '';
      this.message.set('Unité ajoutée.');
    });
  }

  basculerUnite(unite: UniteAdmin): void {
    const modifiee = { ...unite, active: !unite.active };
    this.executer(this.api.put<UniteAdmin>(`/admin/unites/${unite.id}`, modifiee), (item) => {
      this.unites.update((items) => items.map((entry) => entry.id === item.id ? item : entry));
      this.message.set('Unité mise à jour.');
    });
  }

  deciderPremium(abonnement: AbonnementAdmin, approuver: boolean, motif?: string): void {
    if (approuver && !window.confirm(
      `Confirmez-vous la vérification manuelle du paiement de ${abonnement.prix} FCFA hors application ?`)) return;
    this.executer(this.api.post<AbonnementAdmin>(`/admin/abonnements/${abonnement.id}/decision`, { approuver, motif }), () => {
      this.message.set(approuver ? 'Demande Premium approuvée.' : 'Demande Premium refusée.');
      this.chargerOnglet('premium');
    });
  }

  refuserPremium(abonnement: AbonnementAdmin): void {
    const motif = window.prompt('Motif du refus (obligatoire) :');
    if (motif === null) return;
    this.deciderPremium(abonnement, false, motif);
  }

  reglageEditable(cle: string): boolean {
    return ['budget.seuil_defaut', 'rapport.heure_defaut', 'operation.plafond',
      'auth.echecs_max', 'auth.blocage_minutes', 'synchro.lot_max'].includes(cle);
  }

  deconnexion(): void {
    this.api.post<void>('/auth/deconnexion', {}).pipe(finalize(() => {
      this.auth.logoutLocal();
      window.location.assign('/admin/connexion');
    })).subscribe({ error: () => undefined });
  }

  private chargerOnglet(tab: AdminTab): void {
    switch (tab) {
      case 'dashboard':
        this.executer(this.api.get<Dashboard>('/admin/dashboard'), (data) => this.dashboard.set(data));
        break;
      case 'comptes':
        this.chargerComptes();
        break;
      case 'reglages':
        this.executer(this.api.get<ReglageDto[]>('/admin/reglages'), (data) => this.reglages.set(data));
        break;
      case 'referentiels':
        this.executer(this.api.get<CategorieModele[]>('/admin/categories-modeles'), (data) => this.categoriesModeles.set(data));
        this.executer(this.api.get<UniteAdmin[]>('/admin/unites'), (data) => this.unites.set(data));
        break;
      case 'audit':
        this.executer(this.api.get<ApiPage<JournalAudit>>('/admin/journaux/audit', { page: 0, size: 100 }), (data) => this.journalAudit.set(data.items));
        break;
      case 'securite':
        this.executer(this.api.get<ApiPage<JournalSecurite>>('/admin/journaux/securite', { page: 0, size: 100 }), (data) => this.journalSecurite.set(data.items));
        break;
      case 'donnees':
        this.executer(this.api.get<DemandeAdmin[]>('/admin/demandes-donnees'), (data) => this.demandes.set(data));
        break;
      case 'premium':
        this.executer(this.api.get<AbonnementAdmin[]>('/admin/abonnements/en-attente'), (data) => this.abonnements.set(data));
        break;
    }
  }

  private executer<T>(request: Observable<T>, onSuccess: (value: T) => void): void {
    this.enCours.set(true);
    this.erreur.set('');
    request.pipe(finalize(() => this.enCours.set(false))).subscribe({
      next: onSuccess,
      error: (cause: unknown) => this.erreur.set(this.messageErreur(cause)),
    });
  }

  private messageErreur(cause: unknown): string {
    if (typeof cause === 'object' && cause !== null && 'message' in cause && typeof cause.message === 'string') {
      return cause.message;
    }
    return 'La demande a échoué. Vérifiez vos droits et réessayez.';
  }
}
