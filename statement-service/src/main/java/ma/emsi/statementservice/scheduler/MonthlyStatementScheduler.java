package ma.emsi.statementservice.scheduler;

import ma.emsi.statementservice.services.StatementJobService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.batch.core.BatchStatus;
import org.springframework.batch.core.job.JobExecution;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.YearMonth;
import java.time.ZoneOffset;

@Component
public class MonthlyStatementScheduler {

    private static final Logger log =
            LoggerFactory.getLogger(MonthlyStatementScheduler.class);

    private final StatementJobService service;

    public MonthlyStatementScheduler(StatementJobService service) {
        this.service = service;
    }

    @Scheduled(
        cron = "${statement.schedule.cron:0 0 2 1 * *}",
        zone = "UTC"
    )
    public void generatePreviousMonth() {

        YearMonth month =
                YearMonth.now(ZoneOffset.UTC).minusMonths(1);

        try {
            JobExecution execution = service.generate(month);

            if (execution.getStatus() == BatchStatus.COMPLETED) {
                log.info("Monthly statements generated for {}", month);
            } else {
                log.error("Statement job status for {}: {}",
                        month, execution.getStatus());
            }

        } catch (Exception ex) {
            log.error("Monthly statement generation failed for {}", month);
        }
    }
}