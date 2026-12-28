package bf.noodo.tiers;

import bf.noodo.commun.erreur.IntrouvableException;
import bf.noodo.commun.securite.CurrentUser;
import bf.noodo.commun.temps.HorlogeMetier;
import bf.noodo.tiers.depot.TiersRepository;
import bf.noodo.tiers.domaine.TiersEntity;
import bf.noodo.tiers.service.TiersService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Tests unitaires du service des tiers (normalisation, archivage, acces).
 */
@ExtendWith(MockitoExtension.class)
class TiersServiceTest {

    @Mock
    private TiersRepository tiers;
    @Mock
    private JdbcTemplate jdbc;

    @Test
    void creerAssocieAuCompteCourantEtNormaliseLesChampsOptionnels() {
        UUID compteId = UUID.randomUUID();
        CurrentUser user = new CurrentUser(UUID.randomUUID(), compteId, "PROPRIETAIRE");
        when(tiers.saveAndFlush(any(TiersEntity.class))).thenAnswer(invocation -> invocation.getArgument(0));
        TiersService service = new TiersService(tiers, jdbc, new HorlogeMetier());

        var result = service.creer("CLIENT", "  Awa  ", "  70123456 ", "  Koudougou  ", user);

        assertThat(result.nom()).isEqualTo("Awa");
        assertThat(result.telephone()).isEqualTo("70123456");
        assertThat(result.adresse()).isEqualTo("Koudougou");
        assertThat(result.type()).isEqualTo("CLIENT");
        assertThat(result.soldeDu()).isZero();
        verify(tiers).saveAndFlush(any(TiersEntity.class));
    }

    @Test
    void refuseDeModifierUnTiersDUnAutreCompte() {
        UUID compteId = UUID.randomUUID();
        UUID tiersId = UUID.randomUUID();
        CurrentUser user = new CurrentUser(UUID.randomUUID(), compteId, "PROPRIETAIRE");
        when(tiers.findByIdAndCompteId(tiersId, compteId)).thenReturn(Optional.empty());
        TiersService service = new TiersService(tiers, jdbc, new HorlogeMetier());

        assertThatThrownBy(() -> service.modifier(tiersId, "Nom", null, null, user))
                .isInstanceOf(IntrouvableException.class);
    }
}
