package bf.noodo.commun.securite;

import com.auth0.jwt.JWT;
import com.auth0.jwt.JWTVerifier;
import com.auth0.jwt.algorithms.Algorithm;
import com.auth0.jwt.exceptions.JWTVerificationException;
import com.auth0.jwt.interfaces.DecodedJWT;
import com.github.f4b6a3.uuid.UuidCreator;
import org.springframework.stereotype.Service;
import software.amazon.awssdk.services.secretsmanager.SecretsManagerClient;
import software.amazon.awssdk.services.secretsmanager.model.GetSecretValueRequest;

import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.interfaces.ECPrivateKey;
import java.security.interfaces.ECPublicKey;
import java.security.spec.ECGenParameterSpec;
import java.security.spec.PKCS8EncodedKeySpec;
import java.security.spec.X509EncodedKeySpec;
import java.time.Instant;
import java.util.Base64;
import java.util.Optional;
import java.util.UUID;
import software.amazon.awssdk.core.exception.SdkException;

/**
 * Service JWT ES256 (D-08, 5.8).
 */
@Service
public class JwtService {

    private final NoodoProperties properties;
    private final Algorithm algorithm;
    private final JWTVerifier verifier;

    public JwtService(NoodoProperties properties) {
        this.properties = properties;
        // Signature asymetrique ES256 (ECDSA P-256) : canal prive sur l'API et public verifiable par les autres services.
        KeyPair pair = chargerCles(properties);
        ECPublicKey pub = (ECPublicKey) pair.getPublic();
        ECPrivateKey priv = (ECPrivateKey) pair.getPrivate();
        this.algorithm = Algorithm.ECDSA256(pub, priv);
        this.verifier = JWT.require(Algorithm.ECDSA256(pub, null))
                .withIssuer(properties.jwt().issuer())
                .build();
    }

    public String emettreAccessToken(UUID utilisateurId, UUID compteId, String role) {
        return emettreAccessToken(utilisateurId, compteId, role, 0);
    }

    public String emettreAccessToken(UUID utilisateurId, UUID compteId, String role, int sessionVersion) {
        Instant now = Instant.now();
        var ttl = properties.jwt().accessTtl();
        if (("ADMIN".equals(role) || "SUPPORT".equals(role))
                && properties.jwt().adminMax().compareTo(ttl) < 0) {
            ttl = properties.jwt().adminMax();
        }
        var builder = JWT.create()
                .withIssuer(properties.jwt().issuer())
                // sub = utilisatrice, rol = role, cid = compte commercial (absent pour ADMIN/SUPPORT), sv = version de session.
                .withSubject(utilisateurId.toString())
                .withClaim("rol", role)
                .withClaim("sv", sessionVersion)
                .withJWTId(UuidCreator.getTimeOrderedEpoch().toString())
                .withIssuedAt(now)
                .withExpiresAt(now.plus(ttl));
        if (compteId != null) {
            builder.withClaim("cid", compteId.toString());
        }
        return builder.sign(algorithm);
    }

    public Optional<CurrentUser> verifier(String token) {
        try {
            DecodedJWT jwt = verifier.verify(token);
            UUID userId = UUID.fromString(jwt.getSubject());
            String cidClaim = jwt.getClaim("cid").asString();
            UUID compteId = cidClaim != null ? UUID.fromString(cidClaim) : null;
            String role = jwt.getClaim("rol").asString();
            if (role == null || role.isBlank()) {
                return Optional.empty();
            }
            int sessionVersion = jwt.getClaim("sv").isNull() ? 0 : jwt.getClaim("sv").asInt();
            return Optional.of(new CurrentUser(userId, compteId, role, sessionVersion));
        } catch (JWTVerificationException | IllegalArgumentException e) {
            // Toute signature/expiration/issuer invalide est traitee comme un jeton absent (reponse 401 ensuite).
            return Optional.empty();
        }
    }

    // Ordre de chargement des cles : PEM injectees, puis cle ephemere (dev uniquement), puis secrets AWS Secrets Manager.
    private static KeyPair chargerCles(NoodoProperties props) {
        NoodoProperties.Jwt jwt = props.jwt();
        if (jwt.privateKeyPem() != null && !jwt.privateKeyPem().isBlank()
                && jwt.publicKeyPem() != null && !jwt.publicKeyPem().isBlank()) {
            return parsePemPair(jwt.privateKeyPem(), jwt.publicKeyPem());
        }
        if (jwt.ephemeralDevKey()) {
            return genererPaireEphemere();
        }
        try (SecretsManagerClient sm = SecretsManagerClient.create()) {
            String privPem = sm.getSecretValue(GetSecretValueRequest.builder()
                    .secretId(jwt.keySecretId()).build()).secretString();
            String pubPem = sm.getSecretValue(GetSecretValueRequest.builder()
                    .secretId(jwt.keySecretId() + "-pub").build()).secretString();
            return parsePemPair(privPem, pubPem);
        } catch (SdkException e) {
            throw new IllegalStateException("Impossible de charger la clé JWT ES256", e);
        }
    }

    private static KeyPair genererPaireEphemere() {
        try {
            KeyPairGenerator kpg = KeyPairGenerator.getInstance("EC");
            kpg.initialize(new ECGenParameterSpec("secp256r1"));
            return kpg.generateKeyPair();
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("Impossible de générer la clé ES256 de développement", e);
        }
    }

    private static KeyPair parsePemPair(String privPem, String pubPem) {
        try {
            KeyFactory kf = KeyFactory.getInstance("EC");
            byte[] privBytes = decodePem(privPem);
            byte[] pubBytes = decodePem(pubPem);
            ECPrivateKey priv = (ECPrivateKey) kf.generatePrivate(new PKCS8EncodedKeySpec(privBytes));
            ECPublicKey pub = (ECPublicKey) kf.generatePublic(new X509EncodedKeySpec(pubBytes));
            return new KeyPair(pub, priv);
        } catch (GeneralSecurityException | IllegalArgumentException e) {
            throw new IllegalStateException("Clé PEM ES256 invalide", e);
        }
    }

    private static byte[] decodePem(String pem) {
        String clean = pem
                .replaceAll("-----BEGIN [A-Z0-9 ]+-----", "")
                .replaceAll("-----END [A-Z0-9 ]+-----", "")
                .replaceAll("\\s+", "");
        return Base64.getDecoder().decode(clean);
    }
}
