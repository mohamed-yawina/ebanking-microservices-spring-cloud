package ma.emsi.statementservice.services;

import org.springframework.batch.core.job.Job;
import org.springframework.batch.core.job.JobExecution;
import org.springframework.batch.core.launch.JobOperator;
import org.springframework.batch.core.job.parameters.JobParametersBuilder;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;

import java.time.YearMonth;
import java.time.ZoneOffset;
import java.util.UUID;

@Service
public class StatementJobService {

    private final JobOperator jobOperator;
    private final Job job;

    public StatementJobService(
            JobOperator jobOperator,
            @Qualifier("monthlyStatementJob") Job job) {

        this.jobOperator = jobOperator;
        this.job = job;
    }

    public synchronized JobExecution generate(YearMonth month)
            throws Exception {

        if (month == null
                || month.getYear() < 1900
                || month.isAfter(YearMonth.now(ZoneOffset.UTC))) {

            throw new IllegalArgumentException("Invalid statement month");
        }

        return jobOperator.start(
                job,
                new JobParametersBuilder()
                        .addString("month", month.toString())
                        .addString("runId", UUID.randomUUID().toString())
                        .toJobParameters()
        );
    }
}