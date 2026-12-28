package bf.noodo.rapport.api;

import bf.noodo.api.dto.ExportDemandeDto;
import bf.noodo.commun.securite.CurrentUser;
import bf.noodo.rapport.service.ExportMetierService;
import jakarta.validation.Valid;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

/**
 * Controleur REST des exports (/api/v1/exports).
 * Role : expose la generation d'un export, la liste des exports et le telechargement d'un fichier.
 * Utilite : fournir les extractions de donnees aux utilisatrices autorisees.
 * Proprietes utilisees :
 * - service (ExportMetierService)
 */
@RestController
@RequestMapping("/api/v1/exports")
@PreAuthorize("hasRole('PROPRIETAIRE')")
public class ExportController {

    private static final MediaType XLSX_MEDIA_TYPE = MediaType.parseMediaType(
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");

    private final ExportMetierService service;

    public ExportController(ExportMetierService service) {
        this.service = service;
    }

    @GetMapping
    public List<ExportDemandeDto> lister() {
        return service.lister(CurrentUser.orNull());
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ExportDemandeDto generer(@Valid @RequestBody CreationExportCmd cmd) {
        return service.generer(cmd, CurrentUser.orNull());
    }

    @GetMapping("/{id}/telecharger")
    public ResponseEntity<byte[]> telecharger(@PathVariable UUID id) {
        ExportMetierService.FichierExport fichier = service.telecharger(id, CurrentUser.orNull());
        MediaType type = "CSV".equals(fichier.format()) ? MediaType.parseMediaType("text/csv; charset=UTF-8") : XLSX_MEDIA_TYPE;
        return ResponseEntity.ok()
                .contentType(type)
                .cacheControl(CacheControl.noStore())
                .header("X-Content-Type-Options", "nosniff")
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment().filename(fichier.nomFichier()).build().toString())
                .body(fichier.octets());
    }
}
