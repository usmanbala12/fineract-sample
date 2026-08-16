package com.example.fineract.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/** Minimal projection of a savings/loan product list entry. */
@JsonIgnoreProperties(ignoreUnknown = true)
public record ProductSummary(Long id, String name, String shortName) {
}
