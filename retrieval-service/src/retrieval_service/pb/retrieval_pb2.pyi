from google.protobuf.internal import containers as _containers
from google.protobuf import descriptor as _descriptor
from google.protobuf import message as _message
from collections.abc import Iterable as _Iterable, Mapping as _Mapping
from typing import ClassVar as _ClassVar, Optional as _Optional, Union as _Union

DESCRIPTOR: _descriptor.FileDescriptor

class RetrieveRequest(_message.Message):
    __slots__ = ("doc_id", "question", "top_k")
    DOC_ID_FIELD_NUMBER: _ClassVar[int]
    QUESTION_FIELD_NUMBER: _ClassVar[int]
    TOP_K_FIELD_NUMBER: _ClassVar[int]
    doc_id: str
    question: str
    top_k: int
    def __init__(self, doc_id: _Optional[str] = ..., question: _Optional[str] = ..., top_k: _Optional[int] = ...) -> None: ...

class RetrievedChunk(_message.Message):
    __slots__ = ("chunk_id", "page", "text", "score")
    CHUNK_ID_FIELD_NUMBER: _ClassVar[int]
    PAGE_FIELD_NUMBER: _ClassVar[int]
    TEXT_FIELD_NUMBER: _ClassVar[int]
    SCORE_FIELD_NUMBER: _ClassVar[int]
    chunk_id: str
    page: int
    text: str
    score: float
    def __init__(self, chunk_id: _Optional[str] = ..., page: _Optional[int] = ..., text: _Optional[str] = ..., score: _Optional[float] = ...) -> None: ...

class RetrieveResponse(_message.Message):
    __slots__ = ("chunks",)
    CHUNKS_FIELD_NUMBER: _ClassVar[int]
    chunks: _containers.RepeatedCompositeFieldContainer[RetrievedChunk]
    def __init__(self, chunks: _Optional[_Iterable[_Union[RetrievedChunk, _Mapping]]] = ...) -> None: ...

class AnswerRequest(_message.Message):
    __slots__ = ("doc_id", "question", "top_k", "doc_ids")
    DOC_ID_FIELD_NUMBER: _ClassVar[int]
    QUESTION_FIELD_NUMBER: _ClassVar[int]
    TOP_K_FIELD_NUMBER: _ClassVar[int]
    DOC_IDS_FIELD_NUMBER: _ClassVar[int]
    doc_id: str
    question: str
    top_k: int
    doc_ids: _containers.RepeatedScalarFieldContainer[str]
    def __init__(self, doc_id: _Optional[str] = ..., question: _Optional[str] = ..., top_k: _Optional[int] = ..., doc_ids: _Optional[_Iterable[str]] = ...) -> None: ...

class DocumentPage(_message.Message):
    __slots__ = ("doc_id", "page", "chunk_id", "excerpt", "citation_number")
    DOC_ID_FIELD_NUMBER: _ClassVar[int]
    PAGE_FIELD_NUMBER: _ClassVar[int]
    CHUNK_ID_FIELD_NUMBER: _ClassVar[int]
    EXCERPT_FIELD_NUMBER: _ClassVar[int]
    CITATION_NUMBER_FIELD_NUMBER: _ClassVar[int]
    doc_id: str
    page: int
    chunk_id: str
    excerpt: str
    citation_number: int
    def __init__(self, doc_id: _Optional[str] = ..., page: _Optional[int] = ..., chunk_id: _Optional[str] = ..., excerpt: _Optional[str] = ..., citation_number: _Optional[int] = ...) -> None: ...

class AnswerResponse(_message.Message):
    __slots__ = ("text", "cited_pages", "found", "retrieved_pages", "cited_sources", "retrieved_sources")
    TEXT_FIELD_NUMBER: _ClassVar[int]
    CITED_PAGES_FIELD_NUMBER: _ClassVar[int]
    FOUND_FIELD_NUMBER: _ClassVar[int]
    RETRIEVED_PAGES_FIELD_NUMBER: _ClassVar[int]
    CITED_SOURCES_FIELD_NUMBER: _ClassVar[int]
    RETRIEVED_SOURCES_FIELD_NUMBER: _ClassVar[int]
    text: str
    cited_pages: _containers.RepeatedScalarFieldContainer[int]
    found: bool
    retrieved_pages: _containers.RepeatedScalarFieldContainer[int]
    cited_sources: _containers.RepeatedCompositeFieldContainer[DocumentPage]
    retrieved_sources: _containers.RepeatedCompositeFieldContainer[DocumentPage]
    def __init__(self, text: _Optional[str] = ..., cited_pages: _Optional[_Iterable[int]] = ..., found: _Optional[bool] = ..., retrieved_pages: _Optional[_Iterable[int]] = ..., cited_sources: _Optional[_Iterable[_Union[DocumentPage, _Mapping]]] = ..., retrieved_sources: _Optional[_Iterable[_Union[DocumentPage, _Mapping]]] = ...) -> None: ...
