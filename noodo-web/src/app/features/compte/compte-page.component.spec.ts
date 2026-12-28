/**
 * Tests unitaires de la page de profil et de compte.
 */

import { signal } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { of } from 'rxjs';
import { AuthStore } from '../../core/auth/auth.store';
import { ApiClient } from '../../core/http/api';
import { AbonnementDto, DemandeDonneesDto, EmployeDto, ProfilDto, ReglageCompteDto } from '../../shared/models/dto';
import { ComptePageComponent } from './compte-page.component';

describe('ComptePageComponent', () => {
  const reglages: ReglageCompteDto = {
    heureRapport: '19:00',
    rapportActif: true,
    seuilBudgetDefaut: 80,
    alertesRetardActives: true,
  };
  const employe: EmployeDto = {
    id: 'employee-1',
    nom: 'Employée Test',
    telephone: '+22670123456',
    actif: true,
    mdpProvisoire: false,
  };
  const abonnement: AbonnementDto = {
    id: 'subscription-1',
    statut: 'EN_ATTENTE',
    prix: 1000,
    creeLe: '2026-01-01T10:00:00Z',
  };
  const demandeDonnees: DemandeDonneesDto = {
    id: 'request-1',
    type: 'SUPPRESSION',
    statut: 'RECUE',
    echeance: '2026-01-31',
    creeLe: '2026-01-01T10:00:00Z',
  };

  function profil(role: 'PROPRIETAIRE' | 'EMPLOYE', employesMax: number): ProfilDto {
    return {
      utilisateur: {
        id: 'user-1',
        nom: 'Awa Test',
        telephone: '+22670112233',
        role,
        compteId: 'account-1',
        mdpProvisoire: false,
      },
      compte: {
        id: 'account-1',
        nomCommerce: 'Commerce Test',
        activite: 'Vente',
        offre: employesMax > 0 ? 'PREMIUM' : 'GRATUIT',
        fuseau: 'Africa/Ouagadougou',
      },
      droits: {
        noeudsMax: 2,
        tontinesMax: 1,
        defisMax: 1,
        tachesMax: 5,
        budgets: employesMax > 0,
        exportExcel: employesMax > 0,
        employesMax,
        rapportDetaille: employesMax > 0,
      },
    };
  }

  async function creerPage(role: 'PROPRIETAIRE' | 'EMPLOYE', employesMax: number) {
    const compteProfil = profil(role, employesMax);
    const api = {
      get: jest.fn((path: string) => {
        if (path === '/profil') return of(compteProfil);
        if (path === '/profil/consentements') return of([]);
        if (path === '/compte/demandes-donnees') return of([]);
        if (path === '/compte/abonnements') return of([]);
        if (path === '/compte/reglages') return of(reglages);
        if (path === '/employes') return of([]);
        return of(null);
      }),
      put: jest.fn(() => of(compteProfil)),
      post: jest.fn((path: string) => {
        if (path === '/compte/abonnements') return of(abonnement);
        if (path === '/compte/demandes-donnees/suppression') return of(demandeDonnees);
        return of(employe);
      }),
      delete: jest.fn(() => of(undefined)),
    };
    await TestBed.configureTestingModule({
      imports: [ComptePageComponent],
      providers: [
        provideRouter([]),
        { provide: ApiClient, useValue: api },
        { provide: AuthStore, useValue: { utilisateur: signal(compteProfil.utilisateur) } },
      ],
    }).compileComponents();
    return { fixture: TestBed.createComponent(ComptePageComponent), api };
  }

  it('affiche la gestion employé uniquement au propriétaire et charge les réglages', async () => {
    const { fixture, api } = await creerPage('PROPRIETAIRE', 5);
    fixture.detectChanges();

    expect(api.get).toHaveBeenCalledWith('/compte/reglages');
    expect(api.get).toHaveBeenCalledWith('/employes');
    expect(fixture.nativeElement.textContent).toContain('Accès employés');
    expect(fixture.nativeElement.textContent).toContain('Réglages');
    fixture.destroy();
  });

  it('ne propose pas les réglages ni la gestion des employés à un employé', async () => {
    const { fixture, api } = await creerPage('EMPLOYE', 5);
    fixture.detectChanges();

    expect(api.get).not.toHaveBeenCalledWith('/compte/reglages');
    expect(api.get).not.toHaveBeenCalledWith('/employes');
    expect(fixture.nativeElement.textContent).not.toContain('Accès employés');
    expect(fixture.nativeElement.textContent).not.toContain('Réglages');
    fixture.destroy();
  });

  it('transmet au serveur les identifiants saisis par la responsable sans les renvoyer en clair', async () => {
    const { fixture, api } = await creerPage('PROPRIETAIRE', 5);
    const component = fixture.componentInstance;
    component.nomEmploye = employe.nom;
    component.telephoneEmploye = '70 12 34 56';
    component.motDePasseEmploye = 'Employe123';
    component.creerEmploye();

    expect(api.post).toHaveBeenCalledWith('/employes', {
      nom: employe.nom,
      telephone: '+22670123456',
      motDePasse: 'Employe123',
    });
    expect(component.employes()).toEqual([employe]);
    expect(component.motDePasseEmploye).toBe('');
    fixture.destroy();
  });

  it('soumet une demande Premium sans démarrer de paiement automatique', async () => {
    const { fixture, api } = await creerPage('PROPRIETAIRE', 0);
    const component = fixture.componentInstance;
    component.demanderPremium();

    expect(api.post).toHaveBeenCalledWith('/compte/abonnements', {});
    expect(component.abonnements()).toEqual([abonnement]);
    fixture.destroy();
  });

  it('confirme et enregistre une demande de suppression', async () => {
    const { fixture, api } = await creerPage('PROPRIETAIRE', 0);
    const confirmation = jest.spyOn(window, 'confirm').mockReturnValue(true);
    const component = fixture.componentInstance;
    component.demanderSuppression();

    expect(confirmation).toHaveBeenCalled();
    expect(api.post).toHaveBeenCalledWith('/compte/demandes-donnees/suppression', {});
    expect(component.demandesDonnees()).toEqual([demandeDonnees]);
    confirmation.mockRestore();
    fixture.destroy();
  });
});
