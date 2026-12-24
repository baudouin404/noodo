import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { ApiClient } from '../../core/http/api';
import { formatDateFr, formatFcfa } from '../../core/i18n/format';
import {
  ErreurApi,
  RapportDetailleDto,
  RapportResumeDto,
} from '../../shared/models/dto';

type DestinationRapport = 'TOUTES' | 'ACTIVITE' | 'FOYER';
type GranulariteRapport = 'jour' | 'semaine' | 'mois';

@Component({
  selector: 'noodo-rapports-page',
  standalone: true,
  imports: [FormsModule, RouterLink],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div class="app-shell">
      <header class="hdr">
        <div class="row sp">
          <div>
            <p class="sub">Résultats et trésorerie</p>
            <h1 class="ttl">Rapports</h1>
          </div>
          <a class="ibtn" routerLink="/accueil" aria-label="Retour à l’accueil">⌂</a>
        </div>
      </header>
      <main class="body">
        @if (erreur()) { <p class="banner e lift" role="alert">{{ erreur() }}</p> }

        <section class="card filters lift">
          <div class="seg" aria-label="Période du résumé">
            <button type="button" [class.on]="modeResume === 'jour'" (click)="choisirMode('jour')">Par jour</button>
            <button type="button" [class.on]="modeResume === 'mois'" (click)="choisirMode('mois')">Par mois</button>
          </div>
          <div class="fld">
            <label [for]="modeResume === 'jour' ? 'dateResume' : 'moisResume'">
              {{ modeResume === 'jour' ? 'Journée' : 'Mois' }}
            </label>
            <div class="inp">
              @if (modeResume === 'jour') {
                <input id="dateResume" name="dateResume" type="date" [(ngModel)]="date" (change)="changerDate()" />
              } @else {
                <input id="moisResume" name="moisResume" type="month" [(ngModel)]="periode" (change)="chargerResume()" />
              }
            </div>
          </div>
          <div class="fld">
            <label for="destinationResume">Périmètre</label>
            <div class="inp">
              <select id="destinationResume" name="destinationResume" [(ngModel)]="destination" (change)="chargerResume()">
                <option value="TOUTES">Activité et foyer</option>
                <option value="ACTIVITE">Activité</option>
                <option value="FOYER">Foyer</option>
              </select>
            </div>
          </div>
        </section>

        <div class="sec"><h2 class="h2">Résumé {{ modeResume === 'jour' ? 'du jour' : 'du mois' }}</h2></div>
        <section class="card">
          @if (chargementResume()) {
            <p class="sm mut">Calcul du résumé…</p>
          } @else if (resume()) {
            <p class="period-note">{{ dateRange(resume()!) }} · {{ resume()!.fuseau }}</p>
            <div class="summary-grid">
              <div><span class="lbl">Recettes</span><strong class="amt in">{{ montant(resume()!.recettes) }}</strong></div>
              <div><span class="lbl">Dépenses</span><strong class="amt out">{{ montant(resume()!.depenses) }}</strong></div>
            </div>
            <div class="net-row">
              <span>Résultat net de trésorerie</span>
              <strong [class.negative]="resume()!.resultatNet < 0">{{ montant(resume()!.resultatNet) }}</strong>
            </div>
            <p class="sm mut">{{ resume()!.nombreOperations }} opération(s) confirmée(s)</p>
          }
        </section>

        <div class="sec"><h2 class="h2">Rapport du soir · Foyer</h2></div>
        <section class="card evening">
          @if (chargementSoir()) {
            <p class="sm mut">Chargement du rapport du foyer…</p>
          } @else if (rapportSoir()) {
            <p class="period-note">{{ dateRange(rapportSoir()!) }} · {{ rapportSoir()!.fuseau }}</p>
            <div class="summary-grid">
              <div><span class="lbl">Entrées du foyer</span><strong class="amt in">{{ montant(rapportSoir()!.recettes) }}</strong></div>
              <div><span class="lbl">Dépenses du foyer</span><strong class="amt out">{{ montant(rapportSoir()!.depenses) }}</strong></div>
            </div>
            <div class="net-row">
              <span>Résultat net</span>
              <strong [class.negative]="rapportSoir()!.resultatNet < 0">{{ montant(rapportSoir()!.resultatNet) }}</strong>
            </div>
          }
        </section>

        <div class="sec detail-heading">
          <h2 class="h2">Analyse détaillée</h2>
          <span class="premium-label">Premium</span>
        </div>
        <section class="card detail-card">
          <div class="detail-controls">
            <div class="fld">
              <label for="granularite">Détail</label>
              <div class="inp">
                <select id="granularite" name="granularite" [(ngModel)]="granularite">
                  <option value="jour">Par jour</option>
                  <option value="semaine">Par semaine</option>
                  <option value="mois">Par mois</option>
                </select>
              </div>
            </div>
            <div class="fld">
              <label for="destinationDetail">Périmètre</label>
              <div class="inp">
                <select id="destinationDetail" name="destinationDetail" [(ngModel)]="destinationDetail">
                  <option value="ACTIVITE">Activité</option>
                  <option value="FOYER">Foyer</option>
                  <option value="TOUTES">Tout le compte</option>
                </select>
              </div>
            </div>
          </div>
          <button class="btn p detail-button" type="button" [disabled]="chargementDetail()" (click)="chargerDetail()">
            {{ chargementDetail() ? 'Chargement…' : 'Afficher le détail' }}
          </button>
          @if (premiumRequis()) {
            <div class="premium-prompt" role="status">
              <h3 class="h3">Les rapports détaillés sont réservés à Premium</h3>
              <p class="sm mut">Accédez aux tendances, comparaisons et répartitions par catégorie.</p>
            </div>
          } @else if (detail()) {
            <div class="detail-result">
              <p class="period-note">{{ dateRange(detail()!.resume) }} · {{ detail()!.resume.fuseau }}</p>
              <div class="net-row">
                <span>Résultat net</span>
                <strong [class.negative]="detail()!.resume.resultatNet < 0">{{ montant(detail()!.resume.resultatNet) }}</strong>
              </div>
              <p class="comparison">
                Période précédente : {{ montant(detail()!.comparaison.resultatNet) }}
                @if (variation(detail()!.resume.resultatNet, detail()!.comparaison.resultatNet) !== null) {
                  · variation {{ variation(detail()!.resume.resultatNet, detail()!.comparaison.resultatNet) }} %
                }
              </p>
              <h3 class="h3 section-title">Évolution</h3>
              @if (detail()!.evolution.length === 0) {
                <p class="sm mut">Aucune opération confirmée sur cette période.</p>
              } @else {
                @for (point of detail()!.evolution; track point.periode) {
                  <div class="point-row">
                    <span>{{ formaterDate(point.periode) }}</span>
                    <strong [class.negative]="point.resultatNet < 0">{{ montant(point.resultatNet) }}</strong>
                  </div>
                }
              }
              <h3 class="h3 section-title">Répartition par catégorie</h3>
              @if (detail()!.categories.length === 0) {
                <p class="sm mut">Aucune catégorie sur cette période.</p>
              } @else {
                @for (categorie of detail()!.categories; track categorie.categorie + categorie.type) {
                  <div class="category-row">
                    <div class="category-heading">
                      <span>{{ categorie.categorie }} · {{ categorie.type === 'RECETTE' ? 'Recette' : 'Dépense' }}</span>
                      <strong>{{ montant(categorie.montant) }}</strong>
                    </div>
                    <div class="meter" aria-hidden="true">
                      <span [class.income]="categorie.type === 'RECETTE'"
                            [style.width.%]="progressionCategorie(categorie.montant)"></span>
                    </div>
                  </div>
                }
              }
            </div>
          }
        </section>

        <nav class="tab dense" aria-label="Navigation principale">
          <a routerLink="/accueil"><span>⌂</span>Accueil</a>
          <a routerLink="/operations"><span>＋</span>Opérations</a>
          <a routerLink="/tiers"><span>♧</span>Tiers</a>
          <a routerLink="/factures"><span>▤</span>Factures</a>
          <a routerLink="/budgets"><span>◉</span>Budgets</a>
          <a routerLink="/epargne"><span>◎</span>Épargne</a>
          <a class="on" routerLink="/rapports" aria-current="page"><span>▥</span>Rapports</a>
        </nav>
      </main>
    </div>
  `,
  styles: [`
    .filters { margin-top: -20px; }
    .filters .seg { margin-bottom: 14px; }
    .filters .fld { margin-bottom: 12px; }
    .filters .fld:last-child { margin-bottom: 0; }
    .period-note { margin-bottom: 12px; color: var(--muted); font-size: 12px; }
    .summary-grid { display: grid; grid-template-columns: 1fr 1fr; gap: 12px; }
    .summary-grid > div { display: grid; gap: 5px; }
    .summary-grid .amt { font-size: 15px; }
    .net-row { display: flex; justify-content: space-between; gap: 8px; padding: 14px 0 8px; margin-top: 12px; border-top: 1px solid var(--line); font-size: 13px; }
    .net-row strong, .point-row strong { white-space: nowrap; }
    .negative { color: var(--err); }
    .evening { border-left: 4px solid var(--orange); }
    .detail-heading { justify-content: space-between; }
    .premium-label { padding: 4px 8px; border-radius: 999px; background: var(--wax-100); color: var(--wax); font-size: 11px; font-weight: 700; }
    .detail-controls { display: grid; grid-template-columns: 1fr 1fr; gap: 10px; }
    .detail-button { width: 100%; }
    .premium-prompt { margin-top: 16px; padding: 14px; border-radius: 16px; background: var(--canvas); text-align: center; }
    .premium-prompt .h3 { margin-bottom: 6px; }
    .detail-result { margin-top: 18px; }
    .comparison { color: var(--muted); font-size: 12px; }
    .section-title { margin: 18px 0 8px; }
    .point-row, .category-heading { display: flex; justify-content: space-between; gap: 8px; padding: 7px 0; font-size: 12px; }
    .category-row + .category-row { margin-top: 8px; }
    .category-heading { padding: 0; }
    .meter { height: 7px; margin-top: 6px; border-radius: 999px; overflow: hidden; background: var(--canvas); }
    .meter span { display: block; height: 100%; border-radius: inherit; background: var(--orange); }
    .meter span.income { background: var(--wax); }
    @media (max-width: 380px) {
      .detail-controls { grid-template-columns: 1fr; gap: 0; }
    }
  `],
})
export class RapportsPageComponent {
  private readonly api = inject(ApiClient);
  readonly resume = signal<RapportResumeDto | null>(null);
  readonly rapportSoir = signal<RapportResumeDto | null>(null);
  readonly detail = signal<RapportDetailleDto | null>(null);
  readonly chargementResume = signal(true);
  readonly chargementSoir = signal(true);
  readonly chargementDetail = signal(false);
  readonly premiumRequis = signal(false);
  readonly erreur = signal('');

  modeResume: 'jour' | 'mois' = 'jour';
  granularite: GranulariteRapport = 'jour';
  destination: DestinationRapport = 'TOUTES';
  destinationDetail: DestinationRapport = 'ACTIVITE';
  date = this.dateLocale();
  periode = this.periodeLocale();

  constructor() {
    this.chargerResume();
    this.chargerSoir();
  }

  choisirMode(mode: 'jour' | 'mois'): void {
    this.modeResume = mode;
    this.chargerResume();
  }

  changerDate(): void {
    this.chargerResume();
    this.chargerSoir();
  }

  chargerResume(): void {
    this.chargementResume.set(true);
    this.erreur.set('');
    const chemin = this.modeResume === 'jour' ? '/rapports/journalier' : '/rapports/mensuel';
    const params = this.modeResume === 'jour'
      ? { date: this.date, destination: this.destination }
      : { periode: this.periode, destination: this.destination };
    this.api.get<RapportResumeDto>(chemin, params).subscribe({
      next: (resume) => {
        this.resume.set(resume);
        this.chargementResume.set(false);
      },
      error: (cause: ErreurApi) => {
        this.erreur.set(cause.message);
        this.chargementResume.set(false);
      },
    });
  }

  chargerSoir(): void {
    this.chargementSoir.set(true);
    this.api.get<RapportResumeDto>('/rapports/soir', { date: this.date }).subscribe({
      next: (resume) => {
        this.rapportSoir.set(resume);
        this.chargementSoir.set(false);
      },
      error: (cause: ErreurApi) => {
        this.erreur.set(cause.message);
        this.chargementSoir.set(false);
      },
    });
  }

  chargerDetail(): void {
    this.chargementDetail.set(true);
    this.premiumRequis.set(false);
    this.erreur.set('');
    this.detail.set(null);
    const foyerMensuel = this.granularite === 'mois' && this.destinationDetail === 'FOYER';
    const chemin = foyerMensuel
      ? '/rapports/foyer/mensuel'
      : `/rapports/detaille/${this.granularite}`;
    const params = this.granularite === 'mois'
      ? { periode: this.periode, destination: this.destinationDetail }
      : { date: this.date, destination: this.destinationDetail };
    this.api.get<RapportDetailleDto>(chemin, foyerMensuel ? { periode: this.periode } : params).subscribe({
      next: (detail) => {
        this.detail.set(detail);
        this.chargementDetail.set(false);
      },
      error: (cause: ErreurApi) => {
        if (cause.code === 'PREMIUM_REQUIS') {
          this.premiumRequis.set(true);
        } else {
          this.erreur.set(cause.message);
        }
        this.chargementDetail.set(false);
      },
    });
  }

  montant(value: number): string { return formatFcfa(value); }
  formaterDate(value: string): string { return formatDateFr(value); }

  dateRange(resume: RapportResumeDto): string {
    return resume.du === resume.au
      ? this.formaterDate(resume.du)
      : `${this.formaterDate(resume.du)} – ${this.formaterDate(resume.au)}`;
  }

  variation(actuel: number, precedent: number): number | null {
    if (precedent === 0) {
      return actuel === 0 ? 0 : null;
    }
    return Math.round(((actuel - precedent) / Math.abs(precedent)) * 100);
  }

  progressionCategorie(montant: number): number {
    const maximum = Math.max(...(this.detail()?.categories.map((categorie) => categorie.montant) ?? [0]), 1);
    return Math.max(4, Math.round((montant / maximum) * 100));
  }

  private dateLocale(): string {
    const maintenant = new Date();
    return `${maintenant.getFullYear()}-${String(maintenant.getMonth() + 1).padStart(2, '0')}-${String(maintenant.getDate()).padStart(2, '0')}`;
  }

  private periodeLocale(): string {
    return this.dateLocale().slice(0, 7);
  }
}
