import { ChangeDetectionStrategy, Component, input } from '@angular/core';

@Component({
  selector: 'noodo-card',
  standalone: true,
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <section [class]="hero() ? 'hero' : 'card'">
      <ng-content />
    </section>
  `,
})
export class NoodoCardComponent {
  readonly hero = input<boolean>(false);
}
