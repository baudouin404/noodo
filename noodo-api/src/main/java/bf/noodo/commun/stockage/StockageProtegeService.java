package bf.noodo.commun.stockage;

import bf.noodo.commun.erreur.ApiException;
import bf.noodo.commun.erreur.CodeErreur;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.UUID;

/**
 * Stockage local protégé des fichiers (pièces jointes PDF, exports Excel).
 * Chaque fichier est isolé par répertoire compte_id et identifié uniquement par UUID
 * afin d'empêcher toute traversée de chemin ou collision de nom.
 */
@Service
public class StockageProtegeService {

    private final Path racine;

    public StockageProtegeService(
            @Value("${noodo.stockage.repertoire:./data/noodo-fichiers}") String repertoire) {
        this.racine = Path.of(repertoire).toAbsolutePath().normalize();
    }

    public String enregistrer(String categorie, UUID compteId, UUID fichierId, String extension, byte[] contenu) {
        String cle = categorie + "/" + compteId + "/" + fichierId + extension;
        Path cible = resoudre(cle);
        try {
            Files.createDirectories(cible.getParent());
            // Ecriture dans un fichier temporaire puis renommage atomique pour ne jamais exposer un fichier partiel.
            Path tmp = cible.resolveSibling(cible.getFileName() + ".tmp");
            Files.write(tmp, contenu);
            Files.move(tmp, cible, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            return cle;
        } catch (IOException e) {
            throw new ApiException(CodeErreur.ERREUR_INTERNE);
        }
    }

    public byte[] lire(String cle) {
        Path cible = resoudre(cle);
        try {
            if (!Files.exists(cible) || !Files.isRegularFile(cible)) {
                throw new ApiException(CodeErreur.PIECE_INTROUVABLE);
            }
            return Files.readAllBytes(cible);
        } catch (IOException e) {
            throw new ApiException(CodeErreur.ERREUR_INTERNE);
        }
    }

    public void supprimer(String cle) {
        Path cible = resoudre(cle);
        try {
            Files.deleteIfExists(cible);
        } catch (IOException ignored) {
            // La suppression DB reste prioritaire si le fichier a déjà été purgé.
        }
    }

    // Protection contre la traversee de chemin : la cible resolue doit rester sous le repertoire racine.
    private Path resoudre(String cle) {
        Path cible = racine.resolve(cle).normalize();
        if (!cible.startsWith(racine)) {
            throw new ApiException(CodeErreur.INTERDIT);
        }
        return cible;
    }
}
