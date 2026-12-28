/**
 * Composant de vitrine/socle d'accueil reutilisant la barre superieure et une carte hero.
 */

import { ChangeDetectionStrategy, Component } from '@angular/core';
import { FR } from '../../core/i18n/fr';
import { NoodoAppBarComponent } from '../../core/ui/app-bar/app-bar.component';
import { NoodoCardComponent } from '../../core/ui/card/card.component';

@Component({
  selector: 'noodo-socle-accueil',
  standalone: true,
  imports: [NoodoAppBarComponent, NoodoCardComponent],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div class="app-shell">
      <noodo-app-bar [showLogo]="true" />
      <main class="body">
        <noodo-card [hero]="true">
          <p class="lbl">{{ fr.appName }}</p>
          <h1 class="h2" style="margin-top: 6px">{{ fr.tagline }}</h1>
        </noodo-card>
      </main>
    </div>
  `,
})
export class SocleAccueilComponent {
  readonly fr = FR;
}
