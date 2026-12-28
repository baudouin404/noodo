/**
 * Composant UI de controle segmente pour choisir une option parmi une liste.
 * Proprietes / signaux utilises : `selectedChange`.
 */

import { ChangeDetectionStrategy, Component, input, output } from '@angular/core';

export interface SegOption<T extends string = string> {
  value: T;
  label: string;
}

@Component({
  selector: 'noodo-seg',
  standalone: true,
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div class="seg" role="tablist">
      @for (opt of options(); track opt.value) {
        <button
          type="button"
          role="tab"
          [attr.aria-selected]="opt.value === selected()"
          [class.on]="opt.value === selected()"
          (click)="selectedChange.emit(opt.value)"
        >
          {{ opt.label }}
        </button>
      }
    </div>
  `,
})
export class NoodoSegComponent<T extends string = string> {
  readonly options = input.required<SegOption<T>[]>();
  readonly selected = input.required<T>();
  readonly selectedChange = output<T>();
}
