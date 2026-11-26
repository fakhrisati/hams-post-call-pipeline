package ai.hams.fakeservices;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/** Spring Boot entry point of fake-service: fake provider, CRM and webhook receiver. */
@SpringBootApplication
public class FakeservicesApplication {

	/** Starts the application. */
	public static void main(String[] args) {
		SpringApplication.run(FakeservicesApplication.class, args);
	}

}
