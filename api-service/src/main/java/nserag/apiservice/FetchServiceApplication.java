package nserag.apiservice;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;
import org.springframework.grpc.client.ImportGrpcClients;
import nserag.retrieval.v1.RetrievalGrpc;

/** Starts the API and imports the retrieval service's blocking gRPC stub. */
@SpringBootApplication
@ConfigurationPropertiesScan
@ImportGrpcClients(target = "retrieval", types = RetrievalGrpc.RetrievalBlockingStub.class)
public class FetchServiceApplication {

    public static void main(String[] args) {
        SpringApplication.run(FetchServiceApplication.class, args);
    }
}
