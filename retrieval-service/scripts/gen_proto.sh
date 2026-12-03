#!/usr/bin/env bash
set -euo pipefail

OUT=src/retrieval_service/pb
mkdir -p "$OUT"
touch "$OUT/__init__.py"

uv run python -m grpc_tools.protoc \
  -I ../proto \
  --python_out="$OUT" \
  --pyi_out="$OUT" \
  --grpc_python_out="$OUT" \
  ../proto/retrieval.proto

# grpcio-tools emits an absolute import that breaks inside a package
sed -i '' 's/^import retrieval_pb2/from . import retrieval_pb2/' \
  "$OUT/retrieval_pb2_grpc.py"

echo "generated into $OUT"