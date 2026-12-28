package bf.noodo.journal.service;

import bf.noodo.commun.parametre.ReglageGlobalService;
import bf.noodo.api.dto.CategorieDto;
import bf.noodo.api.dto.OperationCreation;
import bf.noodo.api.dto.OperationDto;
import bf.noodo.commun.audit.AuditService;
import bf.noodo.commun.erreur.CodeErreur;
import bf.noodo.commun.erreur.ConflitException;
import bf.noodo.commun.erreur.IntrouvableException;
import bf.noodo.commun.erreur.RegleMetierException;
import bf.noodo.commun.pagination.PageReponse;
import bf.noodo.commun.securite.CurrentUser;
import bf.noodo.commun.securite.NoodoProperties;
import bf.noodo.commun.temps.HorlogeMetier;
import bf.noodo.budget.service.BudgetEvaluator;
import bf.noodo.journal.api.CorrectionCmd;
import bf.noodo.journal.depot.OperationRepository;
import bf.noodo.journal.domaine.OperationEntity;
import bf.noodo.referentiel.depot.CategorieRepository;
import bf.noodo.referentiel.domaine.CategorieEntity;
import bf.noodo.referentiel.service.CategorieService;
import com.github.f4b6a3.uuid.UuidCreator;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Journal des opérations financières : création idempotente et contrepassation (ALG-02, ALG-03, RG-01..03).
 */
@Service
public class OperationService {

    public record CreationResultat(boolean creee, OperationDto operation) {}

    public record CorrectionResultat(CorrectionCmd.CorrectionDto correction, OperationDto versionServeur) {
        public boolean enConflit() {
            return versionServeur != null;
        }
    }

    public record HistoriqueItem(long id, String evenement, UUID acteurId, Instant creeLe) {}

    private final OperationRepository operations;
    private final CategorieRepository categories;
    private final HorlogeMetier horloge;
    private final AuditService auditService;
    private final JdbcTemplate jdbc;
    private final NoodoProperties properties;
    private final BudgetEvaluator budgetEvaluator;
    private final ReglageGlobalService reglagesGlobaux;

    public OperationService(OperationRepository operations,
                            CategorieRepository categories,
                            HorlogeMetier horloge,
                            AuditService auditService,
                            JdbcTemplate jdbc,
                            NoodoProperties properties,
                            BudgetEvaluator budgetEvaluator,
                            ReglageGlobalService reglagesGlobaux) {
        this.operations = operations;
        this.categories = categories;
        this.horloge = horloge;
        this.auditService = auditService;
        this.jdbc = jdbc;
        this.properties = properties;
        this.budgetEvaluator = budgetEvaluator;
        this.reglagesGlobaux = reglagesGlobaux;
    }

    @Transactional
    public CreationResultat creer(OperationCreation cmd, String origine, CurrentUser user) {
        validerCreation(cmd);
        // Idempotence naturelle : l'id UUIDv7 fourni par le client est cle primaire ; un rejeu renvoie l'operation existante.
        Optional<OperationEntity> existante = operations.findById(cmd.id());
        if (existante.isPresent()) {
            return new CreationResultat(false, toDto(existante.get()));
        }
        CategorieEntity cat = verifierCategorie(cmd.categorieId(), cmd.type());
        OperationEntity saved = operations.saveAndFlush(OperationEntity.creer(
                cmd.id(), user.compteId(), cmd.type(), cmd.destination(), cmd.montant(), cat.getId(),
                cmd.moyen(), cmd.dateOperation(), cmd.libelle(), cmd.tiersId(),
                cmd.quantite(), cmd.uniteId(), user.id(), origine, horloge.maintenantUtc()));
        tracerHistorique(user.compteId(), saved.getId(), "CREEE", user.id());
        // Une depense peut declencher une alerte de budget pour le mois de l'operation.
        evaluerBudgetSiDepense(saved.getType(), saved.getCategorieId(), saved.getDateOperation(), user.compteId());
        return new CreationResultat(true, toDto(saved, CategorieService.toDto(cat)));
    }

    @Transactional(readOnly = true)
    public PageReponse<OperationDto> lister(String type, LocalDate du, LocalDate au, UUID categorieId,
                                            String moyen, String q, int page, int taille, CurrentUser user) {
        // Taille de page bornee entre 1 et 100, tri par date d'operation puis id decroissants.
        int safeTaille = Math.min(Math.max(taille, 1), 100);
        PageRequest pageable = PageRequest.of(Math.max(page, 0), safeTaille,
                Sort.by(Sort.Direction.DESC, "dateOperation").and(Sort.by(Sort.Direction.DESC, "id")));
        Specification<OperationEntity> spec = filtrer(type, du, au, categorieId, moyen, q, user);
        Page<OperationEntity> res = operations.findAll(spec, pageable);
        List<OperationDto> items = res.getContent().stream().map(this::toDto).toList();
        return new PageReponse<>(items, res.getNumber(), res.getSize(), res.getTotalElements());
    }

