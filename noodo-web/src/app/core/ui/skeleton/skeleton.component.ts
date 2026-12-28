/**
 * Composant UI de placeholder de chargement (skeleton) dimensionnable.
 * Proprietes / signaux utilises : `height`, `width`.
 */

import { ChangeDetectionStrategy, Component, input } from '@angular/core';

@Component({
  selector: 'noodo-skeleton',
  standalone: true,
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `<div class="sk" [style.height]="height()" [style.width]="width()" aria-hidden="true"></div>`,
})
export class NoodoSkeletonComponent {
  readonly height = input<string>('20px');
  readonly width = input<string>('100%');
}
