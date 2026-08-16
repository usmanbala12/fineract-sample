package com.example.fineract.events;

/** The message could not be decoded — malformed, or a schema we do not have. */
public class EventDecodingException extends RuntimeException {

    public EventDecodingException(String message) {
        super(message);
    }

    public EventDecodingException(String message, Throwable cause) {
        super(message, cause);
    }
}
