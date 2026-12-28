package bf.noodo.commun.parametre;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

/**
 * Service de lecture des reglages globaux stockes dans la table reglage (cle/valeur).
 * Role : fournit valeur(), entier() et entierLong() avec verification de presence et de format.
 * Utilite : centraliser les parametres partages (echecs max, duree de blocage, heure de rapport, seuils).
 * Proprietes utilisees :
 * - jdbc (JdbcTemplate)
 */
@Service
public class ReglageGlobalService {

    private final JdbcTemplate jdbc;

    public ReglageGlobalService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public String valeur(String cle) {
        String valeur = jdbc.query("SELECT valeur FROM reglage WHERE cle=?", rs ->
                rs.next() ? rs.getString("valeur") : null, cle);
        if (valeur == null || valeur.isBlank()) {
            throw new IllegalStateException("Le réglage global requis est absent ou vide.");
        }
        return valeur;
    }

    public int entier(String cle) {
        try {
            return Integer.parseInt(valeur(cle));
        } catch (NumberFormatException e) {
            throw new IllegalStateException("Le réglage global requis n’est pas un entier valide.", e);
        }
    }

    public long entierLong(String cle) {
        try {
            return Long.parseLong(valeur(cle));
        } catch (NumberFormatException e) {
            throw new IllegalStateException("Le réglage global requis n’est pas un entier valide.", e);
        }
    }
}
