package com.example.fineract.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.util.Map;

/**
 * Fineract's create/command endpoints return a small JSON envelope. Different
 * resources populate different id fields (a client returns {@code clientId},
 * a savings account {@code savingsId}, etc.), but {@code resourceId} is always
 * present and holds the id of the affected entity.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record CommandResponse(
        Long officeId,
        Long clientId,
        Long savingsId,
        Long loanId,
        Long resourceId,
        Map<String, Object> changes
) {
    /** The id of the created/affected entity, whichever field Fineract used. */
    public Long id() {
        if (resourceId != null) return resourceId;
        if (clientId != null) return clientId;
        if (savingsId != null) return savingsId;
        if (loanId != null) return loanId;
        return null;
    }
}
