export interface ErreurApi {
  code: string;
  message: string;
  statut: number;
  correlationId: string;
  erreurs?: ChampErreur[];
  retryApresS?: number;
  details?: Record<string, unknown>;
}

export interface ChampErreur {
  champ: string;
  code: string;
  message: string;
}

export interface TokenPair {
  accessToken: string;
  expiresIn: number;
  utilisateur: UtilisateurDto;
}

export interface UtilisateurDto {
  id: string;
  nom: string;
  telephone?: string;
  role: 'PROPRIETAIRE' | 'EMPLOYE' | 'ADMIN' | 'SUPPORT';
  compteId?: string;
  mdpProvisoire: boolean;
}

export interface ProfilDto {
  utilisateur: UtilisateurDto;
  compte: CompteDto;
  droits: DroitsDto;
}

export interface ConsentementDto {
  type: string;
  accepte: boolean;
  versionTexte: string;
  donneLe: string;
}

export interface ProfilModification {
  nom: string;
  telephone: string;
  motDePasseActuel?: string;
}

export interface CompteModification {
  nomCommerce?: string | null;
  activite: string;
  fuseau: string;
}

export interface CompteDto {
  id: string;
  nomCommerce?: string;
  activite?: string;
  offre: 'GRATUIT' | 'PREMIUM';
  fuseau: string;
}

export interface DroitsDto {
  noeudsMax: number | null;
  tontinesMax: number | null;
  defisMax: number | null;
  tachesMax: number | null;
  budgets: boolean;
  exportExcel: boolean;
  employesMax: number;
  rapportDetaille: boolean;
}

export interface ReglageCompteDto {
  heureRapport: string;
  rapportActif: boolean;
  seuilBudgetDefaut: number;
  alertesRetardActives: boolean;
}

export type ReglageCompteModification = ReglageCompteDto;

export interface CategorieDto {
  id: string;
  nom: string;
  type: 'RECETTE' | 'DEPENSE';
  systeme: boolean;
  active: boolean;
}

export interface UniteDto {
  id: string;
  libelle: string;
  globale: boolean;
}

export interface OperationDto {
  id: string;
  type: 'RECETTE' | 'DEPENSE' | 'VERSEMENT_NOEUD';
  destination: 'ACTIVITE' | 'FOYER';
  montant: number;
  categorie?: CategorieDto;
  moyen: 'ESPECES' | 'MOBILE_MONEY' | 'AUTRE';
  dateOperation: string;
  libelle?: string;
  tiers?: TiersResumeDto;
  quantite?: number | null;
  unite?: UniteDto;
  statut: 'CONFIRMEE' | 'ANNULEE';
  estAnnulation: boolean;
  annulationDeId?: string;
  corrigeDeId?: string;
  motif?: string;
  saisiPar: string;
  origine: string;
  version: number;
  creeLe: string;
  pieces?: PieceJointeDto[];
}

export interface OperationCreation {
  id: string;
  type: 'RECETTE' | 'DEPENSE';
  destination: 'ACTIVITE' | 'FOYER';
  montant: number;
  categorieId: string;
  moyen: string;
  dateOperation: string;
  libelle?: string;
  tiersId?: string;
  quantite?: number;
  uniteId?: string;
}

export interface CorrectionOperationCmd {
  type: 'RECETTE' | 'DEPENSE';
  destination: 'ACTIVITE' | 'FOYER';
  montant: number;
  categorieId: string;
  moyen: string;
  dateOperation: string;
  libelle?: string;
  motif: string;
  nouvelleId: string;
  versionBase?: number;
}

export interface CorrectionOperationResultat {
  annulation: OperationDto;
  nouvelle: OperationDto;
}

export interface RapportResumeDto {
  periode: string;
  du: string;
  au: string;
  fuseau: string;
  destination: 'TOUTES' | 'ACTIVITE' | 'FOYER';
  recettes: number;
  depenses: number;
  resultatNet: number;
  nombreOperations: number;
}

export interface RapportCategorieDto {
  categorie: string;
  type: 'RECETTE' | 'DEPENSE';
  montant: number;
}

export interface RapportPointDto {
  periode: string;
  recettes: number;
  depenses: number;
  resultatNet: number;
}

export interface RapportDetailleDto {
  resume: RapportResumeDto;
  comparaison: RapportResumeDto;
  evolution: RapportPointDto[];
  categories: RapportCategorieDto[];
}

export interface PieceJointeDto {
  id: string;
  typeMime: string;
  tailleOctets: number;
  creeLe: string;
}

export interface TiersDto {
  id: string;
  type: 'CLIENT' | 'FOURNISSEUR';
  nom: string;
  telephone?: string;
  adresse?: string;
  archive: boolean;
  soldeDu: number;
}

export interface TiersCreation {
  type: 'CLIENT' | 'FOURNISSEUR';
  nom: string;
  telephone?: string;
  adresse?: string;
}

export interface TiersModification {
  nom: string;
  telephone?: string;
  adresse?: string;
}

export interface TiersResumeDto {
  id: string;
  nom: string;
  type: string;
}

export interface LigneFacture {
  libelle: string;
  quantite: number;
  prixUnitaire: number;
}

export interface FactureDto {
  id: string;
  sens: 'VENTE' | 'ACHAT';
  numero: string;
  tiers: TiersResumeDto;
  dateEmission: string;
  dateEcheance: string;
  lignes: LigneFacture[];
  total: number;
  regle: number;
  reste: number;
  etat: 'BROUILLON' | 'A_PAYER' | 'EN_RETARD' | 'PARTIELLEMENT_PAYEE' | 'SOLDEE' | 'ANNULEE';
  reglements?: ReglementDto[];
  pieces?: PieceJointeDto[];
}

