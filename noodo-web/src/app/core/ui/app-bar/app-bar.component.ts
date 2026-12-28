/**
 * Composant UI de barre superieure affichant le titre, le sous-titre et le logo NOODO.
 * Proprietes / signaux utilises : `titre`, `sousTitre`, `showLogo`.
 */

import { ChangeDetectionStrategy, Component, input } from '@angular/core';

@Component({
  selector: 'noodo-app-bar',
  standalone: true,
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <header class="hdr">
      <div class="row">
        @if (showLogo()) {
          <img
            class="logo"
            src="/assets/logo/nodo-logo-negatif-noeud-couleur.png"
            alt="NOODO"
          />
        } @else {
          <div>
            <h1 class="ttl">{{ titre() }}</h1>
            @if (sousTitre()) {
              <p class="sub">{{ sousTitre() }}</p>
            }
          </div>
        }
        <ng-content select="[actions]" />
      </div>
    </header>
  `,
})
export class NoodoAppBarComponent {
  readonly titre = input<string>('NOODO');
  readonly sousTitre = input<string | null>(null);
  readonly showLogo = input<boolean>(false);
}
