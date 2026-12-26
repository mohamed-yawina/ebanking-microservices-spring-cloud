package ma.emsi.statementservice.controllers;

import ma.emsi.statementservice.dto.StatementSummary;
import ma.emsi.statementservice.dto.StatementDetails;
import ma.emsi.statementservice.services.StatementQueryService;
import ma.emsi.statementservice.services.StatementPdfService;

import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/statements")
public class StatementController {

    private final StatementQueryService queryService;
    private final StatementPdfService pdfService;

    public StatementController(
            StatementQueryService queryService,
            StatementPdfService pdfService) {

        this.queryService = queryService;
        this.pdfService = pdfService;
    }

    @GetMapping("/me")
    public ResponseEntity<List<StatementSummary>> getMyStatements() {

        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(queryService.getMyStatements());
    }

    @GetMapping("/{id}")
    public ResponseEntity<StatementDetails> getMyStatement(
            @PathVariable UUID id) {

        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(queryService.getMyStatement(id));
    }

    @GetMapping("/{id}/pdf")
    public ResponseEntity<byte[]> downloadPdf(
            @PathVariable UUID id) {

        StatementDetails details =
                queryService.getMyStatement(id);

        byte[] pdf = pdfService.generate(details);

        String filename = "releve-"
                + details.statement().statementMonth()
                        .toString().substring(0, 7)
                + "-" + id + ".pdf";

        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_PDF)
                .contentLength(pdf.length)
                .cacheControl(CacheControl.noStore())
                .header(
                        HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment()
                                .filename(filename)
                                .build()
                                .toString()
                )
                .body(pdf);
    }
}