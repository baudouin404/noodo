import { DBSchema, IDBPDatabase, openDB } from 'idb';

export type EtatLocal = 'BROUILLON' | 'EN_ATTENTE' | 'SYNCHRONISEE' | 'CONFIRMEE' | 'ANNULEE' | 'CONFLIT' | 'ERREUR';

export interface OperationLocaleRecord {
  id: string;
  payload: ArrayBuffer;
  iv: Uint8Array;
  etat: EtatLocal;
  dateOperation: string;
}

export interface FilePendingRecord {
  id: string;
  type: 'OPERATION' | 'CORRECTION';
  payload: ArrayBuffer;
  iv: Uint8Array;
  essais: number;
  prochainEssai: number;
  creeLe: number;
  lotCle?: string;
  etat: 'EN_ATTENTE' | 'CONFLIT' | 'ERREUR';
  code?: string;
}

interface NoodoDB extends DBSchema {
  operations: {
    key: string;
    value: OperationLocaleRecord;
    indexes: { 'par-date': string };
  };
  filePending: {
    key: string;
    value: FilePendingRecord;
    indexes: { 'par-essai': number };
  };
  meta: { key: string; value: unknown };
  referentiels: { key: string; value: { payload: ArrayBuffer; iv: Uint8Array } };
}

export async function openLocalDb(utilisateurId: string): Promise<IDBPDatabase<NoodoDB>> {
  return openDB<NoodoDB>(`noodo-${utilisateurId}`, 1, {
    upgrade(db) {
      const ops = db.createObjectStore('operations', { keyPath: 'id' });
      ops.createIndex('par-date', 'dateOperation');
      const f = db.createObjectStore('filePending', { keyPath: 'id' });
      f.createIndex('par-essai', 'prochainEssai');
      db.createObjectStore('meta');
      db.createObjectStore('referentiels');
    },
  });
}
