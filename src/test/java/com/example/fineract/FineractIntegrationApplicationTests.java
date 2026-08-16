package com.example.fineract;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

/**
 * Verifies the Spring context (including the Fineract RestClient bean) starts.
 * Does not require a running Fineract instance — no network calls happen at startup.
 */
@SpringBootTest
class FineractIntegrationApplicationTests {

    @Test
    void contextLoads() {
    }
}
