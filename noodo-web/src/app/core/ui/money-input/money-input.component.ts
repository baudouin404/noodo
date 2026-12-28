/**
 * Composant UI de saisie de montant en FCFA.
 * Nettoie la saisie (chiffres uniquement), formate l'affichage et emet la valeur numerique.
 * Proprietes / signaux utilises : `inputId`, `placeholder`, `error`, `valueChange`, `rawValue`.
 */

import { ChangeDetectionStrategy, Component, input, output, signal } from '@angular/core';
import { FR } from '../../i18n/fr';
import { MONTANT_MAX_FCFA, isValidMontantFcfa } from '../../i18n/format';

@Component({
  selector: 'noodo-money-input',
  standalone: true,
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div class="fld">
      <label [for]="inputId()">{{ label() }}</label>
      <div class="inp" [class.e]="!!error()">
        <input
          [id]="inputId()"
          type="text"
          inputmode="numeric"
          autocomplete="off"
          [placeholder]="placeholder()"
          [value]="rawValue()"
          (input)="onInput($event)"
        />
        <span class="sfx">{{ devise }}</span>
      </div>
      @if (error()) {
        <div class="hlp e" role="alert">{{ error() }}</div>
      }
    </div>
  `,
})
export class NoodoMoneyInputComponent {
  private static nextId = 0;

  readonly inputId = input<string>(`noodo-money-${++NoodoMoneyInputComponent.nextId}`);
  readonly label = input.required<string>();
  readonly placeholder = input<string>('0');
  readonly error = input<string | null>(null);
  readonly valueChange = output<number | null>();

  readonly devise = FR.devise;
  readonly rawValue = signal('');

  onInput(event: Event): void {
    const input = event.target as HTMLInputElement;
    const digitsOnly = input.value.replace(/\D+/g, '');
    input.value = digitsOnly;
    this.rawValue.set(digitsOnly);
    if (!digitsOnly) {
      this.valueChange.emit(null);
      return;
    }
    const parsed = Number.parseInt(digitsOnly, 10);
    if (Number.isSafeInteger(parsed) && parsed <= MONTANT_MAX_FCFA && isValidMontantFcfa(parsed)) {
      this.valueChange.emit(parsed);
    } else if (Number.isSafeInteger(parsed)) {
      this.valueChange.emit(parsed);
    } else {
      this.valueChange.emit(null);
    }
  }
}
