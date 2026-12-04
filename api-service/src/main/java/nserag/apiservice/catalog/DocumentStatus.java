package nserag.apiservice.catalog;

/** Catalogue lifecycle shared by the Java API and the Python ingestion worker. */
public enum DocumentStatus {
    FETCHED, INGESTED, FAILED
}
