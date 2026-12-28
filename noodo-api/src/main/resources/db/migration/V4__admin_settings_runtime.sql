-- Align the editable platform threshold with the business limit enforced by the API.
UPDATE reglage
SET valeur = '2000000',
    description = 'Montant maximal par opération (FCFA)'
WHERE cle = 'operation.plafond'
  AND CASE
        WHEN valeur ~ '^[0-9]+$' THEN valeur::bigint > 2000000
        ELSE false
      END;
