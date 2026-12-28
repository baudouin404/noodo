package bf.noodo.api.dto;

import java.util.List;

/**
 * Donnees du tableau de bord (totaux de la periode, courbe, dernieres operations, alertes, notifications).
 * Proprietes utilisees :
 * - periode (String) : periode concernee (mois ou date)
 * - recettes (long) : total des recettes
 * - depenses (long) : total des depenses
 * - resultatNet (long) : recettes moins depenses
 * - courbe (List<PointCourbe>) : points de la courbe
 * - dernieresOperations (List<OperationDto>) : dernieres operations enregistrees
 * - alertes (List<AlerteDto>) : alertes de budget
 * - nbNotificationsNonLues (int) : nombre de notifications non lues
 */
public record TableauDeBordDto(
        String periode,
        long recettes,
        long depenses,
        long resultatNet,
        List<PointCourbe> courbe,
        List<OperationDto> dernieresOperations,
        List<AlerteDto> alertes,
        int nbNotificationsNonLues
) {}
