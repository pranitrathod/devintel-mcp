package io.devintel.knowledgeservice.repository;

import io.devintel.knowledgeservice.entity.DeadLetterEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

@Repository
public interface DeadLetterRepository extends JpaRepository<DeadLetterEntity, DeadLetterEntity.Key> {

    // The topic, partition and offset uniquely identify a failed record.
    @Modifying
    @Query(value = """
        INSERT INTO ingestion_dead_letters(topic, partition_id, offset_id, payload, failure)
        VALUES (:topic, :partitionId, :offsetId, :payload, :failure)
        ON CONFLICT DO NOTHING
        """, nativeQuery = true)
    int insertIfAbsent(@Param("topic") String topic, @Param("partitionId") int partitionId,
                       @Param("offsetId") long offsetId, @Param("payload") String payload,
                       @Param("failure") String failure);
}
