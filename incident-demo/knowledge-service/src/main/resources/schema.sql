CREATE EXTENSION IF NOT EXISTS vector;
CREATE TABLE IF NOT EXISTS documents (
    id uuid PRIMARY KEY, title text NOT NULL, body text NOT NULL,
    status text NOT NULL DEFAULT 'PENDING', created_at timestamptz NOT NULL DEFAULT now()
);
CREATE TABLE IF NOT EXISTS ingestion_outbox (
    document_id uuid PRIMARY KEY REFERENCES documents(id), published_at timestamptz
);
CREATE TABLE IF NOT EXISTS chunks (
    document_id uuid REFERENCES documents(id), ordinal integer NOT NULL,
    body text NOT NULL, embedding vector(768) NOT NULL,
    PRIMARY KEY(document_id, ordinal)
);
CREATE INDEX IF NOT EXISTS chunks_embedding_idx ON chunks USING hnsw (embedding vector_cosine_ops);

CREATE TABLE IF NOT EXISTS ingestion_dead_letters (
    topic text NOT NULL, partition_id integer NOT NULL, offset_id bigint NOT NULL,
    payload text, failure text NOT NULL, failed_at timestamptz NOT NULL DEFAULT now(),
    PRIMARY KEY(topic,partition_id,offset_id)
);
