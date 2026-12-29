package bf.noodo.tiers.service;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowCallbackHandler;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.github.f4b6a3.uuid.UuidCreator;

import bf.noodo.api.dto.TiersDto;
import bf.noodo.commun.erreur.CodeErreur;
import bf.noodo.commun.erreur.IntrouvableException;
import bf.noodo.commun.securite.CurrentUser;
import bf.noodo.commun.temps.HorlogeMetier;
import bf.noodo.tiers.depot.TiersRepository;
import bf.noodo.tiers.domaine.TiersEntity;

/**
 * Répertoire des clients et fournisseurs (TI-01..05).
 */
@Service
public class TiersService {

    private final TiersRepository tiers;
    private final JdbcTemplate jdbc;
    private final HorlogeMetier horloge;

    public TiersService(TiersRepository tiers, JdbcTemplate jdbc, HorlogeMetier horloge) {
        this.tiers = tiers;
        this.jdbc = jdbc;
        this.horloge = horloge;
    }

    @Transactional(readOnly = true)
    public List<TiersDto> lister(String type, boolean inclureArchives, CurrentUser user) {
        return lister(type, null, inclureArchives, user);
    }

    @Transactional(readOnly = true)
    public List<TiersDto> lister(String type, String q, boolean inclureArchives, CurrentUser user) {
        String recherche = (q == null || q.isBlank()) ? null : q.trim().toLowerCase(java.util.Locale.ROOT);
        Map<UUID, Long> soldes = soldesParTiers(user.compteId());
        return tiers.findAllByCompteIdOrderByNomAsc(user.compteId()).stream()
                .filter(t -> type == null || type.isBlank() || t.getType().equals(type))
                .filter(t -> inclureArchives || !t.isArchive())
                .filter(t -> recherche == null
                        || t.getNom().toLowerCase(java.util.Locale.ROOT).contains(recherche)
                        || (t.getTelephone() != null && t.getTelephone().toLowerCase(java.util.Locale.ROOT).contains(recherche)))
                .map(t -> toDto(t, soldes.getOrDefault(t.getId(), 0L)))
                .toList();
    }

    @Transactional(readOnly = true)
    public TiersDto lire(UUID id, CurrentUser user) {
        TiersEntity existant = trouverPourCompte(id, user);
        return toDto(existant, soldePour(id, user.compteId()));
    }

    @Transactional
    public TiersDto creer(String type, String nom, String telephone, String adresse, CurrentUser user) {
        TiersEntity tiersCree = TiersEntity.creer(
                UuidCreator.getTimeOrderedEpoch(), user.compteId(), type, nom, telephone, adresse,
                horloge.maintenantUtc());
        return toDto(tiers.saveAndFlush(tiersCree), 0);
    }

    @Transactional
    public TiersDto modifier(UUID id, String nom, String telephone, String adresse, CurrentUser user) {
        TiersEntity existant = trouverPourCompte(id, user);
        existant.modifier(nom, telephone, adresse);
        return toDto(tiers.saveAndFlush(existant), soldePour(id, user.compteId()));
    }

    @Transactional
    public TiersDto definirArchive(UUID id, boolean archive, CurrentUser user) {
        TiersEntity existant = trouverPourCompte(id, user);
        existant.definirArchive(archive);
        return toDto(tiers.saveAndFlush(existant), soldePour(id, user.compteId()));
    }

    private TiersEntity trouverPourCompte(UUID id, CurrentUser user) {
        return tiers.findByIdAndCompteId(id, user.compteId())
                .orElseThrow(() -> new IntrouvableException(CodeErreur.TIERS_INTROUVABLE));
    }

    private long soldePour(UUID id, UUID compteId) {
        return soldesParTiers(compteId).getOrDefault(id, 0L);
    }

    private Map<UUID, Long> soldesParTiers(UUID compteId) {
        Map<UUID, Long> soldes = new HashMap<>();
        jdbc.query("""
                SELECT tiers_id, COALESCE(SUM(reste), 0) AS solde_du
                FROM v_facture_etat
                WHERE compte_id = ? AND etat NOT IN ('ANNULEE', 'BROUILLON')
                GROUP BY tiers_id
                """, (RowCallbackHandler) rs -> {
                    soldes.put(rs.getObject("tiers_id", UUID.class), rs.getLong("solde_du"));
                }, compteId);
        return soldes;
    }

    private TiersDto toDto(TiersEntity tiers, long soldeDu) {
        return new TiersDto(tiers.getId(), tiers.getType(), tiers.getNom(), tiers.getTelephone(),
                tiers.getAdresse(), tiers.isArchive(), soldeDu);
    }
}
