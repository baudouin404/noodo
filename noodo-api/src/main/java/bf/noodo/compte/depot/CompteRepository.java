package bf.noodo.compte.depot;

import bf.noodo.compte.domaine.CompteEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

/**
 * Depot Spring Data JPA des comptes commerciaux.
 * Role : persiste et charge les entites CompteEntity.
 * Utilite : acces aux informations d'offre, de statut et de fuseau du compte.
 */
public interface CompteRepository extends JpaRepository<CompteEntity, UUID> {
}
