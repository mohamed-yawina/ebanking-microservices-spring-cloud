package ma.emsi.creditservice;

import ma.emsi.creditservice.config.CreditOpenApiConfig;
import ma.emsi.creditservice.dto.*;
import ma.emsi.creditservice.enums.CreditStatus;
import ma.emsi.creditservice.enums.SubmissionChannel;
import ma.emsi.creditservice.exceptions.CreditConflictException;
import ma.emsi.creditservice.exceptions.CreditNotFoundException;
import ma.emsi.creditservice.security.CreditContextResolver;
import ma.emsi.creditservice.security.JwtCreditContextResolver;
import ma.emsi.creditservice.services.*;
import ma.emsi.creditservice.web.CreditExceptionHandler;
import ma.emsi.creditservice.web.CreditRequestRestController;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.validation.beanvalidation.LocalValidatorFactoryBean;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class CreditRequestRestControllerTest {
    private static final CreditCustomerContext CLIENT = new CreditCustomerContext(42L, SubmissionChannel.ANGULAR);
    private static final CreditAdvisorContext ADVISOR = new CreditAdvisorContext("advisor-test");
    private static final Instant SUBMITTED = Instant.parse("2026-01-01T10:00:00Z");
    private static final CreditRequestResponseDTO RESPONSE = new CreditRequestResponseDTO(UUID.randomUUID(), "CR-TEST", 42L,
            new BigDecimal("125.25"), 12, CreditStatus.PENDING, SubmissionChannel.ANGULAR, SUBMITTED, null, null, null, 0L);
    private CreditRequestService service;
    private CreditActor actor;
    private MockMvc mvc;

    @BeforeEach
    void setup() {
        service = mock(CreditRequestService.class);
        actor = CLIENT;
        CreditContextResolver resolver = () -> actor;
        var validator = new LocalValidatorFactoryBean();
        validator.afterPropertiesSet();
        mvc = MockMvcBuilders.standaloneSetup(new CreditRequestRestController(service, resolver))
                .setControllerAdvice(new CreditExceptionHandler()).setValidator(validator).build();
    }

    @Test
    void createsWithServerIdentityAndChannelAndReturnsLocation() throws Exception {
        when(service.create(eq(CLIENT), any())).thenReturn(RESPONSE);
        mvc.perform(post("/credits").contentType(MediaType.APPLICATION_JSON)
                        .header("X-Customer-Id", "999").header("X-Submission-Channel", "TELEGRAM")
                        .param("customerId", "999").param("channel", "TELEGRAM")
                        .content("{\"amount\":125.25,\"durationMonths\":12}"))
                .andExpect(status().isCreated()).andExpect(header().string("Location", "http://localhost/credits/CR-TEST"))
                .andExpect(jsonPath("$.customerId").value(42)).andExpect(jsonPath("$.channel").value("ANGULAR"));
        verify(service).create(CLIENT, new CreditRequestCreateDTO(new BigDecimal("125.25"), 12));
    }

    @Test
    void rejectsInvalidCreationAndIdentityInJson() throws Exception {
        for (String data : List.of("{\"amount\":0,\"durationMonths\":12}",
                "{\"amount\":100,\"durationMonths\":0}",
                "{\"amount\":100,\"durationMonths\":12,\"customerId\":999}",
                "{\"amount\":100,\"durationMonths\":12,\"channel\":\"TELEGRAM\"}",
                "{\"amount\":100,\"durationMonths\":12,\"status\":\"ACCEPTED\"}")) {
            mvc.perform(post("/credits").contentType(MediaType.APPLICATION_JSON).content(data))
                    .andExpect(status().isBadRequest()).andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                    .andExpect(jsonPath("$.status").value(400));
        }
        verifyNoInteractions(service);
    }

    @Test
    void clientListsOwnAndReadsOnlyViaScopedService() throws Exception {
        when(service.listOwn(CLIENT, PageRequest.of(0, 20))).thenReturn(new PageImpl<>(List.of(RESPONSE)));
        when(service.getOwnByReference(CLIENT, "CR-TEST")).thenReturn(RESPONSE);
        when(service.getOwnByReference(CLIENT, "CR-FOREIGN")).thenThrow(new CreditNotFoundException());
        mvc.perform(get("/credits/me").param("customerId", "999"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.content[0].customerId").value(42));
        mvc.perform(get("/credits/CR-TEST")).andExpect(status().isOk()).andExpect(jsonPath("$.reference").value("CR-TEST"));
        mvc.perform(get("/credits/CR-FOREIGN")).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail").value("Credit request not found"));
        verify(service, never()).getByReference(any(), any());
    }

    @Test
    void advisorConsultationBindsOnlyAllowedFiltersAndPagination() throws Exception {
        actor = ADVISOR;
        Instant to = SUBMITTED.plusSeconds(3600);
        when(service.listForAdvisor(ADVISOR, null, CreditStatus.PENDING, SubmissionChannel.TELEGRAM, SUBMITTED, to, PageRequest.of(1, 5)))
                .thenReturn(new PageImpl<>(List.of(RESPONSE), PageRequest.of(1, 5), 6));
        when(service.getByReference(ADVISOR, "CR-TEST")).thenReturn(RESPONSE);
        mvc.perform(get("/credits").param("status", "PENDING").param("channel", "TELEGRAM")
                        .param("from", SUBMITTED.toString()).param("to", to.toString()).param("page", "1").param("size", "5")
                        .param("customerId", "999"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.page").value(1)).andExpect(jsonPath("$.totalElements").value(6));
        verify(service).listForAdvisor(ADVISOR, null, CreditStatus.PENDING, SubmissionChannel.TELEGRAM, SUBMITTED, to, PageRequest.of(1, 5));
        mvc.perform(get("/credits/CR-TEST")).andExpect(status().isOk());
    }

    @Test
    void rejectsInvalidPaginationEnumsAndDates() throws Exception {
        actor = ADVISOR;
        for (String uri : List.of("/credits?page=-1", "/credits?size=101", "/credits?channel=UNKNOWN", "/credits?from=invalid", "/credits?status=INVALID")) {
            mvc.perform(get(uri)).andExpect(status().isBadRequest()).andExpect(jsonPath("$.status").value(400));
        }
        verifyNoInteractions(service);
    }

    @Test
    void decisionRoutesFixStatusAndUseVerifiedAdvisor() throws Exception {
        actor = ADVISOR;
        when(service.decideByReference(eq(ADVISOR), eq("CR-TEST"), any())).thenReturn(RESPONSE);
        mvc.perform(patch("/credits/CR-TEST/accept").header("X-Advisor-Subject", "fake"))
                .andExpect(status().isOk());
        mvc.perform(patch("/credits/CR-TEST/refuse").contentType(MediaType.APPLICATION_JSON).content("{\"decisionReason\":\"Reason\"}"))
                .andExpect(status().isOk());
        verify(service).decideByReference(ADVISOR, "CR-TEST", new CreditDecisionDTO(CreditStatus.ACCEPTED, null));
        verify(service).decideByReference(ADVISOR, "CR-TEST", new CreditDecisionDTO(CreditStatus.REFUSED, "Reason"));
    }

    @Test
    void refusalReasonAndDecisionIdentityCannotBeForged() throws Exception {
        actor = ADVISOR;
        for (String body : List.of("{}", "{\"decisionReason\":\" \"}", "{\"decisionReason\":\"Reason\",\"advisorSubject\":\"fake\"}",
                "{\"decisionReason\":\"Reason\",\"status\":\"ACCEPTED\"}")) {
            mvc.perform(patch("/credits/CR-TEST/refuse").contentType(MediaType.APPLICATION_JSON).content(body))
                    .andExpect(status().isBadRequest()).andExpect(jsonPath("$.status").value(400));
        }
        verifyNoInteractions(service);
    }

    @Test
    void roleMismatchNeverReachesService() throws Exception {
        mvc.perform(get("/credits").header("X-Role", "ADVISOR")).andExpect(status().isForbidden());
        mvc.perform(patch("/credits/CR-TEST/accept")).andExpect(status().isForbidden());
        actor = ADVISOR;
        mvc.perform(get("/credits/me")).andExpect(status().isForbidden());
        mvc.perform(post("/credits").contentType(MediaType.APPLICATION_JSON).content("{\"amount\":100,\"durationMonths\":12}"))
                .andExpect(status().isForbidden());
        verifyNoInteractions(service);
    }

    @Test
    void conflictsAreGenericAndUnavailableContextIsUnauthorized() throws Exception {
        actor = ADVISOR;
        when(service.decideByReference(eq(ADVISOR), eq("CR-TEST"), any())).thenThrow(new CreditConflictException("Internal details"));
        mvc.perform(patch("/credits/CR-TEST/accept")).andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("Credit request conflicts with its current state"));
        var closed = MockMvcBuilders.standaloneSetup(new CreditRequestRestController(service,
                        new JwtCreditContextResolver(mock(CustomerLookupService.class))))
                .setControllerAdvice(new CreditExceptionHandler()).build();
        closed.perform(get("/credits/CR-TEST")).andExpect(status().isUnauthorized()).andExpect(jsonPath("$.status").value(401));
        assertEquals("bearer", new CreditOpenApiConfig().creditOpenApi().getComponents().getSecuritySchemes().get("bearerAuth").getScheme());
    }
}
