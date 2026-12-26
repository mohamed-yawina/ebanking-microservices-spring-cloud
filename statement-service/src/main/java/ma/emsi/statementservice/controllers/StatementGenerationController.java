package ma.emsi.statementservice.controllers;

import ma.emsi.statementservice.services.StatementJobService;

import org.springframework.batch.core.BatchStatus;
import org.springframework.batch.core.job.JobExecution;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.time.YearMonth;
import java.time.ZoneOffset;
import java.util.Map;

@RestController
@RequestMapping("/statements")
public class StatementGenerationController {

    private final StatementJobService service;

    public StatementGenerationController(StatementJobService service) {
        this.service = service;
    }

    @PostMapping("/generate")
    public Map<String, Object> generate(
            @RequestParam String month) {

        YearMonth period;

        try {
            period = YearMonth.parse(month);

            if (period.getYear() < 1900 ||
                period.isAfter(YearMonth.now(ZoneOffset.UTC))) {
                throw new IllegalArgumentException();
            }

        } catch (RuntimeException ex) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Invalid statement month");
        }

        JobExecution execution;

        try {
            execution = service.generate(period);
        } catch (Exception ex) {
            throw new ResponseStatusException(
                    HttpStatus.SERVICE_UNAVAILABLE,
                    "Statement generation unavailable");
        }

        if (execution.getStatus() != BatchStatus.COMPLETED) {
            throw new ResponseStatusException(
                    HttpStatus.INTERNAL_SERVER_ERROR,
                    "Statement generation failed");
        }

        return Map.of(
                "month", period.toString(),
                "jobExecutionId", execution.getId(),
                "status", execution.getStatus().name()
        );
    }
}