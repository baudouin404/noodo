package bf.noodo.facturation.service;

import bf.noodo.commun.parametre.ReglageGlobalService;
import bf.noodo.api.dto.FactureDto;
import bf.noodo.api.dto.LigneFacture;
import bf.noodo.api.dto.PieceJointeDto;
import bf.noodo.api.dto.ReglementDto;
import bf.noodo.api.dto.TiersResumeDto;
import bf.noodo.commun.audit.AuditService;
import bf.noodo.commun.erreur.CodeErreur;
import bf.noodo.commun.erreur.ConflitException;
import bf.noodo.commun.erreur.IntrouvableException;
import bf.noodo.commun.erreur.RegleMetierException;
import bf.noodo.commun.securite.CurrentUser;
import bf.noodo.commun.securite.NoodoProperties;
import bf.noodo.commun.temps.HorlogeMetier;
import bf.noodo.budget.service.BudgetEvaluator;
import bf.noodo.facturation.api.AnnulationReglementCmd;
import bf.noodo.facturation.api.CreationFactureCmd;
import bf.noodo.facturation.api.CreationReglementCmd;
import bf.noodo.facturation.depot.FactureRepository;
import bf.noodo.facturation.depot.ReglementRepository;
import bf.noodo.facturation.domaine.FactureEntity;
import bf.noodo.facturation.domaine.LigneFactureEntity;
import bf.noodo.facturation.domaine.ReglementEntity;
import bf.noodo.journal.depot.OperationRepository;
import bf.noodo.journal.domaine.OperationEntity;
import bf.noodo.referentiel.depot.CategorieRepository;
import bf.noodo.referentiel.domaine.CategorieEntity;
import bf.noodo.tiers.depot.TiersRepository;
import bf.noodo.tiers.domaine.TiersEntity;
import com.github.f4b6a3.uuid.UuidCreator;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.YearMonth;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Factures et règlements déclaratifs (FA-01..10, EX-11..13).
 */
@Service
public class FactureService {

    private record EtatFacture(long regle, long reste, String etat) {}

    private final FactureRepository factures;
    private final ReglementRepository reglements;
    private final TiersRepository tiers;
    private final CategorieRepository categories;
    private final OperationRepository operations;
    private final JdbcTemplate jdbc;
    private final AuditService auditService;
    private final HorlogeMetier horloge;
    private final NoodoProperties properties;
    private final BudgetEvaluator budgetEvaluator;
    private final ReglageGlobalService reglagesGlobaux;

    public FactureService(FactureRepository factures, ReglementRepository reglements, TiersRepository tiers,
                          CategorieRepository categories, OperationRepository operations, JdbcTemplate jdbc,
                          AuditService auditService, HorlogeMetier horloge, NoodoProperties properties,
                          BudgetEvaluator budgetEvaluator, ReglageGlobalService reglagesGlobaux) {
        this.factures = factures;
        this.reglements = reglements;
        this.tiers = tiers;
        this.categories = categories;
        this.operations = operations;
        this.jdbc = jdbc;
        this.auditService = auditService;
        this.horloge = horloge;
        this.properties = properties;
        this.budgetEvaluator = budgetEvaluator;
        this.reglagesGlobaux = reglagesGlobaux;
    }

    @Transactional(readOnly = true)
    public List<FactureDto> lister(String sens, UUID tiersId, CurrentUser user) {
        return lister(sens, tiersId, null, user);
    }

    @Transactional(readOnly = true)
    public List<FactureDto> lister(String sens, UUID tiersId, String etat, CurrentUser user) {
        List<FactureEntity> resultat = factures.findAllByCompteIdOrderByDateEmissionDescNumeroDesc(user.compteId())
                .stream()
                .filter(f -> sens == null || sens.isBlank() || f.getSens().equals(sens))
                .filter(f -> tiersId == null || f.getTiersId().equals(tiersId))
                .toList();
        List<FactureDto> dtos = toDtos(resultat, user.compteId());
        if (etat == null || etat.isBlank()) {
            return dtos;
        }
        return dtos.stream().filter(d -> d.etat().equals(etat)).toList();
    }

