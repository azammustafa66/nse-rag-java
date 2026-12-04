FROM python:3.12-slim
WORKDIR /app
COPY retrieval-service/pyproject.toml retrieval-service/README.md ./
COPY retrieval-service/src ./src
RUN pip install --no-cache-dir .
EXPOSE 50051
CMD ["python", "-m", "retrieval_service.server"]
