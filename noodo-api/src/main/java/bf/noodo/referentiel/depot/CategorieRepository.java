package bf.noodo.referentiel.depot;

import bf.noodo.referentiel.domaine.CategorieEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Depot Spring Data JPA des categories.
 * Role : persiste et recherche les categories par compte et type.
 * Utilite : verifier l'appartenance d'une categorie avant utilisation.
 */
public interface CategorieRepository extends JpaRepository<CategorieEntity, UUID> {
    List<CategorieEntity> findByActiveTrueOrderByTypeAscNomAsc();
    List<CategorieEntity> findByTypeAndActiveTrueOrderByNomAsc(String type);
    Optional<CategorieEntity> findByIdAndCompteId(UUID id, UUID compteId);
    boolean existsByTypeAndNomIgnoreCase(String type, String nom);
}
