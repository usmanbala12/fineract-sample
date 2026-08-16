package com.example.fineract.service;

import com.example.fineract.client.FineractApiClient;
import com.example.fineract.client.FineractDates;
import com.example.fineract.dto.CreateClientRequest;
import com.example.fineract.idempotency.CommandKey;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

@Service
public class ClientService {

    private static final Logger log = LoggerFactory.getLogger(ClientService.class);
    private static final long HEAD_OFFICE_ID = 1L;

    private final FineractApiClient api;

    public ClientService(FineractApiClient api) {
        this.api = api;
    }

    /** Create and immediately activate an individual client in the head office. */
    public Long createClient(String firstname, String lastname, CommandKey key) {
        var request = new CreateClientRequest(
                HEAD_OFFICE_ID,
                firstname,
                lastname,
                1L,               // legalFormId: person
                true,             // active
                FineractDates.today(),
                FineractDates.DATE_FORMAT,
                FineractDates.LOCALE
        );
        Long clientId = api.post("/clients", request, key).id();
        log.info("Created client id={} ({} {})", clientId, firstname, lastname);
        return clientId;
    }
}
