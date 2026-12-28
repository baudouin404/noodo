package bf.noodo.tiers.depot;

import bf.noodo.tiers.domaine.TiersEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Depot Spring Data JPA des tiers.
 * Role : persiste et charge les clients et fournisseurs d'un compte.
 * Utilite : alimenter les factures, operations et soldes par tiers.
 */
public interface TiersRepository extends JpaRepository<TiersEntity, UUID> {
    List<TiersEntity> findAllByCompteIdOrderByNomAsc(UUID compteId);
    Optional<TiersEntity> findByIdAndCompteId(UUID id, UUID compteId);
}
