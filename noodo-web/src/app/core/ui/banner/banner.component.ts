/**
 * Composant UI de bandeau de message avec variantes (information, succes, erreur).
 * Proprietes / signaux utilises : `variant`, `bannerClass`.
 */

import { ChangeDetectionStrategy, Component, computed, input } from '@angular/core';

@Component({
  selector: 'noodo-banner',
  standalone: true,
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div role="status" [class]="bannerClass()">
      <span>{{ message() }}</span>
    </div>
  `,
})
export class NoodoBannerComponent {
  readonly variant = input<'info' | 'warning' | 'error'>('info');
  readonly message = input.required<string>();

  readonly bannerClass = computed(() => {
    const code = this.variant() === 'warning' ? 'w' : this.variant() === 'error' ? 'e' : 'i';
    return `banner ${code}`;
  });
}