    @Transactional(readOnly = true)
    public bf.noodo.api.dto.FactureSyntheseDto synthese(CurrentUser user) {
        return jdbc.query("""
                SELECT
                  COALESCE(SUM(reste) FILTER (WHERE sens = 'VENTE' AND etat NOT IN ('ANNULEE', 'BROUILLON', 'SOLDEE')), 0) AS creances_clients,
                  COALESCE(SUM(reste) FILTER (WHERE sens = 'VENTE' AND etat = 'EN_RETARD'), 0) AS creances_en_retard,
                  COUNT(*) FILTER (WHERE sens = 'VENTE' AND etat = 'EN_RETARD') AS nb_ventes_retard,
                  COALESCE(SUM(reste) FILTER (WHERE sens = 'ACHAT' AND etat NOT IN ('ANNULEE', 'BROUILLON', 'SOLDEE')), 0) AS dettes_fournisseurs,
                  COALESCE(SUM(reste) FILTER (WHERE sens = 'ACHAT' AND etat = 'EN_RETARD'), 0) AS dettes_en_retard,
                  COUNT(*) FILTER (WHERE sens = 'ACHAT' AND etat = 'EN_RETARD') AS nb_achats_retard
                FROM v_facture_etat
                WHERE compte_id = ?
                """, rs -> rs.next()
                ? new bf.noodo.api.dto.FactureSyntheseDto(
                        rs.getLong("creances_clients"),
                        rs.getLong("creances_en_retard"),
                        rs.getInt("nb_ventes_retard"),
                        rs.getLong("dettes_fournisseurs"),
                        rs.getLong("dettes_en_retard"),
                        rs.getInt("nb_achats_retard"))
                : new bf.noodo.api.dto.FactureSyntheseDto(0, 0, 0, 0, 0, 0),
                user.compteId());
    }

    @Transactional
    public FactureDto creer(CreationFactureCmd cmd, CurrentUser user) {
        long total = validerEtCalculerTotal(cmd);
        TiersEntity tiersEntity = trouverTiers(cmd.tiersId(), user.compteId());
        String typeTiersAttendu = "VENTE".equals(cmd.sens()) ? "CLIENT" : "FOURNISSEUR";
        if (!typeTiersAttendu.equals(tiersEntity.getType()) || tiersEntity.isArchive()) {
            throw new RegleMetierException(CodeErreur.TIERS_TYPE_INCOHERENT);
        }
        String numero = cmd.numero().trim();
        if (factures.existsByCompteIdAndSensAndTiersIdAndNumero(
                user.compteId(), cmd.sens(), cmd.tiersId(), numero)) {
            throw new ConflitException(CodeErreur.REFERENCE_EXISTANTE);
        }
        boolean brouillon = Boolean.TRUE.equals(cmd.brouillon());
        FactureEntity facture = FactureEntity.creer(
                UuidCreator.getTimeOrderedEpoch(), user.compteId(), cmd.sens(), numero, cmd.tiersId(),
                cmd.dateEmission(), cmd.dateEcheance(), total, brouillon, convertirLignes(cmd.lignes()),
                user.id(), horloge.maintenantUtc());
        FactureEntity enregistree = factures.saveAndFlush(facture);
        auditService.tracer("CREER_FACTURE", "facture", enregistree.getId());
        return toDto(enregistree, tiersEntity, lireEtat(enregistree, user.compteId()), List.of(), List.of());
    }

