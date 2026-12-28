package bf.noodo.synchro.service;

import bf.noodo.commun.parametre.ReglageGlobalService;
import bf.noodo.api.dto.LotSynchro;
import bf.noodo.api.dto.OperationCreation;
import bf.noodo.api.dto.OperationDto;
import bf.noodo.api.dto.OperationSynchro;
import bf.noodo.api.dto.ResultatSynchro;
import bf.noodo.commun.erreur.ApiException;
import bf.noodo.commun.erreur.CodeErreur;
import bf.noodo.commun.erreur.NoodoException;
import bf.noodo.commun.erreur.RegleMetierException;
import bf.noodo.commun.securite.CurrentUser;
import bf.noodo.journal.api.CorrectionCmd;
import bf.noodo.journal.service.OperationService;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.github.f4b6a3.uuid.UuidCreator;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Synchronisation hors-ligne par lots idempotents (SY-01, SY-03, ALG-06, RG-18, RG-19).
 */
@Service
public class SynchroService {

    public record ReponseLot(List<ResultatSynchro> resultats) {}

    public record EtatSynchro(Instant curseur, int enAttenteConflits) {}

    private static final int LOT_MAX = 50;

    private final OperationService operationService;
    private final ObjectMapper objectMapper;
    private final JdbcTemplate jdbc;
    private final ReglageGlobalService reglagesGlobaux;

    public SynchroService(OperationService operationService, ObjectMapper objectMapper, JdbcTemplate jdbc,
                          ReglageGlobalService reglagesGlobaux) {
        this.operationService = operationService;
        this.objectMapper = objectMapper;
        this.jdbc = jdbc;
        this.reglagesGlobaux = reglagesGlobaux;
    }

    @Transactional
    public ReponseLot traiterLot(String cleIdempotence, LotSynchro lot, CurrentUser user) {
        if (cleIdempotence == null || cleIdempotence.isBlank()) {
            throw new ApiException(CodeErreur.CLE_IDEMPOTENCE_REQUISE);
        }
        if (lot == null || lot.operations() == null || lot.operations().isEmpty()) {
            throw new ApiException(CodeErreur.VALIDATION);
        }
        // Taille maximale du lot : min(50, reglage global synchro.lot_max).
        int plafond = Math.min(LOT_MAX, reglagesGlobaux.entier("synchro.lot_max"));
        if (lot.operations().size() > plafond) {
            throw new ApiException(CodeErreur.LOT_TROP_GRAND);
        }
        // Rejeu d'un lot deja traite (meme compte + meme cle d'idempotence) : renvoie le resultat stocke sans retraiter.
        Optional<ReponseLot> rejeu = trouverLotExistant(user.compteId(), cleIdempotence);
        if (rejeu.isPresent()) {
            return rejeu.get();
        }
        List<ResultatSynchro> resultats = new ArrayList<>();
        for (OperationSynchro op : lot.operations()) {
            resultats.add(traiterElement(op, user));
        }
        enregistrerLot(user.compteId(), cleIdempotence, lot.operations().size(), resultats);
        return new ReponseLot(resultats);
    }

    @Transactional(readOnly = true)
    public EtatSynchro etat(CurrentUser user) {
        // Curseur de synchronisation : date de reception de la derniere operation du compte (filtre RLS actif).
        Instant curseur = jdbc.query(
                "SELECT max(recu_le) AS curseur FROM operation WHERE compte_id = ?",
                rs -> rs.next() && rs.getTimestamp("curseur") != null
                        ? rs.getTimestamp("curseur").toInstant()
                        : Instant.now(),
                user.compteId()
        );
        return new EtatSynchro(curseur, 0);
    }

    private ResultatSynchro traiterElement(OperationSynchro op, CurrentUser user) {
        try {
            if (op == null || op.type() == null || op.charge() == null) {
                throw new RegleMetierException(CodeErreur.VALIDATION);
            }
            return switch (op.type()) {
                case "OPERATION" -> traiterCreation(op, user);
                case "CORRECTION" -> traiterCorrection(op, user);
                default -> new ResultatSynchro(extraireId(op), "REFUSEE", CodeErreur.VALIDATION.name(), null);
            };
        } catch (NoodoException e) {
            // Un element refuse n'annule pas les autres elements du lot : le statut et le code sont renvoyes au client.
            return new ResultatSynchro(extraireId(op), "REFUSEE", e.code().name(), null);
        }
    }

