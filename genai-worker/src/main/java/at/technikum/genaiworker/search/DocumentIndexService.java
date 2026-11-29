package at.technikum.genaiworker.search;

import co.elastic.clients.elasticsearch.ElasticsearchClient;
import co.elastic.clients.elasticsearch._types.ElasticsearchException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.io.IOException;

/**
 * GenAIWorker -> Elasticsearch: sends document indexing information for
 * processed documents to Elasticsearch (index "documents"), so processed
 * document information is indexed and can be searched.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class DocumentIndexService {

    public static final String INDEX_NAME = "documents";

    private final ElasticsearchClient elasticsearchClient;

    public void index(ProcessedDocument document) {
        try {
            elasticsearchClient.index(i -> i
                    .index(INDEX_NAME)
                    .id(document.id())
                    .document(document));
            log.info("Document ID {} indexed in Elasticsearch index '{}'",
                    document.id(), INDEX_NAME);
        } catch (IOException | ElasticsearchException e) {
            throw new SearchIndexException(
                    "Indexing document ID " + document.id() + " in Elasticsearch failed", e);
        }
    }
}
