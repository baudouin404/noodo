package bf.noodo.auth.depot;

import bf.noodo.auth.domaine.JetonRafraichissementEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

/**
 * Depot Spring Data JPA des jetons de rafraichissement.
 * Role : accede a la table des refresh tokens (recherche par hash, revocation par utilisateur).
 * Utilite : supporte la rotation des jetons et la detection de reutilisation.
 */
public interface JetonRafraichissementRepository extends JpaRepository<JetonRafraichissementEntity, UUID> {

    Optional<JetonRafraichissementEntity> findByHash(String hash);

    @Modifying
    @Query("UPDATE JetonRafraichissementEntity j SET j.revoqueLe = :now WHERE j.familleId = :familleId AND j.revoqueLe IS NULL")
    int revoquerFamille(@Param("familleId") UUID familleId, @Param("now") Instant now);
}
