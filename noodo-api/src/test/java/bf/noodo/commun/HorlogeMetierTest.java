package bf.noodo.commun;

import bf.noodo.commun.temps.HorlogeMetier;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Tests unitaires de l'horloge metier (fuseau, date du jour, fenetre autorisee).
 */
class HorlogeMetierTest {

    @Test
    void jourMetierUtiliseAfricaOuagadougouEtFenetreD11() {
        Clock fixed = Clock.fixed(Instant.parse("2026-12-09T23:30:00Z"), ZoneOffset.UTC);
        HorlogeMetier horloge = new HorlogeMetier(fixed);

        LocalDate today = horloge.aujourdHui();
        assertThat(today).isEqualTo(LocalDate.of(2026, 12, 9));
        assertThat(horloge.estDansFenetreOperation(today)).isTrue();
        assertThat(horloge.estDansFenetreOperation(today.minusDays(366))).isTrue();
        assertThat(horloge.estDansFenetreOperation(today.minusDays(367))).isFalse();
        assertThat(horloge.estDansFenetreOperation(today.plusDays(1))).isFalse();
    }
}
