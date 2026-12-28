/**
 * Composant UI enveloppant un champ de formulaire (label, identifiant, erreur, indication).
 * Proprietes / signaux utilises : `forId`, `error`, `hint`.
 */

import { ChangeDetectionStrategy, Component, input } from '@angular/core';

@Component({
  selector: 'noodo-field',
  standalone: true,
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div class="fld">
      <label [for]="forId()">{{ label() }}</label>
      <div class="inp" [class.e]="!!error()">
        <ng-content />
      </div>
      @if (error()) {
        <div class="hlp e" role="alert">{{ error() }}</div>
      } @else if (hint()) {
        <div class="hlp">{{ hint() }}</div>
      }
    </div>
  `,
})
export class NoodoFieldComponent {
  readonly label = input.required<string>();
  readonly forId = input<string>('');
  readonly error = input<string | null>(null);
  readonly hint = input<string | null>(null);
}
