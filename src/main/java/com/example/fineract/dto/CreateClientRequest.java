package com.example.fineract.dto;

import com.example.fineract.codes.LegalForm;

/**
 * Body for POST /clients. Null fields are omitted from the JSON (see Jackson config).
 */
public record CreateClientRequest(
        Long officeId,
        String firstname,
        String lastname,
        LegalForm legalFormId,
        Boolean active,
        String activationDate,
        String dateFormat,
        String locale
) {
}
