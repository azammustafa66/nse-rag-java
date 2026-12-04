package nserag.apiservice.catalog;

import java.util.Locale;
import java.time.OffsetDateTime;
import nserag.apiservice.dto.DownloadResult;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class DocumentCatalog {
    private final JdbcTemplate jdbc;

    public DocumentCatalog(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /** Stores legacy PDF content and retains the existing status on repeat downloads. */
    @Transactional
    public void record(DownloadResult result, String symbol, String fiscalYear, String filingId, OffsetDateTime publishedAt, byte[] content) {
        jdbc.update("""
                INSERT INTO documents (doc_id, symbol, fiscal_year, filing_id, published_at, object_key, status)
                VALUES (?, ?, ?, ?, ?, ?, 'FETCHED')
                ON CONFLICT (doc_id) DO UPDATE SET
                    symbol = COALESCE(documents.symbol, EXCLUDED.symbol),
                    fiscal_year = COALESCE(documents.fiscal_year, EXCLUDED.fiscal_year),
                    filing_id = COALESCE(documents.filing_id, EXCLUDED.filing_id),
                    published_at = COALESCE(documents.published_at, EXCLUDED.published_at)
                """, result.hash(), symbol.trim().toUpperCase(Locale.ROOT), fiscalYear.trim(), filingId,
                publishedAt, result.hash());
        jdbc.update("INSERT INTO document_files (doc_id, content) VALUES (?, ?) ON CONFLICT (doc_id) DO NOTHING",
                result.hash(), content);
    }
    /** Stores SEC content and metadata together while retaining status on repeat downloads. */
    @Transactional
    public void recordSec(DownloadResult result, String symbol, String fiscalYear, String filingId,
                          OffsetDateTime publishedAt, String mediaType, byte[] content) {
        jdbc.update("""
                INSERT INTO documents (doc_id, symbol, fiscal_year, filing_id, published_at, object_key, status)
                VALUES (?, ?, ?, ?, ?, ?, 'FETCHED')
                ON CONFLICT (doc_id) DO UPDATE SET
                    filing_id = COALESCE(documents.filing_id, EXCLUDED.filing_id),
                    published_at = COALESCE(documents.published_at, EXCLUDED.published_at)
                """, result.hash(), symbol.trim().toUpperCase(Locale.ROOT), fiscalYear.trim(), filingId,
                publishedAt, result.hash());
        jdbc.update("INSERT INTO sec_filing_files (doc_id, media_type, content) VALUES (?, ?, ?) ON CONFLICT (doc_id) DO NOTHING",
                result.hash(), mediaType, content);
    }

}
