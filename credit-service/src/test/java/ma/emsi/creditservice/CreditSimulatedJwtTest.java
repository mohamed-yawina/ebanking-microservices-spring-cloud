package ma.emsi.creditservice;

import ma.emsi.creditservice.enums.SubmissionChannel;
import ma.emsi.creditservice.security.CreditSecurityConfig;
import ma.emsi.creditservice.security.JwtCreditContextResolver;
import ma.emsi.creditservice.services.*;
import ma.emsi.creditservice.web.CreditRequestRestController;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Simulated authenticated JWTs for HTTP role rules; these do not exercise JWT decoding. */
@WebMvcTest(controllers = CreditRequestRestController.class, properties = {
        "spring.config.location=optional:classpath:/credit-service-test.properties",
        "spring.cloud.config.enabled=false", "spring.cloud.config.import-check.enabled=false"
})
@Import({CreditSecurityConfig.class, JwtCreditContextResolver.class})
class CreditSimulatedJwtTest {
    @Autowired MockMvc mvc;
    @MockitoBean CreditRequestService service;
    @MockitoBean CustomerLookupService customers;
    @MockitoBean JwtDecoder decoder;

    @Test
    void absentJwtAndUntrustedHeadersCannotAuthenticate() throws Exception {
        mvc.perform(get("/credits/me").header("X-User-Id", "42").header("X-Roles", "CLIENT"))
                .andExpect(status().isUnauthorized());
        mvc.perform(post("/credits")).andExpect(status().isUnauthorized());
        mvc.perform(get("/credits/CR-TEST").with(user("fake").roles("CLIENT")))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(service, customers);
    }

    @Test
    void clientCannotUseAdvisorEndpointsOrUndeclaredRoutes() throws Exception {
        var client = jwt().jwt(j -> j.subject("client-test")).authorities(new SimpleGrantedAuthority("ROLE_CLIENT"));
        mvc.perform(get("/credits").with(client)).andExpect(status().isForbidden());
        mvc.perform(patch("/credits/CR-TEST/accept").with(client)).andExpect(status().isForbidden());
        mvc.perform(patch("/credits/CR-TEST/refuse").with(client)).andExpect(status().isForbidden());
        mvc.perform(delete("/credits/CR-TEST").with(client)).andExpect(status().isForbidden());
        mvc.perform(get("/credits/CR-TEST/details").with(client)).andExpect(status().isForbidden());
        verifyNoInteractions(service, customers);
    }

    @Test
    void advisorCannotSubmitOrUsePersonalRoute() throws Exception {
        var advisor = jwt().jwt(j -> j.subject("advisor-test")).authorities(new SimpleGrantedAuthority("ROLE_ADVISOR"));
        mvc.perform(post("/credits").with(advisor)).andExpect(status().isForbidden());
        mvc.perform(get("/credits/me").with(advisor)).andExpect(status().isForbidden());
        when(service.listForAdvisor(eq(new CreditAdvisorContext("advisor-test")), isNull(), isNull(), isNull(), isNull(), isNull(), eq(PageRequest.of(0, 20))))
                .thenReturn(Page.empty());
        mvc.perform(get("/credits").with(advisor)).andExpect(status().isOk());
        verifyNoInteractions(customers);
    }

    @Test
    void dualRolesUseExplicitContextForPersonalAndAdvisorRoutes() throws Exception {
        var dual = jwt().jwt(j -> j.subject("dual-test")).authorities(new SimpleGrantedAuthority("ROLE_CLIENT"), new SimpleGrantedAuthority("ROLE_ADVISOR"));
        when(customers.getCurrentCustomerId()).thenReturn(42L);
        when(service.listOwn(new CreditCustomerContext(42L, SubmissionChannel.ANGULAR), PageRequest.of(0, 20))).thenReturn(Page.empty());
        when(service.listForAdvisor(eq(new CreditAdvisorContext("dual-test")), isNull(), isNull(), isNull(), isNull(), isNull(), eq(PageRequest.of(0, 20))))
                .thenReturn(Page.empty());
        mvc.perform(get("/credits/me").with(dual)).andExpect(status().isOk());
        mvc.perform(get("/credits").with(dual)).andExpect(status().isOk());
        verify(customers, times(1)).getCurrentCustomerId();
        verify(service).listOwn(new CreditCustomerContext(42L, SubmissionChannel.ANGULAR), PageRequest.of(0, 20));
    }

    @Test
    void authenticatedJwtWithoutBusinessRoleIsDenied() throws Exception {
        mvc.perform(get("/credits/CR-TEST").with(jwt().jwt(j -> j.subject("unknown")).authorities(new SimpleGrantedAuthority("SCOPE_openid"))))
                .andExpect(status().isForbidden());
        verifyNoInteractions(service, customers);
    }
}
