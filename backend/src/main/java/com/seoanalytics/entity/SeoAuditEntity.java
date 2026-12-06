package com.seoanalytics.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

/**
 * Persisted SEO audit. The full report is stored as JSON so the API can return the exact
 * report that was produced, while summary columns keep dashboards fast.
 */
@Entity
@Table(name = "seo_audit")
public class SeoAuditEntity {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "url", nullable = false, length = 2048)
    private String url;

    @Column(name = "final_url", length = 2048)
    private String finalUrl;

    @Column(name = "http_status")
    private Integer httpStatus;

    @Column(name = "seo_score", nullable = false)
    private int seoScore;

    @Column(name = "critical_count", nullable = false)
    private int criticalCount;

    @Column(name = "warning_count", nullable = false)
    private int warningCount;

    @Column(name = "passed_count", nullable = false)
    private int passedCount;

    @Column(name = "page_title", length = 512)
    private String pageTitle;

    @Column(name = "report_json", nullable = false, length = 1_000_000)
    private String reportJson;

    @Column(name = "checked_at", nullable = false)
    private Instant checkedAt;

    protected SeoAuditEntity() {
    }

    public SeoAuditEntity(UUID id, String url, String finalUrl, Integer httpStatus, int seoScore,
                          int criticalCount, int warningCount, int passedCount, String pageTitle,
                          String reportJson, Instant checkedAt) {
        this.id = id;
        this.url = url;
        this.finalUrl = finalUrl;
        this.httpStatus = httpStatus;
        this.seoScore = seoScore;
        this.criticalCount = criticalCount;
        this.warningCount = warningCount;
        this.passedCount = passedCount;
        this.pageTitle = pageTitle;
        this.reportJson = reportJson;
        this.checkedAt = checkedAt;
    }

    public UUID getId() {
        return id;
    }

    public String getUrl() {
        return url;
    }

    public String getFinalUrl() {
        return finalUrl;
    }

    public Integer getHttpStatus() {
        return httpStatus;
    }

    public int getSeoScore() {
        return seoScore;
    }

    public int getCriticalCount() {
        return criticalCount;
    }

    public int getWarningCount() {
        return warningCount;
    }

    public int getPassedCount() {
        return passedCount;
    }

    public String getPageTitle() {
        return pageTitle;
    }

    public String getReportJson() {
        return reportJson;
    }

    public Instant getCheckedAt() {
        return checkedAt;
    }
}
