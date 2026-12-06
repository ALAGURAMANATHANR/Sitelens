package com.seoanalytics.entity.openseo;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "openseo_backlink_metrics")
public class OpenSeoBacklinkMetricsEntity {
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
    @Column(name = "referring_domains")
    private Integer referringDomains;
    private Long backlinks;
    @Column(name = "referring_pages")
    private Integer referringPages;
    @Column(name = "outbound_domains")
    private Long outboundDomains;
    @Column(name = "toxicity_score")
    private Integer toxicityScore;
    @Column(name = "fetched_at", nullable = false)
    private Instant fetchedAt;

    protected OpenSeoBacklinkMetricsEntity() { }

    public OpenSeoBacklinkMetricsEntity(UUID id, String domain, String provider, String source, String status,
                                        Integer referringDomains, Long backlinks, Integer referringPages,
                                        Long outboundDomains, Integer toxicityScore, Instant fetchedAt) {
        this.id = id;
        this.domain = domain;
        this.provider = provider;
        this.source = source;
        this.status = status;
        this.referringDomains = referringDomains;
        this.backlinks = backlinks;
        this.referringPages = referringPages;
        this.outboundDomains = outboundDomains;
        this.toxicityScore = toxicityScore;
        this.fetchedAt = fetchedAt;
    }

    public UUID getId() { return id; }
    public String getDomain() { return domain; }
    public String getProvider() { return provider; }
    public String getSource() { return source; }
    public String getStatus() { return status; }
    public Integer getReferringDomains() { return referringDomains; }
    public Long getBacklinks() { return backlinks; }
    public Integer getReferringPages() { return referringPages; }
    public Long getOutboundDomains() { return outboundDomains; }
    public Integer getToxicityScore() { return toxicityScore; }
    public Instant getFetchedAt() { return fetchedAt; }
}