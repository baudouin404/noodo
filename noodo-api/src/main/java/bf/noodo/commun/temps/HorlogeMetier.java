package bf.noodo.commun.temps;

import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;

/**
 * Horloge métier fixée sur Africa/Ouagadougou (RG-30, D-11).
 */
@Component
public class HorlogeMetier {

    public static final ZoneId FUSEAU_METIER = ZoneId.of("Africa/Ouagadougou");
    public static final int FENETRE_OPERATION_JOURS = 366;

    private final Clock clock;

    public HorlogeMetier() {
        this(Clock.systemUTC());
    }

    public HorlogeMetier(Clock clock) {
        this.clock = clock;
    }

    public Instant maintenantUtc() {
        return Instant.now(clock);
    }

    public LocalDate aujourdHui() {
        return LocalDate.now(clock.withZone(FUSEAU_METIER));
    }

    public boolean estDansFenetreOperation(LocalDate dateOperation) {
        if (dateOperation == null) {
            return false;
        }
        LocalDate aujourdHui = aujourdHui();
        LocalDate borneMin = aujourdHui.minusDays(FENETRE_OPERATION_JOURS);
        return !dateOperation.isBefore(borneMin) && !dateOperation.isAfter(aujourdHui);
    }
}
