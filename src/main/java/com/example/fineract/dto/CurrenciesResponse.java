package com.example.fineract.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.util.List;

/** Response of GET /currencies. We only need the enabled (selected) codes. */
@JsonIgnoreProperties(ignoreUnknown = true)
public record CurrenciesResponse(List<Currency> selectedCurrencyOptions) {

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Currency(String code, String name) {
    }
}
