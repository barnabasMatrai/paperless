package at.technikum.genaiworker.search;

import java.time.Instant;

/**
 * Document indexing information sent by the GenAIWorker to Elasticsearch
 * (index "documents") so processed documents can be searched.
 *
 * @param id         document ID (same ID used in the database)
 * @param content    document text (OCR result) used for full-text search
 * @param summary    AI-generated summary (Google Gemini)
 * @param indexedAt  timestamp when indexing information was produced
 */
public record ProcessedDocument(
        String id,
        String content,
        String summary,
        Instant indexedAt
) {
}
