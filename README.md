# Filings RAG

Filings RAG is a polyglot backend for finding annual reports and answering questions grounded in their contents. It combines Java microservices for client-facing requests and report acquisition with a Python service for PDF processing, retrieval, and AI-generated answers with page citations.

The project is under development. The Java API discovers and stores SEC filings, and Python indexes SEC HTML, text and existing PDF documents.

## Architecture

```text
Client
  |
  v
Java API gateway :8080 (Eureka discovery + circuit breaker)
  |
  +--> Java API service --> SEC EDGAR --> PostgreSQL catalogue + filing bytes
                            Python worker --> chunks and embeddings in pgvector
  +--> Java API service --gRPC--> Python retrieval and Gemini answers
```

- **Discovery service** (`discovery-service/`): Eureka registry on port 8761.
- **API gateway** (`api-gateway/`): routes `/api/**` and `/ask` to the discovered API service and protects it with a circuit breaker.
- **API service** (`api-service`): discovers annual SEC filings and downloads HTML or text to local storage. It exposes HTTP endpoints for report discovery and downloads.
- **Retrieval service** (`retrieval-service/`): Python components for PDF text extraction, boilerplate removal, chunking, BM25 search, reciprocal rank fusion, and Gemini-based answer generation. Exploratory scripts exercise vector and hybrid search. It exposes hybrid retrieval and grounded answer generation over gRPC.

## Repository layout

```text
discovery-service/  Eureka service registry
api-gateway/        Java client-facing gateway
api-service/        Java SEC filing discovery, download, and question-answering service
retrieval-service/  Python PDF processing and retrieval service
pom.xml             Maven aggregator for the Java services
```

## Local development

Requirements: Java 21, Python 3.12, and [uv](https://docs.astral.sh/uv/). The Java services include Maven wrappers. Dependencies must be available from the configured Maven and Python package repositories.

Start each service in a separate terminal from its directory. Start Eureka first, then the API service and gateway. Reimport Maven projects in IntelliJ so the new discovery module and run configuration are available.

```sh
cd discovery-service
./mvnw spring-boot:run
```

```sh
cd api-service
export SEC_USER_AGENT='Your Name your-email@example.com'
./mvnw spring-boot:run
```

```sh
cd api-gateway
./mvnw spring-boot:run
```

```sh
cd retrieval-service
uv sync
uv run python -m retrieval_service.server
```

The Python gRPC server defaults to port 50051 and requires a Gemini API key and a PostgreSQL database with pgvector. See the retrieval service README for setup and ingestion. The Python service also polls the catalogue for downloaded filings and indexes them automatically.

## SEC annual filings

The Java API resolves a ticker through SEC EDGAR and returns 10-K, 20-F and 40-F filings, including amendments and historical submissions. This covers SEC filers across exchanges; it does not filter for the NYSE. Set a descriptive User-Agent with your name and contact email, as required by the SEC:

```sh
export SEC_USER_AGENT='Your Name your-email@example.com'
cd api-service
./mvnw spring-boot:run
```

The gateway is available on port 8080; the API service also listens directly on 8081. Eureka is available at `http://localhost:8761`. Registration and discovery can take a short time after startup. For example:

```sh
curl http://localhost:8080/api/reports/INFY
curl http://localhost:8080/api/reports/INFY/raw
curl -X POST 'http://localhost:8080/api/reports/INFY/download?filingId=0001193125-26-270520'
curl -X POST http://localhost:8080/api/reports/INFY/download-all
curl http://localhost:8080/api/reports/INFY/status
```

The gateway counts connection failures and upstream HTTP 500, 503 and 504 responses toward the circuit breaker. It opens after at least five calls if 50% fail, then probes recovery after 30 seconds. Existing application responses such as 202, 404 and 502 pass through unchanged. While the circuit is open or the API cannot be reached, the gateway returns HTTP 503. Gateway connect and read timeouts are five and 180 seconds respectively.

For Docker Compose, set `SEC_USER_AGENT` and `GEMINI_API_KEY` in your environment and run `docker compose up --build`. Compose provides the registry address to both Java services.

Use an accession number returned by discovery as `filingId`. Downloads are saved locally by SHA-256 hash and recorded in the catalogue with status `FETCHED`. SEC HTML and text are stored separately in `sec_filing_files` and picked up by the Python ingestion worker. Citations from these unpaginated sources use page 0. Filings without a report date are listed but skipped by batch download because their fiscal year is unknown. The SEC limits request rates; the Java client limits itself to five requests per second per process.

The direct `POST /api/filings/download` endpoint accepts an SEC archive URL, `symbol`, `fiscalYear`, and optional `filingId` and `publishedAt`. Existing PDF records remain available to the current retrieval service. For retrieval setup see the [Python README](retrieval-service/README.md).

To restrict a question to an inclusive fiscal-year range, supply both `fromFiscalYear` and `toFiscalYear` (up to 50 years). Only filings in the range participate in status checks and retrieval:

```sh
curl -X POST http://localhost:8080/ask -H 'Content-Type: application/json' \
  -d '{"symbol":"AAPL","fromFiscalYear":2017,"toFiscalYear":2026,"question":"What was total revenue in each fiscal year?"}'
```

The response maps each answer marker such as `[2]` to a `citationNumber` in `citedSources`. Each source includes its `chunkId`, document hash, page, and the exact retrieved `excerpt`. `retrievedSources` provides the same fields for all passages considered.

## Prepare reports and ask

Start a background job for up to ten inclusive fiscal years:

```sh
curl -X POST http://localhost:8080/api/report-jobs \
  -H 'Content-Type: application/json' \
  -d '{"symbol":"AAPL","fromFiscalYear":2017,"toFiscalYear":2026}'
```

Poll `GET /api/report-jobs/{jobId}` every 60 seconds. The response contains progress counts and `ready: true` only when all selected reports are ingested. Its statuses include `QUEUED`, `DISCOVERING`, `DOWNLOADING`, `INDEXING`, `READY`, and `FAILED`. `cachedReports` counts filings that were already indexed. Missing filings or ingestion errors produce a `FAILED` status; `POST /api/report-jobs/{jobId}/retry` retries a failed job and requeues failed selected filings.

When `ready` is true, submit the question separately against the exact prepared documents:

```sh
curl -X POST http://localhost:8080/ask \
  -H 'Content-Type: application/json' \
  -d '{"jobId":"JOB_ID","question":"What was total revenue each year?"}'
```

The job survives API restarts. Start the Java service first so Flyway applies migrations, then start the Python worker. Gemini quota responses and transient embedding server errors are retried with bounded delays.

## Retrieval experiments

The Python scripts can process a local report and explore BM25, vector search, hybrid retrieval, and grounded answers. Set `GEMINI_API_KEY` in the environment or `retrieval-service/.env` for scripts that call Gemini. The sample PDF path is defined in `retrieval-service/scripts/common.py`; adjust it to match the report you downloaded. See the [retrieval service README](retrieval-service/README.md) for commands, caching details, and script descriptions.

## Tests

From the repository root, run Java tests with a Maven installation:

```sh
mvn test
```

Or run `./mvnw test` from each Java service directory. Run the Python tests and lint checks from `retrieval-service/`:

```sh
uv run pytest
uv run ruff check src scripts
```

## License

See [LICENSE](LICENSE).
