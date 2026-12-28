/**
 * Contrats TypeScript refletant les DTO JSON de l'API et les commandes envoyees par le frontend.
 * Centralise les types partages par les services, les pages et le moteur hors ligne.
 */

/** Contrat d'erreur standard renvoye par l'API (code, message, statut HTTP, correlationId, erreurs de champ, retryApresS, details). */
export interface ErreurApi {
  code: string;
  message: string;
  statut: number;
  correlationId: string;
  erreurs?: ChampErreur[];
  retryApresS?: number;
  details?: Record<string, unknown>;
}

/** Erreur de validation associee a un champ de formulaire. */
export interface ChampErreur {
  champ: string;
  code: string;
  message: string;
}

/** Reponse d'authentification : jeton d'acces, duree de validite et utilisateur connecte. */
export interface TokenPair {
  accessToken: string;
  expiresIn: number;
  utilisateur: UtilisateurDto;
}

/** Utilisateur authentifie et son role (PROPRIETAIRE, EMPLOYE, ADMIN, SUPPORT). */
export interface UtilisateurDto {
  id: string;
  nom: string;
  telephone?: string;
  role: 'PROPRIETAIRE' | 'EMPLOYE' | 'ADMIN' | 'SUPPORT';
  compteId?: string;
  mdpProvisoire: boolean;
}

/** Agregat du profil : utilisateur, compte et droits d'offre. */
export interface ProfilDto {
  utilisateur: UtilisateurDto;
  compte: CompteDto;
  droits: DroitsDto;
}

/** Consentement enregistre (type, acceptation, version du texte, date). */
export interface ConsentementDto {
  type: string;
  accepte: boolean;
  versionTexte: string;
  donneLe: string;
}

/** Donnees envoyees pour modifier le profil (nom, telephone, mot de passe actuel optionnel). */
export interface ProfilModification {
  nom: string;
  telephone: string;
  motDePasseActuel?: string;
}

/** Donnees envoyees pour modifier le commerce (nom, activite, fuseau). */
export interface CompteModification {
  nomCommerce?: string | null;
  activite: string;
  fuseau: string;
}

/** Compte commercial (nom, activite, offre GRATUIT/PREMIUM, fuseau). */
export interface CompteDto {
  id: string;
  nomCommerce?: string;
  activite?: string;
  offre: 'GRATUIT' | 'PREMIUM';
  fuseau: string;
}

/** Quotas et fonctionnalites autorises par l'offre du compte. */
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

/** Reglages du compte : heure du rapport, seuil de budget, alertes de retard. */
export interface ReglageCompteDto {
  heureRapport: string;
  rapportActif: boolean;
  seuilBudgetDefaut: number;
  alertesRetardActives: boolean;
}

/** Alias du contrat de modification des reglages du compte. */
export type ReglageCompteModification = ReglageCompteDto;

/** Categorie de recette ou de depense (systeme ou personnalisee, active). */
export interface CategorieDto {
  id: string;
  nom: string;
  type: 'RECETTE' | 'DEPENSE';
  systeme: boolean;
  active: boolean;
}

/** Unite de mesure (globale ou personnalisee). */
export interface UniteDto {
  id: string;
  libelle: string;
  globale: boolean;
}

/** Operation financiere complete (categorie, tiers, unite, statut, liens de correction/annulation, version, pieces). */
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

/** Donnees de creation d'une operation (id UUIDv7 idempotent, type, montant, categorie, date...). */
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

/** Commande de correction d'une operation (nouvelles valeurs, motif, nouvelleId, versionBase). */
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

/** Resultat d'une correction : operation de contrepassation et nouvelle operation. */
export interface CorrectionOperationResultat {
  annulation: OperationDto;
  nouvelle: OperationDto;
}

/** Resume d'un rapport sur une periode (recettes, depenses, resultat net, operations). */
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

/** Total d'un rapport pour une categorie et un type. */
export interface RapportCategorieDto {
  categorie: string;
  type: 'RECETTE' | 'DEPENSE';
  montant: number;
}

/** Point d'evolution periodique d'un rapport. */
export interface RapportPointDto {
  periode: string;
  recettes: number;
  depenses: number;
  resultatNet: number;
}

/** Rapport detaille : resume, comparaison, evolution et repartition par categorie. */
export interface RapportDetailleDto {
  resume: RapportResumeDto;
  comparaison: RapportResumeDto;
  evolution: RapportPointDto[];
  categories: RapportCategorieDto[];
}

/** Metadonnees d'une piece jointe PDF. */
export interface PieceJointeDto {
  id: string;
  typeMime: string;
  tailleOctets: number;
  creeLe: string;
}

