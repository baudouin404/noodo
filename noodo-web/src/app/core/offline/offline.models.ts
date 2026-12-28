/**
 * Modeles TypeScript de la file hors ligne : commandes de creation/correction, conflits et elements en attente.
 */

import { CorrectionOperationCmd, OperationCreation, OperationDto } from '../../shared/models/dto';

export interface CreationHorsLigne {
  type: 'OPERATION';
  charge: OperationCreation;
}

export interface CorrectionHorsLigne {
  type: 'CORRECTION';
  charge: CorrectionOperationCmd;
  cibleId: string;
  versionBase: number;
}

export type CommandeHorsLigne = CreationHorsLigne | CorrectionHorsLigne;

export interface ConflitHorsLigne {
  commande: CommandeHorsLigne;
  serveur: OperationDto;
}

export interface ElementFileAttente {
  id: string;
  type: 'OPERATION' | 'CORRECTION';
  commande: CommandeHorsLigne;
  serveur?: OperationDto;
  etat: 'EN_ATTENTE' | 'CONFLIT' | 'ERREUR';
  essais: number;
  code?: string;
}
