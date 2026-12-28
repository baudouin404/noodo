// Configuration Playwright pour les tests E2E du frontend NOODO.
import { defineConfig, devices } from '@playwright/test';

export default defineConfig({
  testDir: './e2e',
  fullyParallel: true,
  forbidOnly: !!process.env['CI'],
  // En CI : deux tentatives en cas de test instable ; en local aucune.
  retries: process.env['CI'] ? 2 : 0,
  reporter: [['html', { open: 'never' }], ['list']],
  use: {
    // URL de base du serveur Angular local.
    baseURL: 'http://127.0.0.1:4200',
    // Trace conservee uniquement lors d'un premier echec.
    trace: 'on-first-retry',
  },
  projects: [
    // Profil mobile Chromium (Pixel 7) correspondant a l'usage principal.
    { name: 'chromium', use: { ...devices['Pixel 7'] } },
  ],
  webServer: {
    // Lance `ng serve` avec proxy vers l'API si le serveur n'est pas deja actif.
    command: 'npx ng serve --proxy-config proxy.conf.json --host 127.0.0.1 --port 4200',
    url: 'http://127.0.0.1:4200',
    reuseExistingServer: !process.env['CI'],
    timeout: 120_000,
  },
});
