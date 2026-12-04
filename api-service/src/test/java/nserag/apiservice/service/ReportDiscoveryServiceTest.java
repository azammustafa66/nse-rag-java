package nserag.apiservice.service;

import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class ReportDiscoveryServiceTest {
    @Test
    void resolvesTickerAndReadsRecentAndHistoricalAnnualFilings() {
        var builder = RestClient.builder();
        var server = MockRestServiceServer.bindTo(builder).build();
        server.expect(requestTo("https://www.sec.gov/files/company_tickers.json"))
                .andRespond(withSuccess("{\"0\":{\"cik_str\":1067491,\"ticker\":\"INFY\",\"title\":\"Infosys Ltd\"}}", MediaType.APPLICATION_JSON));
        server.expect(requestTo("https://data.sec.gov/submissions/CIK0001067491.json"))
                .andRespond(withSuccess("""
                    {"name":"Infosys Ltd","filings":{"recent":{"form":["20-F","10-Q","20-F"],
                    "filingDate":["2026-06-15","2026-01-01","2000-05-03"],
                    "reportDate":["2026-03-31","2025-12-31","2000-03-31"],
                    "accessionNumber":["0001193125-26-270520","0001193125-26-000001","0001012870-00-002524"],
                    "primaryDocument":["infy-20260331.htm","quarter.htm",""]},
                    "files":[{"name":"CIK0001067491-submissions-001.json"}]}}
                    """, MediaType.APPLICATION_JSON));
        server.expect(requestTo("https://data.sec.gov/submissions/CIK0001067491-submissions-001.json"))
                .andRespond(withSuccess("""
                    {"form":["10-K"],"filingDate":["1999-05-17"],"reportDate":["1999-03-31"],
                    "accessionNumber":["0001012870-99-001580"],"primaryDocument":["filing.htm"]}
                    """, MediaType.APPLICATION_JSON));
        var reports = new ReportDiscoveryService(builder.build()).fetchAnnualReports("infy");
        assertEquals(3, reports.size());
        assertEquals("2026", reports.get(0).fiscalYear());
        assertEquals("https://www.sec.gov/Archives/edgar/data/1067491/000119312526270520/infy-20260331.htm", reports.get(0).url());
        assertEquals("https://www.sec.gov/Archives/edgar/data/1067491/0001012870-00-002524.txt", reports.get(1).url());
        assertEquals("10-K", reports.get(2).form());
        server.verify();
    }
}
