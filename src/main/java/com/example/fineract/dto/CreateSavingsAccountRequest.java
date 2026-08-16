package com.example.fineract.dto;

/**
 * Body for POST /savingsaccounts. Product-derived fields (interest rates,
 * periods, etc.) default from the product, so only these are required.
 */
public record CreateSavingsAccountRequest(
        Long clientId,
        Long productId,
        String submittedOnDate,
        String dateFormat,
        String locale
) {
}