    private ResultatSynchro traiterCreation(OperationSynchro op, CurrentUser user) {
        OperationCreation cmd = objectMapper.convertValue(op.charge(), OperationCreation.class);
        OperationService.CreationResultat res = operationService.creer(cmd, "MOBILE", user);
        // Si l'id existe deja avec un contenu different, le client doit arbitrer : statut CONFLIT avec la version serveur.
        if (!res.creee() && !correspond(cmd, res.operation())) {
            return new ResultatSynchro(cmd.id(), "CONFLIT", null, res.operation());
        }
        return new ResultatSynchro(cmd.id(), res.creee() ? "CREEE" : "DEJA_PRESENTE", null, res.operation());
    }

    private ResultatSynchro traiterCorrection(OperationSynchro op, CurrentUser user) {
        if (op.cibleId() == null || op.versionBase() == null) {
            throw new RegleMetierException(CodeErreur.VALIDATION);
        }
        CorrectionCmd cmd = objectMapper.convertValue(op.charge(), CorrectionCmd.class);
        OperationService.CorrectionResultat res =
                operationService.corrigerAvecVersion(op.cibleId(), cmd, user, op.versionBase());
        // Correction avec versionBase : si l'operation a change cote serveur, renvoie CONFLIT et la version courante.
        if (res.enConflit()) {
            return new ResultatSynchro(op.cibleId(), "CONFLIT", null, res.versionServeur());
        }
        return new ResultatSynchro(op.cibleId(), "CREEE", null, res.correction().nouvelle());
    }

    private Optional<ReponseLot> trouverLotExistant(UUID compteId, String cle) {
        return jdbc.query(
                "SELECT resultat::text AS resultat FROM lot_synchro WHERE compte_id = ? AND cle_idempotence = ?",
                rs -> {
                    if (!rs.next()) {
                        return Optional.empty();
                    }
                    try {
                        List<ResultatSynchro> list = objectMapper.readValue(
                                rs.getString("resultat"), new TypeReference<>() {});
                        return Optional.of(new ReponseLot(list));
                    } catch (JsonProcessingException e) {
                        return Optional.empty();
                    }
                },
                compteId, cle
        );
    }

    private void enregistrerLot(UUID compteId, String cle, int nb, List<ResultatSynchro> resultats) {
        try {
            String json = objectMapper.writeValueAsString(resultats);
            jdbc.update(
                    "INSERT INTO lot_synchro (id, compte_id, cle_idempotence, nb_operations, resultat) VALUES (?, ?, ?, ?, CAST(? AS jsonb))",
                    UuidCreator.getTimeOrderedEpoch(), compteId, cle, nb, json);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Impossible de sérialiser le lot de synchro", e);
        }
    }

    private UUID extraireId(OperationSynchro op) {
        if (op == null) {
            return null;
        }
        if (op.cibleId() != null) {
            return op.cibleId();
        }
        Object raw = op.charge() != null ? op.charge().get("id") : null;
        if (raw instanceof String s) {
            try {
                return UUID.fromString(s);
            } catch (IllegalArgumentException ignored) {
                return null;
            }
        }
        return null;
    }

    private boolean correspond(OperationCreation cmd, OperationDto serveur) {
        return cmd.type().equals(serveur.type())
                && cmd.destination().equals(serveur.destination())
                && cmd.montant() == serveur.montant()
                && cmd.categorieId().equals(serveur.categorie() != null ? serveur.categorie().id() : null)
                && cmd.moyen().equals(serveur.moyen())
                && cmd.dateOperation().equals(serveur.dateOperation())
                && java.util.Objects.equals(cmd.libelle(), serveur.libelle())
                && java.util.Objects.equals(cmd.tiersId(), serveur.tiers() != null ? serveur.tiers().id() : null)
                && java.util.Objects.equals(cmd.quantite(), serveur.quantite())
                && java.util.Objects.equals(cmd.uniteId(), serveur.unite() != null ? serveur.unite().id() : null);
    }
}
