/**
 * Composant UI de panneau inferieur coulissant (sheet) avec titre et fermeture.
 * Proprietes / signaux utilises : `open`, `titre`, `closed`.
 */

import { ChangeDetectionStrategy, Component, input, output } from '@angular/core';

@Component({
  selector: 'noodo-sheet',
  standalone: true,
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    @if (open()) {
      <div class="ov" (click)="closed.emit()" aria-hidden="true"></div>
      <div class="sheet" role="dialog" aria-modal="true">
        <div class="grab" aria-hidden="true"></div>
        @if (titre()) {
          <h2 class="h2" style="margin-bottom: 14px">{{ titre() }}</h2>
        }
        <ng-content />
      </div>
    }
  `,
})
export class NoodoSheetComponent {
  readonly open = input<boolean>(false);
  readonly titre = input<string | null>(null);
  readonly closed = output<void>();
}
