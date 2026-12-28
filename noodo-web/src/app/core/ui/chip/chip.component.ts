/**
 * Composant UI d'etiquette d'etat coloree selon l'etat fourni.
 * Proprietes / signaux utilises : `chipClass`.
 */

import { ChangeDetectionStrategy, Component, computed, input } from '@angular/core';

const CHIP_CLASS_MAP: Record<string, string> = {
  A_PAYER: 'c-pay',
  EN_RETARD: 'c-ret',
  PARTIELLEMENT_PAYEE: 'c-par',
  SOLDEE: 'c-sol',
  CONFIRMEE: 'c-ok',
  SYNCHRONISEE: 'c-ok',
  EN_ATTENTE: 'c-att',
  BROUILLON: 'c-bro',
  ANNULEE: 'c-ann',
  PREMIUM: 'c-pre',
  ERREUR: 'c-err',
  CONFLIT: 'c-err',
};

@Component({
  selector: 'noodo-chip',
  standalone: true,
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `<span [class]="chipClass()">{{ label() }}</span>`,
})
export class NoodoChipComponent {
  readonly etat = input.required<string>();
  readonly label = input.required<string>();

  readonly chipClass = computed(() => `chip ${CHIP_CLASS_MAP[this.etat()] ?? 'c-bro'}`);
}
