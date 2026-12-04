# Filings RAG

Filings RAG discovers company filings from SEC EDGAR and answers questions using their contents. A Java API stores filings by SHA-256 hash, and a Python service extracts text, builds embeddings and BM25 indexes, and generates answers with citations.

SEC discovery covers annual 10-K, 20-F and 40-F filings, including amendments and older submissions. It covers SEC filers across exchanges; it is not restricted to NYSE companies. The user selects a ticker, not a company name.

## Architecture

```text
Client
  │ HTTP :8080
  ▼
API gateway ── Eureka discovery ──► API service :8081 ──► SEC EDGAR
                                          │
                                          ├──► nsecatalog: documents, jobs, files
                                          └──► Python retrieval :50051 ──► Gemini
                                                       │
                                                       └──► nserag: chunks and pgvector
```

- **Discovery service** (`discovery-service/`): Eureka registry, port 8761.
- **API gateway** (`api-gateway/`): routes `/api/**` and `/ask` to the discovered API service. It preserves the path, query string and request body.
- **API service** (`api-service/`): discovers and downloads filings, manages report-preparation jobs, and forwards questions to Python over gRPC.
- **Retrieval service** (`retrieval-service/`): ingests PDFs and SEC HTML/text, stores chunks and embeddings, combines BM25 and vector retrieval, and generates grounded answers.
- **PostgreSQL**: `nsecatalog` stores the catalogue and filing bytes; `nserag` stores retrieval chunks and pgvector embeddings. The databases are separate even when hosted by the same server.
- **Kafka** is included in Compose and an answer publisher exists, but the current answer flow does not publish events.

## Requirements