/** Tiers client ou fournisseur avec solde du et etat d'archivage. */
export interface TiersDto {
  id: string;
  type: 'CLIENT' | 'FOURNISSEUR';
  nom: string;
  telephone?: string;
  adresse?: string;
  archive: boolean;
  soldeDu: number;
}

/** Donnees de creation d'un tiers. */
export interface TiersCreation {
  type: 'CLIENT' | 'FOURNISSEUR';
  nom: string;
  telephone?: string;
  adresse?: string;
}

/** Donnees de modification d'un tiers. */
export interface TiersModification {
  nom: string;
  telephone?: string;
  adresse?: string;
}

/** Resume leger d'un tiers pour les listes et relations. */
export interface TiersResumeDto {
  id: string;
  nom: string;
  type: string;
}

/** Ligne de facture (libelle, quantite, prix unitaire). */
export interface LigneFacture {
  libelle: string;
  quantite: number;
  prixUnitaire: number;
}

/** Facture complete (sens, numero, tiers, dates, lignes, totaux, etat, reglements, pieces). */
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

/** Donnees de creation d'une facture (vente/achat, lignes, brouillon...). */
export interface CreationFacture {
  sens: 'VENTE' | 'ACHAT';
  numero: string;
  tiersId: string;
  dateEmission: string;
  dateEcheance: string;
  lignes: LigneFacture[];
}

/** Donnees d'ajout d'un reglement a une facture. */
export interface CreationReglement {
  montant: number;
  categorieId: string;
  moyen: 'ESPECES' | 'MOBILE_MONEY' | 'AUTRE';
  dateReglement: string;
}

/** Motif d'annulation d'un reglement. */
export interface AnnulationReglement {
  motif: string;
}

/** Reglement de facture (montant, moyen, date, annulation, operation liee). */
export interface ReglementDto {
  id: string;
  montant: number;
  moyen: string;
  dateReglement: string;
  annule: boolean;
  operationId: string;
}

/** Synthese des creances clients et dettes fournisseurs, avec retards. */
export interface FactureSyntheseDto {
  creancesClients: number;
  creancesEnRetard: number;
  nbFacturesVenteEnRetard: number;
  dettesFournisseurs: number;
  dettesEnRetard: number;
  nbFacturesAchatEnRetard: number;
}

/** Donnees de creation d'un abonnement metier recurrent. */
export interface CreationAbonnementMetier {
  tiersId: string;
  prestation: string;
  montant: number;
  dateDebut: string;
  jourFacturation: number;
}

/** Abonnement metier recurrent d'un tiers (prestation, montant, rappels, statut). */
export interface AbonnementMetierDto {
  id: string;
  tiers: TiersResumeDto;
  prestation: string;
  montant: number;
  dateDebut: string;
  jourFacturation: number;
  statut: 'ACTIF' | 'PAUSE' | 'TERMINE';
  dernierRappel?: string | null;
  rappelDu: boolean;
}

/** Demande d'export (format, periode, statut, expiration). */
export interface ExportDemandeDto {
  id: string;
  format: 'XLSX' | 'CSV';
  du: string;
  au: string;
  statut: string;
  expireLe?: string | null;
  creeLe: string;
}

/** Parametres de generation d'un export (periode, format, filtres). */
export interface CreationExport {
  du: string;
  au: string;
  format: 'XLSX' | 'CSV';
  destination?: 'TOUTES' | 'ACTIVITE' | 'FOYER';
  type?: 'RECETTE' | 'DEPENSE';
  categorieId?: string;
  tiersId?: string;
}

/** Badge d'epargne ou de defi. */
export interface BadgeDto {
  code: string;
  titre: string;
  description: string;
  obtenu: boolean;
}

/** Budget mensuel d'une categorie (plafond, consommation, pourcentage, seuil). */
export interface BudgetDto {
  id: string;
  categorie: CategorieDto;
  periode: string;
  plafond: number;
  consomme: number;
  pct: number;
  seuilPct: number;
}

/** Donnees de creation d'un budget mensuel. */
export interface CreationBudget {
  categorieId: string;
  periode: string;
  plafond: number;
  seuilPct: number;
}

/** Donnees de modification d'un budget (plafond, seuil). */
export interface ModificationBudget {
  plafond: number;
  seuilPct: number;
}

/** Noeud d'epargne (objectif) avec cible, epargne, pourcentage, date cible et statut. */
export interface NoeudDto {
  id: string;
  nom: string;
  cible: number;
  epargne: number;
  pct: number;
  dateCible: string;
  statut: 'EN_COURS' | 'ATTEINT' | 'CLOS' | 'SUSPENDU_OFFRE';
}