    @Transactional(readOnly = true)
    public OperationDto lire(UUID id, CurrentUser user) {
        OperationEntity op = trouverAutorisee(id, user);
        return toDto(op);
    }

    @Transactional(readOnly = true)
    public List<HistoriqueItem> historique(UUID id, CurrentUser user) {
        trouverAutorisee(id, user);
        return jdbc.query(
                "SELECT id, evenement, acteur_id, cree_le FROM operation_historique WHERE operation_id = ? ORDER BY id ASC",
                (rs, rowNum) -> new HistoriqueItem(
                        rs.getLong("id"),
                        rs.getString("evenement"),
                        (UUID) rs.getObject("acteur_id"),
                        rs.getTimestamp("cree_le").toInstant()),
                id
        );
    }

    // Correction synchrone : une version de base perimee leve 409 VERSION_CONFLIT avec la version serveur.
    @Transactional
    public CorrectionCmd.CorrectionDto corriger(UUID id, CorrectionCmd cmd, CurrentUser user) {
        CorrectionResultat resultat = corrigerAvecVersion(id, cmd, user, cmd.versionBase());
        if (resultat.enConflit()) {
            throw new ConflitException(CodeErreur.VERSION_CONFLIT,
                    Map.of("versionServeur", resultat.versionServeur().version()));
        }
        return resultat.correction();
    }

    @Transactional
    public CorrectionResultat corrigerAvecVersion(UUID id, CorrectionCmd cmd, CurrentUser user, Integer versionBase) {
        // Verrou pessimiste : serialise les corrections concurrentes sur la meme operation.
        OperationEntity op = operations.findForUpdate(id)
                .orElseThrow(() -> new IntrouvableException(CodeErreur.OPERATION_INTROUVABLE));
        verifierAuteurSiEmploye(op, user);
        if (versionBase != null && op.getVersion() != versionBase) {
            return new CorrectionResultat(null, versionServeurCourante(op, user));
        }
        verifierCorrigeable(op, cmd);
        CategorieEntity cat = verifierCategorie(cmd.categorieId(), cmd.type());
        Instant maintenant = horloge.maintenantUtc();
        // Modelise une correction par une ecriture append-only : l'original passe ANNULEE, une contrepassation l'equilibre,
        // puis une nouvelle operation porte les valeurs corrigees et reference l'original (corrige_de_id).
        op.annuler();
        operations.save(op);
        OperationEntity annulation = operations.saveAndFlush(OperationEntity.contrepassation(
                UuidCreator.getTimeOrderedEpoch(), op, cmd.motif(), user.id(), maintenant));
        UUID nouvelleId = cmd.nouvelleId() != null ? cmd.nouvelleId() : UuidCreator.getTimeOrderedEpoch();
        OperationEntity nouvelle = operations.saveAndFlush(OperationEntity.creer(
                nouvelleId, user.compteId(), cmd.type(),
                cmd.destination() != null ? cmd.destination() : op.getDestination(), cmd.montant(), cat.getId(),
                cmd.moyen(), cmd.dateOperation(), cmd.libelle(), op.getTiersId(),
                op.getQuantite(), op.getUniteId(), user.id(), op.getOrigine(), maintenant).marquerCorrigeDe(op.getId()));
        tracerHistorique(user.compteId(), op.getId(), "ANNULEE", user.id());
        tracerHistorique(user.compteId(), nouvelle.getId(), "CORRIGEE", user.id());
        evaluerBudgetSiDepense(nouvelle.getType(), nouvelle.getCategorieId(), nouvelle.getDateOperation(), user.compteId());
        auditService.tracer("CORRIGER_OPERATION", "operation", op.getId());
        return new CorrectionResultat(
                new CorrectionCmd.CorrectionDto(toDto(annulation), toDto(nouvelle, CategorieService.toDto(cat))),
                null);
    }

    private void validerCreation(OperationCreation cmd) {
        if (cmd == null || cmd.id() == null || cmd.categorieId() == null
                || cmd.dateOperation() == null
                || !("RECETTE".equals(cmd.type()) || "DEPENSE".equals(cmd.type()))
                || !("ESPECES".equals(cmd.moyen()) || "MOBILE_MONEY".equals(cmd.moyen()) || "AUTRE".equals(cmd.moyen()))) {
            throw new RegleMetierException(CodeErreur.VALIDATION);
        }
        // Le plafond effectif est le plus restrictif entre la configuration statique et le reglage global modifiable par l'admin.
        long plafond = Math.min(properties.limites().operationMax(),
                reglagesGlobaux.entierLong("operation.plafond"));
        if (cmd.montant() <= 0 || cmd.montant() > plafond) {
            throw new RegleMetierException(CodeErreur.MONTANT_INVALIDE);
        }
        if (!horloge.estDansFenetreOperation(cmd.dateOperation())) {
            throw new RegleMetierException(CodeErreur.DATE_INVALIDE);
        }
    }

