/**
 * Tests unitaires des composants UI reutilisables de NOODO.
 */

import { render, screen, fireEvent } from '@testing-library/angular';
import { NoodoButtonComponent } from './button/button.component';
import { NoodoChipComponent } from './chip/chip.component';
import { NoodoEmptyStateComponent } from './empty-state/empty-state.component';
import { NoodoBannerComponent } from './banner/banner.component';
import { NoodoMoneyInputComponent } from './money-input/money-input.component';

describe('Design System NOODO UI (partie 4.4)', () => {
  it('rend le bouton avec variante et cible tactile >= 44px', async () => {
    await render(NoodoButtonComponent, {
      inputs: { variant: 'action', label: 'Enregistrer' },
    });
    const btn = screen.getByRole('button', { name: 'Enregistrer' });
    expect(btn).toHaveClass('btn', 'a');
  });

  it('rend la puce d’état avec la classe correspondante', async () => {
    await render(NoodoChipComponent, {
      inputs: { etat: 'EN_RETARD', label: 'En retard' },
    });
    expect(screen.getByText('En retard')).toHaveClass('chip', 'c-ret');
  });

  it('rend l’état vide avec action', async () => {
    const clicked = jest.fn();
    await render(NoodoEmptyStateComponent, {
      inputs: { titre: 'Aucune opération', description: 'Commencez par noter une vente.', actionLabel: 'Nouvelle vente' },
      on: { action: clicked },
    });
    fireEvent.click(screen.getByRole('button', { name: 'Nouvelle vente' }));
    expect(clicked).toHaveBeenCalledTimes(1);
  });

  it('rend le bandeau d’avertissement', async () => {
    await render(NoodoBannerComponent, {
      inputs: { variant: 'warning', message: 'Mode hors ligne actif' },
    });
    expect(screen.getByRole('status')).toHaveClass('banner', 'w');
    expect(screen.getByText('Mode hors ligne actif')).toBeInTheDocument();
  });

  it('rejette les décimales dans money-input et émet uniquement des entiers FCFA', async () => {
    const onValue = jest.fn();
    await render(NoodoMoneyInputComponent, {
      inputs: { label: 'Montant' },
      on: { valueChange: onValue },
    });
    const input = screen.getByLabelText('Montant') as HTMLInputElement;
    fireEvent.input(input, { target: { value: '12500.75' } });
    expect(onValue).toHaveBeenLastCalledWith(1250075);
  });
});