/** Versement sur un noeud d'epargne. */
export interface VersementDto {
  id: string;
  montant: number;
  moyen: string;
  dateVersement: string;
}

/** Donnees de creation/modification d'un noeud d'epargne. */
export interface NoeudCreation {
  nom: string;
  cible: number;
  dateCible: string;
}

/** Alias du contrat de modification d'un noeud d'epargne. */
export type NoeudModification = NoeudCreation;

/** Donnees de versement sur un noeud d'epargne. */
export interface VersementCreation {
  montant: number;
  moyen: 'ESPECES' | 'MOBILE_MONEY' | 'AUTRE';
  dateVersement: string;
}

/** Tontine (cotisation, frequence, membres, rang, statut, cumuls, tour courant). */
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

/** Cotisation de tontine (tour, sens, montant, moyen). */
export interface CotisationDto {
  id: string;
  tour: number;
  sens: 'VERSEE' | 'RECUE';
  montant: number;
  moyen: string;
}

/** Defi d'epargne hebdomadaire (type, cible, realise, pourcentage, statut). */
export interface DefiDto {
  id: string;
  type: 'VENTES_MIN' | 'DEPENSES_MAX';
  cible: number;
  realise: number;
  pct: number;
  statut: 'ACTIF' | 'ATTEINT' | 'NON_ATTEINT' | 'ANNULE';
  semaineDebut: string;
}

/** Donnees du tableau de bord (totaux, courbe, dernieres operations, alertes, notifications). */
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

/** Point de la courbe d'evolution du cumul. */
export interface PointCourbe {
  jour: string;
  cumul: number;
}

/** Alerte de budget (type, categorie, pourcentage). */
export interface AlerteDto {
  type: 'BUDGET_SEUIL' | 'BUDGET_100';
  categorie: string;
  pct: number;
}

/** Notification in-app (type, titre, corps, cible, etat lu, date). */
export interface NotificationDto {
  id: string;
  type: string;
  titre: string;
  corps?: string;
  cible?: string;
  lue: boolean;
  creeLe: string;
}

/** Lot d'operations/corrections envoye par le client hors ligne. */
export interface LotSynchro {
  operations: OperationSynchro[];
}

/** Element de synchronisation (creation ou correction) avec version de base. */
export interface OperationSynchro {
  type: 'OPERATION' | 'CORRECTION';
  charge: Record<string, unknown>;
  cibleId?: string;
  versionBase?: number;
}

/** Resultat serveur pour un element de synchronisation (statut, code, etat serveur). */
export interface ResultatSynchro {
  id: string;
  resultat: 'CREEE' | 'DEJA_PRESENTE' | 'CONFLIT' | 'REFUSEE';
  code?: string;
  serveur?: OperationDto;
}

/** Abonnement PREMIUM du compte (statut, periode, prix, motif de refus). */
export interface AbonnementDto {
  id: string;
  statut: 'AUCUN' | 'EN_ATTENTE' | 'ACTIF' | 'EXPIRE' | 'RESILIE' | 'REFUSE';
  debut?: string;
  fin?: string;
  prix: number;
  motifRefus?: string;
  creeLe: string;
}

/** Employe du compte (nom, telephone, actif, mot de passe provisoire). */
export interface EmployeDto {
  id: string;
  nom: string;
  telephone: string;
  actif: boolean;
  mdpProvisoire: boolean;
}

/** Export genere (statut, URL, expiration). */
export interface ExportDto {
  id: string;
  statut: 'EN_COURS' | 'PRET' | 'ECHEC' | 'EXPIRE';
  url?: string;
  expireLe?: string;
}

/** Demande RGPD (export/suppression) avec statut, echeance et motif de traitement. */
export interface DemandeDonneesDto {
  id: string;
  type: 'EXPORT' | 'SUPPRESSION';
  statut: 'RECUE' | 'EN_RETRACTATION' | 'EN_COURS' | 'TRAITEE' | 'ANNULEE' | 'REFUSEE';
  echeance: string;
  creeLe: string;
  motifTraitement?: string;
}

/** Vue admin masquee d'un compte (nom/telephone masques, offre, statut, blocage). */
export interface CompteAdminDto {
  id: string;
  nomMasque: string;
  telephoneMasque: string;
  offre: string;
  statut: string;
  derniereConnexion?: string;
  bloque: boolean;
}

/** Reglage global administrable (cle, valeur, description, version). */
export interface ReglageDto {
  cle: string;
  valeur: string;
  description?: string;
  version: number;
}

/** Enveloppe de pagination generique (contenu, page, taille, total). */
export interface PageReponse<T> {
  contenu: T[];
  page: number;
  taille: number;
  total: number;
}
