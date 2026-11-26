package ai.hams.api.entity;

import ai.hams.api.model.StepStatus;
import ai.hams.api.model.StepType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.FetchType;
import jakarta.persistence.Table;
import java.time.Instant;

/**
 * Row of {@code call_steps}. The API only inserts steps and reads them; pipeline-service changes
 * their status. {@code next_run_at}, {@code created_at} and {@code updated_at} are filled by MySQL.
 */
@Entity
@Table(name = "call_steps")
public class CallStepEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "call_id", nullable = false)
    private CallEntity call;

    @Column(name = "tenant_id", nullable = false)
    private long tenantId;

    @Column(name = "step_type", nullable = false, length = 32)
    private String stepType;

    @Column(name = "step_version", nullable = false)
    private int stepVersion;

    @Column(nullable = false, length = 32)
    private String status;

    @Column(name = "idempotency_key", nullable = false, length = 160)
    private String idempotencyKey;

    @Column(nullable = false)
    private int attempts;

    @Column(name = "next_run_at", insertable = false, updatable = false)
    private Instant nextRunAt;

    @Column(name = "locked_until", insertable = false, updatable = false)
    private Instant lockedUntil;

    @Column(name = "last_error", insertable = false, updatable = false, columnDefinition = "TEXT")
    private String lastError;

    @Column(name = "created_at", insertable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", insertable = false, updatable = false)
    private Instant updatedAt;

    /** Empty constructor required by JPA. */
    protected CallStepEntity() {
    }

    /** A new step row; use {@link CallEntity#addStep}. Key: {@code {callId}:{stepType}:v{version}}, e.g. {@code 1001:CRM:v1}. */
    CallStepEntity(CallEntity call, StepType type, int version, StepStatus status) {
        long callId = call.getId();
        this.call = call;
        this.tenantId = call.getTenantId();
        this.stepType = type.name();
        this.stepVersion = version;
        this.status = status.name();
        this.idempotencyKey = callId + ":" + type.name() + ":v" + version;
        this.attempts = 0;
    }

    /** The generated step id. */
    public Long getId() {
        return id;
    }

    /** The call this step belongs to. */
    public CallEntity getCall() {
        return call;
    }

    /** The tenant of the call (copied for the claim query). */
    public long getTenantId() {
        return tenantId;
    }

    /** TRANSCRIBE, SUMMARIZE, SCORE, CRM or WEBHOOK. */
    public String getStepType() {
        return stepType;
    }

    /** The scoring version this step belongs to. */
    public int getStepVersion() {
        return stepVersion;
    }

    /** The step status. */
    public String getStatus() {
        return status;
    }

    /** The key sent to CRM and webhook. */
    public String getIdempotencyKey() {
        return idempotencyKey;
    }

    /** How many times a worker started this step. */
    public int getAttempts() {
        return attempts;
    }

    /** Earliest time the step may run (backoff). */
    public Instant getNextRunAt() {
        return nextRunAt;
    }

    /** Why the last attempt failed, or null. */
    public String getLastError() {
        return lastError;
    }

    /** When the step row last changed. */
    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
