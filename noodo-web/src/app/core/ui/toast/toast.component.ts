/**
 * Composant UI de notification toast temporaire.
 * Proprietes / signaux utilises : `visible`.
 */

import { ChangeDetectionStrategy, Component, input } from '@angular/core';

@Component({
  selector: 'noodo-toast',
  standalone: true,
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    @if (visible()) {
      <div class="toast" role="status" aria-live="polite">{{ message() }}</div>
    }
  `,
})
export class NoodoToastComponent {
  readonly message = input.required<string>();
  readonly visible = input<boolean>(false);
}
