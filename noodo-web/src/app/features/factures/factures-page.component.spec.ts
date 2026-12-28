/**
 * Tests unitaires de la page de facturation.
 */

import { signal } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { of } from 'rxjs';
import { AuthStore } from '../../core/auth/auth.store';
import { ApiClient } from '../../core/http/api';
import { CategorieDto, FactureDto, TiersDto } from '../../shared/models/dto';
import { FacturesPageComponent } from './factures-page.component';

describe('FacturesPageComponent', () => {
  it('crée une facture calculée puis enregistre un règlement sur le bon journal', async () => {
    const client: TiersDto = {
      id: 'client-1',
      type: 'CLIENT',
      nom: 'Awa',
      archive: false,
      soldeDu: 0,
    };
    const categorie: CategorieDto = {
      id: 'categorie-1',
      nom: 'Ventes',
      type: 'RECETTE',
      systeme: true,
      active: true,
    };
    const facture: FactureDto = {
      id: 'facture-1',
      sens: 'VENTE',
      numero: 'F-001',
      tiers: { id: client.id, nom: client.nom, type: client.type },
      dateEmission: '2026-12-24',
      dateEcheance: '2027-01-05',
      lignes: [{ libelle: 'Repas', quantite: 2, prixUnitaire: 5000 }],
      total: 10000,
      regle: 0,
      reste: 10000,
      etat: 'A_PAYER',
      reglements: [],
      pieces: [],
    };
    const factureReglee: FactureDto = {
      ...facture,
      regle: 4000,
      reste: 6000,
      etat: 'PARTIELLEMENT_PAYEE',
      reglements: [{
        id: 'reglement-1',
        montant: 4000,
        moyen: 'ESPECES',
        dateReglement: '2026-12-24',
        annule: false,
        operationId: 'operation-1',
      }],
    };
    const api = {
      get: jest.fn((path: string) => {
        if (path === '/tiers') return of([client]);
        if (path === '/factures') return of([]);
        if (path === '/categories') return of([categorie]);
        return of([]);
      }),
      post: jest.fn((path: string) => of(path === '/factures' ? facture : factureReglee)),
    };
    await TestBed.configureTestingModule({
      imports: [FacturesPageComponent],
      providers: [
        provideRouter([]),
        { provide: ApiClient, useValue: api },
        { provide: AuthStore, useValue: { utilisateur: signal({ role: 'PROPRIETAIRE' }) } },
      ],
    }).compileComponents();

    const fixture = TestBed.createComponent(FacturesPageComponent);
    const component = fixture.componentInstance;
    component.numero = ' F-001 ';
    component.tiersId = client.id;
    component.ligneLibelle = ' Repas ';
    component.quantite = 2;
    component.prixUnitaire = 5000;

    component.creerFacture();

    expect(api.post).toHaveBeenNthCalledWith(1, '/factures', {
      sens: 'VENTE',
      numero: 'F-001',
      tiersId: client.id,
      dateEmission: expect.any(String),
      dateEcheance: expect.any(String),
      lignes: [{ libelle: 'Repas', quantite: 2, prixUnitaire: 5000 }],
      brouillon: false,
    });
    expect(component.factures()).toEqual([facture]);

    component.ouvrirReglement(facture);
    component.montantReglement = 4000;
    component.enregistrerReglement(facture);

    expect(api.post).toHaveBeenNthCalledWith(2, '/factures/facture-1/reglements', {
      montant: 4000,
      categorieId: categorie.id,
      moyen: 'ESPECES',
      dateReglement: expect.any(String),
    });
    expect(component.factures()[0]).toEqual(factureReglee);
    fixture.destroy();
  });

  it('ne montre pas les actions de règlement à un employé', async () => {
    const facture: FactureDto = {
      id: 'facture-employee',
      sens: 'VENTE',
      numero: 'F-002',
      tiers: { id: 'client-1', nom: 'Awa', type: 'CLIENT' },
      dateEmission: '2026-12-24',
      dateEcheance: '2027-01-05',
      lignes: [{ libelle: 'Repas', quantite: 1, prixUnitaire: 5000 }],
      total: 5000,
      regle: 1000,
      reste: 4000,
      etat: 'PARTIELLEMENT_PAYEE',
      reglements: [{
        id: 'reglement-1',
        montant: 1000,
        moyen: 'ESPECES',
        dateReglement: '2026-12-24',
        annule: false,
        operationId: 'operation-1',
      }],
      pieces: [],
    };
    const api = {
      get: jest.fn((path: string) => of(path === '/factures' ? [facture] : [])),
      post: jest.fn(),
    };
    await TestBed.configureTestingModule({
      imports: [FacturesPageComponent],
      providers: [
        provideRouter([]),
        { provide: ApiClient, useValue: api },
        { provide: AuthStore, useValue: { utilisateur: signal({ role: 'EMPLOYE' }) } },
      ],
    }).compileComponents();

    const fixture = TestBed.createComponent(FacturesPageComponent);
    fixture.detectChanges();

    expect(fixture.nativeElement.textContent).toContain('Règlements enregistrés');
    expect(fixture.nativeElement.textContent).not.toContain('Ajouter un règlement');
    expect(fixture.nativeElement.textContent).not.toContain('Annuler le règlement');
    fixture.destroy();
  });
});
