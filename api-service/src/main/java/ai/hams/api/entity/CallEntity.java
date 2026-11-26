package ai.hams.api.entity;

import ai.hams.api.model.StepStatus;
import ai.hams.api.model.StepType;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.PostLoad;
import jakarta.persistence.PostPersist;
import jakarta.persistence.Table;
import jakarta.persistence.Transient;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import org.hibernate.annotations.DynamicUpdate;
import org.springframework.data.domain.Persistable;

/**
 * Row of {@code calls}. The id is the callId sent by the contact center (assigned, not generated),
 * so the entity implements {@link Persistable} to make {@code save} insert directly instead of
 * selecting first. {@code created_at} and {@code updated_at} are filled by MySQL.
 */
@Entity
@Table(name = "calls")
@DynamicUpdate
public class CallEntity implements Persistable<Long> {

    @Id
    private Long id;

    @Column(name = "tenant_id", nullable = false)
    private long tenantId;

    @Column(name = "recording_link", nullable = false, columnDefinition = "TEXT")
    private String recordingLink;

    @Column(name = "call_ended_at", nullable = false)
    private Instant callEndedAt;

    @Column(nullable = false, length = 32)
    private String status;

    @Column(name = "scoring_version", nullable = false)
    private int scoringVersion;

    @Column(columnDefinition = "LONGTEXT")
    private String transcript;

    @Column(columnDefinition = "LONGTEXT")
    private String summary;

    private Integer score;

    @Column(name = "created_at", insertable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", insertable = false, updatable = false)
    private Instant updatedAt;

    /** Bidirectional: the step owns the {@code call_id} foreign key; saving a call also saves its new steps. */
    @OneToMany(mappedBy = "call", cascade = CascadeType.ALL)
    @OrderBy("stepVersion ASC, id ASC")
    private List<CallStepEntity> steps = new ArrayList<>();

    @Transient
    private boolean isNew = true;

    /** Empty constructor required by JPA. */
    protected CallEntity() {
    }

    /** A new call in its first scoring version. */
    public CallEntity(long id, long tenantId, String recordingLink, Instant callEndedAt, String status) {
        this.id = id;
        this.tenantId = tenantId;
        this.recordingLink = recordingLink;
        this.callEndedAt = callEndedAt;
        this.status = status;
        this.scoringVersion = 1;
    }

    /** Adds a step and sets both sides of the relation. */
    public void addStep(StepType type, int version, StepStatus status) {
        steps.add(new CallStepEntity(this, type, version, status));
    }

    /** After load or insert the call is no longer new, so the next save is an update. */
    @PostLoad
    @PostPersist
    void markNotNew() {
        this.isNew = false;
    }

    /** The call id from the contact center. */
    @Override
    public Long getId() {
        return id;
    }

    /** True until the call was inserted or loaded; tells Spring Data to insert instead of merge. */
    @Override
    public boolean isNew() {
        return isNew;
    }

    /** The tenant the call belongs to. */
    public long getTenantId() {
        return tenantId;
    }

    /** Link to the call recording. */
    public String getRecordingLink() {
        return recordingLink;
    }

    /** When the call ended. */
    public Instant getCallEndedAt() {
        return callEndedAt;
    }

    /** Overall call status. */
    public String getStatus() {
        return status;
    }

    /** Changes the overall call status. */
    public void setStatus(String status) {
        this.status = status;
    }

    /** The active scoring version. */
    public int getScoringVersion() {
        return scoringVersion;
    }

    /** Changes the active scoring version (re-score). */
    public void setScoringVersion(int scoringVersion) {
        this.scoringVersion = scoringVersion;
    }

    /** The transcript, or null before TRANSCRIBE completed. */
    public String getTranscript() {
        return transcript;
    }

    /** The summary, or null before SUMMARIZE completed. */
    public String getSummary() {
        return summary;
    }

    /** The score of the active version, or null. */
    public Integer getScore() {
        return score;
    }

    /** When the call row was inserted. */
    public Instant getCreatedAt() {
        return createdAt;
    }

    /** When the call row last changed. */
    public Instant getUpdatedAt() {
        return updatedAt;
    }

    /** All step rows of the call, every version. */
    public List<CallStepEntity> getSteps() {
        return steps;
    }
}
