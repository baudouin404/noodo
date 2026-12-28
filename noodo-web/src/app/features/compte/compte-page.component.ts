/**
 * Page de gestion du profil et du compte.
 * Regroupe les informations personnelles, le commerce, les consentements, les reglages, les employes, les demandes RGPD et l'abonnement PREMIUM.
 * Proprietes / signaux utilises : `api`, `auth`, `profil`, `consentements`, `reglages`, `employes`, `demandesDonnees`, `abonnements`, `erreur`, `succes`, `chargementConsentements`, `chargementEmployes`, `enregistrementProfil`, `enregistrementCompte`, `enregistrementReglages`, `creationEmploye`, `activationEnCours`, `demandePremiumEnCours`, `demandeSuppressionEnCours`, `annulationDemandeEnCours`, `proprietaire`, `nombreEmployesActifs`, `premiumEnAttente`, `demandeSuppressionActive`.
 */

import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core';
import { DatePipe } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { ApiClient } from '../../core/http/api';
import { AuthStore } from '../../core/auth/auth.store';
import {
  CompteDto,
  ConsentementDto,
  AbonnementDto,
  DemandeDonneesDto,
  EmployeDto,
  ProfilDto,
  ReglageCompteDto,
} from '../../shared/models/dto';

@Component({
  selector: 'noodo-compte-page',
  standalone: true,
  imports: [DatePipe, FormsModule, RouterLink],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div class="app-shell">
      <header class="hdr">
        <div class="row sp">
          <div>
            <p class="sub">Vos informations et accès</p>
            <h1 class="ttl">Mon compte</h1>
          </div>
          <a class="ibtn" routerLink="/accueil" aria-label="Retour à l’accueil">⌂</a>
        </div>
      </header>

      <main class="body">
        @if (erreur()) { <p class="banner e lift" role="alert">{{ erreur() }}</p> }
        @if (succes()) { <p class="banner i lift" role="status">{{ succes() }}</p> }

        <section class="card">
          <h2 class="h2">Profil personnel</h2>
          @if (!profil()) {
            <p class="sm mut">Chargement du profil…</p>
          } @else {
            <form (ngSubmit)="enregistrerProfil()">
              <div class="fld">
                <label for="nomProfil">Nom et prénoms</label>
                <div class="inp"><input id="nomProfil" name="nomProfil" [(ngModel)]="nom" required minlength="2" maxlength="80" /></div>
              </div>
              <div class="fld">
                <label for="telephoneProfil">Numéro de téléphone</label>
                <div class="inp"><input id="telephoneProfil" name="telephoneProfil" [(ngModel)]="telephone" required inputmode="tel" /></div>
              </div>
              <div class="fld">
                <label for="motDePasseActuel">Mot de passe actuel</label>
                <div class="inp"><input id="motDePasseActuel" name="motDePasseActuel" [(ngModel)]="motDePasseActuel" type="password" autocomplete="current-password" /></div>
                <p class="hlp">Requis uniquement pour modifier le numéro de téléphone.</p>
              </div>
              <button class="btn p" type="submit" [disabled]="enregistrementProfil()">
                {{ enregistrementProfil() ? 'Enregistrement…' : 'Enregistrer mon profil' }}
              </button>
            </form>
          }
        </section>

        <section class="card">
          <h2 class="h2">Consentements acceptés</h2>
          @if (chargementConsentements()) {
            <p class="sm mut">Chargement…</p>
          } @else if (consentements().length === 0) {
            <p class="sm mut">Aucun consentement accepté enregistré.</p>
          } @else {
            @for (consentement of consentements(); track consentement.type + consentement.donneLe) {
              <div class="consent-row">
                <div>
                  <strong>{{ nomConsentement(consentement.type) }}</strong>
                  <p class="sm mut">Version {{ consentement.versionTexte }} · {{ dateConsentement(consentement.donneLe) }}</p>
                </div>
                <span class="accepted">Accepté</span>
              </div>
            }
          }
        </section>

        @if (proprietaire() && profil()) {
          <section class="card">
            <h2 class="h2">Informations du compte</h2>
            <form (ngSubmit)="enregistrerCompte()">
              <div class="fld">
                <label for="nomCommerce">Nom du commerce</label>
                <div class="inp"><input id="nomCommerce" name="nomCommerce" [(ngModel)]="nomCommerce" maxlength="80" /></div>
              </div>
              <div class="fld">
                <label for="activite">Activité</label>
                <div class="inp"><input id="activite" name="activite" [(ngModel)]="activite" required minlength="2" maxlength="60" /></div>
              </div>
              <div class="fld">
                <label for="fuseau">Fuseau horaire</label>
                <div class="inp"><input id="fuseau" name="fuseau" [(ngModel)]="fuseau" required maxlength="64" /></div>
                <p class="hlp">Utilisez un fuseau IANA, par exemple Africa/Ouagadougou.</p>
              </div>
              <button class="btn p" type="submit" [disabled]="enregistrementCompte()">Enregistrer le compte</button>
            </form>
          </section>

          <section class="card">
            <h2 class="h2">Réglages</h2>
            @if (!reglages()) {
              <p class="sm mut">Chargement des réglages…</p>
            } @else {
              <form (ngSubmit)="enregistrerReglages()">
                <div class="fld">
                  <label for="heureRapport">Heure du rapport du soir</label>
                  <div class="inp"><input id="heureRapport" name="heureRapport" type="time" [(ngModel)]="heureRapport" required /></div>
                </div>
                <label class="check-row">
                  <input type="checkbox" name="rapportActif" [(ngModel)]="rapportActif" />
                  <span>Activer le rapport du soir</span>
                </label>
                <div class="fld">
                  <label for="seuilBudget">Seuil d’alerte budget (%)</label>
                  <div class="inp"><input id="seuilBudget" name="seuilBudget" type="number" min="50" max="99" [(ngModel)]="seuilBudgetDefaut" required /></div>
                </div>
                <label class="check-row">
                  <input type="checkbox" name="alertesRetard" [(ngModel)]="alertesRetardActives" />
                  <span>Activer les alertes de retard</span>
                </label>
                <button class="btn p" type="submit" [disabled]="enregistrementReglages()">Enregistrer les réglages</button>
              </form>
            }
          </section>

          <section class="card">
            <h2 class="h2">Offre Premium</h2>
            <p class="sm mut">1 000 FCFA pour 30 jours après validation manuelle. Le paiement et son contrôle se font hors de l’application ; aucun paiement automatique n’est activé.</p>
            @if (abonnements().length === 0) {
              <p class="sm mut">Aucune demande Premium enregistrée.</p>
            } @else {
              @for (abonnement of abonnements(); track abonnement.id) {
                <div class="workflow-row">
                  <div>
                    <strong>{{ abonnement.statut }} · {{ abonnement.prix }} FCFA</strong>
                    <p class="sm mut">
                      @if (abonnement.fin) { Accès jusqu’au {{ abonnement.fin | date:'mediumDate' }} }
                      @else if (abonnement.motifRefus) { {{ abonnement.motifRefus }} }
                      @else { Demande reçue le {{ abonnement.creeLe | date:'short' }} }
                    </p>
                  </div>
                </div>
              }
            }
            <button class="btn p" type="button" [disabled]="demandePremiumEnCours() || premiumEnAttente() || profil()?.compte?.offre === 'PREMIUM'"
              (click)="demanderPremium()">
              {{ demandePremiumEnCours() ? 'Envoi…' : (premiumEnAttente() ? 'Demande en attente' : 'Demander Premium') }}
            </button>
          </section>

          <section class="card">
            <h2 class="h2">Données personnelles</h2>
            <p class="sm mut">Les données personnelles ne sont pas exportables. Vous pouvez demander la suppression de votre compte ; l’équipe anonymisera les informations identifiantes et conservera l’historique financier requis.</p>
            @if (demandesDonnees().length === 0) {
              <p class="sm mut">Aucune demande de suppression en cours.</p>
            } @else {
              @for (demande of demandesDonnees(); track demande.id) {
                <div class="workflow-row">
                  <div>
                    <strong>Suppression · {{ demande.statut }}</strong>
                    <p class="sm mut">
                      Échéance {{ demande.echeance }}
                      @if (demande.motifTraitement) { · {{ demande.motifTraitement }} }
                    </p>
                  </div>
                  @if (demande.statut === 'RECUE' || demande.statut === 'EN_RETRACTATION') {
                    <button class="btn secondary" type="button" [disabled]="annulationDemandeEnCours()"
                      (click)="annulerDemandeSuppression(demande)">Annuler</button>
                  }
                </div>
              }
            }
            @if (!demandeSuppressionActive()) {
              <button class="btn secondary" type="button" [disabled]="demandeSuppressionEnCours()"
                (click)="demanderSuppression()">
                {{ demandeSuppressionEnCours() ? 'Envoi…' : 'Demander la suppression du compte' }}
              </button>
            }
          </section>

          <section class="card">
            <div class="section-head">
              <h2 class="h2">Accès employés</h2>
              @if (profil()?.droits?.employesMax) {
                <span class="count">{{ nombreEmployesActifs() }}/{{ profil()!.droits.employesMax }}</span>
              }
            </div>
            @if (profil()?.droits?.employesMax === 0) {
              <p class="sm mut">La gestion des employés est réservée à l’offre Premium.</p>
            } @else {
              <form (ngSubmit)="creerEmploye()" class="employee-form">
                <div class="fld">
                  <label for="nomEmploye">Nom de l’employé</label>
                  <div class="inp"><input id="nomEmploye" name="nomEmploye" [(ngModel)]="nomEmploye" required minlength="2" maxlength="80" /></div>
                </div>
                <div class="fld">
                  <label for="telephoneEmploye">Téléphone de connexion</label>
                  <div class="inp"><input id="telephoneEmploye" name="telephoneEmploye" [(ngModel)]="telephoneEmploye" required inputmode="tel" /></div>
                </div>
                <div class="fld">
                  <label for="motDePasseEmploye">Mot de passe initial</label>
                  <div class="inp"><input id="motDePasseEmploye" name="motDePasseEmploye" [(ngModel)]="motDePasseEmploye" type="password" required minlength="8" autocomplete="new-password" /></div>
                  <p class="hlp">8 caractères minimum et au moins un chiffre. Communiquez-le directement à l’employé.</p>
                </div>
                <button class="btn p" type="submit" [disabled]="creationEmploye() || nombreEmployesActifs() >= profil()!.droits.employesMax">
                  {{ creationEmploye() ? 'Création…' : 'Créer l’accès' }}
                </button>
              </form>
              <div class="employee-list">
                @if (chargementEmployes()) {
                  <p class="sm mut">Chargement des accès…</p>
                } @else if (employes().length === 0) {
                  <p class="sm mut">Aucun accès employé pour le moment.</p>
                } @else {
                  @for (employe of employes(); track employe.id) {
                    <article class="employee-row">
                      <div>
                        <strong>{{ employe.nom }}</strong>
                        <p class="sm mut">{{ employe.telephone }} · {{ employe.actif ? 'Actif' : 'Désactivé' }}</p>
                      </div>
                      <button class="btn secondary" type="button" [disabled]="activationEnCours() === employe.id" (click)="basculerEmploye(employe)">
                        {{ employe.actif ? 'Désactiver' : 'Réactiver' }}
                      </button>
                    </article>
                  }
                }
              </div>
            }
          </section>
        }

        <nav class="tab dense" aria-label="Navigation principale">
          <a routerLink="/accueil"><span>⌂</span>Accueil</a>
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
    .card + .card { margin-top: 14px; }
    .card .h2 { margin: 0 0 14px; }
    .check-row, .consent-row, .employee-row, .section-head { display: flex; align-items: center; justify-content: space-between; gap: 12px; }
    .check-row { margin: 12px 0 18px; color: var(--ink); font-size: 14px; }
    .check-row input { width: 20px; height: 20px; accent-color: var(--marine); }
    .consent-row, .employee-row { padding: 12px 0; border-top: 1px solid var(--line); }
    .consent-row .sm, .employee-row .sm { margin: 4px 0 0; }
    .accepted, .count { color: var(--marine); font-size: 12px; font-weight: 700; white-space: nowrap; }
    .employee-form { padding-top: 4px; }
    .employee-list { margin-top: 18px; }
    .employee-row .btn { width: auto; min-width: 100px; padding: 0 12px; }
    .section-head .h2 { margin-bottom: 0; }
    .btn.secondary { background: var(--canvas); color: var(--text); }
    .workflow-row { display: flex; align-items: center; justify-content: space-between; gap: 12px; padding: 12px 0; border-top: 1px solid var(--line); }
    .workflow-row .sm { margin: 4px 0 0; }
    .workflow-row .btn { width: auto; min-width: 90px; padding: 0 12px; }
  `],
})
export class ComptePageComponent {
  private readonly api = inject(ApiClient);
  readonly auth = inject(AuthStore);

  readonly profil = signal<ProfilDto | null>(null);
  readonly consentements = signal<ConsentementDto[]>([]);
  readonly reglages = signal<ReglageCompteDto | null>(null);
  readonly employes = signal<EmployeDto[]>([]);
  readonly demandesDonnees = signal<DemandeDonneesDto[]>([]);
  readonly abonnements = signal<AbonnementDto[]>([]);
  readonly erreur = signal('');
  readonly succes = signal('');
  readonly chargementConsentements = signal(true);
  readonly chargementEmployes = signal(true);
  readonly enregistrementProfil = signal(false);
  readonly enregistrementCompte = signal(false);
  readonly enregistrementReglages = signal(false);
  readonly creationEmploye = signal(false);
  readonly activationEnCours = signal<string | null>(null);
  readonly demandePremiumEnCours = signal(false);
  readonly demandeSuppressionEnCours = signal(false);
  readonly annulationDemandeEnCours = signal(false);
  readonly proprietaire = computed(() => this.auth.utilisateur()?.role === 'PROPRIETAIRE');
  readonly nombreEmployesActifs = computed(() => this.employes().filter((employe) => employe.actif).length);
  readonly premiumEnAttente = computed(() => this.abonnements().some((abonnement) => abonnement.statut === 'EN_ATTENTE'));
  readonly demandeSuppressionActive = computed(() => this.demandesDonnees().some((demande) =>
    ['RECUE', 'EN_RETRACTATION', 'EN_COURS'].includes(demande.statut)));

  nom = '';
  telephone = '';
  motDePasseActuel = '';
  nomCommerce = '';
  activite = '';
  fuseau = 'Africa/Ouagadougou';
  heureRapport = '19:00';
  rapportActif = true;
  seuilBudgetDefaut = 80;
  alertesRetardActives = true;
  nomEmploye = '';
  telephoneEmploye = '';
  motDePasseEmploye = '';

  constructor() {
    this.charger();
  }

  enregistrerProfil(): void {
    this.reinitialiserMessages();
    this.enregistrementProfil.set(true);
    this.api.put<ProfilDto>('/profil', {
      nom: this.nom.trim(),
      telephone: this.normaliserTelephone(this.telephone),
      motDePasseActuel: this.motDePasseActuel || undefined,
    }).subscribe({
      next: (profil) => {
        this.profil.set(profil);
        this.nom = profil.utilisateur.nom;
        this.telephone = profil.utilisateur.telephone ?? '';
        this.motDePasseActuel = '';
        this.succes.set('Profil mis à jour.');
        this.enregistrementProfil.set(false);
      },
      error: (cause: unknown) => {
        this.erreur.set(this.messageErreur(cause));
        this.enregistrementProfil.set(false);
      },
    });
  }

  enregistrerCompte(): void {
    this.reinitialiserMessages();
    this.enregistrementCompte.set(true);
    this.api.put<CompteDto>('/compte', {
      nomCommerce: this.nomCommerce.trim() || null,
      activite: this.activite.trim(),
      fuseau: this.fuseau.trim(),
    }).subscribe({
      next: (compte) => {
        this.profil.update((profil) => profil ? { ...profil, compte } : profil);
        this.succes.set('Informations du compte mises à jour.');
        this.enregistrementCompte.set(false);
      },
      error: (cause: unknown) => {
        this.erreur.set(this.messageErreur(cause));
        this.enregistrementCompte.set(false);
      },
    });
  }

  enregistrerReglages(): void {
    this.reinitialiserMessages();
    this.enregistrementReglages.set(true);
    this.api.put<ReglageCompteDto>('/compte/reglages', {
      heureRapport: this.heureRapport,
      rapportActif: this.rapportActif,
      seuilBudgetDefaut: Number(this.seuilBudgetDefaut),
      alertesRetardActives: this.alertesRetardActives,
    }).subscribe({
      next: (reglages) => {
        this.appliquerReglages(reglages);
        this.succes.set('Réglages enregistrés.');
        this.enregistrementReglages.set(false);
      },
      error: (cause: unknown) => {
        this.erreur.set(this.messageErreur(cause));
        this.enregistrementReglages.set(false);
      },
    });
  }

  creerEmploye(): void {
    this.reinitialiserMessages();
    this.creationEmploye.set(true);
    this.api.post<EmployeDto>('/employes', {
      nom: this.nomEmploye.trim(),
      telephone: this.normaliserTelephone(this.telephoneEmploye),
      motDePasse: this.motDePasseEmploye,
    }).subscribe({
      next: (employe) => {
        this.employes.update((employes) => [employe, ...employes]);
        this.nomEmploye = '';
        this.telephoneEmploye = '';
        this.motDePasseEmploye = '';
        this.succes.set('Accès employé créé. Communiquez le mot de passe initial directement à la personne concernée.');
        this.creationEmploye.set(false);
      },
      error: (cause: unknown) => {
        this.erreur.set(this.messageErreur(cause));
        this.creationEmploye.set(false);
      },
    });
  }

  basculerEmploye(employe: EmployeDto): void {
    this.reinitialiserMessages();
    this.activationEnCours.set(employe.id);
    this.api.put<EmployeDto>(`/employes/${employe.id}/activation`, { actif: !employe.actif }).subscribe({
      next: (misAJour) => {
        this.employes.update((employes) => employes.map((item) => item.id === misAJour.id ? misAJour : item));
        this.succes.set(misAJour.actif ? 'Accès réactivé.' : 'Accès désactivé.');
        this.activationEnCours.set(null);
      },
      error: (cause: unknown) => {
        this.erreur.set(this.messageErreur(cause));
        this.activationEnCours.set(null);
      },
    });
  }

  demanderPremium(): void {
    this.reinitialiserMessages();
    this.demandePremiumEnCours.set(true);
    this.api.post<AbonnementDto>('/compte/abonnements', {}).subscribe({
      next: (abonnement) => {
        this.abonnements.update((items) => [abonnement, ...items]);
        this.succes.set('Demande envoyée. La validation Premium est manuelle.');
        this.demandePremiumEnCours.set(false);
      },
      error: (cause: unknown) => {
        this.erreur.set(this.messageErreur(cause));
        this.demandePremiumEnCours.set(false);
      },
    });
  }

  demanderSuppression(): void {
    if (!window.confirm('Confirmez-vous la demande de suppression ? Les données identifiantes seront anonymisées après traitement, mais les écritures financières seront conservées.')) {
      return;
    }
    this.reinitialiserMessages();
    this.demandeSuppressionEnCours.set(true);
    this.api.post<DemandeDonneesDto>('/compte/demandes-donnees/suppression', {}).subscribe({
      next: (demande) => {
        this.demandesDonnees.update((items) => [demande, ...items]);
        this.succes.set('Demande de suppression enregistrée.');
        this.demandeSuppressionEnCours.set(false);
      },
      error: (cause: unknown) => {
        this.erreur.set(this.messageErreur(cause));
        this.demandeSuppressionEnCours.set(false);
      },
    });
  }

  annulerDemandeSuppression(demande: DemandeDonneesDto): void {
    this.reinitialiserMessages();
    this.annulationDemandeEnCours.set(true);
    this.api.delete<void>(`/compte/demandes-donnees/${demande.id}`).subscribe({
      next: () => {
        this.demandesDonnees.update((items) => items.map((item) =>
          item.id === demande.id ? { ...item, statut: 'ANNULEE' } : item));
        this.succes.set('Demande de suppression annulée.');
        this.annulationDemandeEnCours.set(false);
      },
      error: (cause: unknown) => {
        this.erreur.set(this.messageErreur(cause));
        this.annulationDemandeEnCours.set(false);
      },
    });
  }

  nomConsentement(type: string): string {
    return type === 'TRAITEMENT' ? 'Traitement des données' : type;
  }

  dateConsentement(value: string): string {
    return new Date(value).toLocaleString('fr-FR');
  }

  private charger(): void {
    this.api.get<ProfilDto>('/profil').subscribe({
      next: (profil) => {
        this.profil.set(profil);
        this.nom = profil.utilisateur.nom;
        this.telephone = profil.utilisateur.telephone ?? '';
        this.nomCommerce = profil.compte.nomCommerce ?? '';
        this.activite = profil.compte.activite ?? '';
        this.fuseau = profil.compte.fuseau;
        this.api.get<ConsentementDto[]>('/profil/consentements').subscribe({
          next: (consentements) => {
            this.consentements.set(consentements);
            this.chargementConsentements.set(false);
          },
          error: (cause: unknown) => {
            this.erreur.set(this.messageErreur(cause));
            this.chargementConsentements.set(false);
          },
        });
        if (this.proprietaire()) {
          this.api.get<DemandeDonneesDto[]>('/compte/demandes-donnees').subscribe({
            next: (demandes) => this.demandesDonnees.set(demandes),
            error: (cause: unknown) => this.erreur.set(this.messageErreur(cause)),
          });
          this.api.get<AbonnementDto[]>('/compte/abonnements').subscribe({
            next: (abonnements) => this.abonnements.set(abonnements),
            error: (cause: unknown) => this.erreur.set(this.messageErreur(cause)),
          });
          this.api.get<ReglageCompteDto>('/compte/reglages').subscribe({
            next: (reglages) => this.appliquerReglages(reglages),
            error: (cause: unknown) => this.erreur.set(this.messageErreur(cause)),
          });
          this.api.get<EmployeDto[]>('/employes').subscribe({
            next: (employes) => {
              this.employes.set(employes);
              this.chargementEmployes.set(false);
            },
            error: (cause: unknown) => {
              this.erreur.set(this.messageErreur(cause));
              this.chargementEmployes.set(false);
            },
          });
        } else {
          this.chargementEmployes.set(false);
        }
      },
      error: (cause: unknown) => this.erreur.set(this.messageErreur(cause)),
    });
  }

  private appliquerReglages(reglages: ReglageCompteDto): void {
    this.reglages.set(reglages);
    this.heureRapport = reglages.heureRapport.slice(0, 5);
    this.rapportActif = reglages.rapportActif;
    this.seuilBudgetDefaut = reglages.seuilBudgetDefaut;
    this.alertesRetardActives = reglages.alertesRetardActives;
  }

  private normaliserTelephone(value: string): string {
    const compact = value.replace(/\s+/g, '');
    return /^\d{8}$/.test(compact) ? `+226${compact}` : compact;
  }

  private reinitialiserMessages(): void {
    this.erreur.set('');
    this.succes.set('');
  }

  private messageErreur(cause: unknown): string {
    if (typeof cause === 'object' && cause !== null && 'message' in cause && typeof cause.message === 'string') {
      return cause.message;
    }
    return 'La requête a échoué. Vérifiez les informations puis réessayez.';
  }
}
