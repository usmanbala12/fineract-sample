package com.example.fineract.dto;

/**
 * Body for POST /clients. {@code legalFormId} 1 = PERSON, 2 = ENTITY.
 * Null fields are omitted from the JSON (see Jackson config).
 */
public record CreateClientRequest(
        Long officeId,
        String firstname,
        String lastname,
        Long legalFormId,
        Boolean active,
        String activationDate,
        String dateFormat,
        String locale
) {
}
