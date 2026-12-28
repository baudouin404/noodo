/**
 * Composant UI bouton reutilisable (label, variante, taille, type, etat desactive) emettant un evenement de clic.
 * Proprietes / signaux utilises : `variant`, `size`, `type`, `disabled`, `clicked`, `classes`.
 */

import { ChangeDetectionStrategy, Component, computed, input, output } from '@angular/core';

export type ButtonVariant = 'primary' | 'action' | 'outline' | 'ghost' | 'danger';

@Component({
  selector: 'noodo-button',
  standalone: true,
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <button
      [type]="type()"
      [class]="classes()"
      [disabled]="disabled()"
      (click)="clicked.emit($event)"
    >
      {{ label() }}
    </button>
  `,
})
export class NoodoButtonComponent {
  readonly label = input.required<string>();
  readonly variant = input<ButtonVariant>('primary');
  readonly size = input<'md' | 'sm'>('md');
  readonly type = input<'button' | 'submit'>('button');
  readonly disabled = input<boolean>(false);
  readonly clicked = output<MouseEvent>();

  readonly classes = computed(() => {
    const variantClass: Record<ButtonVariant, string> = {
      primary: 'p',
      action: 'a',
      outline: 'o',
      ghost: 'g',
      danger: 'd',
    };
    const list = ['btn', variantClass[this.variant()]];
    if (this.size() === 'sm') list.push('sm');
    if (this.disabled()) list.push('dis');
    return list.join(' ');
  });
}
