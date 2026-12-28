package bf.noodo.auth.depot;

import bf.noodo.auth.domaine.UtilisateurEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.Collection;
import java.util.UUID;

/**
 * Depot Spring Data JPA des utilisateurs.
 * Role : recherche par telephone, comptage par role et persistance des comptes ADMIN/PROPRIETAIRE/EMPLOYE.
 * Utilite : point d'acces unique aux donnees d'authentification et de gestion des utilisateurs.
 */
public interface UtilisateurRepository extends JpaRepository<UtilisateurEntity, UUID> {
    Optional<UtilisateurEntity> findByTelephone(String telephone);
    long countByRoleIn(Collection<String> roles);
}
