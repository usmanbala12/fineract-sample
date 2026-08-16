package com.example.fineract.web;

import com.example.fineract.dto.OnboardingResult;
import com.example.fineract.service.ClientService;
import com.example.fineract.service.OnboardingService;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * Trigger endpoints for the demo.
 *
 *   POST /api/onboarding/run     -> ensures products, then creates client + savings + loan
 *   POST /api/clients            -> just creates a client
 */
@RestController
@RequestMapping("/api")
public class OnboardingController {

    private final OnboardingService onboarding;
    private final ClientService clients;

    public OnboardingController(OnboardingService onboarding, ClientService clients) {
        this.onboarding = onboarding;
        this.clients = clients;
    }

    public record NameRequest(String firstname, String lastname) {
        String firstnameOrDefault() {
            return firstname == null || firstname.isBlank() ? "John" : firstname;
        }

        String lastnameOrDefault() {
            return lastname == null || lastname.isBlank() ? "Doe" : lastname;
        }
    }

    @PostMapping("/onboarding/run")
    public OnboardingResult run(@RequestBody(required = false) NameRequest body) {
        NameRequest req = body != null ? body : new NameRequest(null, null);
        return onboarding.run(req.firstnameOrDefault(), req.lastnameOrDefault());
    }

    @PostMapping("/clients")
    public Map<String, Long> createClient(@RequestBody(required = false) NameRequest body) {
        NameRequest req = body != null ? body : new NameRequest(null, null);
        Long id = clients.createClient(req.firstnameOrDefault(), req.lastnameOrDefault());
        return Map.of("clientId", id);
    }
}
