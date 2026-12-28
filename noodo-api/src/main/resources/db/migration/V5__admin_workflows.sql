ALTER TABLE utilisateur
    ADD COLUMN session_version integer NOT NULL DEFAULT 0 CHECK (session_version >= 0);

ALTER TABLE demande_donnees
    DROP CONSTRAINT demande_donnees_statut_check,
    ADD CONSTRAINT demande_donnees_statut_check
        CHECK (statut IN ('RECUE','EN_RETRACTATION','EN_COURS','TRAITEE','ANNULEE','REFUSEE')),
    ADD COLUMN motif_traitement varchar(250),
    ADD COLUMN traitee_par uuid REFERENCES utilisateur(id);

CREATE UNIQUE INDEX uq_abonnement_en_attente_compte
    ON abonnement (compte_id)
    WHERE statut = 'EN_ATTENTE';
