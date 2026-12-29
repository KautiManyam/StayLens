-- OR-of-lexemes tsquery for natural-language queries.
--
-- websearch_to_tsquery ANDs every word, so a long query like
-- "quiet place with fast wifi for remote work" only matches reviews containing all of
-- quiet & place & fast & wifi & remot & work, which is almost none. That would make the FTS
-- baseline artificially weak. Instead we take the query's English lexemes (stemmed, stopwords
-- removed) and OR them; ts_rank_cd still rewards reviews that match more of them, closer together.
--
-- Returns NULL when the query has no lexemes (e.g. only stopwords): tsv @@ NULL matches nothing.
-- The lexemes are cast straight to tsquery (no second parse/stem pass), each single-quoted.
CREATE OR REPLACE FUNCTION staylens_or_tsquery(q text) RETURNS tsquery
LANGUAGE sql IMMUTABLE PARALLEL SAFE AS $$
  SELECT string_agg('''' || replace(replace(lex, '\', '\\'), '''', '''''') || '''', ' | ')::tsquery
  FROM unnest(tsvector_to_array(to_tsvector('english', coalesce(q, '')))) AS lex
$$;
