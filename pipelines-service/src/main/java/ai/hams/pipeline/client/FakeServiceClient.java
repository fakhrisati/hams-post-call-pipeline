package ai.hams.pipeline.client;

import ai.hams.pipeline.domain.entity.CallEntity;
import ai.hams.pipeline.domain.entity.CallStepEntity;
import jakarta.annotation.PostConstruct;
import java.net.SocketTimeoutException;
import java.net.http.HttpClient;
import java.net.http.HttpTimeoutException;
import java.time.Duration;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Supplier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpStatusCodeException;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

/**
 * HTTP calls to fake-service. Every failure becomes a {@link StepCallException} saying whether it
 * may be retried. CRM and WEBHOOK send {@code Idempotency-Key: {callId}:{stepType}:v{version}} so a
 * retry after "saved but returned an error" is not saved twice.
 */
@Component
public class FakeServiceClient {

    @Value("${pipeline.fake-service-base-url}")
    private String fakeServiceBaseUrl;

    @Value("${pipeline.provider-timeout-ms}")
    private long providerTimeoutMs;

    @Value("${pipeline.side-effect-timeout-ms}")
    private long sideEffectTimeoutMs;

    private RestClient providerRestClient;
    private RestClient sideEffectRestClient;

    /** Builds the two HTTP clients after the settings are injected: provider (25 s timeout) and side-effect (10 s timeout). */
    @PostConstruct
    void createRestClients() {
        providerRestClient = createRestClient(providerTimeoutMs);
        sideEffectRestClient = createRestClient(sideEffectTimeoutMs);
    }

    /** POST /transcribe: returns the transcript of the call's recording. */
    public String transcribe(CallEntity callEntity, CallStepEntity callStepEntity) {
        Map<String, Object> requestBody = new HashMap<>();
        requestBody.put("callId", callEntity.getId());
        requestBody.put("tenantId", callEntity.getTenantId());
        requestBody.put("recordingLink", callEntity.getRecordingLink());
        Map<?, ?> responseBody = send(() -> providerRestClient.post().uri("/transcribe")
                .contentType(MediaType.APPLICATION_JSON).body(requestBody)
                .retrieve().body(Map.class));
        return requireField(responseBody, "transcript").toString();
    }

    /** POST /llm/summarize: returns the summary of the transcript. */
    public String summarize(CallEntity callEntity, CallStepEntity callStepEntity) {
        Map<String, Object> requestBody = new HashMap<>();
        requestBody.put("callId", callEntity.getId());
        requestBody.put("tenantId", callEntity.getTenantId());
        requestBody.put("transcript", callEntity.getTranscript());
        requestBody.put("version", callStepEntity.getStepVersion());
        Map<?, ?> responseBody = send(() -> providerRestClient.post().uri("/llm/summarize")
                .contentType(MediaType.APPLICATION_JSON).body(requestBody)
                .retrieve().body(Map.class));
        return requireField(responseBody, "summary").toString();
    }

    /** POST /llm/score: returns the quality score of the transcript. */
    public int score(CallEntity callEntity, CallStepEntity callStepEntity) {
        Map<String, Object> requestBody = new HashMap<>();
        requestBody.put("callId", callEntity.getId());
        requestBody.put("tenantId", callEntity.getTenantId());
        requestBody.put("transcript", callEntity.getTranscript());
        requestBody.put("version", callStepEntity.getStepVersion());
        Map<?, ?> responseBody = send(() -> providerRestClient.post().uri("/llm/score")
                .contentType(MediaType.APPLICATION_JSON).body(requestBody)
                .retrieve().body(Map.class));
        return Integer.parseInt(requireField(responseBody, "score").toString());
    }

    /** POST /crm/update with the Idempotency-Key header: saves summary and score to the tenant's CRM. */
    public void updateCrm(CallEntity callEntity, CallStepEntity callStepEntity) {
        Map<String, Object> requestBody = new HashMap<>();
        requestBody.put("callId", callEntity.getId());
        requestBody.put("tenantId", callEntity.getTenantId());
        requestBody.put("version", callStepEntity.getStepVersion());
        requestBody.put("summary", callEntity.getSummary());
        requestBody.put("score", callEntity.getScore());
        send(() -> sideEffectRestClient.post().uri("/crm/update")
                .contentType(MediaType.APPLICATION_JSON)
                .header("Idempotency-Key", callStepEntity.getIdempotencyKey())
                .body(requestBody)
                .retrieve().toBodilessEntity());
    }

    /** {@code version} is the scoring version; receivers drop payloads older than the newest they have seen. */
    public void sendWebhook(CallEntity callEntity, CallStepEntity callStepEntity) {
        Map<String, Object> requestBody = new HashMap<>();
        requestBody.put("callId", callEntity.getId());
        requestBody.put("tenantId", callEntity.getTenantId());
        requestBody.put("version", callStepEntity.getStepVersion());
        requestBody.put("summary", callEntity.getSummary());
        requestBody.put("score", callEntity.getScore());
        requestBody.put("idempotencyKey", callStepEntity.getIdempotencyKey());
        send(() -> sideEffectRestClient.post().uri("/webhook/send")
                .contentType(MediaType.APPLICATION_JSON)
                .header("Idempotency-Key", callStepEntity.getIdempotencyKey())
                .body(requestBody)
                .retrieve().toBodilessEntity());
    }

    /** Runs the request and turns any failure into a {@link StepCallException}. */
    private <T> T send(Supplier<T> request) {
        try {
            return request.get();
        } catch (HttpStatusCodeException exception) {
            int statusCode = exception.getStatusCode().value();
            boolean throttled = statusCode == 429;
            boolean retryable = throttled || exception.getStatusCode().is5xxServerError();
            throw new StepCallException("HTTP " + statusCode, retryable, throttled, false);
        } catch (ResourceAccessException exception) {
            boolean timedOut = exception.getCause() instanceof HttpTimeoutException
                    || exception.getCause() instanceof SocketTimeoutException;
            String message = timedOut ? "timeout" : "connection error: " + exception.getMessage();
            throw new StepCallException(message, true, false, timedOut);
        } catch (RestClientException exception) {
            throw new StepCallException("bad response: " + exception.getMessage(), true, false, false);
        }
    }

    /** The field from the response; a missing field is a retryable error instead of invented data. */
    private Object requireField(Map<?, ?> responseBody, String field) {
        if (responseBody == null || responseBody.get(field) == null) {
            throw new StepCallException("response has no " + field, true, false, false);
        }
        return responseBody.get(field);
    }

    /** A RestClient to fake-service over HTTP/1.1 with a 2 s connect timeout and the given read timeout. */
    private RestClient createRestClient(long timeoutMs) {
        HttpClient httpClient = HttpClient.newBuilder()
                .version(HttpClient.Version.HTTP_1_1)
                .connectTimeout(Duration.ofSeconds(2))
                .build();
        JdkClientHttpRequestFactory requestFactory = new JdkClientHttpRequestFactory(httpClient);
        requestFactory.setReadTimeout(Duration.ofMillis(timeoutMs));
        return RestClient.builder().baseUrl(fakeServiceBaseUrl).requestFactory(requestFactory).build();
    }
}
