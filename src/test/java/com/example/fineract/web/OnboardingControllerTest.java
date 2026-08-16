package com.example.fineract.web;

import com.example.fineract.client.FineractApiException;
import com.example.fineract.dto.OnboardingResult;
import com.example.fineract.idempotency.IdempotencyConflictException;
import com.example.fineract.idempotency.IdempotencyKey;
import com.example.fineract.idempotency.RequestInFlightException;
import com.example.fineract.persistence.OnboardingStatus;
import com.example.fineract.persistence.OnboardingStep;
import com.example.fineract.security.Roles;
import com.example.fineract.security.SecurityConfig;
import com.example.fineract.service.OnboardingService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import java.math.BigDecimal;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** The HTTP contract: who may call what, what is required, and how refusals are signalled. */
@WebMvcTest(OnboardingController.class)
@Import(SecurityConfig.class)
class OnboardingControllerTest {

    private static final String BODY = """
            {"firstname":"Ada","lastname":"Lovelace"}""";

    private static final String CALLER = "partner-a";

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private OnboardingService onboarding;

    /** The filter chain needs a decoder bean; jwt() injects the authentication directly. */
    @MockitoBean
    private JwtDecoder jwtDecoder;

    /** Authorised through the production claim-to-authority mapping, not a stand-in. */
    private static RequestPostProcessor caller(String... roles) {
        return jwt()
                .jwt(builder -> builder.subject(CALLER)
                        .claim(SecurityConfig.ROLES_CLAIM, java.util.List.of(roles)))
                .authorities(SecurityConfig.rolesClaimAuthorities());
    }

    private static OnboardingResult completedResult() {
        return new OnboardingResult("run-0001", CALLER, OnboardingStatus.COMPLETED,
                OnboardingStep.LOAN_DISBURSED, false, 1,
                33L, 11L, 44L, new BigDecimal("500"), 22L, 55L);
    }

    @Test
    void runsOnboardingForACallerWithTheWriteRole() throws Exception {
        given(onboarding.run(any(), eq(CALLER), any(), any())).willReturn(completedResult());

        mockMvc.perform(post("/api/onboarding/run")
                        .with(caller(Roles.ONBOARDING_WRITE))
                        .header(OnboardingController.IDEMPOTENCY_HEADER, "run-0001")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(BODY))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.clientId").value(33))
                .andExpect(jsonPath("$.requestedBy").value(CALLER))
                .andExpect(jsonPath("$.status").value("COMPLETED"));
    }

    @Test
    void rejectsAnUnauthenticatedRequest() throws Exception {
        mockMvc.perform(post("/api/onboarding/run")
                        .header(OnboardingController.IDEMPOTENCY_HEADER, "run-0001")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(BODY))
                .andExpect(status().isUnauthorized());

        verify(onboarding, never()).run(any(), any(), any(), any());
    }

    /** Reading what happened is a lesser privilege than disbursing a loan. */
    @Test
    void rejectsAReadOnlyCallerAttemptingToOnboard() throws Exception {
        mockMvc.perform(post("/api/onboarding/run")
                        .with(caller(Roles.ONBOARDING_READ))
                        .header(OnboardingController.IDEMPOTENCY_HEADER, "run-0001")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(BODY))
                .andExpect(status().isForbidden());

        verify(onboarding, never()).run(any(), any(), any(), any());
    }

    @Test
    void rejectsATokenCarryingNoRoles() throws Exception {
        mockMvc.perform(post("/api/clients")
                        .with(caller())
                        .header(OnboardingController.IDEMPOTENCY_HEADER, "run-0001")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(BODY))
                .andExpect(status().isForbidden());
    }

    @Test
    void allowsAReadOnlyCallerToLookUpARequest() throws Exception {
        given(onboarding.lookup(any(), eq(CALLER))).willReturn(completedResult());

        mockMvc.perform(get("/api/onboarding/run-0001").with(caller(Roles.ONBOARDING_READ)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.idempotencyKey").value("run-0001"));
    }

    /** Without the header these endpoints are not safe to retry, so it is mandatory. */
    @Test
    void rejectsARequestWithNoIdempotencyKey() throws Exception {
        mockMvc.perform(post("/api/onboarding/run")
                        .with(caller(Roles.ONBOARDING_WRITE))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(BODY))
                .andExpect(status().isBadRequest());

        verify(onboarding, never()).run(any(), any(), any(), any());
    }

    @Test
    void rejectsABlankIdempotencyKey() throws Exception {
        mockMvc.perform(post("/api/onboarding/run")
                        .with(caller(Roles.ONBOARDING_WRITE))
                        .header(OnboardingController.IDEMPOTENCY_HEADER, "   ")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(BODY))
                .andExpect(status().isBadRequest());

        verify(onboarding, never()).run(any(), any(), any(), any());
    }

    /** Blank names are refused rather than defaulted — this opens real accounts. */
    @Test
    void rejectsABlankName() throws Exception {
        mockMvc.perform(post("/api/onboarding/run")
                        .with(caller(Roles.ONBOARDING_WRITE))
                        .header(OnboardingController.IDEMPOTENCY_HEADER, "run-0002")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"firstname":"","lastname":"Lovelace"}"""))
                .andExpect(status().isBadRequest());

        verify(onboarding, never()).run(any(), any(), any(), any());
    }

    @Test
    void reportsAnInFlightDuplicateAsConflict() throws Exception {
        willThrow(new RequestInFlightException(IdempotencyKey.of("run-0001")))
                .given(onboarding).run(any(), any(), any(), any());

        mockMvc.perform(post("/api/onboarding/run")
                        .with(caller(Roles.ONBOARDING_WRITE))
                        .header(OnboardingController.IDEMPOTENCY_HEADER, "run-0001")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(BODY))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.title").value("Request already in progress"));
    }

    /**
     * Fineract's error bodies name internal parameters, validation codes and
     * platform versions. They belong in the log and on the request row, not in a
     * response to whoever called us.
     */
    @Test
    void doesNotForwardUpstreamErrorDetailToTheCaller() throws Exception {
        String upstreamBody = """
                {"developerMessage":"The parameter `daysInMonthType` is mandatory.",                "userMessageGlobalisationCode":"validation.msg.loanproduct.daysInMonthType"}""";
        willThrow(new FineractApiException(org.springframework.http.HttpStatus.BAD_REQUEST, upstreamBody))
                .given(onboarding).run(any(), any(), any(), any());

        mockMvc.perform(post("/api/onboarding/run")
                        .with(caller(Roles.ONBOARDING_WRITE))
                        .header(OnboardingController.IDEMPOTENCY_HEADER, "run-0003")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(BODY))
                .andExpect(status().isBadGateway())
                .andExpect(jsonPath("$.reference").exists())
                .andExpect(content().string(not(containsString("daysInMonthType"))))
                .andExpect(content().string(not(containsString("developerMessage"))));
    }

    @Test
    void reportsAReusedKeyAsUnprocessable() throws Exception {
        willThrow(new IdempotencyConflictException(IdempotencyKey.of("run-0001")))
                .given(onboarding).run(any(), any(), any(), any());

        mockMvc.perform(post("/api/onboarding/run")
                        .with(caller(Roles.ONBOARDING_WRITE))
                        .header(OnboardingController.IDEMPOTENCY_HEADER, "run-0001")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(BODY))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.title").value("Idempotency key reused"));
    }
}
