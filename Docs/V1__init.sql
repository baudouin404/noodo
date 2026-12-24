-- NOODO V1__init.sql — PostgreSQL 16
CREATE EXTENSION IF NOT EXISTS citext;

-- UUID v7 généré par l'application (Java: com.github.f4b6a3 uuid-creator).

CREATE TABLE compte (
  id uuid PRIMARY KEY,
  type text NOT NULL CHECK (type IN ('UTILISATRICE','SYSTEME')),
  nom_commerce text,
  activite text,
  offre text NOT NULL DEFAULT 'GRATUIT' CHECK (offre IN ('GRATUIT','PREMIUM')),
  statut text NOT NULL DEFAULT 'ACTIF' CHECK (statut IN ('ACTIF','SUSPENDU','SUPPRESSION_DEMANDEE','ANONYMISE')),
  fuseau text NOT NULL DEFAULT 'Africa/Ouagadougou',
  cree_le timestamptz NOT NULL DEFAULT now()
);
COMMENT ON TABLE compte IS 'Compte (tenant). Une utilisatrice propriétaire = un compte ; un compte SYSTEME porte les données globales.';

CREATE TABLE utilisateur (
  id uuid PRIMARY KEY,
  compte_id uuid REFERENCES compte(id),
  role text NOT NULL CHECK (role IN ('PROPRIETAIRE','EMPLOYE','ADMIN','SUPPORT')),
  nom text NOT NULL,
  telephone text UNIQUE CHECK (telephone ~ '^\+226[0-9]{8}$'),
  email citext UNIQUE,
  mdp_hash text NOT NULL,
  mfa_secret text,
  mfa_actif boolean NOT NULL DEFAULT false,
  echecs_consecutifs int NOT NULL DEFAULT 0 CHECK (echecs_consecutifs>=0),
  bloque_jusqua timestamptz,
  mdp_provisoire boolean NOT NULL DEFAULT false,
  actif boolean NOT NULL DEFAULT true,
  derniere_connexion timestamptz,
  cree_le timestamptz NOT NULL DEFAULT now(),
  CHECK ((role IN ('ADMIN','SUPPORT') AND compte_id IS NULL) OR (role IN ('PROPRIETAIRE','EMPLOYE') AND compte_id IS NOT NULL))
);
COMMENT ON TABLE utilisateur IS 'Personne qui se connecte (propriétaire, employée, administrateur).';
CREATE INDEX ix_utilisateur_1 ON utilisateur (compte_id);

CREATE TABLE consentement (
  id uuid PRIMARY KEY,
  compte_id uuid NOT NULL REFERENCES compte(id),
  utilisateur_id uuid NOT NULL REFERENCES utilisateur(id),
  type text NOT NULL CHECK (type IN ('TRAITEMENT','MESSAGES')),
  accepte boolean NOT NULL,
  version_texte text NOT NULL,
  donne_le timestamptz NOT NULL DEFAULT now()
);
COMMENT ON TABLE consentement IS 'Consentements horodatés (loi 010-2004).';
CREATE INDEX ix_consentement_1 ON consentement (compte_id);

CREATE TABLE jeton_rafraichissement (
  id uuid PRIMARY KEY,
  utilisateur_id uuid NOT NULL REFERENCES utilisateur(id),
  famille_id uuid NOT NULL,
  hash text NOT NULL UNIQUE,
  appareil text,
  ip inet,
  expire_le timestamptz NOT NULL,
  revoque_le timestamptz,
  remplace_par uuid,
  cree_le timestamptz NOT NULL DEFAULT now()
);
COMMENT ON TABLE jeton_rafraichissement IS 'Jetons de rafraîchissement rotatifs (hash SHA-256).';
CREATE INDEX ix_jeton_rafraichissement_1 ON jeton_rafraichissement (utilisateur_id);

CREATE TABLE reinitialisation_mdp (
  id uuid PRIMARY KEY,
  utilisateur_id uuid NOT NULL REFERENCES utilisateur(id),
  code_hash text NOT NULL,
  expire_le timestamptz NOT NULL,
  utilise_le timestamptz,
  essais int NOT NULL DEFAULT 0,
  genere_par uuid NOT NULL REFERENCES utilisateur(id),
  cree_le timestamptz NOT NULL DEFAULT now()
);
COMMENT ON TABLE reinitialisation_mdp IS 'Codes de réinitialisation générés par le support.';
CREATE INDEX ix_reinitialisation_mdp_1 ON reinitialisation_mdp (utilisateur_id);

CREATE TABLE categorie (
  id uuid PRIMARY KEY,
  compte_id uuid NOT NULL REFERENCES compte(id),
  nom text NOT NULL CHECK (char_length(nom) BETWEEN 2 AND 60),
  type text NOT NULL CHECK (type IN ('RECETTE','DEPENSE')),
  systeme boolean NOT NULL DEFAULT false,
  active boolean NOT NULL DEFAULT true,
  cree_le timestamptz NOT NULL DEFAULT now()
);
COMMENT ON TABLE categorie IS 'Catégories de recette/dépense du compte.';
CREATE UNIQUE INDEX uq_categorie_26 ON categorie (compte_id, type, lower(nom));
CREATE INDEX ix_categorie_1 ON categorie (compte_id);

CREATE TABLE categorie_modele (
  id uuid PRIMARY KEY,
  nom text NOT NULL,
  type text NOT NULL CHECK (type IN ('RECETTE','DEPENSE')),
  type_activite text NOT NULL DEFAULT 'TOUS' CHECK (type_activite IN ('VENTE','SERVICE','AUTRE','TOUS')),
  active boolean NOT NULL DEFAULT true
);
COMMENT ON TABLE categorie_modele IS 'Catégories modèles globales copiées à l’inscription.';

CREATE TABLE unite (
  id uuid PRIMARY KEY,
  compte_id uuid REFERENCES compte(id),
  libelle text NOT NULL,
  active boolean NOT NULL DEFAULT true
);
COMMENT ON TABLE unite IS 'Unités de quantité ; compte_id NULL = globale.';
CREATE INDEX ix_unite_1 ON unite (compte_id);

