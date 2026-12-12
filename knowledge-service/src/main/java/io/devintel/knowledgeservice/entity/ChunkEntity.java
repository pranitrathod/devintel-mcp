package io.devintel.knowledgeservice.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import jakarta.persistence.Table;
import java.io.Serializable;
import java.util.Objects;
import java.util.UUID;
import org.hibernate.annotations.Array;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "chunks")
@IdClass(ChunkEntity.Key.class)
public class ChunkEntity {
    @Id
    @Column(name = "document_id", nullable = false)
    private UUID documentId;

    @Id
    @Column(name = "ordinal", nullable = false)
    private int ordinal;

    @Column(name = "body", nullable = false, columnDefinition = "text")
    private String body;

    @JdbcTypeCode(SqlTypes.VECTOR)
    @Array(length = 768)
    @Column(name = "embedding", nullable = false, columnDefinition = "vector(768)")
    private float[] embedding;

    protected ChunkEntity() {}

    public UUID getDocumentId() { return documentId; }
    public int getOrdinal() { return ordinal; }
    public String getBody() { return body; }
    public float[] getEmbedding() { return embedding == null ? null : embedding.clone(); }

    public static class Key implements Serializable {
        private UUID documentId;
        private int ordinal;

        public Key() {}

        public Key(UUID documentId, int ordinal) {
            this.documentId = documentId;
            this.ordinal = ordinal;
        }

        @Override
        public boolean equals(Object other) {
            return other instanceof Key key
                && Objects.equals(documentId, key.documentId) && ordinal == key.ordinal;
        }

        @Override
        public int hashCode() {
            return Objects.hash(documentId, ordinal);
        }
    }
}
