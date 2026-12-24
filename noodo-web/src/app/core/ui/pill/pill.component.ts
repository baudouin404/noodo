import { ChangeDetectionStrategy, Component, input, output } from '@angular/core';

@Component({
  selector: 'noodo-pill',
  standalone: true,
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <button type="button" class="pill" [class.on]="active()" (click)="toggled.emit()">
      {{ label() }}
    </button>
  `,
})
export class NoodoPillComponent {
  readonly label = input.required<string>();
  readonly active = input<boolean>(false);
  readonly toggled = output<void>();
}
