package ai.hams.api;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/** Spring Boot entry point of api-service: receives call events, shows call status and starts re-scores. */
@SpringBootApplication
public class ApiApplication {
    /** Starts the application. */
    public static void main(String[] args) {
        SpringApplication.run(ApiApplication.class, args);
    }
}
