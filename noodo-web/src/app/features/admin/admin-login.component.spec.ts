/**
 * Tests unitaires du composant de connexion administrateur.
 */

import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { of, throwError } from 'rxjs';
import { AuthStore } from '../../core/auth/auth.store';
import { ApiClient } from '../../core/http/api';
import { TokenPair } from '../../shared/models/dto';
import { AdminLoginComponent } from './admin-login.component';

describe('AdminLoginComponent', () => {
  it('authenticates with the admin MFA endpoint and stores the returned session', async () => {
    const session: TokenPair = {
      accessToken: 'access-token',
      expiresIn: 900,
      utilisateur: {
        id: 'admin-1',
        nom: 'Admin test',
        telephone: '+22670123456',
        role: 'ADMIN',
        mdpProvisoire: true,
      },
    };
    const api = { post: jest.fn(() => of(session)) };
    const auth = { setSession: jest.fn() };
    await TestBed.configureTestingModule({
      imports: [AdminLoginComponent],
      providers: [
        provideRouter([]),
        { provide: ApiClient, useValue: api },
        { provide: AuthStore, useValue: auth },
      ],
    }).compileComponents();

    const fixture = TestBed.createComponent(AdminLoginComponent);
    const component = fixture.componentInstance;
    component.telephone = '+226 70 12 34 56';
    component.motDePasse = 'temporary-password';
    component.codeMfa = '123456';
    component.soumettre();

    expect(api.post).toHaveBeenCalledWith('/admin/auth/connexion', {
      telephone: '+22670123456',
      motDePasse: 'temporary-password',
      codeMfa: '123456',
    });
    expect(auth.setSession).toHaveBeenCalledWith(session);
    fixture.destroy();
  });

  it('displays the safe API error message when admin authentication fails', async () => {
    const api = {
      post: jest.fn(() => throwError(() => ({
        code: 'MFA_INVALIDE',
        message: 'Code de vérification incorrect.',
        statut: 401,
        correlationId: 'test-correlation',
      }))),
    };
    const auth = { setSession: jest.fn() };
    await TestBed.configureTestingModule({
      imports: [AdminLoginComponent],
      providers: [
        provideRouter([]),
        { provide: ApiClient, useValue: api },
        { provide: AuthStore, useValue: auth },
      ],
    }).compileComponents();

    const fixture = TestBed.createComponent(AdminLoginComponent);
    const component = fixture.componentInstance;
    component.telephone = '+22670123456';
    component.motDePasse = 'temporary-password';
    component.codeMfa = '123456';
    component.soumettre();

    expect(component.erreur()).toBe('Code de vérification incorrect.');
    expect(component.motDePasse).toBe('');
    expect(component.codeMfa).toBe('');
    fixture.destroy();
  });
});
