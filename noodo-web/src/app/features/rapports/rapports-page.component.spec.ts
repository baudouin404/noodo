/**
 * Tests unitaires de la page des rapports.
 */

import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { of, throwError } from 'rxjs';
import { ApiClient } from '../../core/http/api';
import { RapportResumeDto } from '../../shared/models/dto';
import { RapportsPageComponent } from './rapports-page.component';

describe('RapportsPageComponent', () => {
  const resume: RapportResumeDto = {
    periode: '2026-03-08',
    du: '2026-03-08',
    au: '2026-03-08',
    fuseau: 'Africa/Ouagadougou',
    destination: 'TOUTES',
    recettes: 12000,
    depenses: 4000,
    resultatNet: 8000,
    nombreOperations: 2,
  };

  it('charge les résumés gratuit du jour et du soir avec leurs périmètres respectifs', async () => {
    const api = { get: jest.fn(() => of(resume)) };
    await TestBed.configureTestingModule({
      imports: [RapportsPageComponent],
      providers: [provideRouter([]), { provide: ApiClient, useValue: api }],
    }).compileComponents();

    const fixture = TestBed.createComponent(RapportsPageComponent);
    const component = fixture.componentInstance;
    expect(api.get).toHaveBeenNthCalledWith(1, '/rapports/journalier', {
      date: component.date,
      destination: 'TOUTES',
    });
    expect(api.get).toHaveBeenNthCalledWith(2, '/rapports/soir', { date: component.date });

    component.modeResume = 'mois';
    component.destination = 'FOYER';
    component.chargerResume();
    expect(api.get).toHaveBeenLastCalledWith('/rapports/mensuel', {
      periode: component.periode,
      destination: 'FOYER',
    });
    fixture.destroy();
  });

  it('affiche l’accès Premium requis pour le bilan mensuel du foyer', async () => {
    const api = {
      get: jest.fn((path: string) => path === '/rapports/foyer/mensuel'
        ? throwError(() => ({
            code: 'PREMIUM_REQUIS',
            message: 'Cette fonctionnalité nécessite Premium.',
            statut: 403,
            correlationId: 'test',
          }))
        : of(resume)),
    };
    await TestBed.configureTestingModule({
      imports: [RapportsPageComponent],
      providers: [provideRouter([]), { provide: ApiClient, useValue: api }],
    }).compileComponents();

    const fixture = TestBed.createComponent(RapportsPageComponent);
    const component = fixture.componentInstance;
    component.granularite = 'mois';
    component.destinationDetail = 'FOYER';
    component.chargerDetail();

    expect(api.get).toHaveBeenLastCalledWith('/rapports/foyer/mensuel', { periode: component.periode });
    expect(component.premiumRequis()).toBe(true);
    fixture.detectChanges();
    expect(fixture.nativeElement.textContent).toContain('réservés à Premium');
    fixture.destroy();
  });
});
