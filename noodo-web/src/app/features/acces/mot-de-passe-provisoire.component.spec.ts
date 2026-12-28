/**
 * Tests unitaires du composant de changement de mot de passe provisoire.
 */

import { signal } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { of } from 'rxjs';
import { AuthStore } from '../../core/auth/auth.store';
import { ApiClient } from '../../core/http/api';
import { SyncEngine } from '../../core/offline/sync-engine';
import { MotDePasseProvisoireComponent } from './mot-de-passe-provisoire.component';

describe('MotDePasseProvisoireComponent', () => {
  it('refuse la validation si les nouveaux mots de passe diffèrent', async () => {
    const api = { put: jest.fn(() => of(null)) };
    await TestBed.configureTestingModule({
      imports: [MotDePasseProvisoireComponent],
      providers: [
        provideRouter([]),
        { provide: ApiClient, useValue: api },
        { provide: AuthStore, useValue: { setSession: jest.fn(), utilisateur: signal(null) } },
        { provide: SyncEngine, useValue: { preparer: jest.fn(), memoriserSessionHorsLigne: jest.fn() } },
      ],
    }).compileComponents();

    const fixture = TestBed.createComponent(MotDePasseProvisoireComponent);
    const component = fixture.componentInstance;
    component.motDePasseActuel = 'Temporary-Password-123';
    component.nouveauMotDePasse = 'Personal-Password-123';
    component.confirmation = 'Different-Password-456';
    component.changer();

    expect(api.put).not.toHaveBeenCalled();
    expect(component.erreur()).toContain('ne correspondent pas');
    fixture.destroy();
  });
});
