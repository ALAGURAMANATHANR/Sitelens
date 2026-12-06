package com.seoanalytics.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

/**
 * A point-in-time provider metric snapshot. {@code provider} and {@code metricName} keep
 * every value attributable to the provider that produced it.
 */
@Entity
@Table(name = "domain_metric_snapshot")
public class DomainMetricSnapshotEntity {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "domain", nullable = false, length = 255)
    private String domain;

    @Column(name = "provider", nullable = false, length = 64)
    private String provider;

    @Column(name = "metric_name", nullable = false, length = 64)
    private String metricName;

    @Column(name = "domain_rank")
    private Integer domainRank;

    @Column(name = "referring_domains")
    private Integer referringDomains;

    @Column(name = "backlinks")
    private Long backlinks;

    @Column(name = "referring_pages")
    private Integer referringPages;

    @Column(name = "recorded_at", nullable = false)
    private Instant recordedAt;

    @Column(name = "fetched_at", nullable = false)
    private Instant fetchedAt;

    protected DomainMetricSnapshotEntity() {
    }

    public DomainMetricSnapshotEntity(UUID id, String domain, String provider, String metricName, Integer domainRank,
                                      Integer referringDomains, Long backlinks, Integer referringPages,
                                      Instant recordedAt, Instant fetchedAt) {
        this.id = id;
        this.domain = domain;
        this.provider = provider;
        this.metricName = metricName;
        this.domainRank = domainRank;
        this.referringDomains = referringDomains;
        this.backlinks = backlinks;
        this.referringPages = referringPages;
        this.recordedAt = recordedAt;
        this.fetchedAt = fetchedAt;
    }

    public UUID getId() {
        return id;
    }

    public String getDomain() {
        return domain;
    }

    public String getProvider() {
        return provider;
    }

    public String getMetricName() {
        return metricName;
    }

    public Integer getDomainRank() {
        return domainRank;
    }

    public Integer getReferringDomains() {
        return referringDomains;
    }

    public Long getBacklinks() {
        return backlinks;
    }

    public Integer getReferringPages() {
        return referringPages;
    }

    public Instant getRecordedAt() {
        return recordedAt;
    }

    public Instant getFetchedAt() {
        return fetchedAt;
    }
}
