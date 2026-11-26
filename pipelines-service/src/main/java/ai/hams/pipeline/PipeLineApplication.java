package ai.hams.pipeline;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

/** Spring Boot entry point of pipeline-service: runs the workers, the lease reaper and the tenant ring reconciler. */
@SpringBootApplication
@EnableScheduling
public class PipeLineApplication {

    /** Starts the application. */
    public static void main(String[] args) {
        SpringApplication.run(PipeLineApplication.class, args);
    }
}
