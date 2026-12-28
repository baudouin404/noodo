/**
 * Tests unitaires de la politique de synchronisation (taille des lots et delais de reessai).
 */

import { batchSyncItems, retryDelayMs } from './sync-policy';

describe('offline sync policy', () => {
  it('splits queued work into batches of at most 50 items', () => {
    const items = Array.from({ length: 51 }, (_, index) => index);

    expect(batchSyncItems(items).map((batch) => batch.length)).toEqual([50, 1]);
    expect(batchSyncItems([])).toEqual([]);
  });

  it('uses the required progressive retry schedule and caps at 15 minutes', () => {
    expect([1, 2, 3, 4, 5, 6].map(retryDelayMs)).toEqual([
      5_000, 15_000, 60_000, 300_000, 900_000, 900_000,
    ]);
  });
});
