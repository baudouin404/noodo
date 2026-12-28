/**
 * Tests unitaires de la page des tiers.
 */

import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { of } from 'rxjs';
import { ApiClient } from '../../core/http/api';
import { TiersDto } from '../../shared/models/dto';
import { TiersPageComponent } from './tiers-page.component';

describe('TiersPageComponent', () => {
  it('crée un contact avec les champs normalisés puis l’ajoute à la liste', async () => {
    const client: TiersDto = {
      id: 'tiers-1',
      type: 'CLIENT',
      nom: 'Awa Traoré',
      telephone: '70112233',
      archive: false,
      soldeDu: 0,
    };
    const api = {
      get: jest.fn().mockReturnValue(of([])),
      post: jest.fn().mockReturnValue(of(client)),
      put: jest.fn(),
    };
    await TestBed.configureTestingModule({
      imports: [TiersPageComponent],
      providers: [provideRouter([]), { provide: ApiClient, useValue: api }],
    }).compileComponents();

    const fixture = TestBed.createComponent(TiersPageComponent);
    const component = fixture.componentInstance;
    component.nom = '  Awa Traoré ';
    component.telephone = ' 70112233 ';
    component.adresse = ' ';

    component.enregistrer();

    expect(api.post).toHaveBeenCalledWith('/tiers', {
      type: 'CLIENT',
      nom: 'Awa Traoré',
      telephone: '70112233',
      adresse: undefined,
    });
    expect(component.tiers()).toEqual([client]);
    expect(component.confirmation()).toBe('Contact ajouté.');
  });
});
