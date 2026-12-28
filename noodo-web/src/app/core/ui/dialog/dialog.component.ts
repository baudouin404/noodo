/**
 * Composant UI de boite de dialogue accessible pour confirmations et actions destructives.
 * Proprietes / signaux utilises : `open`, `confirmLabel`, `cancelLabel`, `destructive`, `confirmed`, `cancelled`.
 */

import { ChangeDetectionStrategy, Component, input, output } from '@angular/core';
import { NoodoButtonComponent } from '../button/button.component';

@Component({
  selector: 'noodo-dialog',
  standalone: true,
  imports: [NoodoButtonComponent],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    @if (open()) {
      <div class="ov" (click)="cancelled.emit()" aria-hidden="true"></div>
      <div class="dlg" role="dialog" aria-modal="true">
        <h2 class="h2" style="margin-bottom: 8px">{{ titre() }}</h2>
        <p class="mut sm" style="margin-bottom: 18px">{{ message() }}</p>
        <div class="row g12">
          <noodo-button [label]="cancelLabel()" variant="outline" size="sm" (clicked)="cancelled.emit()" />
          <noodo-button
            [label]="confirmLabel()"
            [variant]="destructive() ? 'danger' : 'primary'"
            size="sm"
            (clicked)="confirmed.emit()"
          />
        </div>
      </div>
    }
  `,
})
export class NoodoDialogComponent {
  readonly open = input<boolean>(false);
  readonly titre = input.required<string>();
  readonly message = input.required<string>();
  readonly confirmLabel = input<string>('Confirmer');
  readonly cancelLabel = input<string>('Annuler');
  readonly destructive = input<boolean>(false);
  readonly confirmed = output<void>();
  readonly cancelled = output<void>();
}
