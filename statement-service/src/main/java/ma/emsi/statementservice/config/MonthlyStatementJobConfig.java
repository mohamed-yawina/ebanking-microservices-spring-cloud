package ma.emsi.statementservice.config;

import ma.emsi.statementservice.batch.*;
import ma.emsi.statementservice.clients.EbankStatementClient;

import org.springframework.batch.core.configuration.annotation.StepScope;
import org.springframework.batch.core.job.Job;
import org.springframework.batch.core.job.builder.JobBuilder;
import org.springframework.batch.core.repository.JobRepository;
import org.springframework.batch.core.step.Step;
import org.springframework.batch.core.step.builder.StepBuilder;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;

import java.time.YearMonth;

@Configuration(proxyBeanMethods = false)
public class MonthlyStatementJobConfig {

    @Bean
    @StepScope
    public StatementItemReader statementItemReader(
            EbankStatementClient client,
            @Value("#{jobParameters['month']}") String month) {

        return new StatementItemReader(
                client, YearMonth.parse(month));
    }

    @Bean
    public StatementItemProcessor statementItemProcessor() {
        return new StatementItemProcessor();
    }

    @Bean
    public StatementItemWriter statementItemWriter(
            JdbcTemplate jdbc) {

        return new StatementItemWriter(jdbc);
    }

    @Bean
    public Step monthlyStatementStep(
            JobRepository repository,
            PlatformTransactionManager transactionManager,
            StatementItemReader reader,
            StatementItemProcessor processor,
            StatementItemWriter writer) {

        return new StepBuilder(
                "monthlyStatementStep", repository)
                .<AccountOperations, GeneratedStatement>chunk(
                        10, transactionManager)
                .reader(reader)
                .processor(processor)
                .writer(writer)
                .build();
    }

    @Bean
    public Job monthlyStatementJob(
            JobRepository repository,
            Step monthlyStatementStep) {

        return new JobBuilder(
                "monthlyStatementJob", repository)
                .start(monthlyStatementStep)
                .build();
    }
}