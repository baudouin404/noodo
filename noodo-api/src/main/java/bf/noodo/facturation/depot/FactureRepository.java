package bf.noodo.facturation.depot;

import bf.noodo.facturation.domaine.FactureEntity;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Depot Spring Data JPA des factures.
 * Role : accuse les factures et leurs lignes en base.
 * Utilite : recherche et persistance des factures d'un compte.
 */
public interface FactureRepository extends JpaRepository<FactureEntity, UUID> {
    List<FactureEntity> findAllByCompteIdOrderByDateEmissionDescNumeroDesc(UUID compteId);
    Optional<FactureEntity> findByIdAndCompteId(UUID id, UUID compteId);
    boolean existsByCompteIdAndSensAndTiersIdAndNumero(UUID compteId, String sens, UUID tiersId, String numero);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT f FROM FactureEntity f WHERE f.id = :id AND f.compteId = :compteId")
    Optional<FactureEntity> findForUpdate(@Param("id") UUID id, @Param("compteId") UUID compteId);
}
