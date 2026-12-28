/**
 * Tests unitaires de la page des budgets.
 */

import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { of, throwError } from 'rxjs';
import { ApiClient } from '../../core/http/api';
import { BudgetDto, CategorieDto, NotificationDto } from '../../shared/models/dto';
import { BudgetsPageComponent } from './budgets-page.component';

describe('BudgetsPageComponent', () => {
  const categorie: CategorieDto = {
    id: 'cat-depense',
    nom: 'Transport',
    type: 'DEPENSE',
    systeme: false,
    active: true,
  };
  const budget: BudgetDto = {
    id: 'budget-1',
    categorie,
    periode: '2026-12',
    plafond: 25000,
    consomme: 20000,
    pct: 80,
    seuilPct: 80,
  };
  const notification: NotificationDto = {
    id: 'notice-1',
    type: 'BUDGET_SEUIL',
    titre: 'Votre budget approche de sa limite',
    corps: 'Transport a atteint 80 %.',
    cible: '/budgets?periode=2026-12',
    lue: false,
    creeLe: '2026-12-24T00:00:00Z',
  };

  it('crée un budget avec un seuil réglé puis marque son alerte comme lue', async () => {
    const api = {
      get: jest.fn((path: string) => {
        if (path === '/budgets') return of([budget]);
        if (path === '/categories') return of([categorie]);
        if (path === '/notifications') return of([notification]);
        return of([]);
      }),
      post: jest.fn((path: string) => of(path.startsWith('/notifications/') ? notification : budget)),
      put: jest.fn(),
      delete: jest.fn(),
    };
    await TestBed.configureTestingModule({
      imports: [BudgetsPageComponent],
      providers: [provideRouter([]), { provide: ApiClient, useValue: api }],
    }).compileComponents();

    const fixture = TestBed.createComponent(BudgetsPageComponent);
    const component = fixture.componentInstance;
    component.categorieId = categorie.id;
    component.plafond = 30000;
    component.seuilPct = 75;
    component.enregistrerBudget();

    expect(api.post).toHaveBeenCalledWith('/budgets', {
      categorieId: categorie.id,
      periode: expect.any(String),
      plafond: 30000,
      seuilPct: 75,
    });
    expect(component.budgets()).toEqual([budget, budget]);

    component.marquerLue(notification);
    expect(api.post).toHaveBeenLastCalledWith('/notifications/notice-1/lecture', {});
    expect(component.notifications()).toEqual([]);
    fixture.destroy();
  });

  it('affiche la restriction Premium sans charger les autres ressources', async () => {
    const api = {
      get: jest.fn(() => throwError(() => ({
        code: 'PREMIUM_REQUIS',
        message: 'Cette fonction est réservée à Premium.',
        statut: 403,
        correlationId: 'test',
      }))),
      post: jest.fn(),
      put: jest.fn(),
      delete: jest.fn(),
    };
    await TestBed.configureTestingModule({
      imports: [BudgetsPageComponent],
      providers: [provideRouter([]), { provide: ApiClient, useValue: api }],
    }).compileComponents();

    const fixture = TestBed.createComponent(BudgetsPageComponent);
    expect(fixture.componentInstance.premiumRequis()).toBe(true);
    expect(api.get).toHaveBeenCalledTimes(1);
    fixture.destroy();
  });

  it('n’affiche pas le formulaire à un employé non autorisé', async () => {
    const api = {
      get: jest.fn(() => throwError(() => ({
        code: 'INTERDIT',
        message: 'Vous n’avez pas accès à cette action.',
        statut: 403,
        correlationId: 'test',
      }))),
      post: jest.fn(),
      put: jest.fn(),
      delete: jest.fn(),
    };
    await TestBed.configureTestingModule({
      imports: [BudgetsPageComponent],
      providers: [provideRouter([]), { provide: ApiClient, useValue: api }],
    }).compileComponents();

    const fixture = TestBed.createComponent(BudgetsPageComponent);
    fixture.detectChanges();
    expect(fixture.componentInstance.accesRefuse()).toBe(true);
    expect(fixture.nativeElement.textContent).toContain('Accès réservé à la propriétaire');
    expect(fixture.nativeElement.textContent).not.toContain('Créer un budget');
    fixture.destroy();
  });
});
