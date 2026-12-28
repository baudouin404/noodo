ALTER TABLE operation
    ADD COLUMN destination text NOT NULL DEFAULT 'ACTIVITE'
    CHECK (destination IN ('ACTIVITE', 'FOYER'));

CREATE OR REPLACE VIEW v_operation_effective AS
SELECT *
FROM operation
WHERE statut = 'CONFIRMEE'
  AND NOT est_annulation
  AND type IN ('RECETTE', 'DEPENSE');
