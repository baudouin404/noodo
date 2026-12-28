/**
 * Tests unitaires de la page d'epargne.
 */

import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { of, throwError } from 'rxjs';
import { ApiClient } from '../../core/http/api';
import { NoeudDto, VersementDto } from '../../shared/models/dto';
import { EpargnePageComponent } from './epargne-page.component';

describe('EpargnePageComponent', () => {
  const noeud: NoeudDto = {
    id: 'noeud-1',
    nom: 'Fonds équipement',
    cible: 50000,
    epargne: 0,
    pct: 0,
    dateCible: '2027-01-23',
    statut: 'EN_COURS',
  };
  const versement: VersementDto = {
    id: 'versement-1',
    montant: 10000,
    moyen: 'ESPECES',
    dateVersement: '2026-12-24',
  };

  it('crée un objectif avec un nom normalisé', async () => {
    const api = {
      get: jest.fn(() => of([])),
      post: jest.fn(() => of(noeud)),
      put: jest.fn(),
    };
    await TestBed.configureTestingModule({
      imports: [EpargnePageComponent],
      providers: [provideRouter([]), { provide: ApiClient, useValue: api }],
    }).compileComponents();

    const fixture = TestBed.createComponent(EpargnePageComponent);
    const component = fixture.componentInstance;
    component.nom = '  Fonds équipement  ';
    component.cible = 50000;
    component.dateCible = noeud.dateCible;
    component.enregistrerNoeud();

    expect(api.post).toHaveBeenCalledWith('/noeuds', {
      nom: 'Fonds équipement',
      cible: 50000,
      dateCible: noeud.dateCible,
    });
    expect(component.noeuds()).toEqual([noeud]);
    fixture.destroy();
  });

  it('enregistre un versement et charge sa progression et son historique', async () => {
    let noeuds = [noeud];
    const api = {
      get: jest.fn((path: string) => path === '/noeuds' ? of(noeuds) : of([versement])),
      post: jest.fn((path: string) => {
        if (path.endsWith('/versements')) {
          noeuds = [{ ...noeud, epargne: 10000, pct: 20 }];
          return of(versement);
        }
        return of(noeud);
      }),
      put: jest.fn(),
    };
    await TestBed.configureTestingModule({
      imports: [EpargnePageComponent],
      providers: [provideRouter([]), { provide: ApiClient, useValue: api }],
    }).compileComponents();

    const fixture = TestBed.createComponent(EpargnePageComponent);
    const component = fixture.componentInstance;
    component.ouvrirVersement(noeud);
    component.montantVersement = 10000;
    component.dateVersement = versement.dateVersement;
    component.verser(noeud);

    expect(api.post).toHaveBeenCalledWith('/noeuds/noeud-1/versements', {
      montant: 10000,
      moyen: 'ESPECES',
      dateVersement: versement.dateVersement,
    });
    expect(component.noeuds()[0].epargne).toBe(10000);
    component.basculerHistorique(component.noeuds()[0]);
    expect(api.get).toHaveBeenCalledWith('/noeuds/noeud-1/versements');
    expect(component.historiques()['noeud-1']).toEqual([versement]);
    fixture.destroy();
  });

  it('refuse localement un versement supérieur à 2 000 000 F', async () => {
    const api = {
      get: jest.fn(() => of([noeud])),
      post: jest.fn(),
      put: jest.fn(),
    };
    await TestBed.configureTestingModule({
      imports: [EpargnePageComponent],
      providers: [provideRouter([]), { provide: ApiClient, useValue: api }],
    }).compileComponents();

    const fixture = TestBed.createComponent(EpargnePageComponent);
    const component = fixture.componentInstance;
    component.ouvrirVersement(noeud);
    component.montantVersement = 2_000_001;
    component.verser(noeud);

    expect(api.post).not.toHaveBeenCalled();
    expect(component.erreur()).toContain('2 000 000 F');
    fixture.destroy();
  });

  it('cache le formulaire à un employé non autorisé', async () => {
    const api = {
      get: jest.fn(() => throwError(() => ({
        code: 'INTERDIT',
        message: 'Vous n’avez pas accès à cette action.',
        statut: 403,
        correlationId: 'test',
      }))),
      post: jest.fn(),
      put: jest.fn(),
    };
    await TestBed.configureTestingModule({
      imports: [EpargnePageComponent],
      providers: [provideRouter([]), { provide: ApiClient, useValue: api }],
    }).compileComponents();

    const fixture = TestBed.createComponent(EpargnePageComponent);
    fixture.detectChanges();
    expect(fixture.nativeElement.textContent).toContain('Accès réservé à la propriétaire');
    expect(fixture.nativeElement.textContent).not.toContain('Créer un objectif');
    fixture.destroy();
  });
});