CREATE TABLE tiers (
  id uuid PRIMARY KEY,
  compte_id uuid NOT NULL REFERENCES compte(id),
  type text NOT NULL CHECK (type IN ('CLIENT','FOURNISSEUR')),
  nom text NOT NULL CHECK (char_length(nom) BETWEEN 2 AND 80),
  telephone text,
  adresse text,
  archive boolean NOT NULL DEFAULT false,
  cree_le timestamptz NOT NULL DEFAULT now()
);
COMMENT ON TABLE tiers IS 'Clients et fournisseurs.';
CREATE INDEX ix_tiers_1 ON tiers (compte_id);
CREATE INDEX ix_tiers_2 ON tiers (compte_id, lower(nom));

CREATE TABLE operation (
  id uuid PRIMARY KEY,
  compte_id uuid NOT NULL REFERENCES compte(id),
  type text NOT NULL CHECK (type IN ('RECETTE','DEPENSE','VERSEMENT_NOEUD')),
  montant bigint NOT NULL CHECK (montant > 0 AND montant <= 100000000),
  categorie_id uuid REFERENCES categorie(id),
  moyen text NOT NULL CHECK (moyen IN ('ESPECES','MOBILE_MONEY','AUTRE')),
  date_operation date NOT NULL,
  libelle text CHECK (char_length(libelle)<=80),
  tiers_id uuid REFERENCES tiers(id),
  quantite int CHECK (quantite>0),
  unite_id uuid REFERENCES unite(id),
  statut text NOT NULL DEFAULT 'CONFIRMEE' CHECK (statut IN ('CONFIRMEE','ANNULEE')),
  est_annulation boolean NOT NULL DEFAULT false,
  annulation_de_id uuid REFERENCES operation(id),
  corrige_de_id uuid REFERENCES operation(id),
  motif text,
  saisi_par uuid NOT NULL REFERENCES utilisateur(id),
  origine text NOT NULL DEFAULT 'MOBILE' CHECK (origine IN ('MOBILE','WEB','REGLEMENT','JOB','SYSTEME')),
  version int NOT NULL DEFAULT 1,
  cree_le timestamptz NOT NULL DEFAULT now(),
  recu_le timestamptz NOT NULL DEFAULT now(),
  CHECK ((est_annulation = false) OR (annulation_de_id IS NOT NULL AND motif IS NOT NULL)),
  CHECK (categorie_id IS NOT NULL OR type='VERSEMENT_NOEUD')
);
COMMENT ON TABLE operation IS 'Recette ou dépense. Jamais modifiée ni supprimée (contrepassation).';
CREATE INDEX ix_operation_1 ON operation (compte_id, date_operation DESC);
CREATE INDEX ix_operation_2 ON operation (compte_id, categorie_id, date_operation);
CREATE INDEX ix_operation_3 ON operation (compte_id, tiers_id);
CREATE INDEX ix_operation_4 ON operation (compte_id, saisi_par);

CREATE TABLE operation_historique (
  id bigserial PRIMARY KEY,
  compte_id uuid NOT NULL REFERENCES compte(id),
  operation_id uuid NOT NULL REFERENCES operation(id),
  evenement text NOT NULL CHECK (evenement IN ('CREEE','ANNULEE','CORRIGEE','CONFLIT_RESOLU')),
  acteur_id uuid REFERENCES utilisateur(id),
  details jsonb,
  cree_le timestamptz NOT NULL DEFAULT now()
);
COMMENT ON TABLE operation_historique IS 'Trace append-only de chaque événement sur une opération.';
CREATE INDEX ix_operation_historique_1 ON operation_historique (operation_id);

CREATE TABLE facture (
  id uuid PRIMARY KEY,
  compte_id uuid NOT NULL REFERENCES compte(id),
  sens text NOT NULL CHECK (sens IN ('VENTE','ACHAT')),
  numero text NOT NULL,
  tiers_id uuid NOT NULL REFERENCES tiers(id),
  date_emission date NOT NULL,
  date_echeance date NOT NULL,
  total bigint NOT NULL CHECK (total>0),
  brouillon boolean NOT NULL DEFAULT false,
  annulee boolean NOT NULL DEFAULT false,
  lignes jsonb NOT NULL,
  cree_par uuid NOT NULL REFERENCES utilisateur(id),
  cree_le timestamptz NOT NULL DEFAULT now(),
  CHECK (date_echeance >= date_emission)
);
COMMENT ON TABLE facture IS 'Facture client (créance) ou fournisseur (dette). L’état est calculé par la vue v_facture_etat.';
CREATE UNIQUE INDEX uq_facture_54 ON facture (compte_id, sens, tiers_id, numero);
CREATE INDEX ix_facture_1 ON facture (compte_id, date_echeance);
CREATE INDEX ix_facture_2 ON facture (tiers_id);

CREATE TABLE piece_jointe (
  id uuid PRIMARY KEY,
  compte_id uuid NOT NULL REFERENCES compte(id),
  operation_id uuid REFERENCES operation(id),
  facture_id uuid REFERENCES facture(id),
  cle_s3 text NOT NULL,
  type_mime text NOT NULL CHECK (type_mime IN ('image/jpeg','image/png','application/pdf')),
  taille_octets int NOT NULL CHECK (taille_octets BETWEEN 1 AND 5242880),
  cree_le timestamptz NOT NULL DEFAULT now(),
  CHECK ((operation_id IS NOT NULL) <> (facture_id IS NOT NULL))
);
COMMENT ON TABLE piece_jointe IS 'Fichier rattaché à une opération (S3).';
CREATE INDEX ix_piece_jointe_1 ON piece_jointe (operation_id);
CREATE INDEX ix_piece_jointe_2 ON piece_jointe (facture_id);

CREATE TABLE reglement (
  id uuid PRIMARY KEY,
  compte_id uuid NOT NULL REFERENCES compte(id),
  facture_id uuid NOT NULL REFERENCES facture(id),
  montant bigint NOT NULL CHECK (montant>0),
  moyen text NOT NULL CHECK (moyen IN ('ESPECES','MOBILE_MONEY','AUTRE')),
  date_reglement date NOT NULL,
  operation_id uuid NOT NULL REFERENCES operation(id),
  annule boolean NOT NULL DEFAULT false,
  cree_le timestamptz NOT NULL DEFAULT now()
);
COMMENT ON TABLE reglement IS 'Règlement (partiel ou total) d’une facture client ou fournisseur.';
CREATE INDEX ix_reglement_1 ON reglement (facture_id);