    @Transactional
    public FactureDto modifierBrouillon(UUID id, bf.noodo.facturation.api.ModificationFactureCmd cmd, CurrentUser user) {
        FactureEntity facture = factures.findForUpdate(id, user.compteId())
                .orElseThrow(() -> new IntrouvableException(CodeErreur.FACTURE_INTROUVABLE));
        if (facture.isAnnulee()) {
            throw new ConflitException(CodeErreur.FACTURE_NON_MODIFIABLE);
        }
        if (!facture.isBrouillon()) {
            throw new ConflitException(CodeErreur.FACTURE_NON_BROUILLON);
        }
        long total = validerEtCalculerTotalLignes(cmd.dateEmission(), cmd.dateEcheance(), cmd.lignes());
        facture.modifierBrouillon(cmd.dateEmission(), cmd.dateEcheance(), total, convertirLignes(cmd.lignes()));
        FactureEntity maj = factures.saveAndFlush(facture);
        auditService.tracer("MODIFIER_FACTURE", "facture", id);
        return lire(maj.getId(), user);
    }

    @Transactional
    public FactureDto emettre(UUID id, CurrentUser user) {
        FactureEntity facture = factures.findForUpdate(id, user.compteId())
                .orElseThrow(() -> new IntrouvableException(CodeErreur.FACTURE_INTROUVABLE));
        if (facture.isAnnulee()) {
            throw new ConflitException(CodeErreur.FACTURE_NON_MODIFIABLE);
        }
        if (!facture.isBrouillon()) {
            throw new ConflitException(CodeErreur.FACTURE_NON_BROUILLON);
        }
        facture.emettre();
        factures.saveAndFlush(facture);
        auditService.tracer("EMETTRE_FACTURE", "facture", id);
        return lire(id, user);
    }

    @Transactional(readOnly = true)
    public FactureDto lire(UUID id, CurrentUser user) {
        FactureEntity facture = trouverFacture(id, user.compteId());
        TiersEntity tiersEntity = trouverTiers(facture.getTiersId(), user.compteId());
        List<ReglementEntity> paiements = reglements.findAllByCompteIdAndFactureIdInOrderByDateReglementAsc(
                user.compteId(), List.of(id));
        List<PieceJointeDto> pieces = lirePiecesParFacture(user.compteId(), List.of(id))
                .getOrDefault(id, List.of());
        return toDto(facture, tiersEntity, lireEtat(facture, user.compteId()), paiements, pieces);
    }

    @Transactional
    public FactureDto regler(UUID factureId, CreationReglementCmd cmd, CurrentUser user) {
        FactureEntity facture = factures.findForUpdate(factureId, user.compteId())
                .orElseThrow(() -> new IntrouvableException(CodeErreur.FACTURE_INTROUVABLE));
        if (facture.isAnnulee()) {
            throw new ConflitException(CodeErreur.FACTURE_NON_MODIFIABLE);
        }
        if (facture.isBrouillon()) {
            throw new ConflitException(CodeErreur.FACTURE_BROUILLON);
        }
        long plafond = Math.min(properties.limites().operationMax(),
                reglagesGlobaux.entierLong("operation.plafond"));
        if (cmd.montant() > plafond) {
            throw new RegleMetierException(CodeErreur.MONTANT_INVALIDE);
        }
        if (!horloge.estDansFenetreOperation(cmd.dateReglement())) {
            throw new RegleMetierException(CodeErreur.DATE_INVALIDE);
        }
        EtatFacture etat = lireEtat(facture, user.compteId());
        if (etat.reste() <= 0) {
            throw new ConflitException(CodeErreur.FACTURE_SOLDEE);
        }
        if (cmd.montant() > etat.reste()) {
            throw new RegleMetierException(CodeErreur.REGLEMENT_SUPERIEUR_AU_RESTE);
        }
        CategorieEntity categorie = categories.findByIdAndCompteId(cmd.categorieId(), user.compteId())
                .filter(CategorieEntity::isActive)
                .orElseThrow(() -> new IntrouvableException(CodeErreur.INTROUVABLE));
        String typeOperation = "VENTE".equals(facture.getSens()) ? "RECETTE" : "DEPENSE";
        if (!typeOperation.equals(categorie.getType())) {
            throw new RegleMetierException(CodeErreur.CATEGORIE_TYPE_INCOHERENT);
        }

        Instant maintenant = horloge.maintenantUtc();
        UUID operationId = UuidCreator.getTimeOrderedEpoch();
        OperationEntity operation = operations.saveAndFlush(OperationEntity.creer(
                operationId, user.compteId(), typeOperation, cmd.montant(), categorie.getId(),
                cmd.moyen(), cmd.dateReglement(), "Règlement facture " + facture.getNumero(),
                facture.getTiersId(), null, null, user.id(), "REGLEMENT", maintenant));
        tracerHistorique(user.compteId(), operation.getId(), "CREEE", user.id());
        if ("DEPENSE".equals(typeOperation)) {
            budgetEvaluator.evaluer(user.compteId(), categorie.getId(), YearMonth.from(cmd.dateReglement()).toString());
        }
        ReglementEntity reglement = reglements.saveAndFlush(ReglementEntity.creer(
                UuidCreator.getTimeOrderedEpoch(), user.compteId(), factureId, cmd.montant(), cmd.moyen(),
                cmd.dateReglement(), operation.getId(), maintenant));
        auditService.tracer("CREER_REGLEMENT", "reglement", reglement.getId());
        return lire(factureId, user);
    }

