package at.technikum.genaiworker.messaging;

import at.technikum.genaiworker.config.RabbitMQConfig;
import at.technikum.genaiworker.genai.GenAiException;
import at.technikum.genaiworker.genai.GeminiClient;
import at.technikum.genaiworker.search.DocumentIndexService;
import at.technikum.genaiworker.search.ProcessedDocument;
import at.technikum.genaiworker.search.SearchIndexException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.AmqpException;
import org.springframework.amqp.AmqpRejectAndDontRequeueException;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

import java.time.Instant;

/**
 * GenAIWorker: consumes tasks from the message bus, processes documents and
 * produces results back onto the message bus. It does not know anything about
 * MinIO or the database; everything arrives and leaves via the message bus.
 *
 * Connections:
 * - MessageBus -> GenAIWorker: receives tasks (OCR results) on {@link RabbitMQConfig#OCR_RESULTS_GENAI_QUEUE}
 * - GenAIWorker -> Google Gemini: sends prompts for AI-based processing
 * - GenAIWorker -> MessageBus: publishes results (e.g. summaries) on {@link RabbitMQConfig#GENAI_RESULTS_QUEUE}
 * - GenAIWorker -> Elasticsearch: sends document indexing information
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class OcrResultListener {

    private final GeminiClient geminiClient;
    private final SummaryResultPublisher summaryResultPublisher;
    private final DocumentIndexService documentIndexService;

    @RabbitListener(queues = RabbitMQConfig.OCR_RESULTS_GENAI_QUEUE)
    public void onMessage(OcrDocumentEvent event) {
        if (event == null
                || event.documentId() == null
                || event.documentId().isBlank()) {
            throw new AmqpRejectAndDontRequeueException(
                    "OCR result has an empty document ID");
        }

        String documentId = event.documentId().trim();
        String text = event.content() == null ? "" : event.content();

        log.info("Received OCR result for document ID {} ({} characters)", documentId, text.length());

        if (text.isBlank()) {
            log.warn("OCR result for document ID {} contains no text, nothing to summarize", documentId);
            return;
        }

        // GenAIWorker -> Google Gemini: send a prompt for AI-based processing.
        String summary;
        try {
            summary = geminiClient.summarize(text);
        } catch (GenAiException e) {
            log.error("Could not create summary for document ID {}: {}", documentId, e.getMessage());
            throw new AmqpRejectAndDontRequeueException(
                    "Summary generation failed for document ID " + documentId, e);
        }

        log.info("Summary for document ID {} created ({} characters)", documentId, summary.length());
        log.debug("Summary for document ID {}: {}", documentId, summary);

        // GenAIWorker -> MessageBus: publish the result; PaperlessREST listens (SummaryResultListener).
        try {
            summaryResultPublisher.publish(new SummaryResultEvent(documentId, summary));
        } catch (AmqpException e) {
            log.error("Could not publish summary for document ID {}: {}", documentId, e.getMessage());
            throw new AmqpRejectAndDontRequeueException(
                    "Publishing summary failed for document ID " + documentId, e);
        }

        // GenAIWorker -> Elasticsearch: send document indexing information.
        indexProcessedDocument(documentId, text, summary);

        log.info("Finished processing OCR result for document ID {}", documentId);
    }

    private void indexProcessedDocument(String documentId, String text, String summary) {
        ProcessedDocument processed = new ProcessedDocument(
                documentId, text, summary, Instant.now());
        try {
            documentIndexService.index(processed);
        } catch (SearchIndexException e) {
            // Summary was already published; don't let indexing failure block summary storage.
            log.warn("Could not index document ID {} in Elasticsearch: {}", documentId, e.getMessage());
        }
    }
}