CREATE TABLE abonnement_metier (
  id uuid PRIMARY KEY,
  compte_id uuid NOT NULL REFERENCES compte(id),
  tiers_id uuid NOT NULL REFERENCES tiers(id),
  prestation text NOT NULL CHECK (char_length(prestation) BETWEEN 2 AND 80),
  montant bigint NOT NULL CHECK (montant>0),
  date_debut date NOT NULL,
  jour_facturation int NOT NULL CHECK (jour_facturation BETWEEN 1 AND 28),
  statut text NOT NULL DEFAULT 'ACTIF' CHECK (statut IN ('ACTIF','PAUSE','TERMINE')),
  dernier_rappel date,
  cree_le timestamptz NOT NULL DEFAULT now()
);
COMMENT ON TABLE abonnement_metier IS 'Abonnement métier : prestation récurrente vendue à un client (F19). Aucune facturation automatique.';
CREATE INDEX ix_abonnement_metier_1 ON abonnement_metier (compte_id);
CREATE INDEX ix_abonnement_metier_2 ON abonnement_metier (tiers_id);

CREATE TABLE budget (
  id uuid PRIMARY KEY,
  compte_id uuid NOT NULL REFERENCES compte(id),
  categorie_id uuid NOT NULL REFERENCES categorie(id),
  periode char(7) NOT NULL CHECK (periode ~ '^[0-9]{4}-(0[1-9]|1[0-2])$'),
  plafond bigint NOT NULL CHECK (plafond>0),
  seuil_pct int NOT NULL DEFAULT 80 CHECK (seuil_pct BETWEEN 50 AND 99),
  cree_le timestamptz NOT NULL DEFAULT now()
);
COMMENT ON TABLE budget IS 'Plafond mensuel par catégorie.';
CREATE UNIQUE INDEX uq_budget_74 ON budget (compte_id, categorie_id, periode);
CREATE INDEX ix_budget_1 ON budget (compte_id, periode);

CREATE TABLE alerte (
  id uuid PRIMARY KEY,
  compte_id uuid NOT NULL REFERENCES compte(id),
  budget_id uuid NOT NULL REFERENCES budget(id) ON DELETE CASCADE,
  seuil text NOT NULL CHECK (seuil IN ('SEUIL','100')),
  emise_le timestamptz NOT NULL DEFAULT now()
);
COMMENT ON TABLE alerte IS 'Alerte déjà émise (une par seuil et période).';
CREATE UNIQUE INDEX uq_alerte_79 ON alerte (budget_id, seuil);

CREATE TABLE defi (
  id uuid PRIMARY KEY,
  compte_id uuid NOT NULL REFERENCES compte(id),
  type text NOT NULL CHECK (type IN ('VENTES_MIN','DEPENSES_MAX')),
  cible bigint NOT NULL CHECK (cible>0),
  semaine_debut date NOT NULL CHECK (extract(isodow from semaine_debut)=1),
  statut text NOT NULL DEFAULT 'ACTIF' CHECK (statut IN ('ACTIF','ATTEINT','NON_ATTEINT','ANNULE')),
  realise bigint NOT NULL DEFAULT 0,
  cree_le timestamptz NOT NULL DEFAULT now()
);
COMMENT ON TABLE defi IS 'Défi hebdomadaire.';
CREATE UNIQUE INDEX uq_defi_83 ON defi (compte_id, semaine_debut) WHERE statut IN ('ACTIF','ATTEINT','NON_ATTEINT');
CREATE INDEX ix_defi_1 ON defi (compte_id, semaine_debut);

CREATE TABLE noeud (
  id uuid PRIMARY KEY,
  compte_id uuid NOT NULL REFERENCES compte(id),
  nom text NOT NULL CHECK (char_length(nom) BETWEEN 2 AND 60),
  cible bigint NOT NULL CHECK (cible>0),
  date_cible date NOT NULL,
  statut text NOT NULL DEFAULT 'EN_COURS' CHECK (statut IN ('EN_COURS','ATTEINT','CLOS','SUSPENDU_OFFRE')),
  cree_le timestamptz NOT NULL DEFAULT now()
);
COMMENT ON TABLE noeud IS 'Objectif d’épargne.';
CREATE INDEX ix_noeud_1 ON noeud (compte_id);

CREATE TABLE versement (
  id uuid PRIMARY KEY,
  compte_id uuid NOT NULL REFERENCES compte(id),
  noeud_id uuid NOT NULL REFERENCES noeud(id),
  montant bigint NOT NULL CHECK (montant>0),
  moyen text NOT NULL CHECK (moyen IN ('ESPECES','MOBILE_MONEY','AUTRE')),
  date_versement date NOT NULL,
  operation_id uuid REFERENCES operation(id),
  cree_le timestamptz NOT NULL DEFAULT now()
);
COMMENT ON TABLE versement IS 'Versement dans un Nœud.';
CREATE INDEX ix_versement_1 ON versement (noeud_id);

CREATE TABLE tontine (
  id uuid PRIMARY KEY,
  compte_id uuid NOT NULL REFERENCES compte(id),
  nom text NOT NULL,
  montant_cotisation bigint NOT NULL CHECK (montant_cotisation>0),
  frequence text NOT NULL CHECK (frequence IN ('HEBDOMADAIRE','MENSUELLE')),
  nb_membres int NOT NULL CHECK (nb_membres BETWEEN 2 AND 50),
  mon_rang int NOT NULL CHECK (mon_rang>=1),
  date_debut date NOT NULL,
  statut text NOT NULL DEFAULT 'ACTIVE' CHECK (statut IN ('ACTIVE','TERMINEE','SUSPENDUE_OFFRE')),
  cree_le timestamptz NOT NULL DEFAULT now(),
  CHECK (mon_rang <= nb_membres)
);
COMMENT ON TABLE tontine IS 'Tontine de l’utilisatrice.';
CREATE INDEX ix_tontine_1 ON tontine (compte_id);

