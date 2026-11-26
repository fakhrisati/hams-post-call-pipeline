package ai.hams.pipeline.domain.entity;

import java.time.Instant;

import ai.hams.pipeline.domain.StepStatus;
import ai.hams.pipeline.domain.StepType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.DynamicUpdate;

/** JPA mapping of a row in call_steps: one step of one call in one version. Only changed columns are updated. */
@Entity
@DynamicUpdate
@Table (name = "call_steps")
public class CallStepEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id")
    private Long id;

    @Column(name = "call_id", nullable = false)
    private Long callId;

    @Column(name = "tenant_id", nullable = false)
    private Long tenantId;

    @Enumerated(EnumType.STRING)
    @Column(name = "step_type", nullable = false, length = 32)
    private StepType stepType;

    @Column(name = "step_version", nullable = false)
    private Integer stepVersion = 1;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 32)
    private StepStatus status;

    @Column(name = "idempotency_key", nullable = false, length = 160)
    private String idempotencyKey;

    @Column(name = "attempts", nullable = false)
    private Integer attempts = 0;

    @Column(name = "next_run_at", nullable = false)
    private Instant nextRunAt;

    @Column(name = "locked_until")
    private Instant lockedUntil;

    @Column(name = "last_error", columnDefinition = "TEXT")
    private String lastError;

    @Column(name = "created_at", nullable = false, insertable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", insertable = false, updatable = false)
    private Instant updatedAt;

    /** Step id (getter and setter). */
    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    /** Call this step belongs to (getter and setter). */
    public Long getCallId() { return callId; }
    public void setCallId(Long callId) { this.callId = callId; }
    /** Tenant of the call, used to claim per tenant (getter and setter). */
    public Long getTenantId() { return tenantId; }
    public void setTenantId(Long tenantId) { this.tenantId = tenantId; }
    /** Which step this is (getter and setter). */
    public StepType getStepType() { return stepType; }
    public void setStepType(StepType stepType) { this.stepType = stepType; }
    /** Scoring version of this step (getter and setter). */
    public Integer getStepVersion() { return stepVersion; }
    public void setStepVersion(Integer stepVersion) { this.stepVersion = stepVersion; }
    /** Step status (getter and setter). */
    public StepStatus getStatus() { return status; }
    public void setStatus(StepStatus status) { this.status = status; }
    /** Key {callId}:{stepType}:v{version} sent to CRM and webhook (getter and setter). */
    public String getIdempotencyKey() { return idempotencyKey; }
    public void setIdempotencyKey(String idempotencyKey) { this.idempotencyKey = idempotencyKey; }
    /** Number of started attempts; also the fencing token (getter and setter). */
    public Integer getAttempts() { return attempts; }
    public void setAttempts(Integer attempts) { this.attempts = attempts; }
    /** Earliest time the step may be claimed, used for backoff (getter and setter). */
    public Instant getNextRunAt() { return nextRunAt; }
    public void setNextRunAt(Instant nextRunAt) { this.nextRunAt = nextRunAt; }
    /** Lease end: the claiming worker owns the step until then (getter and setter). */
    public Instant getLockedUntil() { return lockedUntil; }
    public void setLockedUntil(Instant lockedUntil) { this.lockedUntil = lockedUntil; }
    /** Why the last attempt failed (getter and setter). */
    public String getLastError() { return lastError; }
    public void setLastError(String lastError) { this.lastError = lastError; }
    /** When the step row was inserted (set by MySQL). */
    public Instant getCreatedAt() { return createdAt; }
    /** When the step row last changed (set by MySQL). */
    public Instant getUpdatedAt() { return updatedAt; }

}
