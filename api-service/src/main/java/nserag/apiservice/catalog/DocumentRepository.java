package nserag.apiservice.catalog;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface DocumentRepository extends JpaRepository<Document, String> {
    List<Document> findBySymbolAndFiscalYear(String symbol, String fiscalYear);
    List<Document> findBySymbol(String symbol);
}
