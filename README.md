# NSE RAG

NSE RAG is a polyglot backend for finding annual reports and answering questions grounded in their contents. It combines Java microservices for client-facing requests and report acquisition with a Python service for PDF processing, retrieval, and AI-generated answers with page citations.

The project is under development. Report discovery and download endpoints and the Python retrieval components exist, but the full request-to-answer workflow is not wired together yet. The Python retrieval service exposes a gRPC endpoint and contract; the Java-to-Python connection is still in development.

## Architecture

```text
Client
  |
  v
Java API gateway (client entry point; routing in development)
  |
  +--> Java fetch service --> NSE report discovery and PDF download
  |
  +--[gRPC integration planned]--> Python retrieval service
                         PDF extraction and cleaning
                         -> chunks -> lexical / vector retrieval
                         -> Gemini answer with page citations
```

- **API gateway** (`api-gateway/`): Spring Boot application intended to handle client requests. Routing and integration with the other services are still to be implemented.
- **Fetch service** (`fetch-service/`): discovers annual reports from NSE and downloads PDFs to local storage. It exposes HTTP endpoints for report discovery and downloads.
- **Retrieval service** (`retrieval-service/`): Python components for PDF text extraction, boilerplate removal, chunking, BM25 search, reciprocal rank fusion, and Gemini-based answer generation. Exploratory scripts exercise vector and hybrid search. It exposes hybrid retrieval over gRPC; answer generation is available through an exploratory script.

## Repository layout

```text
api-gateway/        Java client-facing gateway
fetch-service/      Java NSE report discovery and download service
retrieval-service/  Python PDF processing and retrieval service
pom.xml             Maven aggregator for the Java services
```

## Local development

Requirements: Java 21, Python 3.12, and [uv](https://docs.astral.sh/uv/). The Java services include Maven wrappers. Dependencies must be available from the configured Maven and Python package repositories.

Start each service in a separate terminal from its directory. The Java applications default to port 8080, so assign different ports when running them together:

```sh
cd api-gateway
./mvnw spring-boot:run -Dspring-boot.run.arguments=--server.port=8080
```

```sh
cd fetch-service
./mvnw spring-boot:run -Dspring-boot.run.arguments=--server.port=8081
```

```sh
cd retrieval-service
uv sync
uv run python -m retrieval_service.server
```

The Python gRPC server defaults to port 50051 and requires a Gemini API key and a PostgreSQL database with pgvector. See the retrieval service README for setup and ingestion. These commands start the individual applications; they do not establish the end-to-end integration.

## Fetching reports

With the fetch service running on port 8081:

```sh
# List annual reports for a symbol.
curl http://localhost:8081/api/reports/INFY

# Retrieve the raw NSE response.
curl http://localhost:8081/api/reports/INFY/raw

# Download a report using a filing ID returned by report discovery.
curl -X POST 'http://localhost:8081/api/reports/INFY/download?filingId=FILING_ID'
```

The service also accepts `POST /api/filings/download` with a JSON body containing a `url`. Downloads are restricted to configured hosts and saved by default under `fetch-service/data/raw` when the service is started from its directory. NSE availability and responses depend on the upstream service.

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
