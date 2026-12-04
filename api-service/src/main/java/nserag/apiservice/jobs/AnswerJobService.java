package nserag.apiservice.jobs;

import java.time.Duration;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ConcurrentHashMap;
import jakarta.annotation.PreDestroy;
import nserag.apiservice.catalog.Document;
import nserag.apiservice.catalog.DocumentRepository;
import nserag.apiservice.catalog.DocumentStatus;
import nserag.apiservice.dto.AnnualReport;
import nserag.apiservice.service.FetchService;
import nserag.apiservice.service.ReportDiscoveryService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.ObjectMapper;

/** Persists job state so a browser can poll it and work can resume after restart. */
@Service
public class AnswerJobService {
    private static final Logger log = LoggerFactory.getLogger(AnswerJobService.class);
    private final JdbcTemplate db;
    private final ReportDiscoveryService discovery;
    private final FetchService fetch;
    private final DocumentRepository documents;
    private final ObjectMapper mapper;
    private final ExecutorService executor = Executors.newFixedThreadPool(2);
    private final Set<String> active = ConcurrentHashMap.newKeySet();

    public AnswerJobService(JdbcTemplate db, ReportDiscoveryService discovery, FetchService fetch,
                            DocumentRepository documents, ObjectMapper mapper) {
        this.db = db; this.discovery = discovery; this.fetch = fetch; this.documents = documents;
        this.mapper = mapper;
    }

    /** Polling response; document IDs are populated only when the selected filings are ready. */
    public record Job(String jobId, String symbol, int fromFiscalYear, int toFiscalYear, String status,
                      int totalReports, int downloadedReports, int ingestedReports, int cachedReports,
                      Instant downloadsFinishedAt, Instant ingestionFinishedAt, String message,
                      boolean ready, List<String> documentIds, int pollAfterSeconds,
                      Instant createdAt, Instant updatedAt) {}

    /** Persists a new job before scheduling it and returns its polling ID. */
    public String create(AnswerJobRequest request) {
        String id = UUID.randomUUID().toString();
        db.update("INSERT INTO answer_jobs (job_id,symbol,from_year,to_year,question,status) VALUES (?,?,?,?,?,'QUEUED')",
                id, request.symbol().toUpperCase(Locale.ROOT), request.fromFiscalYear(), request.toFiscalYear(), "");
        submit(id);
        return id;
    }

    /** Requeues a failed job; failed selected documents are reset during preparation. */
    public void retry(String id) {
        if (active.contains(id)) throw new ResponseStatusException(HttpStatus.CONFLICT, "Job is still finalizing; retry shortly");
        int changed = db.update("UPDATE answer_jobs SET status='QUEUED',retry_failed=TRUE,message='Retry queued',updated_at=now() WHERE job_id=? AND status='FAILED'", id);
        if (changed == 0) {
            get(id);
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Only failed jobs can be retried");
        }
        submit(id);
    }

    /** Returns persisted progress, or 404 if the job ID is unknown. */
    public Job get(String id) {
        var rows = db.query("SELECT * FROM answer_jobs WHERE job_id=?", (rs, n) -> {
            String json = rs.getString("document_ids_json");
            return new Job(rs.getString("job_id"), rs.getString("symbol"), rs.getInt("from_year"), rs.getInt("to_year"),
                    rs.getString("status"), rs.getInt("total_reports"), rs.getInt("downloaded_reports"),
                    rs.getInt("ingested_reports"), rs.getInt("cached_reports"),
                    instant(rs.getTimestamp("downloads_finished_at")), instant(rs.getTimestamp("ingestion_finished_at")), rs.getString("message"),
                    "READY".equals(rs.getString("status")),
                    json == null ? List.of() : mapper.readValue(json, new tools.jackson.core.type.TypeReference<List<String>>() {}),
                    60, rs.getTimestamp("created_at").toInstant(), rs.getTimestamp("updated_at").toInstant());
        }, id);
        if (rows.isEmpty()) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Job not found");
        return rows.getFirst();
    }

    private static Instant instant(java.sql.Timestamp timestamp) { return timestamp == null ? null : timestamp.toInstant(); }

    @EventListener(ApplicationReadyEvent.class)
    public void resume() {
        try {
            db.queryForList("SELECT job_id FROM answer_jobs WHERE status NOT IN ('READY','COMPLETED','FAILED')", String.class)
                    .forEach(this::submit);
        } catch (org.springframework.dao.DataAccessException ex) {
            log.debug("Answer jobs unavailable during startup: {}", ex.getMessage());
        }
    }

    private void submit(String id) {
        if (active.add(id)) executor.submit(() -> {
            try { runWithLock(id); }
            catch (InterruptedException ex) { Thread.currentThread().interrupt(); }
            catch (Exception ex) {
                log.warn("Answer job {} failed", id, ex);
                update(id, "FAILED", "Job failed: " + (ex.getMessage() == null ? ex.getClass().getSimpleName() : ex.getMessage()));
            } finally { active.remove(id); }
        });
    }