CREATE TABLE cotisation (
  id uuid PRIMARY KEY,
  compte_id uuid NOT NULL REFERENCES compte(id),
  tontine_id uuid NOT NULL REFERENCES tontine(id),
  tour int NOT NULL CHECK (tour>=1),
  sens text NOT NULL CHECK (sens IN ('VERSEE','RECUE')),
  montant bigint NOT NULL CHECK (montant>0),
  moyen text NOT NULL CHECK (moyen IN ('ESPECES','MOBILE_MONEY','AUTRE')),
  operation_id uuid NOT NULL REFERENCES operation(id),
  cree_le timestamptz NOT NULL DEFAULT now()
);
COMMENT ON TABLE cotisation IS 'Cotisation d’un tour.';
CREATE UNIQUE INDEX uq_cotisation_100 ON cotisation (tontine_id, tour, sens);

CREATE TABLE abonnement (
  id uuid PRIMARY KEY,
  compte_id uuid NOT NULL REFERENCES compte(id),
  statut text NOT NULL CHECK (statut IN ('EN_ATTENTE','ACTIF','EXPIRE','RESILIE','REFUSE')),
  debut timestamptz,
  fin timestamptz,
  valide_par uuid REFERENCES utilisateur(id),
  motif_refus text,
  prix_fcfa int NOT NULL DEFAULT 1000,
  cree_le timestamptz NOT NULL DEFAULT now()
);
COMMENT ON TABLE abonnement IS 'Abonnement Premium.';
CREATE INDEX ix_abonnement_1 ON abonnement (compte_id);
CREATE INDEX ix_abonnement_2 ON abonnement (statut);

CREATE TABLE reglage (
  cle text PRIMARY KEY,
  valeur text NOT NULL,
  description text,
  modifie_le timestamptz NOT NULL DEFAULT now(),
  modifie_par uuid REFERENCES utilisateur(id)
);
COMMENT ON TABLE reglage IS 'Réglages globaux (clé/valeur).';

CREATE TABLE parametre_version (
  id bigserial PRIMARY KEY,
  entite text NOT NULL CHECK (entite IN ('REGLAGE','CATEGORIE_MODELE','UNITE','COMPTE')),
  entite_id text NOT NULL,
  version int NOT NULL CHECK (version>=1),
  avant jsonb,
  apres jsonb NOT NULL,
  modifie_par uuid NOT NULL REFERENCES utilisateur(id),
  cree_le timestamptz NOT NULL DEFAULT now()
);
COMMENT ON TABLE parametre_version IS 'Versionnage de chaque modification des paramètres administrables (EX-26), append-only.';
CREATE INDEX ix_parametre_version_1 ON parametre_version (entite, entite_id, version);

CREATE TABLE reglage_compte (
  compte_id uuid PRIMARY KEY REFERENCES compte(id),
  heure_rapport time NOT NULL DEFAULT '19:00',
  rapport_actif boolean NOT NULL DEFAULT true,
  seuil_budget_defaut int NOT NULL DEFAULT 80 CHECK (seuil_budget_defaut BETWEEN 50 AND 99),
  alertes_retard_actives boolean NOT NULL DEFAULT true
);
COMMENT ON TABLE reglage_compte IS 'Réglages propres au compte.';

CREATE TABLE droit_offre (
  offre text NOT NULL CHECK (offre IN ('GRATUIT','PREMIUM')),
  ressource text NOT NULL,
  limite int
);
COMMENT ON TABLE droit_offre IS 'Limites par offre.';
CREATE UNIQUE INDEX uq_droit_offre_119 ON droit_offre (offre, ressource);

CREATE TABLE notification (
  id uuid PRIMARY KEY,
  compte_id uuid NOT NULL REFERENCES compte(id),
  type text NOT NULL CHECK (type IN ('BUDGET_SEUIL','BUDGET_100','FACTURE_RETARD','DEFI','RAPPORT_SOIR','PREMIUM','SYSTEME')),
  titre text NOT NULL,
  corps text,
  cible text,
  lue_le timestamptz,
  cree_le timestamptz NOT NULL DEFAULT now()
);
COMMENT ON TABLE notification IS 'Notification utilisatrice.';
CREATE INDEX ix_notification_1 ON notification (compte_id, cree_le DESC);

CREATE TABLE lot_synchro (
  id uuid PRIMARY KEY,
  compte_id uuid NOT NULL REFERENCES compte(id),
  cle_idempotence text NOT NULL,
  nb_operations int NOT NULL CHECK (nb_operations BETWEEN 1 AND 50),
  resultat jsonb NOT NULL,
  cree_le timestamptz NOT NULL DEFAULT now()
);
COMMENT ON TABLE lot_synchro IS 'Lot de synchronisation reçu.';
CREATE UNIQUE INDEX uq_lot_synchro_127 ON lot_synchro (compte_id, cle_idempotence);

CREATE TABLE cle_idempotence_requete (
  cle text PRIMARY KEY,
  compte_id uuid NOT NULL REFERENCES compte(id),
  empreinte text NOT NULL,
  statut_http int NOT NULL,
  reponse jsonb,
  expire_le timestamptz NOT NULL
);
COMMENT ON TABLE cle_idempotence_requete IS 'Rejeu des requêtes POST (en-tête Idempotency-Key).';

CREATE TABLE outbox (
  id bigserial PRIMARY KEY,
  compte_id uuid,
  type text NOT NULL,
  charge jsonb NOT NULL,
  traite_le timestamptz,
  tentatives int NOT NULL DEFAULT 0,
  cree_le timestamptz NOT NULL DEFAULT now()
);
COMMENT ON TABLE outbox IS 'Événements à publier (transactional outbox).';
CREATE INDEX ix_outbox_1 ON outbox (traite_le NULLS FIRST, id);

CREATE TABLE export_demande (
  id uuid PRIMARY KEY,
  compte_id uuid NOT NULL REFERENCES compte(id),
  format text NOT NULL CHECK (format IN ('XLSX','CSV')),
  du date NOT NULL,
  au date NOT NULL,
  statut text NOT NULL DEFAULT 'EN_COURS' CHECK (statut IN ('EN_COURS','PRET','ECHEC','EXPIRE')),
  cle_s3 text,
  expire_le timestamptz,
  cree_le timestamptz NOT NULL DEFAULT now(),
  CHECK (au >= du),
  CHECK (au - du <= 366)
);
COMMENT ON TABLE export_demande IS 'Demande d’export Excel/CSV.';

