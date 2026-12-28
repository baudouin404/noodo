package bf.noodo.commun.erreur;

/**
 * Exception signifiant qu'une ressource est introuvable.
 * Role : porte par defaut le code INTROUVABLE ou un code plus precis.
 * Utilite : produire une reponse 404 standardisee.
 */
public class IntrouvableException extends NoodoException {
    public IntrouvableException() {
        super(CodeErreur.INTROUVABLE);
    }

    public IntrouvableException(CodeErreur code) {
        super(code);
    }
}