    @Transactional
    public FactureDto annulerReglement(UUID factureId, UUID reglementId, AnnulationReglementCmd cmd,
                                       CurrentUser user) {
        FactureEntity facture = factures.findForUpdate(factureId, user.compteId())
                .orElseThrow(() -> new IntrouvableException(CodeErreur.FACTURE_INTROUVABLE));
        ReglementEntity reglement = reglements.findForUpdate(reglementId, factureId, user.compteId())
                .orElseThrow(() -> new IntrouvableException(CodeErreur.INTROUVABLE));
        if (reglement.isAnnule()) {
            throw new ConflitException(CodeErreur.REGLEMENT_DEJA_ANNULE);
        }
        OperationEntity operation = operations.findForUpdate(reglement.getOperationId())
                .orElseThrow(() -> new IntrouvableException(CodeErreur.OPERATION_INTROUVABLE));
        Instant maintenant = horloge.maintenantUtc();
        operation.annuler();
        operations.saveAndFlush(operation);
        OperationEntity contrepassation = operations.saveAndFlush(OperationEntity.contrepassation(
                UuidCreator.getTimeOrderedEpoch(), operation, cmd.motif().trim(), user.id(), maintenant));
        reglement.annuler();
        reglements.saveAndFlush(reglement);
        tracerHistorique(user.compteId(), operation.getId(), "ANNULEE", user.id());
        tracerHistorique(user.compteId(), contrepassation.getId(), "CREEE", user.id());
        auditService.tracer("ANNULER_REGLEMENT", "reglement", reglementId);
        return lire(facture.getId(), user);
    }

    @Transactional
    public FactureDto annulerFacture(UUID id, CurrentUser user) {
        FactureEntity facture = factures.findForUpdate(id, user.compteId())
                .orElseThrow(() -> new IntrouvableException(CodeErreur.FACTURE_INTROUVABLE));
        if (facture.isAnnulee()) {
            throw new ConflitException(CodeErreur.FACTURE_NON_MODIFIABLE);
        }
        if (reglements.existsByCompteIdAndFactureIdAndAnnuleFalse(user.compteId(), id)) {
            throw new ConflitException(CodeErreur.FACTURE_AVEC_REGLEMENT);
        }
        facture.annuler();
        FactureEntity annulee = factures.saveAndFlush(facture);
        auditService.tracer("ANNULER_FACTURE", "facture", id);
        return toDto(annulee, trouverTiers(annulee.getTiersId(), user.compteId()),
                lireEtat(annulee, user.compteId()), List.of(),
                lirePiecesParFacture(user.compteId(), List.of(id)).getOrDefault(id, List.of()));
    }

