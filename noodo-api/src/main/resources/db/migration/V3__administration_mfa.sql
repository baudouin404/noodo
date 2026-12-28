-- L’interface d’administration s’exécute sous le rôle applicatif normal :
-- les droits transversaux sont accordés par rôle transactionnel, jamais par BYPASSRLS.
DROP POLICY p_unite ON unite;
CREATE POLICY p_unite ON unite
    USING (compte_id IS NULL OR compte_id = nullif(current_setting('noodo.compte_id', true), '')::uuid)
    WITH CHECK (
        (current_setting('noodo.role', true) IN ('ADMIN', 'SUPPORT') AND compte_id IS NULL)
        OR compte_id = nullif(current_setting('noodo.compte_id', true), '')::uuid
    );

DROP POLICY p_demande_donnees ON demande_donnees;
CREATE POLICY p_demande_donnees_tenant ON demande_donnees
    USING (compte_id = nullif(current_setting('noodo.compte_id', true), '')::uuid)
    WITH CHECK (compte_id = nullif(current_setting('noodo.compte_id', true), '')::uuid);
CREATE POLICY p_demande_donnees_admin_select ON demande_donnees
    FOR SELECT USING (current_setting('noodo.role', true) IN ('ADMIN', 'SUPPORT'));
CREATE POLICY p_demande_donnees_admin_update ON demande_donnees
    FOR UPDATE
    USING (current_setting('noodo.role', true) IN ('ADMIN', 'SUPPORT'))
    WITH CHECK (current_setting('noodo.role', true) IN ('ADMIN', 'SUPPORT'));

DROP POLICY p_abonnement ON abonnement;
CREATE POLICY p_abonnement_tenant ON abonnement
    USING (compte_id = nullif(current_setting('noodo.compte_id', true), '')::uuid)
    WITH CHECK (compte_id = nullif(current_setting('noodo.compte_id', true), '')::uuid);
CREATE POLICY p_abonnement_admin_select ON abonnement
    FOR SELECT USING (current_setting('noodo.role', true) IN ('ADMIN', 'SUPPORT'));
CREATE POLICY p_abonnement_admin_update ON abonnement
    FOR UPDATE
    USING (current_setting('noodo.role', true) = 'ADMIN')
    WITH CHECK (current_setting('noodo.role', true) = 'ADMIN');

ALTER TABLE categorie_modele ENABLE ROW LEVEL SECURITY;
ALTER TABLE categorie_modele FORCE ROW LEVEL SECURITY;
CREATE POLICY p_categorie_modele_read ON categorie_modele FOR SELECT USING (true);
CREATE POLICY p_categorie_modele_admin_write ON categorie_modele
    FOR ALL
    USING (current_setting('noodo.role', true) = 'ADMIN')
    WITH CHECK (current_setting('noodo.role', true) = 'ADMIN');

ALTER TABLE reglage ENABLE ROW LEVEL SECURITY;
ALTER TABLE reglage FORCE ROW LEVEL SECURITY;
CREATE POLICY p_reglage_read ON reglage FOR SELECT USING (true);
CREATE POLICY p_reglage_admin_write ON reglage
    FOR ALL
    USING (current_setting('noodo.role', true) = 'ADMIN')
    WITH CHECK (current_setting('noodo.role', true) = 'ADMIN');

ALTER TABLE parametre_version ENABLE ROW LEVEL SECURITY;
ALTER TABLE parametre_version FORCE ROW LEVEL SECURITY;
CREATE POLICY p_parametre_version_admin_read ON parametre_version
    FOR SELECT USING (current_setting('noodo.role', true) = 'ADMIN');
CREATE POLICY p_parametre_version_admin_insert ON parametre_version
    FOR INSERT WITH CHECK (current_setting('noodo.role', true) = 'ADMIN');
