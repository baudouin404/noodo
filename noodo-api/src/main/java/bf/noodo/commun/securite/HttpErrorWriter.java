package bf.noodo.commun.securite;

import bf.noodo.api.dto.ErreurApi;
import bf.noodo.commun.erreur.ApiExceptionHandler;
import bf.noodo.commun.erreur.CodeErreur;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

/**
 * Utilitaire unique d'écriture JSON d'une ErreurApi dans les filtres et handlers de sécurité.
 */
public final class HttpErrorWriter {

    private HttpErrorWriter() {}

    public static void write(HttpServletResponse response, ObjectMapper mapper, CodeErreur code) throws IOException {
        write(response, mapper, code, null);
    }

    public static void write(HttpServletResponse response, ObjectMapper mapper, CodeErreur code,
                             Integer retryAfterSeconds) throws IOException {
        ErreurApi err = ApiExceptionHandler.construireErreur(code, null, null, retryAfterSeconds, null);
        response.setStatus(code.httpStatus().value());
        if (retryAfterSeconds != null) {
            response.setHeader(HttpHeaders.RETRY_AFTER, String.valueOf(retryAfterSeconds));
        }
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        mapper.writeValue(response.getOutputStream(), err);
    }
}