CREATE TABLE demande_donnees (
  id uuid PRIMARY KEY,
  compte_id uuid NOT NULL REFERENCES compte(id),
  type text NOT NULL CHECK (type IN ('EXPORT','SUPPRESSION')),
  statut text NOT NULL DEFAULT 'RECUE' CHECK (statut IN ('RECUE','EN_RETRACTATION','EN_COURS','TRAITEE','ANNULEE')),
  echeance date NOT NULL,
  traitee_le timestamptz,
  cree_le timestamptz NOT NULL DEFAULT now()
);
COMMENT ON TABLE demande_donnees IS 'Droits des personnes (export/suppression).';

CREATE TABLE journal_audit (
  id bigserial PRIMARY KEY,
  compte_id uuid,
  acteur_id uuid,
  action text NOT NULL,
  cible_type text,
  cible_id text,
  details jsonb,
  ip inet,
  cree_le timestamptz NOT NULL DEFAULT now()
);
COMMENT ON TABLE journal_audit IS 'Audit métier et administration (append-only).';
CREATE INDEX ix_journal_audit_1 ON journal_audit (compte_id, cree_le DESC);
CREATE INDEX ix_journal_audit_2 ON journal_audit (acteur_id);

CREATE TABLE journal_securite (
  id bigserial PRIMARY KEY,
  utilisateur_id uuid,
  evenement text NOT NULL CHECK (evenement IN ('CONNEXION_OK','CONNEXION_ECHEC','COMPTE_BLOQUE','MFA_ECHEC','MDP_CHANGE','MDP_REINITIALISE','JETON_REUTILISE','SESSION_REVOQUEE')),
  identifiant text,
  ip inet,
  agent text,
  cree_le timestamptz NOT NULL DEFAULT now()
);
COMMENT ON TABLE journal_securite IS 'Événements de sécurité (append-only).';
CREATE INDEX ix_journal_securite_1 ON journal_securite (cree_le DESC);

CREATE TABLE paiement (
  id uuid PRIMARY KEY,
  compte_id uuid NOT NULL REFERENCES compte(id),
  facture_id uuid REFERENCES facture(id),
  montant bigint NOT NULL CHECK (montant>0),
  statut text NOT NULL DEFAULT 'DECLARE' CHECK (statut IN ('DECLARE','INITIE','EN_ATTENTE','PAYE','ECHOUE')),
  reference_externe text UNIQUE,
  cree_le timestamptz NOT NULL DEFAULT now()
);
COMMENT ON TABLE paiement IS 'Paiement Mobile Money (désactivé en V1, structure prête).';

CREATE TABLE evenement_prestataire (
  id bigserial PRIMARY KEY,
  prestataire text NOT NULL,
  id_evenement text NOT NULL,
  signature_valide boolean NOT NULL,
  charge jsonb NOT NULL,
  traite_le timestamptz,
  cree_le timestamptz NOT NULL DEFAULT now()
);
COMMENT ON TABLE evenement_prestataire IS 'Webhooks reçus (désactivé en V1).';
CREATE UNIQUE INDEX uq_evenement_prestataire_156 ON evenement_prestataire (prestataire, id_evenement);


-- ===== VUES =====
CREATE VIEW v_facture_etat AS
SELECT f.id, f.compte_id, f.sens, f.numero, f.tiers_id, f.total,
       COALESCE(r.regle,0) AS regle,
       f.total - COALESCE(r.regle,0) AS reste,
       CASE
         WHEN f.annulee THEN 'ANNULEE'
         WHEN f.brouillon THEN 'BROUILLON'
         WHEN COALESCE(r.regle,0) >= f.total THEN 'SOLDEE'
         WHEN f.date_echeance < (now() AT TIME ZONE 'Africa/Ouagadougou')::date THEN 'EN_RETARD'
         WHEN COALESCE(r.regle,0) > 0 THEN 'PARTIELLEMENT_PAYEE'
         ELSE 'A_PAYER' END AS etat
FROM facture f
LEFT JOIN (SELECT facture_id, SUM(montant) AS regle FROM reglement WHERE NOT annule GROUP BY facture_id) r ON r.facture_id=f.id;

-- Opérations effectives : confirmées, non annulation, hors transferts internes.
CREATE VIEW v_operation_effective AS
SELECT * FROM operation WHERE statut='CONFIRMEE' AND NOT est_annulation AND type IN ('RECETTE','DEPENSE');

CREATE VIEW v_resultat_mensuel AS
SELECT compte_id, to_char(date_operation,'YYYY-MM') AS periode,
       COALESCE(SUM(montant) FILTER (WHERE type='RECETTE'),0) AS recettes,
       COALESCE(SUM(montant) FILTER (WHERE type='DEPENSE'),0) AS depenses,
       COALESCE(SUM(montant) FILTER (WHERE type='RECETTE'),0) - COALESCE(SUM(montant) FILTER (WHERE type='DEPENSE'),0) AS resultat_net
FROM v_operation_effective GROUP BY compte_id, to_char(date_operation,'YYYY-MM');

CREATE VIEW v_budget_consommation AS
SELECT b.id, b.compte_id, b.categorie_id, b.periode, b.plafond, b.seuil_pct,
       COALESCE(SUM(o.montant),0) AS consomme,
       ROUND(COALESCE(SUM(o.montant),0) * 100.0 / b.plafond, 1) AS pct
FROM budget b
LEFT JOIN v_operation_effective o ON o.compte_id=b.compte_id AND o.categorie_id=b.categorie_id AND o.type='DEPENSE'
     AND to_char(o.date_operation,'YYYY-MM')=b.periode
GROUP BY b.id;

CREATE VIEW v_noeud_progression AS
SELECT n.id, n.compte_id, n.nom, n.cible, COALESCE(SUM(v.montant),0) AS epargne,
       LEAST(100, ROUND(COALESCE(SUM(v.montant),0)*100.0/n.cible)) AS pct
FROM noeud n LEFT JOIN versement v ON v.noeud_id=n.id GROUP BY n.id;


