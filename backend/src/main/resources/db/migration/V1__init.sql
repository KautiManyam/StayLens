CREATE EXTENSION IF NOT EXISTS vector;

CREATE TABLE listings (
  id               BIGINT PRIMARY KEY,           -- Inside Airbnb listing id
  name             TEXT NOT NULL,
  description      TEXT,
  neighbourhood    TEXT,
  room_type        TEXT,
  price_cents      INTEGER,
  accommodates     INTEGER,
  bedrooms         NUMERIC,
  rating           NUMERIC,                      -- review_scores_rating
  review_count     INTEGER,
  latitude         DOUBLE PRECISION,
  longitude        DOUBLE PRECISION,
  picture_url      TEXT,
  amenities        TEXT[]
);

CREATE TABLE reviews (
  id                 BIGINT PRIMARY KEY,         -- Inside Airbnb review id
  listing_id         BIGINT NOT NULL REFERENCES listings(id),
  review_date        DATE,
  comments_redacted  TEXT NOT NULL,              -- raw text is NEVER stored
  redaction_count    INTEGER NOT NULL DEFAULT 0,
  tsv                TSVECTOR GENERATED ALWAYS AS
                       (to_tsvector('english', comments_redacted)) STORED,
  embedding          VECTOR(1536)
);

CREATE INDEX reviews_listing_idx ON reviews(listing_id);
CREATE INDEX reviews_tsv_idx     ON reviews USING GIN (tsv);

CREATE TABLE ask_log (
  id            BIGSERIAL PRIMARY KEY,
  listing_id    BIGINT,
  question      TEXT,
  abstained     BOOLEAN,
  cited_ids     BIGINT[],
  dropped_ids   BIGINT[],        -- citations removed by the validator
  latency_ms    INTEGER,
  created_at    TIMESTAMPTZ DEFAULT now()
);
