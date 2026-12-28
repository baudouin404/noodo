package bf.noodo.commun;

import bf.noodo.commun.securite.JwtService;
import bf.noodo.commun.securite.NoodoProperties;
import com.github.f4b6a3.uuid.UuidCreator;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.Base64;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Tests unitaires de l'emission et de la verification des jetons JWT ES256.
 */
class JwtServiceTest {

    private final NoodoProperties props = new NoodoProperties(
            List.of("http://localhost:4200"),
            new NoodoProperties.Jwt("noodo", Duration.ofMinutes(15), Duration.ofDays(30), Duration.ofHours(8),
                    "noodo/jwt-key", null, null, true, false),
            new NoodoProperties.Limites(100_000_000L, 50, 5_242_880, 3),
            new NoodoProperties.Paiements(false),
            new NoodoProperties.S3("bucket", Duration.ofMinutes(5)),
            new NoodoProperties.Push("", "")
    );

    @Test
    void emetEtVerifieJetonEs256EtRejetteJetonAltere() {
        JwtService service = new JwtService(props);
        UUID userId = UuidCreator.getTimeOrderedEpoch();
        UUID compteId = UuidCreator.getTimeOrderedEpoch();

        String token = service.emettreAccessToken(userId, compteId, "PROPRIETAIRE");
        var decoded = service.verifier(token);

        assertThat(decoded).isPresent();
        assertThat(decoded.get().id()).isEqualTo(userId);
        assertThat(decoded.get().compteId()).isEqualTo(compteId);
        assertThat(decoded.get().role()).isEqualTo("PROPRIETAIRE");

        assertThat(service.verifier(token + "tampered")).isEmpty();

        String algNone = Base64.getUrlEncoder().withoutPadding().encodeToString("{\"alg\":\"none\"}".getBytes())
                + "." + Base64.getUrlEncoder().withoutPadding().encodeToString("{\"sub\":\"bad\"}".getBytes()) + ".";
        assertThat(service.verifier(algNone)).isEmpty();
    }
}
