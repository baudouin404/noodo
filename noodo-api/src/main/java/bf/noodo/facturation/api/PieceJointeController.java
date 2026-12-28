package bf.noodo.facturation.api;

import bf.noodo.api.dto.PieceJointeDto;
import bf.noodo.commun.securite.CurrentUser;
import bf.noodo.facturation.service.PieceJointeService;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.UUID;

/**
 * Controleur REST des pieces jointes de facture (/api/v1/factures/{id}/pieces et /pieces).
 * Role : expose le televersement multipart, la liste, le telechargement et la suppression des PDF.
 * Utilite : conserver les justificatifs PDF rattaches aux factures.
 * Proprietes utilisees :
 * - service (PieceJointeService)
 */
@RestController
@RequestMapping("/api/v1")
@PreAuthorize("hasAnyRole('PROPRIETAIRE','EMPLOYE')")
public class PieceJointeController {

    private final PieceJointeService service;

    public PieceJointeController(PieceJointeService service) {
        this.service = service;
    }

    @GetMapping("/factures/{factureId}/pieces")
    public List<PieceJointeDto> lister(@PathVariable UUID factureId) {
        return service.listerPourFacture(factureId, CurrentUser.orNull());
    }

    @PostMapping(value = "/factures/{factureId}/pieces", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    public PieceJointeDto televerser(@PathVariable UUID factureId,
                                     @RequestParam("fichier") MultipartFile fichier) {
        return service.televerserPdfFacture(factureId, fichier, CurrentUser.orNull());
    }

    @GetMapping("/pieces/{pieceId}/contenu")
    public ResponseEntity<byte[]> telecharger(@PathVariable UUID pieceId) {
        PieceJointeService.ContenuPiece piece = service.telecharger(pieceId, CurrentUser.orNull());
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(piece.typeMime()))
                .cacheControl(CacheControl.noStore())
                .header("X-Content-Type-Options", "nosniff")
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment().filename("facture-" + piece.id() + ".pdf").build().toString())
                .body(piece.octets());
    }

    @DeleteMapping("/pieces/{pieceId}")
    @PreAuthorize("hasRole('PROPRIETAIRE')")
    public ResponseEntity<Void> supprimer(@PathVariable UUID pieceId) {
        service.supprimer(pieceId, CurrentUser.orNull());
        return ResponseEntity.noContent().build();
    }
}
