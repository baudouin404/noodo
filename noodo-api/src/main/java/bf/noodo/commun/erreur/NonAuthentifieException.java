package bf.noodo.commun.erreur;

/**
 * Exception d'authentification echouee ou de session invalide.
 * Role : porte le CodeErreur (identifiants invalides, compte bloque, jeton invalide) et un eventuel Retry-After.
 * Utilite : produire une reponse 401/423 avec les bons en-tetes.
 */
public class NonAuthentifieException extends NoodoException {
    public NonAuthentifieException(CodeErreur code) {
        super(code);
    }

    public NonAuthentifieException(CodeErreur code, Integer retryApresS) {
        super(code, retryApresS);
    }
}
