package com.seoanalytics.service;

import com.seoanalytics.config.AppProperties;
import com.seoanalytics.entity.KeywordTrackerEntity;
import com.seoanalytics.exception.ApiException;
import com.seoanalytics.exception.ErrorCode;
import com.seoanalytics.repository.KeywordTrackerRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.List;

/**
 * Opt-in local scheduler for stored keyword identities.
 *
 * <p>It checks at most {@code app.scheduler.batch-size} due keywords per tick, ordered by
 * the oldest check first. The default is disabled so a fresh checkout never spends
 * provider quota without explicit configuration. In a multi-node deployment, replace this
 * with a shared queue and a distributed lease; otherwise every node would check every
 * keyword.</p>
 */
@Component
@ConditionalOnProperty(prefix = "app.scheduler", name = "enabled", havingValue = "true")
public class KeywordCheckScheduler {

    private static final Logger log = LoggerFactory.getLogger(KeywordCheckScheduler.class);

    private final KeywordRankService keywordRankService;
    private final KeywordTrackerRepository trackerRepository;
    private final AppProperties properties;

    public KeywordCheckScheduler(KeywordRankService keywordRankService,
                                 KeywordTrackerRepository trackerRepository,
                                 AppProperties properties) {
        this.keywordRankService = keywordRankService;
        this.trackerRepository = trackerRepository;
        this.properties = properties;
    }

    @Scheduled(fixedDelayString = "${app.scheduler.interval-ms:900000}",
            initialDelayString = "${app.scheduler.initial-delay-ms:60000}")
    public void runDueChecks() {
        AppProperties.Scheduler scheduler = properties.scheduler();
        if (scheduler == null || !scheduler.enabled()) {
            return;
        }
        long intervalMs = Math.max(1, scheduler.intervalMs());
        int batchSize = Math.max(1, scheduler.batchSize());
        Instant dueBefore = Instant.now().minusMillis(intervalMs);
        List<KeywordTrackerEntity> trackers = trackerRepository.findAllByOrderByLastCheckedAtAsc();
        int attempted = 0;
        int succeeded = 0;

        for (KeywordTrackerEntity tracker : trackers) {
            if (attempted >= batchSize) {
                break;
            }
            Instant lastCheckedAt = tracker.getLastCheckedAt();
            if (lastCheckedAt != null && lastCheckedAt.isAfter(dueBefore)) {
                continue;
            }
            attempted++;
            try {
                keywordRankService.check(new KeywordRankService.KeywordRankRequestValues(
                        tracker.getKeyword(),
                        tracker.getTargetDomain(),
                        tracker.getLocationCode(),
                        tracker.getLanguageCode(),
                        tracker.getDevice()));
                succeeded++;
            } catch (ApiException failure) {
                log.warn("scheduled keyword check failed keywordKey={} code={}",
                        tracker.getKeywordKey(), failure.code());
                if (failure.code() == ErrorCode.PROVIDER_NOT_CONFIGURED) {
                    // Every remaining keyword would fail the same way; wait for credentials
                    // or the next tick instead of generating a burst of errors.
                    break;
                }
            }
        }

        if (attempted > 0) {
            log.info("scheduled keyword checks completed attempted={} succeeded={} batchSize={}",
                    attempted, succeeded, batchSize);
        }
    }
}