    private long validerEtCalculerTotal(CreationFactureCmd cmd) {
        if (cmd == null || !("VENTE".equals(cmd.sens()) || "ACHAT".equals(cmd.sens()))
                || cmd.numero() == null || cmd.numero().isBlank()) {
            throw new RegleMetierException(CodeErreur.LIGNES_INVALIDES);
        }
        return validerEtCalculerTotalLignes(cmd.dateEmission(), cmd.dateEcheance(), cmd.lignes());
    }

    private long validerEtCalculerTotalLignes(java.time.LocalDate dateEmission, java.time.LocalDate dateEcheance,
                                              List<LigneFacture> lignes) {
        if (dateEmission == null || dateEcheance == null
                || dateEcheance.isBefore(dateEmission)
                || lignes == null || lignes.isEmpty() || lignes.size() > 50) {
            throw new RegleMetierException(CodeErreur.LIGNES_INVALIDES);
        }
        try {
            long total = 0;
            for (LigneFacture ligne : lignes) {
                if (ligne == null || ligne.libelle() == null || ligne.libelle().trim().length() < 2
                        || ligne.libelle().trim().length() > 80 || ligne.quantite() <= 0
                        || ligne.prixUnitaire() <= 0) {
                    throw new RegleMetierException(CodeErreur.LIGNES_INVALIDES);
                }
                total = Math.addExact(total, Math.multiplyExact((long) ligne.quantite(), ligne.prixUnitaire()));
            }
            if (total <= 0) {
                throw new RegleMetierException(CodeErreur.LIGNES_INVALIDES);
            }
            return total;
        } catch (ArithmeticException e) {
            throw new RegleMetierException(CodeErreur.LIGNES_INVALIDES);
        }
    }

    private List<LigneFactureEntity> convertirLignes(List<LigneFacture> lignes) {
        return lignes.stream()
                .map(ligne -> new LigneFactureEntity(ligne.libelle().trim(), ligne.quantite(), ligne.prixUnitaire()))
                .toList();
    }

    private List<FactureDto> toDtos(List<FactureEntity> liste, UUID compteId) {
        if (liste.isEmpty()) {
            return List.of();
        }
        Map<UUID, TiersEntity> tiersParId = tiers.findAllByCompteIdOrderByNomAsc(compteId).stream()
                .collect(Collectors.toMap(TiersEntity::getId, tiers -> tiers));
        List<UUID> factureIds = liste.stream().map(FactureEntity::getId).toList();
        Map<UUID, List<ReglementEntity>> reglementsParFacture =
                reglements.findAllByCompteIdAndFactureIdInOrderByDateReglementAsc(compteId, factureIds).stream()
                        .collect(Collectors.groupingBy(ReglementEntity::getFactureId));
        Map<UUID, List<PieceJointeDto>> piecesParFacture = lirePiecesParFacture(compteId, factureIds);
        Map<UUID, EtatFacture> etats = lireEtats(liste, compteId);
        return liste.stream().map(facture -> toDto(facture, tiersParId.get(facture.getTiersId()),
                etats.get(facture.getId()),
                reglementsParFacture.getOrDefault(facture.getId(), List.of()),
                piecesParFacture.getOrDefault(facture.getId(), List.of()))).toList();
    }

