package nserag.apiservice.catalog;

import java.time.OffsetDateTime;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;

@Entity
@Table(name = "documents")
public class Document {
    @Getter
    @Id
    @Column(name = "doc_id")
    private String docId;

    private String symbol;

    @Getter
    @Column(name = "fiscal_year")
    private String fiscalYear;

    @Getter
    @Column(name = "filing_id")
    private String filingId;

    @Getter
    @Column(name = "published_at")
    private OffsetDateTime publishedAt;

    @Column(name = "object_key")
    private String objectKey;

    @Column(name = "created_at", insertable = false, updatable = false)
    private OffsetDateTime createdAt;

    @Getter
    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private DocumentStatus status;

    protected Document() {}

}