For local development, use Java 21, Python 3.12, [uv](https://docs.astral.sh/uv/), and PostgreSQL with the pgvector extension available. Each Java service has a Maven wrapper. Local defaults expect PostgreSQL on `localhost:5433`, with `nsecatalog` and `nserag` databases and an `admin` user. Create both databases before starting the services; the Java service applies catalogue Flyway migrations, and Python creates its retrieval schema.

Set these values in your shell or an appropriate local environment file:

```sh
export SEC_USER_AGENT='Your Name your-email@example.com'
export GEMINI_API_KEY='your-gemini-api-key'
```

SEC requests require a descriptive user agent with contact information. Never commit credentials or real `.env` files. The Java SEC client limits itself to five requests per second per process; multiple processes share the SEC limit for their network. Gemini ingestion can incur API charges and rate limits.

## Run locally

Reimport the Maven projects in IntelliJ after adding or changing modules. Start the following in separate terminals, in order:

```sh
cd discovery-service
./mvnw spring-boot:run
```

```sh
cd api-service
./mvnw spring-boot:run
```

```sh
cd retrieval-service
uv sync
uv run python -m retrieval_service.server
```

```sh
cd api-gateway
./mvnw spring-boot:run
```

The gateway listens on `http://localhost:8080`, the API service on `http://localhost:8081`, and Eureka on `http://localhost:8761`. Discovery can take a short time after startup. Use the gateway for client requests; direct access to port 8081 is useful for debugging. The IntelliJ **Discovery Service**, **API Service**, and **API Gateway** configurations can also start the Java services after the Maven modules are imported.

The API datasource can be overridden with `CATALOG_JDBC_URL`, `CATALOG_DB_USER`, and `CATALOG_DB_PASSWORD`. Python uses `CATALOG_DSN` for the catalogue and `NSE_RAG_DSN` for retrieval storage. Both Java clients use `EUREKA_URL` to locate the registry. Set `EUREKA_ENABLED=false` to run the API service directly without Eureka; the gateway still needs service discovery to route requests. See the service configuration files for defaults.

### Docker Compose

From the repository root, set `SEC_USER_AGENT` and `GEMINI_API_KEY`, then run:

```sh
docker compose up --build
```

Compose starts Eureka, the gateway, the API, retrieval, Kafka, and a pgvector-enabled PostgreSQL container. It uses its own PostgreSQL volume, `nserag` credentials, and host port 55432. The initialization script creates `nsecatalog` only when the PostgreSQL data volume is first initialized; an existing volume may need the database created separately.

## Prepare reports and ask

The frontend can prepare an inclusive range of at most **ten fiscal years**. Start a job through the gateway:

```sh
curl -s -X POST http://localhost:8080/api/report-jobs \
  -H 'Content-Type: application/json' \
  -d '{"symbol":"AAPL","fromFiscalYear":2017,"toFiscalYear":2025}' | jq
```

The response contains a `jobId`. Poll with that value about every 60 seconds:

```sh
curl -s http://localhost:8080/api/report-jobs/JOB_ID | jq
```

Statuses are `QUEUED`, `DISCOVERING`, `DOWNLOADING`, `INDEXING`, `READY`, and `FAILED`. The response includes progress counts, `cachedReports`, timestamps, `documentIds`, and `ready`. A job selects one non-amended annual filing per year, reuses filings already in the catalogue, and waits for Python to index them. It fails if a year has no matching filing or processing fails; the message identifies the issue. Unfinished jobs are resumed when the API restarts.

Once `ready` is `true`, replace `JOB_ID` with the returned value and ask:

```sh
curl -s -X POST http://localhost:8080/ask \
  -H 'Content-Type: application/json' \
  -d '{"jobId":"JOB_ID","question":"What was total revenue in each fiscal year?"}' | jq
```

`/ask` uses the exact documents selected by the job. To retry a failed preparation job and requeue its failed selected filings:

```sh
curl -X POST http://localhost:8080/api/report-jobs/JOB_ID/retry
```

You can also ask with a `symbol` and optional `fiscalYear`, with `symbol` plus both `fromFiscalYear` and `toFiscalYear` (at most 50 inclusive years), or with a `docId` for direct testing. A symbol-wide or year-range request checks every matching catalogue record: a failed record results in 502, and a pending record in 202. A job ID avoids including unrelated filings.

## Discovery and downloads

```sh
# List annual filings and their accession numbers.
curl -s http://localhost:8080/api/reports/INFY | jq

# Inspect the current SEC submissions response.
curl -s http://localhost:8080/api/reports/INFY/raw | jq

# Download the filing identified by an accession number from the list.
curl -X POST 'http://localhost:8080/api/reports/INFY/download?filingId=ACCESSION_NUMBER'

# Download every discovered annual filing, then inspect catalogue status.
curl -X POST http://localhost:8080/api/reports/INFY/download-all
curl -s http://localhost:8080/api/reports/INFY/status | jq
```

`download-all` is synchronous and can fetch many filings. Its response contains a result or error per filing. Filings without an SEC report date are listed but skipped because their fiscal year is unknown. The direct `POST /api/filings/download` endpoint accepts an SEC archive `url`, `symbol`, and `fiscalYear`, with optional `filingId` and `publishedAt`.

A download is stored under its SHA-256 hash and recorded with status `FETCHED`. SEC HTML/text bytes live in `sec_filing_files`, and legacy PDF bytes in `document_files`. The worker verifies the hash, extracts text, embeds the chunks, and sets the status to `INGESTED` or `FAILED`. Re-downloading the same content does not reset its status. Gemini rate-limit and transient server errors are retried with bounded delays; persistent failures can be retried through the job endpoint.

## Citations and gateway failures

Answer markers such as `[2]` map to `citationNumber` in `citedSources`. Each source contains a `docId`, `chunkId`, `excerpt`, and `page`; `retrievedSources` contains all passages considered. SEC HTML/text is not reliably paginated, so its page value is `0`. Generated answers and calculated percentages should be checked against the cited excerpts.

The gateway counts connection failures and upstream HTTP 500, 503, and 504 responses toward its circuit breaker. After at least five calls, it opens if at least 50% fail and probes recovery after 30 seconds. Application responses such as 202, 404, and 502 pass through unchanged. An open circuit or unreachable API returns HTTP 503. Gateway connection and read timeouts are five and 180 seconds respectively.

## Repository layout and tests

```text
discovery-service/  Eureka registry
api-gateway/        Gateway routes and circuit breaker
api-service/        SEC discovery, catalogue, report jobs, and question API
retrieval-service/  Ingestion, indexing, retrieval, and answer generation
proto/              Shared gRPC contract
```

Run `./mvnw test` in each Java service directory, or `mvn test` from the repository root if Maven is installed. From `retrieval-service/`, run:

```sh
uv run pytest
uv run ruff check src scripts
```

Java generates protobuf bindings during the Maven build. After changing `proto/retrieval.proto`, regenerate Python bindings with `scripts/gen_proto.sh` from `retrieval-service/` and restart both services. See the [retrieval service README](retrieval-service/README.md) for retrieval experiments and service-specific setup.

## License

See [LICENSE](LICENSE).
