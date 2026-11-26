package ai.hams.pipeline.domain.entity;

import java.time.Instant;

import ai.hams.pipeline.domain.CallStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.DynamicUpdate;

/** JPA mapping of a row in calls; pipeline-service writes the results and the status. Only changed columns are updated. */
@Entity
@DynamicUpdate
@Table (name = "calls")
public class CallEntity {


    @Id 
    @Column(name = "id", nullable = false)
    private Long id;

    @Column(name = "tenant_id", nullable = false)
    private Long tenantId;

    @Column(name = "recording_link", nullable = false, columnDefinition = "TEXT")
    private String recordingLink;

    @Column(name = "call_ended_at", nullable = false)
    private Instant callEndedAt;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 32)
    private CallStatus status;

    @Column(name = "scoring_version", nullable = false)
    private Integer scoringVersion = 1;

    @Column(name = "transcript", columnDefinition = "LONGTEXT")
    private String transcript;

    @Column(name = "summary", columnDefinition = "LONGTEXT")
    private String summary;

    @Column(name = "score")
    private Integer score;

    @Column(name = "created_at", nullable = false, insertable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", insertable = false, updatable = false)
    private Instant updatedAt;

    /** Call id (getter and setter). */
    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    /** Tenant the call belongs to (getter and setter). */
    public Long getTenantId() { return tenantId; }
    public void setTenantId(Long tenantId) { this.tenantId = tenantId; }
    /** Link to the recording sent to transcription (getter and setter). */
    public String getRecordingLink() { return recordingLink; }
    public void setRecordingLink(String recordingLink) { this.recordingLink = recordingLink; }
    /** When the call ended (getter and setter). */
    public Instant getCallEndedAt() { return callEndedAt; }
    public void setCallEndedAt(Instant callEndedAt) { this.callEndedAt = callEndedAt; }
    /** Overall call status (getter and setter). */
    public CallStatus getStatus() { return status; }
    public void setStatus(CallStatus status) { this.status = status; }
    /** Active scoring version; only its score is saved (getter and setter). */
    public Integer getScoringVersion() { return scoringVersion; }
    public void setScoringVersion(Integer scoringVersion) { this.scoringVersion = scoringVersion; }
    /** Transcript saved by TRANSCRIBE (getter and setter). */
    public String getTranscript() { return transcript; }
    public void setTranscript(String transcript) { this.transcript = transcript; }
    /** Summary saved by SUMMARIZE (getter and setter). */
    public String getSummary() { return summary; }
    public void setSummary(String summary) { this.summary = summary; }
    /** Score saved by SCORE (getter and setter). */
    public Integer getScore() { return score; }
    public void setScore(Integer score) { this.score = score; }
    /** When the call row was inserted (set by MySQL). */
    public Instant getCreatedAt() { return createdAt; }
    /** When the call row last changed (set by MySQL). */
    public Instant getUpdatedAt() { return updatedAt; }
}