-- ===== IMMUABILITÉ : opérations non modifiables/supprimables =====
CREATE FUNCTION trg_operation_immuable() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
  IF TG_OP='DELETE' THEN RAISE EXCEPTION 'OPERATION_NON_SUPPRIMABLE'; END IF;
  -- seule transition autorisée : statut CONFIRMEE -> ANNULEE (+ version)
  IF NEW.montant<>OLD.montant OR NEW.type<>OLD.type OR NEW.categorie_id IS DISTINCT FROM OLD.categorie_id
     OR NEW.date_operation<>OLD.date_operation OR NEW.compte_id<>OLD.compte_id OR NEW.moyen<>OLD.moyen
     OR NEW.est_annulation<>OLD.est_annulation OR NOT (OLD.statut='CONFIRMEE' AND NEW.statut='ANNULEE') THEN
    RAISE EXCEPTION 'OPERATION_IMMUABLE';
  END IF;
  RETURN NEW;
END $$;
CREATE TRIGGER operation_immuable BEFORE UPDATE OR DELETE ON operation FOR EACH ROW EXECUTE FUNCTION trg_operation_immuable();

-- ===== APPEND-ONLY =====
CREATE FUNCTION trg_append_only() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN RAISE EXCEPTION 'TABLE_APPEND_ONLY'; END $$;
CREATE TRIGGER ao_operation_historique BEFORE UPDATE OR DELETE ON operation_historique FOR EACH ROW EXECUTE FUNCTION trg_append_only();
CREATE TRIGGER ao_journal_audit BEFORE UPDATE OR DELETE ON journal_audit FOR EACH ROW EXECUTE FUNCTION trg_append_only();
CREATE TRIGGER ao_journal_securite BEFORE UPDATE OR DELETE ON journal_securite FOR EACH ROW EXECUTE FUNCTION trg_append_only();
CREATE TRIGGER ao_parametre_version BEFORE UPDATE OR DELETE ON parametre_version FOR EACH ROW EXECUTE FUNCTION trg_append_only();

-- ===== Règlement <= reste à payer =====
CREATE FUNCTION trg_reglement_plafond() RETURNS trigger LANGUAGE plpgsql AS $$
DECLARE v_total bigint; v_regle bigint;
BEGIN
  SELECT total INTO v_total FROM facture WHERE id=NEW.facture_id FOR UPDATE;
  SELECT COALESCE(SUM(montant),0) INTO v_regle FROM reglement WHERE facture_id=NEW.facture_id AND NOT annule;
  IF v_regle + NEW.montant > v_total THEN RAISE EXCEPTION 'REGLEMENT_SUPERIEUR_AU_RESTE'; END IF;
  RETURN NEW;
END $$;
CREATE TRIGGER reglement_plafond BEFORE INSERT ON reglement FOR EACH ROW EXECUTE FUNCTION trg_reglement_plafond();

-- ===== Cohérence du total de facture =====
CREATE FUNCTION trg_facture_lignes() RETURNS trigger LANGUAGE plpgsql AS $$
DECLARE s bigint; n int;
BEGIN
  n := jsonb_array_length(NEW.lignes);
  IF n < 1 OR n > 50 THEN RAISE EXCEPTION 'FACTURE_LIGNES_INVALIDES'; END IF;
  SELECT SUM((l->>'quantite')::bigint * (l->>'prix_unitaire')::bigint) INTO s FROM jsonb_array_elements(NEW.lignes) l;
  IF s IS DISTINCT FROM NEW.total THEN RAISE EXCEPTION 'FACTURE_TOTAL_INCOHERENT'; END IF;
  RETURN NEW;
END $$;
CREATE TRIGGER facture_lignes BEFORE INSERT OR UPDATE ON facture FOR EACH ROW EXECUTE FUNCTION trg_facture_lignes();

-- ===== Numérotation de facture par compte =====
CREATE TABLE sequence_facture (compte_id uuid NOT NULL REFERENCES compte(id), annee int NOT NULL, dernier int NOT NULL DEFAULT 0, PRIMARY KEY (compte_id, annee));
CREATE FUNCTION prochain_numero_facture(p_compte uuid) RETURNS text LANGUAGE plpgsql AS $$
DECLARE a int := extract(year from (now() AT TIME ZONE 'Africa/Ouagadougou'))::int; d int;
BEGIN
  INSERT INTO sequence_facture VALUES (p_compte, a, 1) ON CONFLICT (compte_id, annee) DO UPDATE SET dernier = sequence_facture.dernier + 1 RETURNING dernier INTO d;
  RETURN format('F-%s-%s', a, lpad(d::text,4,'0'));
END $$;


-- ===== DONNÉES DE RÉFÉRENCE =====
INSERT INTO compte (id, type, nom_commerce) VALUES ('00000000-0000-7000-8000-000000000000','SYSTEME','NOODO');
INSERT INTO droit_offre (offre, ressource, limite) VALUES
 ('GRATUIT','NOEUD',2),('GRATUIT','TONTINE',1),('GRATUIT','DEFI_SEMAINE',1),('GRATUIT','TACHE',5),('GRATUIT','EXPORT_EXCEL',0),('GRATUIT','EMPLOYE',0),('GRATUIT','BUDGET_PLAFOND',0),('GRATUIT','RAPPORT_DETAILLE',0),
 ('PREMIUM','NOEUD',NULL),('PREMIUM','TONTINE',NULL),('PREMIUM','DEFI_SEMAINE',NULL),('PREMIUM','TACHE',NULL),('PREMIUM','EXPORT_EXCEL',1),('PREMIUM','EMPLOYE',5),('PREMIUM','BUDGET_PLAFOND',1),('PREMIUM','RAPPORT_DETAILLE',1);
-- Pour EXPORT_EXCEL, EMPLOYE, BUDGET_PLAFOND, RAPPORT_DETAILLE : limite 0 = interdit, 1 ou NULL = autorisé (EMPLOYE : nombre maximal).
INSERT INTO reglage (cle, valeur, description) VALUES
 ('budget.seuil_defaut','80','Seuil d''alerte de budget (%)'),('rapport.heure_defaut','19:00','Heure du rapport du soir'),
 ('operation.plafond','100000000','Montant maximal par opération (FCFA)'),('premium.prix','1000','Prix mensuel Premium (FCFA)'),
 ('auth.echecs_max','5','Échecs avant blocage'),('auth.blocage_minutes','10','Durée du blocage'),('auth.code_mdp_minutes','30','Validité du code de réinitialisation'),
 ('synchro.lot_max','50','Taille maximale d''un lot'),('export.validite_heures','24','Validité du lien d''export');