    private CategorieEntity verifierCategorie(UUID categorieId, String type) {
        CategorieEntity cat = categories.findById(categorieId)
                .orElseThrow(() -> new IntrouvableException(CodeErreur.INTROUVABLE));
        if (!cat.getType().equals(type)) {
            throw new RegleMetierException(CodeErreur.CATEGORIE_TYPE_INCOHERENT);
        }
        return cat;
    }

    private void verifierCorrigeable(OperationEntity op, CorrectionCmd cmd) {
        if ("ANNULEE".equals(op.getStatut())) {
            throw new ConflitException(CodeErreur.OPERATION_DEJA_ANNULEE);
        }
        // Les operations issues d'un reglement de facture sont gerees par la facturation et ne sont pas corrigibles ici.
        if ("REGLEMENT".equals(op.getOrigine())) {
            throw new ConflitException(CodeErreur.OPERATION_LIEE_REGLEMENT);
        }
        if (cmd.motif() == null || cmd.motif().trim().length() < 3) {
            throw new RegleMetierException(CodeErreur.MOTIF_REQUIS);
        }
        if (!horloge.estDansFenetreOperation(cmd.dateOperation())) {
            throw new RegleMetierException(CodeErreur.DATE_INVALIDE);
        }
    }

    private OperationEntity trouverAutorisee(UUID id, CurrentUser user) {
        OperationEntity op = operations.findById(id)
                .orElseThrow(() -> new IntrouvableException(CodeErreur.OPERATION_INTROUVABLE));
        verifierAuteurSiEmploye(op, user);
        return op;
    }

    private OperationDto versionServeurCourante(OperationEntity op, CurrentUser user) {
        if (!"ANNULEE".equals(op.getStatut())) {
            return toDto(op);
        }
        return operations.findFirstByCorrigeDeIdOrderByCreeLeDesc(op.getId())
                .filter(courante -> !user.estEmployee() || courante.getSaisiPar().equals(user.id()))
                .map(this::toDto)
                .orElseGet(() -> toDto(op));
    }

    // Isolation des employes : un EMPLOYE ne voit et ne corrige que les operations qu'il a saisies (reponse 404 sinon).
    private void verifierAuteurSiEmploye(OperationEntity op, CurrentUser user) {
        if (user.estEmployee() && !op.getSaisiPar().equals(user.id())) {
            throw new IntrouvableException(CodeErreur.OPERATION_INTROUVABLE);
        }
    }

    private Specification<OperationEntity> filtrer(String type, LocalDate du, LocalDate au, UUID categorieId,
                                                   String moyen, String q, CurrentUser user) {
        return (root, query, cb) -> {
            List<Predicate> preds = new ArrayList<>();
            // Filtre de securite obligatoire pour les employes, combine aux filtres optionnels type/date/categorie/moyen/recherche.
            if (user.estEmployee()) {
                preds.add(cb.equal(root.get("saisiPar"), user.id()));
            }
            if (type != null && !type.isBlank()) preds.add(cb.equal(root.get("type"), type));
            if (du != null) preds.add(cb.greaterThanOrEqualTo(root.get("dateOperation"), du));
            if (au != null) preds.add(cb.lessThanOrEqualTo(root.get("dateOperation"), au));
            if (categorieId != null) preds.add(cb.equal(root.get("categorieId"), categorieId));
            if (moyen != null && !moyen.isBlank()) preds.add(cb.equal(root.get("moyen"), moyen));
            if (q != null && !q.isBlank()) {
                preds.add(cb.like(cb.lower(cb.coalesce(root.get("libelle"), "")), "%" + q.trim().toLowerCase() + "%"));
            }
            return cb.and(preds.toArray(Predicate[]::new));
        };
    }

    private void tracerHistorique(UUID compteId, UUID operationId, String evenement, UUID acteurId) {
        jdbc.update("INSERT INTO operation_historique (compte_id, operation_id, evenement, acteur_id) VALUES (?, ?, ?, ?)",
                compteId, operationId, evenement, acteurId);
    }

    private void evaluerBudgetSiDepense(String type, UUID categorieId, LocalDate dateOperation, UUID compteId) {
        if ("DEPENSE".equals(type)) {
            budgetEvaluator.evaluer(compteId, categorieId, YearMonth.from(dateOperation).toString());
        }
    }

    private OperationDto toDto(OperationEntity op) {
        CategorieDto cat = op.getCategorieId() != null
                ? categories.findById(op.getCategorieId()).map(CategorieService::toDto).orElse(null)
                : null;
        return toDto(op, cat);
    }

    private OperationDto toDto(OperationEntity op, CategorieDto cat) {
        return new OperationDto(op.getId(), op.getType(), op.getDestination(), op.getMontant(), cat, op.getMoyen(),
                op.getDateOperation(), op.getLibelle(), null, op.getQuantite(), null, op.getStatut(),
                op.isEstAnnulation(), op.getAnnulationDeId(), op.getCorrigeDeId(), op.getMotif(),
                op.getSaisiPar(), op.getOrigine(), op.getVersion(), op.getCreeLe(), List.of());
    }
}
