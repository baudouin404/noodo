package bf.noodo.facturation.depot;

import bf.noodo.facturation.domaine.ReglementEntity;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Depot Spring Data JPA des reglements de facture.
 * Role : persiste et charge les entites ReglementEntity.
 * Utilite : calcul des montants regles/restants et liaison avec les operations.
 */
public interface ReglementRepository extends JpaRepository<ReglementEntity, UUID> {
    List<ReglementEntity> findAllByCompteIdAndFactureIdInOrderByDateReglementAsc(
            UUID compteId, List<UUID> factureIds);
    boolean existsByCompteIdAndFactureIdAndAnnuleFalse(UUID compteId, UUID factureId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT r FROM ReglementEntity r WHERE r.id = :id AND r.factureId = :factureId AND r.compteId = :compteId")
    Optional<ReglementEntity> findForUpdate(@Param("id") UUID id, @Param("factureId") UUID factureId,
                                           @Param("compteId") UUID compteId);
}
