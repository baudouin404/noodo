package bf.noodo.commun.securite;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import java.time.Duration;
import java.util.List;

/**
 * Propriétés applicatives externalisées et validées au démarrage (partie 10.3).
 */
@Validated
@ConfigurationProperties(prefix = "noodo")
public record NoodoProperties(
        @NotEmpty List<@NotBlank String> corsOrigins,
        @NotNull @Valid Jwt jwt,
        @NotNull @Valid Limites limites,
        @NotNull @Valid Paiements paiements,
        @NotNull @Valid S3 s3,
        @NotNull @Valid Push push
) {
    public record Jwt(
            @NotBlank String issuer,
            @NotNull Duration accessTtl,
            @NotNull Duration refreshTtl,
            @NotNull Duration adminMax,
            @NotBlank String keySecretId,
            String privateKeyPem,
            String publicKeyPem,
            boolean ephemeralDevKey,
            boolean cookieSecure
    ) {}

    public record Limites(
            @Positive long operationMax,
            @Positive int lotMax,
            @Positive int pieceMaxOctets,
            @Positive int piecesParObjet
    ) {}

    public record Paiements(boolean actif) {}

    public record S3(@NotBlank String bucket, @NotNull Duration urlTtl) {}

    public record Push(String vapidPublic, String vapidPrivateSecretId) {}
}
