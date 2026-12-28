package bf.noodo.journal.depot;

import bf.noodo.journal.domaine.OperationEntity;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Depot Spring Data JPA des operations financieres.
 * Role : persiste et charge les OperationEntity avec specification de filtrage.
 * Utilite : support du journal, des rapports et des vues SQL.
 */
public interface OperationRepository extends JpaRepository<OperationEntity, UUID>, JpaSpecificationExecutor<OperationEntity> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT o FROM OperationEntity o WHERE o.id = :id")
    Optional<OperationEntity> findForUpdate(@Param("id") UUID id);

    Optional<OperationEntity> findFirstByCorrigeDeIdOrderByCreeLeDesc(UUID corrigeDeId);

    @Query("SELECT o FROM OperationEntity o WHERE o.recuLe >= :depuis ORDER BY o.recuLe ASC, o.id ASC")
    List<OperationEntity> findDepuis(@Param("depuis") Instant depuis);

    Page<OperationEntity> findAll(Specification<OperationEntity> spec, Pageable pageable);
}
