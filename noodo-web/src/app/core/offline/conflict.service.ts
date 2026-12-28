/**
 * Service exposant les conflits de synchronisation en attente et declarant leur resolution (choix serveur ou local).
 * Proprietes / signaux utilises : `sync`, `conflits`.
 */

import { Injectable, computed, inject } from '@angular/core';
import { SyncEngine } from './sync-engine';

@Injectable({ providedIn: 'root' })
export class ConflictService {
  private readonly sync = inject(SyncEngine);

  readonly conflits = computed(() => this.sync.file().filter((element) => element.etat === 'CONFLIT'));

  async resoudre(id: string, choix: 'SERVEUR' | 'LOCAL'): Promise<void> {
    await this.sync.resoudreConflit(id, choix);
  }
}
