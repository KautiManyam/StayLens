-- Approximate-nearest-neighbour index for cosine search over review embeddings (pgvector HNSW).
--
-- Shipped as a normal migration rather than a separate `index` command: Flyway runs with
-- outOfOrder=true, and HNSW maintains itself on INSERT/UPDATE, so it does not matter whether
-- this runs before or after `embed` backfills the vectors (rows with a NULL embedding are simply
-- not indexed). At ~12-18k rows a fresh build and incremental maintenance both take seconds.
CREATE INDEX IF NOT EXISTS reviews_embedding_hnsw ON reviews USING hnsw (embedding vector_cosine_ops);
