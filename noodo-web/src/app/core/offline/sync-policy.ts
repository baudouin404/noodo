/**
 * Politique de synchronisation : taille maximale d'un lot (50) et delais de reessai progressifs.
 */

export const MAX_SYNC_BATCH_SIZE = 50;

// Delais de reessai progressifs : 5 s, 15 s, 1 min, 5 min puis 15 min (plafond) selon le nombre d'echecs.
const RETRY_DELAYS_MS = [5_000, 15_000, 60_000, 300_000, 900_000] as const;

export function retryDelayMs(failedAttempts: number): number {
  const index = Math.min(Math.max(failedAttempts - 1, 0), RETRY_DELAYS_MS.length - 1);
  return RETRY_DELAYS_MS[index];
}

// Decoupe les elements en lots contigus de MAX_SYNC_BATCH_SIZE (50, aligne sur noodo.limites.lot-max cote serveur).
export function batchSyncItems<T>(items: readonly T[]): T[][] {
  const batches: T[][] = [];
  for (let index = 0; index < items.length; index += MAX_SYNC_BATCH_SIZE) {
    batches.push(items.slice(index, index + MAX_SYNC_BATCH_SIZE));
  }
  return batches;
}
