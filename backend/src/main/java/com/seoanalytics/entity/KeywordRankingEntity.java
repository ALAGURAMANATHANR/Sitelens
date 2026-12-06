package com.seoanalytics.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

import java.time.Instant;

/**
 * One ranking observation. {@code position} is {@code null} when the target domain was not
 * found inside the checked depth — position 0 is never used as a sentinel.
 */
@Entity
@Table(name = "keyword_ranking")
public class KeywordRankingEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id", nullable = false, updatable = false)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "tracker_id", nullable = false)
    private KeywordTrackerEntity tracker;

    @Column(name = "checked_at", nullable = false)
    private Instant checkedAt;

    @Column(name = "position")
    private Integer position;

    @Column(name = "found", nullable = false)
    private boolean found;

    @Column(name = "depth_checked", nullable = false)
    private int depthChecked;

    @Column(name = "previous_position")
    private Integer previousPosition;

    @Column(name = "change")
    private Integer change;

    @Column(name = "result_url", length = 2048)
    private String resultUrl;

    @Column(name = "result_title", length = 512)
    private String resultTitle;

    @Column(name = "result_snippet", length = 1_000_000)
    private String resultSnippet;

    @Column(name = "provider", nullable = false, length = 64)
    private String provider;

    @Column(name = "serp_features", length = 4000)
    private String serpFeatures;

    protected KeywordRankingEntity() {
    }

    public KeywordRankingEntity(KeywordTrackerEntity tracker, Instant checkedAt, Integer position, boolean found,
                                int depthChecked, Integer previousPosition, Integer change, String resultUrl,
                                String resultTitle, String resultSnippet, String provider) {
        this(tracker, checkedAt, position, found, depthChecked, previousPosition, change, resultUrl,
                resultTitle, resultSnippet, provider, null);
    }

    public KeywordRankingEntity(KeywordTrackerEntity tracker, Instant checkedAt, Integer position, boolean found,
                                int depthChecked, Integer previousPosition, Integer change, String resultUrl,
                                String resultTitle, String resultSnippet, String provider, String serpFeatures) {
        this.tracker = tracker;
        this.checkedAt = checkedAt;
        this.position = position;
        this.found = found;
        this.depthChecked = depthChecked;
        this.previousPosition = previousPosition;
        this.change = change;
        this.resultUrl = resultUrl;
        this.resultTitle = resultTitle;
        this.resultSnippet = resultSnippet;
        this.provider = provider;
        this.serpFeatures = serpFeatures;
    }

    public Long getId() {
        return id;
    }

    public KeywordTrackerEntity getTracker() {
        return tracker;
    }

    public Instant getCheckedAt() {
        return checkedAt;
    }

    public Integer getPosition() {
        return position;
    }

    public boolean isFound() {
        return found;
    }

    public int getDepthChecked() {
        return depthChecked;
    }

    public Integer getPreviousPosition() {
        return previousPosition;
    }

    public Integer getChange() {
        return change;
    }

    public String getResultUrl() {
        return resultUrl;
    }

    public String getResultTitle() {
        return resultTitle;
    }

    public String getResultSnippet() {
        return resultSnippet;
    }

    public String getProvider() {
        return provider;
    }

    public String getSerpFeatures() {
        return serpFeatures;
    }
}