export interface CreationFacture {
  sens: 'VENTE' | 'ACHAT';
  numero: string;
  tiersId: string;
  dateEmission: string;
  dateEcheance: string;
  lignes: LigneFacture[];
}

export interface CreationReglement {
  montant: number;
  categorieId: string;
  moyen: 'ESPECES' | 'MOBILE_MONEY' | 'AUTRE';
  dateReglement: string;
}

export interface AnnulationReglement {
  motif: string;
}

export interface ReglementDto {
  id: string;
  montant: number;
  moyen: string;
  dateReglement: string;
  annule: boolean;
  operationId: string;
}

export interface AbonnementMetierDto {
  id: string;
  tiers: TiersResumeDto;
  prestation: string;
  montant: number;
  dateDebut: string;
  jourFacturation: number;
  statut: 'ACTIF' | 'PAUSE' | 'TERMINE';
}

export interface BudgetDto {
  id: string;
  categorie: CategorieDto;
  periode: string;
  plafond: number;
  consomme: number;
  pct: number;
  seuilPct: number;
}

export interface CreationBudget {
  categorieId: string;
  periode: string;
  plafond: number;
  seuilPct: number;
}

export interface ModificationBudget {
  plafond: number;
  seuilPct: number;
}

export interface NoeudDto {
  id: string;
  nom: string;
  cible: number;
  epargne: number;
  pct: number;
  dateCible: string;
  statut: 'EN_COURS' | 'ATTEINT' | 'CLOS' | 'SUSPENDU_OFFRE';
}

export interface VersementDto {
  id: string;
  montant: number;
  moyen: string;
  dateVersement: string;
}

export interface NoeudCreation {
  nom: string;
  cible: number;
  dateCible: string;
}

export type NoeudModification = NoeudCreation;

export interface VersementCreation {
  montant: number;
  moyen: 'ESPECES' | 'MOBILE_MONEY' | 'AUTRE';
  dateVersement: string;
}

export interface TontineDto {
  id: string;
  nom: string;
  montantCotisation: number;
  frequence: 'HEBDOMADAIRE' | 'MENSUELLE';
  nbMembres: number;
  monRang: number;
  dateDebut: string;
  statut: 'ACTIVE' | 'TERMINEE' | 'SUSPENDUE_OFFRE';
  cumulVerse: number;
  cumulRecu: number;
  tourCourant: number;
}

export interface CotisationDto {
  id: string;
  tour: number;
  sens: 'VERSEE' | 'RECUE';
  montant: number;
  moyen: string;
}

export interface DefiDto {
  id: string;
  type: 'VENTES_MIN' | 'DEPENSES_MAX';
  cible: number;
  realise: number;
  pct: number;
  statut: 'ACTIF' | 'ATTEINT' | 'NON_ATTEINT' | 'ANNULE';
  semaineDebut: string;
}

export interface TableauDeBordDto {
  periode: string;
  recettes: number;
  depenses: number;
  resultatNet: number;
  courbe: PointCourbe[];
  dernieresOperations: OperationDto[];
  alertes: AlerteDto[];
  nbNotificationsNonLues: number;
}

export interface PointCourbe {
  jour: string;
  cumul: number;
}

export interface AlerteDto {
  type: 'BUDGET_SEUIL' | 'BUDGET_100';
  categorie: string;
  pct: number;
}

export interface NotificationDto {
  id: string;
  type: string;
  titre: string;
  corps?: string;
  cible?: string;
  lue: boolean;
  creeLe: string;
}

export interface LotSynchro {
  operations: OperationSynchro[];
}

export interface OperationSynchro {
  type: 'OPERATION' | 'CORRECTION';
  charge: Record<string, unknown>;
  cibleId?: string;
  versionBase?: number;
}

export interface ResultatSynchro {
  id: string;
  resultat: 'CREEE' | 'DEJA_PRESENTE' | 'CONFLIT' | 'REFUSEE';
  code?: string;
  serveur?: OperationDto;
}

export interface AbonnementDto {
  id: string;
  statut: 'AUCUN' | 'EN_ATTENTE' | 'ACTIF' | 'EXPIRE' | 'RESILIE' | 'REFUSE';
  debut?: string;
  fin?: string;
  prix: number;
  motifRefus?: string;
  creeLe: string;
}

export interface EmployeDto {
  id: string;
  nom: string;
  telephone: string;
  actif: boolean;
  mdpProvisoire: boolean;
}

export interface ExportDto {
  id: string;
  statut: 'EN_COURS' | 'PRET' | 'ECHEC' | 'EXPIRE';
  url?: string;
  expireLe?: string;
}

export interface DemandeDonneesDto {
  id: string;
  type: 'EXPORT' | 'SUPPRESSION';
  statut: 'RECUE' | 'EN_RETRACTATION' | 'EN_COURS' | 'TRAITEE' | 'ANNULEE' | 'REFUSEE';
  echeance: string;
  creeLe: string;
  motifTraitement?: string;
}

export interface CompteAdminDto {
  id: string;
  nomMasque: string;
  telephoneMasque: string;
  offre: string;
  statut: string;
  derniereConnexion?: string;
  bloque: boolean;
}

export interface ReglageDto {
  cle: string;
  valeur: string;
  description?: string;
  version: number;
}

export interface PageReponse<T> {
  contenu: T[];
  page: number;
  taille: number;
  total: number;
}