    private void runWithLock(String id) throws Exception {
        // A session lock prevents two API instances from processing the same job.
        try (var conn = Objects.requireNonNull(db.getDataSource()).getConnection()) {
            boolean postgres = conn.getMetaData().getDatabaseProductName().equals("PostgreSQL");
            long key = UUID.fromString(id).getMostSignificantBits();
            if (postgres) {
                try (var stmt = conn.prepareStatement("SELECT pg_try_advisory_lock(?)")) {
                    stmt.setLong(1, key);
                    try (var rs = stmt.executeQuery()) { rs.next(); if (!rs.getBoolean(1)) return; }
                }
            }
            try { run(id); }
            finally {
                if (postgres) try (var stmt = conn.prepareStatement("SELECT pg_advisory_unlock(?)")) {
                    stmt.setLong(1, key);
                    stmt.execute();
                }
            }
        }
    }

    void run(String id) throws InterruptedException {
        Job job = get(id);
        Boolean retryFailed = db.queryForObject("SELECT retry_failed FROM answer_jobs WHERE job_id=?", Boolean.class, id);
        update(id, "DISCOVERING", "Finding annual filings");
        List<AnnualReport> filings = discovery.fetchAnnualReports(job.symbol());
        // Select the latest original filing for each year; amendments may contain only changes.
        Map<Integer, AnnualReport> selected = new TreeMap<>();
        for (AnnualReport f : filings) {
            if (f.fiscalYear() == null || f.filingDate() == null || f.form().endsWith("/A")) continue;
            int year;
            try { year = Integer.parseInt(f.fiscalYear()); } catch (NumberFormatException ex) { continue; }
            if (year < job.fromFiscalYear() || year > job.toFiscalYear()) continue;
            selected.merge(year, f, (a, b) -> a.filingDate().isAfter(b.filingDate()) ? a : b);
        }
        List<Integer> missing = new ArrayList<>();
        for (int y = job.fromFiscalYear(); y <= job.toFiscalYear(); y++) if (!selected.containsKey(y)) missing.add(y);
        if (!missing.isEmpty()) throw new IllegalStateException("No annual filing found for fiscal years " + missing);
        db.update("UPDATE answer_jobs SET total_reports=?, downloaded_reports=0, ingested_reports=0, updated_at=now() WHERE job_id=?", selected.size(), id);
        update(id, "DOWNLOADING", "Downloading annual filings");
        List<String> ids = new ArrayList<>();
        int cachedCount = 0;
        for (var report : selected.values()) {
            var cached = documents.findBySymbolAndFiscalYear(job.symbol(), report.fiscalYear()).stream()
                    .filter(d -> report.accessionNumber().equals(d.getFilingId())).findFirst();
            if (cached.isPresent() && cached.get().getStatus() == DocumentStatus.FAILED && Boolean.TRUE.equals(retryFailed))
                db.update("UPDATE documents SET status='FETCHED',ingestion_error=NULL WHERE doc_id=? AND status='FAILED'", cached.get().getDocId());
            if (cached.isPresent() && cached.get().getStatus() == DocumentStatus.INGESTED) cachedCount++;
            String docId = cached.isPresent() ? cached.get().getDocId() : fetch.download(report.url(), report).hash();
            ids.add(docId);
            db.update("UPDATE answer_jobs SET downloaded_reports=?, cached_reports=?, updated_at=now() WHERE job_id=?", ids.size(), cachedCount, id);
        }
        db.update("UPDATE answer_jobs SET downloads_finished_at=now() WHERE job_id=?", id);
        update(id, "INDEXING", "Waiting for reports to be indexed");
        // The Python worker owns status transitions; polling avoids running ingestion on the API thread.
        Instant deadline = Instant.now().plus(Duration.ofMinutes(60));
        while (true) {
            int ingested = 0;
            for (String docId : ids) {
                Document doc = documents.findById(docId).orElseThrow(() -> new IllegalStateException("Downloaded report missing from catalogue"));
                if (doc.getStatus() == DocumentStatus.FAILED) {
                    String error = db.queryForObject("SELECT ingestion_error FROM documents WHERE doc_id=?", String.class, docId);
                    throw new IllegalStateException("Ingestion failed for fiscal year " + doc.getFiscalYear() + " (" + docId + ")" + (error == null ? "" : ": " + error));
                }
                if (doc.getStatus() == DocumentStatus.INGESTED) ingested++;
            }
            db.update("UPDATE answer_jobs SET ingested_reports=?, updated_at=now() WHERE job_id=?", ingested, id);
            if (ingested == ids.size()) break;
            if (Instant.now().isAfter(deadline)) throw new IllegalStateException("Timed out waiting for ingestion");
            Thread.sleep(5000);
        }
        db.update("UPDATE answer_jobs SET ingestion_finished_at=now() WHERE job_id=?", id);
        db.update("UPDATE answer_jobs SET status='READY', document_ids_json=?, message=?, updated_at=now() WHERE job_id=?",
                mapper.writeValueAsString(ids), "Reports ready", id);
    }

    private void update(String id, String status, String message) {
        db.update("UPDATE answer_jobs SET status=?,message=?,updated_at=now() WHERE job_id=?", status, message, id);
    }

    @PreDestroy public void close() { executor.shutdownNow(); }
}
