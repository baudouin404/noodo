package bf.noodo.api.dto;

import java.util.List;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;

/**
 * Lot d'operations/corrections envoye par le client hors ligne pour synchronisation.
 * Proprietes utilisees :
 * - operations (List<OperationSynchro>) : operations du lot de synchronisation
 */
public record LotSynchro(@NotNull @NotEmpty List<@Valid OperationSynchro> operations) {}