INSERT INTO categorie_modele (id, nom, type, type_activite) VALUES
 (gen_random_uuid(),'Ventes','RECETTE','TOUS'),(gen_random_uuid(),'Services','RECETTE','SERVICE'),(gen_random_uuid(),'Autres recettes','RECETTE','TOUS'),
 (gen_random_uuid(),'Achats marchandises','DEPENSE','VENTE'),(gen_random_uuid(),'Transport','DEPENSE','TOUS'),(gen_random_uuid(),'Loyer','DEPENSE','TOUS'),
 (gen_random_uuid(),'Électricité et eau','DEPENSE','TOUS'),(gen_random_uuid(),'Salaires','DEPENSE','TOUS'),(gen_random_uuid(),'Communication','DEPENSE','TOUS'),(gen_random_uuid(),'Autres dépenses','DEPENSE','TOUS');
INSERT INTO unite (id, compte_id, libelle) VALUES
 (gen_random_uuid(),NULL,'pièce'),(gen_random_uuid(),NULL,'mètre'),(gen_random_uuid(),NULL,'kg'),(gen_random_uuid(),NULL,'sac'),(gen_random_uuid(),NULL,'paquet'),(gen_random_uuid(),NULL,'litre');

-- ===== ROW LEVEL SECURITY =====
-- L'application exécute SET LOCAL noodo.compte_id = '<uuid>' au début de chaque transaction.
DO $$ BEGIN IF NOT EXISTS (SELECT FROM pg_roles WHERE rolname='noodo_app') THEN CREATE ROLE noodo_app LOGIN; END IF; END $$; -- rôle de l'application (sans BYPASSRLS, non propriétaire)
DO $$ BEGIN IF NOT EXISTS (SELECT FROM pg_roles WHERE rolname='noodo_admin') THEN CREATE ROLE noodo_admin LOGIN BYPASSRLS; END IF; END $$; -- support/jobs d'administration (journalisé)
ALTER TABLE consentement ENABLE ROW LEVEL SECURITY; ALTER TABLE consentement FORCE ROW LEVEL SECURITY;
CREATE POLICY p_consentement ON consentement USING (compte_id = nullif(current_setting('noodo.compte_id', true),'')::uuid) WITH CHECK (compte_id = nullif(current_setting('noodo.compte_id', true),'')::uuid);
ALTER TABLE categorie ENABLE ROW LEVEL SECURITY; ALTER TABLE categorie FORCE ROW LEVEL SECURITY;
CREATE POLICY p_categorie ON categorie USING (compte_id = nullif(current_setting('noodo.compte_id', true),'')::uuid) WITH CHECK (compte_id = nullif(current_setting('noodo.compte_id', true),'')::uuid);
ALTER TABLE unite ENABLE ROW LEVEL SECURITY; ALTER TABLE unite FORCE ROW LEVEL SECURITY;
CREATE POLICY p_unite ON unite USING (compte_id IS NULL OR compte_id = nullif(current_setting('noodo.compte_id', true),'')::uuid) WITH CHECK (compte_id = nullif(current_setting('noodo.compte_id', true),'')::uuid);
ALTER TABLE tiers ENABLE ROW LEVEL SECURITY; ALTER TABLE tiers FORCE ROW LEVEL SECURITY;
CREATE POLICY p_tiers ON tiers USING (compte_id = nullif(current_setting('noodo.compte_id', true),'')::uuid) WITH CHECK (compte_id = nullif(current_setting('noodo.compte_id', true),'')::uuid);
ALTER TABLE operation ENABLE ROW LEVEL SECURITY; ALTER TABLE operation FORCE ROW LEVEL SECURITY;
CREATE POLICY p_operation ON operation USING (compte_id = nullif(current_setting('noodo.compte_id', true),'')::uuid) WITH CHECK (compte_id = nullif(current_setting('noodo.compte_id', true),'')::uuid);
ALTER TABLE operation_historique ENABLE ROW LEVEL SECURITY; ALTER TABLE operation_historique FORCE ROW LEVEL SECURITY;
CREATE POLICY p_operation_historique ON operation_historique USING (compte_id = nullif(current_setting('noodo.compte_id', true),'')::uuid) WITH CHECK (compte_id = nullif(current_setting('noodo.compte_id', true),'')::uuid);
ALTER TABLE facture ENABLE ROW LEVEL SECURITY; ALTER TABLE facture FORCE ROW LEVEL SECURITY;
CREATE POLICY p_facture ON facture USING (compte_id = nullif(current_setting('noodo.compte_id', true),'')::uuid) WITH CHECK (compte_id = nullif(current_setting('noodo.compte_id', true),'')::uuid);
ALTER TABLE piece_jointe ENABLE ROW LEVEL SECURITY; ALTER TABLE piece_jointe FORCE ROW LEVEL SECURITY;
CREATE POLICY p_piece_jointe ON piece_jointe USING (compte_id = nullif(current_setting('noodo.compte_id', true),'')::uuid) WITH CHECK (compte_id = nullif(current_setting('noodo.compte_id', true),'')::uuid);
ALTER TABLE reglement ENABLE ROW LEVEL SECURITY; ALTER TABLE reglement FORCE ROW LEVEL SECURITY;
CREATE POLICY p_reglement ON reglement USING (compte_id = nullif(current_setting('noodo.compte_id', true),'')::uuid) WITH CHECK (compte_id = nullif(current_setting('noodo.compte_id', true),'')::uuid);
ALTER TABLE abonnement_metier ENABLE ROW LEVEL SECURITY; ALTER TABLE abonnement_metier FORCE ROW LEVEL SECURITY;
CREATE POLICY p_abonnement_metier ON abonnement_metier USING (compte_id = nullif(current_setting('noodo.compte_id', true),'')::uuid) WITH CHECK (compte_id = nullif(current_setting('noodo.compte_id', true),'')::uuid);
ALTER TABLE budget ENABLE ROW LEVEL SECURITY; ALTER TABLE budget FORCE ROW LEVEL SECURITY;
CREATE POLICY p_budget ON budget USING (compte_id = nullif(current_setting('noodo.compte_id', true),'')::uuid) WITH CHECK (compte_id = nullif(current_setting('noodo.compte_id', true),'')::uuid);
ALTER TABLE alerte ENABLE ROW LEVEL SECURITY; ALTER TABLE alerte FORCE ROW LEVEL SECURITY;
CREATE POLICY p_alerte ON alerte USING (compte_id = nullif(current_setting('noodo.compte_id', true),'')::uuid) WITH CHECK (compte_id = nullif(current_setting('noodo.compte_id', true),'')::uuid);
ALTER TABLE defi ENABLE ROW LEVEL SECURITY; ALTER TABLE defi FORCE ROW LEVEL SECURITY;
CREATE POLICY p_defi ON defi USING (compte_id = nullif(current_setting('noodo.compte_id', true),'')::uuid) WITH CHECK (compte_id = nullif(current_setting('noodo.compte_id', true),'')::uuid);
ALTER TABLE noeud ENABLE ROW LEVEL SECURITY; ALTER TABLE noeud FORCE ROW LEVEL SECURITY;
CREATE POLICY p_noeud ON noeud USING (compte_id = nullif(current_setting('noodo.compte_id', true),'')::uuid) WITH CHECK (compte_id = nullif(current_setting('noodo.compte_id', true),'')::uuid);
ALTER TABLE versement ENABLE ROW LEVEL SECURITY; ALTER TABLE versement FORCE ROW LEVEL SECURITY;
CREATE POLICY p_versement ON versement USING (compte_id = nullif(current_setting('noodo.compte_id', true),'')::uuid) WITH CHECK (compte_id = nullif(current_setting('noodo.compte_id', true),'')::uuid);
ALTER TABLE tontine ENABLE ROW LEVEL SECURITY; ALTER TABLE tontine FORCE ROW LEVEL SECURITY;
CREATE POLICY p_tontine ON tontine USING (compte_id = nullif(current_setting('noodo.compte_id', true),'')::uuid) WITH CHECK (compte_id = nullif(current_setting('noodo.compte_id', true),'')::uuid);
ALTER TABLE cotisation ENABLE ROW LEVEL SECURITY; ALTER TABLE cotisation FORCE ROW LEVEL SECURITY;
CREATE POLICY p_cotisation ON cotisation USING (compte_id = nullif(current_setting('noodo.compte_id', true),'')::uuid) WITH CHECK (compte_id = nullif(current_setting('noodo.compte_id', true),'')::uuid);
ALTER TABLE abonnement ENABLE ROW LEVEL SECURITY; ALTER TABLE abonnement FORCE ROW LEVEL SECURITY;
CREATE POLICY p_abonnement ON abonnement USING (compte_id = nullif(current_setting('noodo.compte_id', true),'')::uuid) WITH CHECK (compte_id = nullif(current_setting('noodo.compte_id', true),'')::uuid);
ALTER TABLE reglage_compte ENABLE ROW LEVEL SECURITY; ALTER TABLE reglage_compte FORCE ROW LEVEL SECURITY;
CREATE POLICY p_reglage_compte ON reglage_compte USING (compte_id = nullif(current_setting('noodo.compte_id', true),'')::uuid) WITH CHECK (compte_id = nullif(current_setting('noodo.compte_id', true),'')::uuid);
ALTER TABLE notification ENABLE ROW LEVEL SECURITY; ALTER TABLE notification FORCE ROW LEVEL SECURITY;
CREATE POLICY p_notification ON notification USING (compte_id = nullif(current_setting('noodo.compte_id', true),'')::uuid) WITH CHECK (compte_id = nullif(current_setting('noodo.compte_id', true),'')::uuid);
ALTER TABLE lot_synchro ENABLE ROW LEVEL SECURITY; ALTER TABLE lot_synchro FORCE ROW LEVEL SECURITY;
CREATE POLICY p_lot_synchro ON lot_synchro USING (compte_id = nullif(current_setting('noodo.compte_id', true),'')::uuid) WITH CHECK (compte_id = nullif(current_setting('noodo.compte_id', true),'')::uuid);
ALTER TABLE cle_idempotence_requete ENABLE ROW LEVEL SECURITY; ALTER TABLE cle_idempotence_requete FORCE ROW LEVEL SECURITY;
CREATE POLICY p_cle_idempotence_requete ON cle_idempotence_requete USING (compte_id = nullif(current_setting('noodo.compte_id', true),'')::uuid) WITH CHECK (compte_id = nullif(current_setting('noodo.compte_id', true),'')::uuid);
ALTER TABLE export_demande ENABLE ROW LEVEL SECURITY; ALTER TABLE export_demande FORCE ROW LEVEL SECURITY;
CREATE POLICY p_export_demande ON export_demande USING (compte_id = nullif(current_setting('noodo.compte_id', true),'')::uuid) WITH CHECK (compte_id = nullif(current_setting('noodo.compte_id', true),'')::uuid);
ALTER TABLE demande_donnees ENABLE ROW LEVEL SECURITY; ALTER TABLE demande_donnees FORCE ROW LEVEL SECURITY;
CREATE POLICY p_demande_donnees ON demande_donnees USING (compte_id = nullif(current_setting('noodo.compte_id', true),'')::uuid) WITH CHECK (compte_id = nullif(current_setting('noodo.compte_id', true),'')::uuid);
ALTER TABLE paiement ENABLE ROW LEVEL SECURITY; ALTER TABLE paiement FORCE ROW LEVEL SECURITY;
CREATE POLICY p_paiement ON paiement USING (compte_id = nullif(current_setting('noodo.compte_id', true),'')::uuid) WITH CHECK (compte_id = nullif(current_setting('noodo.compte_id', true),'')::uuid);
GRANT SELECT, INSERT, UPDATE, DELETE ON ALL TABLES IN SCHEMA public TO noodo_app;
GRANT USAGE, SELECT ON ALL SEQUENCES IN SCHEMA public TO noodo_app;
REVOKE UPDATE, DELETE ON operation_historique, journal_audit, journal_securite, parametre_version FROM noodo_app;
REVOKE DELETE ON operation FROM noodo_app;