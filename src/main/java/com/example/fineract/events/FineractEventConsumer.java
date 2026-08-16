package com.example.fineract.events;

import com.example.fineract.persistence.FineractEventStore;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

/**
 * Consumes Fineract's business events.
 *
 * <p>This is the half of the integration that does not depend on us having
 * asked for anything: a repayment posted in Fineract's own UI, a loan written
 * off by one of its jobs, a status change from a scheduled batch. The
 * onboarding tables record what we requested; this records what the platform
 * says happened.
 *
 * <p>A message that cannot be decoded is logged and acknowledged rather than
 * retried forever. Redelivery would not fix a payload we have no schema for,
 * and a poison message must not stop the partition behind it.
 */
@Component
@ConditionalOnProperty(name = "fineract.events.enabled", havingValue = "true", matchIfMissing = true)
public class FineractEventConsumer {

    private static final Logger log = LoggerFactory.getLogger(FineractEventConsumer.class);

    private final FineractEventDecoder decoder;
    private final FineractEventStore store;

    public FineractEventConsumer(FineractEventDecoder decoder, FineractEventStore store) {
        this.decoder = decoder;
        this.store = store;
    }

    @KafkaListener(
            topics = "${fineract.events.topic}",
            groupId = "${fineract.events.group-id}")
    public void onMessage(ConsumerRecord<String, byte[]> message) {
        FineractEvent event;
        try {
            event = decoder.decode(message.value());
        } catch (EventDecodingException e) {
            log.error("Skipping undecodable message at {}-{} offset {}: {}",
                    message.topic(), message.partition(), message.offset(), e.getMessage());
            return;
        }

        if (store.record(event)) {
            log.info("Recorded {} for {} {} (event {})",
                    event.type(),
                    event.entityReference().map(EntityReference::type).orElse("?"),
                    event.entityReference().map(ref -> String.valueOf(ref.id())).orElse("?"),
                    event.eventId());
        }
    }
}