    private Map<UUID, List<PieceJointeDto>> lirePiecesParFacture(UUID compteId, List<UUID> factureIds) {
        Map<UUID, List<PieceJointeDto>> resultat = new HashMap<>();
        if (factureIds.isEmpty()) {
            return resultat;
        }
        String placeholders = factureIds.stream().map(id -> "?").collect(Collectors.joining(","));
        Object[] params = new Object[factureIds.size() + 1];
        params[0] = compteId;
        for (int i = 0; i < factureIds.size(); i++) {
            params[i + 1] = factureIds.get(i);
        }
        jdbc.query(
                "SELECT id, facture_id, type_mime, taille_octets, cree_le FROM piece_jointe "
                        + "WHERE compte_id = ? AND facture_id IN (" + placeholders + ") ORDER BY cree_le ASC",
                rs -> {
                    UUID factureId = rs.getObject("facture_id", UUID.class);
                    PieceJointeDto dto = new PieceJointeDto(
                            rs.getObject("id", UUID.class),
                            rs.getString("type_mime"),
                            rs.getInt("taille_octets"),
                            rs.getTimestamp("cree_le").toInstant());
                    resultat.computeIfAbsent(factureId, k -> new java.util.ArrayList<>()).add(dto);
                },
                params);
        return resultat;
    }

    private Map<UUID, EtatFacture> lireEtats(List<FactureEntity> liste, UUID compteId) {
        Map<UUID, EtatFacture> etats = new HashMap<>();
        jdbc.query("""
                SELECT id, regle, reste, etat
                FROM v_facture_etat
                WHERE compte_id = ?
                """, rs -> {
            UUID id = rs.getObject("id", UUID.class);
            etats.put(id, new EtatFacture(rs.getLong("regle"), rs.getLong("reste"), rs.getString("etat")));
        }, compteId);
        return etats;
    }

    private EtatFacture lireEtat(FactureEntity facture, UUID compteId) {
        return jdbc.query("""
                SELECT regle, reste, etat
                FROM v_facture_etat
                WHERE compte_id = ? AND id = ?
                """, rs -> rs.next()
                ? new EtatFacture(rs.getLong("regle"), rs.getLong("reste"), rs.getString("etat"))
                : new EtatFacture(0, facture.getTotal(), facture.isAnnulee() ? "ANNULEE" : (facture.isBrouillon() ? "BROUILLON" : "A_PAYER")),
                compteId, facture.getId());
    }

    private FactureDto toDto(FactureEntity facture, TiersEntity tiersEntity, EtatFacture etat,
                             List<ReglementEntity> reglementsEntity, List<PieceJointeDto> piecesDto) {
        if (tiersEntity == null) {
            throw new IntrouvableException(CodeErreur.TIERS_INTROUVABLE);
        }
        List<LigneFacture> lignes = facture.getLignes().stream()
                .map(ligne -> new LigneFacture(ligne.libelle(), ligne.quantite(), ligne.prixUnitaire()))
                .toList();
        List<ReglementDto> reglementsDto = reglementsEntity.stream().map(reglement -> new ReglementDto(
                reglement.getId(), reglement.getMontant(), reglement.getMoyen(), reglement.getDateReglement(),
                reglement.isAnnule(), reglement.getOperationId())).toList();
        return new FactureDto(facture.getId(), facture.getSens(), facture.getNumero(),
                new TiersResumeDto(tiersEntity.getId(), tiersEntity.getNom(), tiersEntity.getType()),
                facture.getDateEmission(), facture.getDateEcheance(), lignes, facture.getTotal(),
                etat.regle(), etat.reste(), etat.etat(), reglementsDto, piecesDto);
    }

    private FactureEntity trouverFacture(UUID id, UUID compteId) {
        return factures.findByIdAndCompteId(id, compteId)
                .orElseThrow(() -> new IntrouvableException(CodeErreur.FACTURE_INTROUVABLE));
    }

    private TiersEntity trouverTiers(UUID id, UUID compteId) {
        return tiers.findByIdAndCompteId(id, compteId)
                .orElseThrow(() -> new IntrouvableException(CodeErreur.TIERS_INTROUVABLE));
    }

    private void tracerHistorique(UUID compteId, UUID operationId, String evenement, UUID acteurId) {
        jdbc.update("INSERT INTO operation_historique (compte_id, operation_id, evenement, acteur_id) VALUES (?, ?, ?, ?)",
                compteId, operationId, evenement, acteurId);
    }
}
