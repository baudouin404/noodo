/**
 * Tests unitaires du moteur de synchronisation hors ligne (file, envoi par lots, conflits et reprises).
 * Proprietes / signaux utilises : `online`.
 */

import { TestBed } from '@angular/core/testing';
import { signal, WritableSignal } from '@angular/core';
import { of, throwError } from 'rxjs';
import { ApiClient } from '../http/api';
import { AuthStore } from '../auth/auth.store';
import { CategorieDto } from '../../shared/models/dto';
import * as localDb from './local-db';
import { lock } from './crypto';
import { NetworkService } from './network.service';
import { SyncEngine } from './sync-engine';

describe('SyncEngine', () => {
  const stores = new Map<string, Map<IDBValidKey, unknown>>();
  let openDatabase: jest.SpyInstance;
  let database: {
    get: jest.Mock;
    put: jest.Mock;
    getAll: jest.Mock;
    delete: jest.Mock;
    transaction: jest.Mock;
  };
  let online: WritableSignal<boolean>;
  let apiPost: jest.Mock;

  beforeEach(() => {
    localStorage.removeItem('noodo-dernier-utilisateur');
    stores.clear();
    for (const name of ['meta', 'referentiels', 'operations', 'filePending']) stores.set(name, new Map());
    const get = jest.fn(async (store: string, key: IDBValidKey) => stores.get(store)?.get(key));
    const put = jest.fn(async (store: string, value: { id?: string }, key?: IDBValidKey) => {
      stores.get(store)?.set(key ?? value.id ?? '', value);
    });
    const getAll = jest.fn(async (store: string) => Array.from(stores.get(store)?.values() ?? []));
    const del = jest.fn(async (store: string, key: IDBValidKey) => stores.get(store)?.delete(key));
    const transaction = jest.fn(() => ({
      objectStore: (name: string) => ({
        put: async (value: { id?: string }) => {
          stores.get(name)?.set(value.id ?? '', value);
        },
      }),
      done: Promise.resolve(),
    }));
    database = { get, put, getAll, delete: del, transaction };
    openDatabase = jest.spyOn(localDb, 'openLocalDb').mockResolvedValue(database as never);
    online = signal(false);
    apiPost = jest.fn().mockReturnValue(of({
      resultats: [{ id: 'local-operation-1', resultat: 'CREEE', serveur: null }],
    }));
    TestBed.configureTestingModule({
      providers: [
        SyncEngine,
        { provide: ApiClient, useValue: { post: apiPost } },
        { provide: AuthStore, useValue: { utilisateur: signal({ id: 'compte-1', compteId: 'compte-1' }), modeHorsLigne: signal(false) } },
        { provide: NetworkService, useValue: { online } },
      ],
    });
  });

  afterEach(() => {
    TestBed.resetTestingModule();
    jest.restoreAllMocks();
    lock();
  });

  it('stores the queued operation encrypted and synchronizes it with an idempotency key', async () => {
    const engine = TestBed.inject(SyncEngine);
    const categories: CategorieDto[] = [];
    await engine.preparer('compte-1', 'MonMotDePasse1');
    await engine.memoriserCategories(categories);
    await engine.mettreEnFile({
      type: 'OPERATION',
      charge: {
        id: 'local-operation-1',
        type: 'DEPENSE',
        destination: 'ACTIVITE',
        montant: 1500,
        categorieId: 'categorie-1',
        moyen: 'ESPECES',
        dateOperation: '2026-04-04',
        libelle: 'Achat hors ligne',
      },
    });

    const pending = stores.get('filePending')?.get('local-operation-1') as { payload: ArrayBuffer };
    expect(new TextDecoder().decode(pending.payload)).not.toContain('Achat hors ligne');
    expect(engine.file()).toHaveLength(1);
    expect(engine.file()[0].etat).toBe('EN_ATTENTE');
    expect(apiPost).not.toHaveBeenCalled();

    online.set(true);
    await engine.synchroniser();

    expect(apiPost).toHaveBeenCalledTimes(1);
    expect(apiPost.mock.calls[0][0]).toBe('/synchro/lots');
    expect(apiPost.mock.calls[0][2]).toEqual(expect.any(String));
    expect(apiPost.mock.calls[0][1].operations).toHaveLength(1);
    expect(engine.file()).toHaveLength(0);
    expect(stores.get('filePending')?.has('local-operation-1')).toBe(false);
    expect(openDatabase).toHaveBeenCalledWith('compte-1');
  });

  it('restores only the encrypted local profile after password verification', async () => {
    const engine = TestBed.inject(SyncEngine);
    const user = {
      id: 'compte-1',
      compteId: 'account-1',
      nom: 'Awa',
      role: 'PROPRIETAIRE' as const,
      mdpProvisoire: false,
    };
    await engine.preparer(user.id, 'MonMotDePasse1');
    await engine.memoriserSessionHorsLigne(user);
    const storedKey = stores.get('meta')?.get('cle-hors-ligne') as { sel: unknown; cleEnveloppee: unknown };
    expect(storedKey.sel).toBeInstanceOf(Uint8Array);
    expect(Object.prototype.toString.call(storedKey.cleEnveloppee)).toBe('[object ArrayBuffer]');
    lock();

    await expect(engine.restaurerSessionHorsLigne('MauvaisMotDePasse1')).rejects.toThrow();
    await expect(engine.restaurerSessionHorsLigne('MonMotDePasse1')).resolves.toEqual(user);
  });

  it('does not retry a failed idempotent batch before its scheduled delay when new work arrives', async () => {
    const engine = TestBed.inject(SyncEngine);
    apiPost.mockReturnValue(throwError(() => ({ statut: 0, code: 'RESEAU_INDISPONIBLE' })));
    await engine.preparer('compte-1', 'MonMotDePasse1');
    await engine.mettreEnFile({
      type: 'OPERATION',
      charge: {
        id: 'local-operation-1',
        type: 'DEPENSE',
        destination: 'ACTIVITE',
        montant: 1500,
        categorieId: 'categorie-1',
        moyen: 'ESPECES',
        dateOperation: '2026-04-04',
        libelle: 'Achat hors ligne',
      },
    });

    online.set(true);
    await engine.synchroniser();
    await new Promise((resolve) => setTimeout(resolve, 0));
    expect(apiPost).toHaveBeenCalledTimes(1);

    await engine.mettreEnFile({
      type: 'OPERATION',
      charge: {
        id: 'local-operation-2',
        type: 'VENTE',
        destination: 'ACTIVITE',
        montant: 2500,
        categorieId: 'categorie-1',
        moyen: 'ESPECES',
        dateOperation: '2026-04-04',
        libelle: 'Vente hors ligne',
      },
    });
    await new Promise((resolve) => setTimeout(resolve, 0));

    expect(apiPost).toHaveBeenCalledTimes(1);
    expect(engine.file()).toHaveLength(2);
    expect(engine.file().every((item) => item.etat === 'EN_ATTENTE')).toBe(true);
  });
});
