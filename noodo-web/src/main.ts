// Point d'entree du frontend Angular : demarre AppComponent avec la configuration globale appConfig
// (routeur, HttpClient + intercepteurs, restauration de session et service worker PWA).
import { bootstrapApplication } from '@angular/platform-browser';
import { AppComponent } from './app/app.component';
import { appConfig } from './app/app.config';

bootstrapApplication(AppComponent, appConfig).catch((err) => console.error(err));
