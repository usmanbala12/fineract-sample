package com.example.fineract.persistence;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;

public interface FineractEventRepository extends JpaRepository<FineractEventRecord, Long> {

    boolean existsByIdempotencyKey(String idempotencyKey);

    /** Everything that happened to any of these entities, newest first. */
    List<FineractEventRecord> findByEntityTypeAndEntityIdInOrderByOccurredAtDesc(
            String entityType, Collection<Long> entityIds);

    List<FineractEventRecord> findByEntityIdInOrderByOccurredAtDesc(Collection<Long> entityIds);
}
