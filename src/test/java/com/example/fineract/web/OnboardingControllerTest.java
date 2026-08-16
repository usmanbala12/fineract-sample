package com.example.fineract.web;

import com.example.fineract.dto.OnboardingResult;
import com.example.fineract.idempotency.IdempotencyConflictException;
import com.example.fineract.idempotency.IdempotencyKey;
import com.example.fineract.idempotency.RequestInFlightException;
import com.example.fineract.persistence.OnboardingStatus;
import com.example.fineract.persistence.OnboardingStep;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** The HTTP contract: what is required, and how each refusal is signalled. */
@WebMvcTest(OnboardingController.class)
class OnboardingControllerTest {

    private static final String BODY = """
            {"firstname":"Ada","lastname":"Lovelace"}""";

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private com.example.fineract.service.OnboardingService onboarding;

    private static OnboardingResult completedResult() {
        return new OnboardingResult("run-0001", OnboardingStatus.COMPLETED,
                OnboardingStep.LOAN_DISBURSED, false, 1,
                33L, 11L, 44L, new BigDecimal("500"), 22L, 55L);
    }

    @Test
    void runsOnboardingWhenGivenAKeyAndAValidBody() throws Exception {
        given(onboarding.run(any(), any(), any())).willReturn(completedResult());

        mockMvc.perform(post("/api/onboarding/run")
                        .header(OnboardingController.IDEMPOTENCY_HEADER, "run-0001")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(BODY))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.clientId").value(33))
                .andExpect(jsonPath("$.loanId").value(55))
                .andExpect(jsonPath("$.status").value("COMPLETED"));
    }

    /** Without the header these endpoints are not safe to retry, so it is mandatory. */
    @Test
    void rejectsARequestWithNoIdempotencyKey() throws Exception {
        mockMvc.perform(post("/api/onboarding/run")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(BODY))
                .andExpect(status().isBadRequest());

        verify(onboarding, never()).run(any(), any(), any());
    }

    @Test
    void rejectsABlankIdempotencyKey() throws Exception {
        mockMvc.perform(post("/api/onboarding/run")
                        .header(OnboardingController.IDEMPOTENCY_HEADER, "   ")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(BODY))
                .andExpect(status().isBadRequest());

        verify(onboarding, never()).run(any(), any(), any());
    }

    /** Blank names are refused rather than defaulted — this opens real accounts. */
    @Test
    void rejectsABlankName() throws Exception {
        mockMvc.perform(post("/api/onboarding/run")
                        .header(OnboardingController.IDEMPOTENCY_HEADER, "run-0002")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"firstname":"","lastname":"Lovelace"}"""))
                .andExpect(status().isBadRequest());

        verify(onboarding, never()).run(any(), any(), any());
    }

    @Test
    void reportsAnInFlightDuplicateAsConflict() throws Exception {
        willThrow(new RequestInFlightException(IdempotencyKey.of("run-0001")))
                .given(onboarding).run(any(), any(), any());

        mockMvc.perform(post("/api/onboarding/run")
                        .header(OnboardingController.IDEMPOTENCY_HEADER, "run-0001")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(BODY))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.title").value("Request already in progress"));
    }

    @Test
    void reportsAReusedKeyAsUnprocessable() throws Exception {
        willThrow(new IdempotencyConflictException(IdempotencyKey.of("run-0001")))
                .given(onboarding).run(any(), any(), any());

        mockMvc.perform(post("/api/onboarding/run")
                        .header(OnboardingController.IDEMPOTENCY_HEADER, "run-0001")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(BODY))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.title").value("Idempotency key reused"));
    }
}
