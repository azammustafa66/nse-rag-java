package nserag.queryservice;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.grpc.client.ImportGrpcClients;
import nserag.retrieval.v1.RetrievalGrpc;

@SpringBootApplication(proxyBeanMethods = false)
@ImportGrpcClients(
        target = "retrieval",
        types = RetrievalGrpc.RetrievalBlockingStub.class
)
public class QueryServiceApplication {

    public static void main(String[] args) {
        SpringApplication.run(QueryServiceApplication.class, args);
    }

}
