/**
 * Page du repertoire des tiers (clients/fournisseurs) : creation, modification, archivage/restauration et affichage des archives.
 * Proprietes / signaux utilises : `api`, `tiers`, `tiersEnEdition`, `afficherArchives`, `chargement`, `enCours`, `erreur`, `confirmation`.
 */

import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { ApiClient } from '../../core/http/api';
import { formatFcfa } from '../../core/i18n/format';
import { ErreurApi, TiersCreation, TiersDto, TiersModification } from '../../shared/models/dto';

type TypeTiers = 'CLIENT' | 'FOURNISSEUR';

@Component({
  selector: 'noodo-tiers-page',
  standalone: true,
  imports: [FormsModule, RouterLink],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div class="app-shell">
      <header class="hdr">
        <div class="row sp">
          <div>
            <p class="sub">Vos relations commerciales</p>
            <h1 class="ttl">Clients et fournisseurs</h1>
          </div>
          <a class="ibtn" routerLink="/accueil" aria-label="Retour à l’accueil">⌂</a>
        </div>
      </header>
      <main class="body">
        @if (erreur()) { <p class="banner e lift" role="alert">{{ erreur() }}</p> }
        @if (confirmation()) { <p class="banner i lift" role="status">{{ confirmation() }}</p> }

        <section class="card form-card lift">
          <h2 class="h2">{{ tiersEnEdition() ? 'Modifier le contact' : 'Ajouter un contact' }}</h2>
          <div class="seg type-switch" aria-label="Type de contact">
            <button type="button" [class.on]="type === 'CLIENT'" [disabled]="!!tiersEnEdition()" (click)="choisirType('CLIENT')">Client</button>
            <button type="button" [class.on]="type === 'FOURNISSEUR'" [disabled]="!!tiersEnEdition()" (click)="choisirType('FOURNISSEUR')">Fournisseur</button>
          </div>
          <form (ngSubmit)="enregistrer()" #formulaire="ngForm">
            <div class="fld">
              <label for="nomTiers">Nom</label>
              <div class="inp"><input id="nomTiers" name="nomTiers" [(ngModel)]="nom" required minlength="2" maxlength="80" autocomplete="organization" /></div>
            </div>
            <div class="fld">
              <label for="telephoneTiers">Téléphone <span class="optional">(facultatif)</span></label>
              <div class="inp"><input id="telephoneTiers" name="telephoneTiers" [(ngModel)]="telephone" maxlength="30" type="tel" autocomplete="tel" /></div>
            </div>
            <div class="fld">
              <label for="adresseTiers">Adresse <span class="optional">(facultatif)</span></label>
              <div class="inp"><input id="adresseTiers" name="adresseTiers" [(ngModel)]="adresse" maxlength="160" autocomplete="street-address" /></div>
            </div>
            <div class="form-actions">
              @if (tiersEnEdition()) {
                <button class="btn o" type="button" (click)="annulerEdition()">Annuler</button>
              }
              <button class="btn p" type="submit" [disabled]="!formulaire.valid || enCours()">
                {{ enCours() ? 'Enregistrement…' : (tiersEnEdition() ? 'Enregistrer' : 'Ajouter') }}
              </button>
            </div>
          </form>
        </section>

        <div class="sec list-heading">
          <h2 class="h2">{{ type === 'CLIENT' ? 'Mes clients' : 'Mes fournisseurs' }}</h2>
          <button class="text-action" type="button" (click)="afficherArchives.set(!afficherArchives())">
            {{ afficherArchives() ? 'Masquer les archives' : 'Voir les archives' }}
          </button>
        </div>
        <div class="seg filter-switch" aria-label="Filtrer les contacts">
          <button type="button" [class.on]="type === 'CLIENT'" (click)="choisirType('CLIENT')">Clients</button>
          <button type="button" [class.on]="type === 'FOURNISSEUR'" (click)="choisirType('FOURNISSEUR')">Fournisseurs</button>
        </div>
        <section class="card">
          @if (chargement()) {
            <p class="sm mut">Chargement de vos contacts…</p>
          } @else if (tiersVisibles().length === 0) {
            <div class="empty">
              <h3 class="h3">Aucun {{ type === 'CLIENT' ? 'client' : 'fournisseur' }}</h3>
              <p class="sm mut">Les contacts ajoutés apparaîtront ici. Ils n’ont pas besoin d’un compte NOODO.</p>
            </div>
          } @else {
            @for (tiers of tiersVisibles(); track tiers.id) {
              <article class="item" [class.archived]="tiers.archive">
                <div class="av" [class.b]="type === 'CLIENT'" [class.o]="type === 'FOURNISSEUR'">{{ initiales(tiers.nom) }}</div>
                <div class="contact-detail">
                  <p class="t">{{ tiers.nom }}</p>
                  <p class="s">{{ tiers.telephone || 'Téléphone non renseigné' }}{{ tiers.adresse ? ' · ' + tiers.adresse : '' }}</p>
                  @if (tiers.archive) { <span class="chip c-ann">Archivé</span> }
                  @else if (tiers.soldeDu > 0) {
                    <p class="s balance">{{ type === 'CLIENT' ? 'Créance à recevoir' : 'Dette à régler' }} · {{ montant(tiers.soldeDu) }}</p>
                  }
                </div>
                <div class="actions">
                  @if (!tiers.archive) {
                    <button class="text-action" type="button" (click)="preparerEdition(tiers)">Modifier</button>
                    <button class="text-action archive-action" type="button" (click)="changerArchivage(tiers)">Archiver</button>
                  } @else {
                    <button class="text-action" type="button" (click)="changerArchivage(tiers)">Restaurer</button>
                  }
                </div>
              </article>
            }
          }
        </section>
        <nav class="tab dense" aria-label="Navigation principale">
          <a routerLink="/accueil"><span>⌂</span>Accueil</a>
          <a routerLink="/operations"><span>＋</span>Opérations</a>
          <a class="on" routerLink="/tiers" aria-current="page"><span>♧</span>Tiers</a>
          <a routerLink="/factures"><span>▤</span>Factures</a>
          <a routerLink="/budgets"><span>◉</span>Budgets</a>
          <a routerLink="/epargne"><span>◎</span>Épargne</a>
          <a routerLink="/rapports"><span>▥</span>Rapports</a>
        </nav>
      </main>
    </div>
  `,
  styles: [`
    .form-card { margin-top: -20px; }
    .type-switch { margin: 16px 0; }
    .filter-switch { margin: 14px 0; }
    .type-switch button:disabled { opacity: 1; }
    .form-actions, .actions { display: flex; gap: 8px; }
    .form-actions .btn { flex: 1; }
    .list-heading { align-items: center; }
    .list-heading .text-action { white-space: nowrap; }
    .contact-detail { min-width: 0; flex: 1; }
    .contact-detail .s { overflow-wrap: anywhere; }
    .balance { color: var(--marine); font-weight: 600; margin-top: 5px; }
    .actions { flex-direction: column; align-items: flex-end; flex: none; }
    .text-action { border: 0; background: transparent; color: var(--wax); font-size: 13px; font-weight: 700; }
    .archive-action { color: var(--muted); }
    .optional { color: var(--muted); font-weight: 400; }
    .archived { opacity: .72; }
    @media (max-width: 420px) {
      .item { gap: 8px; }
      .actions { max-width: 70px; }
    }
  `],
})
export class TiersPageComponent {
  private readonly api = inject(ApiClient);
  readonly tiers = signal<TiersDto[]>([]);
  readonly tiersEnEdition = signal<string | null>(null);
  readonly afficherArchives = signal(false);
  readonly chargement = signal(true);
  readonly enCours = signal(false);
  readonly erreur = signal('');
  readonly confirmation = signal('');

  type: TypeTiers = 'CLIENT';
  nom = '';
  telephone = '';
  adresse = '';

  constructor() {
    this.charger();
  }

  tiersVisibles(): TiersDto[] {
    return this.tiers().filter((tiers) => tiers.type === this.type
      && (this.afficherArchives() || !tiers.archive));
  }

  choisirType(type: TypeTiers): void {
    if (this.tiersEnEdition() && this.type !== type) {
      this.annulerEdition();
    }
    this.type = type;
    this.erreur.set('');
    this.confirmation.set('');
  }

  preparerEdition(tiers: TiersDto): void {
    this.tiersEnEdition.set(tiers.id);
    this.type = tiers.type;
    this.nom = tiers.nom;
    this.telephone = tiers.telephone ?? '';
    this.adresse = tiers.adresse ?? '';
    this.erreur.set('');
    this.confirmation.set('');
    window.scrollTo({ top: 0, behavior: 'smooth' });
  }

  annulerEdition(): void {
    this.tiersEnEdition.set(null);
    this.viderFormulaire();
  }

  enregistrer(): void {
    const id = this.tiersEnEdition();
    const details: TiersModification = {
      nom: this.nom.trim(),
      telephone: this.telephone.trim() || undefined,
      adresse: this.adresse.trim() || undefined,
    };
    const requete = id
      ? this.api.put<TiersDto>(`/tiers/${id}`, details)
      : this.api.post<TiersDto>('/tiers', { ...details, type: this.type } satisfies TiersCreation);
    this.enCours.set(true);
    this.erreur.set('');
    this.confirmation.set('');
    requete.subscribe({
      next: (tiers) => {
        this.tiers.update((items) => id
          ? items.map((item) => item.id === tiers.id ? tiers : item)
          : [...items, tiers].sort((a, b) => a.nom.localeCompare(b.nom, 'fr')));
        this.confirmation.set(id ? 'Contact modifié.' : 'Contact ajouté.');
        this.tiersEnEdition.set(null);
        this.viderFormulaire();
        this.enCours.set(false);
      },
      error: (cause: ErreurApi) => {
        this.erreur.set(cause.message);
        this.enCours.set(false);
      },
    });
  }

  changerArchivage(tiers: TiersDto): void {
    this.erreur.set('');
    this.confirmation.set('');
    const action = tiers.archive ? 'restauration' : 'archivage';
    this.api.post<TiersDto>(`/tiers/${tiers.id}/${action}`, {}).subscribe({
      next: (updated) => {
        this.tiers.update((items) => items.map((item) => item.id === updated.id ? updated : item));
        this.confirmation.set(updated.archive ? 'Contact archivé sans supprimer son historique.' : 'Contact restauré.');
      },
      error: (cause: ErreurApi) => this.erreur.set(cause.message),
    });
  }

  montant(value: number): string { return formatFcfa(value); }
  initiales(value: string): string {
    return value.trim().split(/\s+/).slice(0, 2).map((part) => part.charAt(0).toUpperCase()).join('');
  }

  private charger(): void {
    this.api.get<TiersDto[]>('/tiers', { inclureArchives: true }).subscribe({
      next: (items) => {
        this.tiers.set(items);
        this.chargement.set(false);
      },
      error: (cause: ErreurApi) => {
        this.erreur.set(cause.message);
        this.chargement.set(false);
      },
    });
  }

  private viderFormulaire(): void {
    this.nom = '';
    this.telephone = '';
    this.adresse = '';
  }
}
