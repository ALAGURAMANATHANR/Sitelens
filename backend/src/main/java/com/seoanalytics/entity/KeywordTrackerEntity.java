package com.seoanalytics.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

/**
 * Tracking configuration for one keyword/domain/location/language/device combination.
 */
@Entity
@Table(name = "keyword_tracker")
public class KeywordTrackerEntity {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "keyword_key", nullable = false, unique = true, length = 64)
    private String keywordKey;

    @Column(name = "keyword", nullable = false, length = 255)
    private String keyword;

    @Column(name = "target_domain", nullable = false, length = 255)
    private String targetDomain;

    @Column(name = "location_code", nullable = false, length = 16)
    private String locationCode;

    @Column(name = "location_name", nullable = false, length = 64)
    private String locationName;

    @Column(name = "language_code", nullable = false, length = 16)
    private String languageCode;

    @Column(name = "language_name", nullable = false, length = 64)
    private String languageName;

    @Column(name = "device", nullable = false, length = 16)
    private String device;

    @Column(name = "depth_checked", nullable = false)
    private int depthChecked;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "last_checked_at")
    private Instant lastCheckedAt;

    protected KeywordTrackerEntity() {
    }

    public KeywordTrackerEntity(UUID id, String keywordKey, String keyword, String targetDomain, String locationCode,
                                String locationName, String languageCode, String languageName, String device,
                                int depthChecked, Instant createdAt, Instant lastCheckedAt) {
        this.id = id;
        this.keywordKey = keywordKey;
        this.keyword = keyword;
        this.targetDomain = targetDomain;
        this.locationCode = locationCode;
        this.locationName = locationName;
        this.languageCode = languageCode;
        this.languageName = languageName;
        this.device = device;
        this.depthChecked = depthChecked;
        this.createdAt = createdAt;
        this.lastCheckedAt = lastCheckedAt;
    }

    public UUID getId() {
        return id;
    }

    public String getKeywordKey() {
        return keywordKey;
    }

    public String getKeyword() {
        return keyword;
    }

    public String getTargetDomain() {
        return targetDomain;
    }

    public String getLocationCode() {
        return locationCode;
    }

    public String getLocationName() {
        return locationName;
    }

    public String getLanguageCode() {
        return languageCode;
    }

    public String getLanguageName() {
        return languageName;
    }

    public String getDevice() {
        return device;
    }

    public int getDepthChecked() {
        return depthChecked;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getLastCheckedAt() {
        return lastCheckedAt;
    }

    public void setLastCheckedAt(Instant lastCheckedAt) {
        this.lastCheckedAt = lastCheckedAt;
    }

    public void setDepthChecked(int depthChecked) {
        this.depthChecked = depthChecked;
    }
}
