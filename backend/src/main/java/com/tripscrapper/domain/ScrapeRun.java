package com.tripscrapper.domain;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Record of a single ingestion run (BACKLOG §7, TS-205/208).
 *
 * <p>Mutable aggregate: the orchestrator builds it up incrementally (per-profile
 * counts, errors, completed-profile checkpoints) and persists it as it goes, so
 * a partially-completed run is resumable. {@link #expiresAt} drives a TTL sweep
 * that prunes old runs so Atlas M0 stays under 512 MB.</p>
 */
@Document(collection = "scrapeRuns")
public class ScrapeRun {

    /** Run lifecycle status, stored as a string. */
    public enum Status {
        RUNNING,
        SUCCESS,
        PARTIAL,
        FAILED
    }

    @Id
    private String id;

    private Instant startedAt;
    private Instant finishedAt;
    private Status status;

    /** Number of profiles attempted in this run. */
    private int profilesRun;

    /** Total deals produced (kept after filtering) across all profiles. */
    private int dealsFound;

    /** Number of deals that were newly inserted (not price-only updates). */
    private int dealsNew;

    /** Per-profile kept-deal counts, keyed by profile id. */
    private Map<String, Integer> perProfileCounts = new LinkedHashMap<>();

    /** Profile ids fully completed in this run — used for checkpoint resume. */
    private List<String> completedProfiles = new ArrayList<>();

    /** Per-profile failures; the run isolates these and continues. */
    private List<ProfileError> errors = new ArrayList<>();

    /** TTL field: the run document is removed after this instant. */
    private Instant expiresAt;

    public ScrapeRun() {
    }

    /**
     * A single per-profile error captured during a run.
     *
     * @param profileId the profile that failed
     * @param message   the failure message
     * @param occurredAt when it happened
     */
    public record ProfileError(String profileId, String message, Instant occurredAt) {
    }

    /** Record a profile's result and mark it completed (idempotent per profile). */
    public void recordProfileSuccess(String profileId, int keptCount, int newCount) {
        perProfileCounts.put(profileId, keptCount);
        if (!completedProfiles.contains(profileId)) {
            completedProfiles.add(profileId);
        }
        dealsFound += keptCount;
        dealsNew += newCount;
        recomputeProfilesRun();
    }

    /** Record a profile failure; the orchestrator keeps going. */
    public void recordProfileError(String profileId, String message, Instant occurredAt) {
        errors.add(new ProfileError(profileId, message, occurredAt));
        recomputeProfilesRun();
    }

    /** Attempted profiles = distinct completed + distinct failed-but-not-completed. */
    private void recomputeProfilesRun() {
        long failedOnly = errors.stream()
                .map(ProfileError::profileId)
                .filter(id -> !completedProfiles.contains(id))
                .distinct()
                .count();
        profilesRun = completedProfiles.size() + (int) failedOnly;
    }

    public boolean isProfileCompleted(String profileId) {
        return completedProfiles.contains(profileId);
    }

    // --- getters / setters -------------------------------------------------

    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = id;
    }

    public Instant getStartedAt() {
        return startedAt;
    }

    public void setStartedAt(Instant startedAt) {
        this.startedAt = startedAt;
    }

    public Instant getFinishedAt() {
        return finishedAt;
    }

    public void setFinishedAt(Instant finishedAt) {
        this.finishedAt = finishedAt;
    }

    public Status getStatus() {
        return status;
    }

    public void setStatus(Status status) {
        this.status = status;
    }

    public int getProfilesRun() {
        return profilesRun;
    }

    public void setProfilesRun(int profilesRun) {
        this.profilesRun = profilesRun;
    }

    public int getDealsFound() {
        return dealsFound;
    }

    public void setDealsFound(int dealsFound) {
        this.dealsFound = dealsFound;
    }

    public int getDealsNew() {
        return dealsNew;
    }

    public void setDealsNew(int dealsNew) {
        this.dealsNew = dealsNew;
    }

    public Map<String, Integer> getPerProfileCounts() {
        return perProfileCounts;
    }

    public void setPerProfileCounts(Map<String, Integer> perProfileCounts) {
        this.perProfileCounts = perProfileCounts;
    }

    public List<String> getCompletedProfiles() {
        return completedProfiles;
    }

    public void setCompletedProfiles(List<String> completedProfiles) {
        this.completedProfiles = completedProfiles;
    }

    public List<ProfileError> getErrors() {
        return errors;
    }

    public void setErrors(List<ProfileError> errors) {
        this.errors = errors;
    }

    public Instant getExpiresAt() {
        return expiresAt;
    }

    public void setExpiresAt(Instant expiresAt) {
        this.expiresAt = expiresAt;
    }
}
