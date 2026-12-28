package bf.noodo.referentiel.service;

import bf.noodo.api.dto.CategorieDto;
import bf.noodo.commun.erreur.CodeErreur;
import bf.noodo.commun.erreur.ConflitException;
import bf.noodo.commun.securite.CurrentUser;
import bf.noodo.commun.temps.HorlogeMetier;
import bf.noodo.referentiel.depot.CategorieRepository;
import bf.noodo.referentiel.domaine.CategorieEntity;
import com.github.f4b6a3.uuid.UuidCreator;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * Gestion des catégories de recette/dépense du compte (CAT-01..02, RG-29).
 */
@Service
public class CategorieService {

    private final CategorieRepository depot;
    private final HorlogeMetier horloge;

    public CategorieService(CategorieRepository depot, HorlogeMetier horloge) {
        this.depot = depot;
        this.horloge = horloge;
    }

    @Transactional(readOnly = true)
    public List<CategorieDto> lister(String type) {
        List<CategorieEntity> items = (type != null && !type.isBlank())
                ? depot.findByTypeAndActiveTrueOrderByNomAsc(type)
                : depot.findByActiveTrueOrderByTypeAscNomAsc();
        return items.stream().map(CategorieService::toDto).toList();
    }

    @Transactional
    public CategorieDto creer(String nom, String type, CurrentUser user) {
        if (depot.existsByTypeAndNomIgnoreCase(type, nom.trim())) {
            throw new ConflitException(CodeErreur.CATEGORIE_EXISTANTE);
        }
        CategorieEntity saved = depot.save(CategorieEntity.creer(
                UuidCreator.getTimeOrderedEpoch(), user.compteId(), nom, type, horloge.maintenantUtc()));
        return toDto(saved);
    }

    public static CategorieDto toDto(CategorieEntity c) {
        return new CategorieDto(c.getId(), c.getNom(), c.getType(), c.isSysteme(), c.isActive());
    }
}
