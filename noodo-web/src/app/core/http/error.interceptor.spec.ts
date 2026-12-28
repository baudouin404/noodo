/**
 * Tests unitaires de l'intercepteur d'erreurs HTTP (normalisation ErreurApi et erreur reseau).
 */

import { HttpClient, provideHttpClient, withInterceptors } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { firstValueFrom } from 'rxjs';
import { errorInterceptor } from './error.interceptor';
import { ErreurApi } from '../../shared/models/dto';

describe('errorInterceptor', () => {
  let http: HttpClient;
  let ctrl: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [
        provideHttpClient(withInterceptors([errorInterceptor])),
        provideHttpClientTesting(),
      ],
    });
    http = TestBed.inject(HttpClient);
    ctrl = TestBed.inject(HttpTestingController);
  });

  afterEach(() => ctrl.verify());

  it('propage une ErreurApi renvoyée par le serveur', async () => {
    const promise = firstValueFrom(http.get('/api/v1/test')).catch((e) => e as ErreurApi);
    const req = ctrl.expectOne('/api/v1/test');
    req.flush(
      { code: 'PREMIUM_REQUIS', message: 'Cette fonction est réservée à Premium.', statut: 403, correlationId: 'c1' },
      { status: 403, statusText: 'Forbidden' }
    );

    const err = await promise;
    expect(err.code).toBe('PREMIUM_REQUIS');
    expect(err.statut).toBe(403);
  });

  it('normalise une erreur réseau hors ligne', async () => {
    const promise = firstValueFrom(http.get('/api/v1/test')).catch((e) => e as ErreurApi);
    const req = ctrl.expectOne('/api/v1/test');
    req.error(new ProgressEvent('error'));

    const err = await promise;
    expect(err.code).toBe('RESEAU_INDISPONIBLE');
    expect(err.statut).toBe(0);
  });
});
