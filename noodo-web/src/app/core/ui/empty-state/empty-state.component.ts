/**
 * Composant UI d'etat vide avec titre, description et action optionnelle.
 * Proprietes / signaux utilises : `actionLabel`, `action`.
 */

import { ChangeDetectionStrategy, Component, input, output } from '@angular/core';
import { NoodoButtonComponent } from '../button/button.component';

@Component({
  selector: 'noodo-empty-state',
  standalone: true,
  imports: [NoodoButtonComponent],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div class="empty card">
      <div class="ci" aria-hidden="true">
        <svg width="32" height="32" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round">
          <circle cx="12" cy="12" r="9"/>
          <path d="M12 8v8M8 12h8"/>
        </svg>
      </div>
      <h3 class="h2">{{ titre() }}</h3>
      <p class="mut sm" style="margin: 6px 0 16px">{{ description() }}</p>
      @if (actionLabel()) {
        <noodo-button
          [label]="actionLabel()!"
          variant="action"
          size="sm"
          (clicked)="action.emit()"
        />
      }
    </div>
  `,
})
export class NoodoEmptyStateComponent {
  readonly titre = input.required<string>();
  readonly description = input.required<string>();
  readonly actionLabel = input<string | null>(null);
  readonly action = output<void>();
}
