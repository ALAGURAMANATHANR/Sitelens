package com.seoanalytics.entity.openseo;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "openseo_domain_overview")
public class OpenSeoDomainOverviewEntity {
    @Id
    @Column(nullable = false, updatable = false)
    private UUID id;
    @Column(nullable = false, length = 255)
    private String domain;
    @Column(length = 64)
    private String provider;
    @Column(nullable = false, length = 64)
    private String source;
    @Column(nullable = false, length = 24)
    private String status;
    @Column(name = "authority_score")
    private Integer authorityScore;
    @Column(name = "referring_domains")
    private Integer referringDomains;
    private Long backlinks;
    @Column(name = "referring_pages")
    private Integer referringPages;
    @Column(name = "unavailable_reason", length = 512)
    private String unavailableReason;
    @Column(name = "location_code", nullable = false, length = 16)
    private String locationCode;
    @Column(name = "language_code", nullable = false, length = 16)
    private String languageCode;
    @Column(name = "organic_traffic")
    private Long organicTraffic;
    @Column(name = "organic_keywords")
    private Long organicKeywords;
    @Column(name = "organic_provider", length = 64)
    private String organicProvider;
    @Column(name = "organic_source", nullable = false, length = 64)
    private String organicSource;
    @Column(name = "organic_status", nullable = false, length = 24)
    private String organicStatus;
    @Column(name = "organic_unavailable_reason", length = 512)
    private String organicUnavailableReason;
    @Column(name = "fetched_at", nullable = false)
    private Instant fetchedAt;

    protected OpenSeoDomainOverviewEntity() { }

    public OpenSeoDomainOverviewEntity(UUID id, String domain, String provider, String source, String status,
                                       Integer authorityScore, Integer referringDomains, Long backlinks,
                                       Integer referringPages, String unavailableReason, String locationCode,
                                       String languageCode, Long organicTraffic, Long organicKeywords,
                                       String organicProvider, String organicSource, String organicStatus,
                                       String organicUnavailableReason, Instant fetchedAt) {
        this.id = id;
        this.domain = domain;
        this.provider = provider;
        this.source = source;
        this.status = status;
        this.authorityScore = authorityScore;
        this.referringDomains = referringDomains;
        this.backlinks = backlinks;
        this.referringPages = referringPages;
        this.unavailableReason = unavailableReason;
        this.locationCode = locationCode;
        this.languageCode = languageCode;
        this.organicTraffic = organicTraffic;
        this.organicKeywords = organicKeywords;
        this.organicProvider = organicProvider;
        this.organicSource = organicSource;
        this.organicStatus = organicStatus;
        this.organicUnavailableReason = organicUnavailableReason;
        this.fetchedAt = fetchedAt;
    }

    public UUID getId() { return id; }
    public String getDomain() { return domain; }
    public String getProvider() { return provider; }
    public String getSource() { return source; }
    public String getStatus() { return status; }
    public Integer getAuthorityScore() { return authorityScore; }
    public Integer getReferringDomains() { return referringDomains; }
    public Long getBacklinks() { return backlinks; }
    public Integer getReferringPages() { return referringPages; }
    public String getUnavailableReason() { return unavailableReason; }
    public String getLocationCode() { return locationCode; }
    public String getLanguageCode() { return languageCode; }
    public Long getOrganicTraffic() { return organicTraffic; }
    public Long getOrganicKeywords() { return organicKeywords; }
    public String getOrganicProvider() { return organicProvider; }
    public String getOrganicSource() { return organicSource; }
    public String getOrganicStatus() { return organicStatus; }
    public String getOrganicUnavailableReason() { return organicUnavailableReason; }
    public Instant getFetchedAt() { return fetchedAt; }
}