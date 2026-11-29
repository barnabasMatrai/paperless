package at.technikum.genaiworker.search;

/**
 * Raised when document indexing information cannot be written to Elasticsearch.
 */
public class SearchIndexException extends RuntimeException {

    public SearchIndexException(String message, Throwable cause) {
        super(message, cause);
    }
}
