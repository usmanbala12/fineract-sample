package com.example.fineract.events;

/**
 * What an event was about — "loan 9", "client 11".
 *
 * <p>Fineract's payloads all lead with an {@code id} field, and the envelope's
 * {@code category} says which kind of thing it identifies, so this is derivable
 * without modelling every schema.
 */
public record EntityReference(String type, Long id) {

    public static EntityReference of(String type, Long id) {
        return new EntityReference(type, id);
    }
}
