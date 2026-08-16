package com.example.fineract.persistence;

import com.example.fineract.events.FineractEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collection;
import java.util.List;

/**
 * Stores consumed events, once each.
 *
 * <p>Kafka delivers at least once, and a consumer restart replays from the last
 * committed offset — so the same event will arrive twice sooner or later.
 * Fineract puts an idempotency key on every message for exactly this, and the
 * unique constraint on it is what makes a redelivery a no-op rather than a
 * duplicate row.
 */
@Service
public class FineractEventStore {

    private static final Logger log = LoggerFactory.getLogger(FineractEventStore.class);

    private final FineractEventRepository repository;

    public FineractEventStore(FineractEventRepository repository) {
        this.repository = repository;
    }

    /**
     * @return {@code true} if this event was new, {@code false} if already seen
     */
    @Transactional
    public boolean record(FineractEvent event) {
        if (repository.existsByIdempotencyKey(event.idempotencyKey())) {
            log.debug("Already recorded event {} ({})", event.eventId(), event.type());
            return false;
        }

        var entity = event.entityReference().orElse(null);
        try {
            repository.saveAndFlush(FineractEventRecord.of(
                    event.eventId(),
                    event.idempotencyKey(),
                    event.type(),
                    event.category(),
                    event.tenantId(),
                    entity == null ? null : entity.type(),
                    entity == null ? null : entity.id(),
                    event.occurredAt(),
                    event.businessDate(),
                    event.payloadJson()));
            return true;
        } catch (DataIntegrityViolationException e) {
            // Two partitions delivered the same event concurrently; the constraint
            // decided which one wins, and neither needs to fail.
            log.debug("Concurrent redelivery of event {}", event.eventId());
            return false;
        }
    }

    @Transactional(readOnly = true)
    public List<FineractEventRecord> findForEntities(Collection<Long> entityIds) {
        return entityIds.isEmpty()
                ? List.of()
                : repository.findByEntityIdInOrderByOccurredAtDesc(entityIds);
    }

    @Transactional(readOnly = true)
    public long count() {
        return repository.count();
    }
}
