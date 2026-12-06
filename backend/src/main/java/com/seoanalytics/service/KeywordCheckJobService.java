package com.seoanalytics.service;

import com.seoanalytics.dto.KeywordCheckJobResponse;
import com.seoanalytics.dto.KeywordRankResponse;
import com.seoanalytics.exception.ApiException;
import com.seoanalytics.exception.ErrorCode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.core.task.TaskExecutor;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * In-process job registry for on-demand rank checks.
 *
 * <p>Validation happens before enqueueing, so malformed locations/devices fail with the
 * normal synchronous error envelope. Jobs are retained in memory with a bounded number
 * of completed entries; a production deployment should persist them in the same queue
 * used for scheduled checks.</p>
 */
@Service
public class KeywordCheckJobService {

    private static final Logger log = LoggerFactory.getLogger(KeywordCheckJobService.class);
    private static final int MAX_RETAINED_JOBS = 500;

    private final KeywordRankService keywordRankService;
    private final TaskExecutor executor;
    private final Map<UUID, Job> jobs = new ConcurrentHashMap<>();

    public KeywordCheckJobService(KeywordRankService keywordRankService,
                                  @Qualifier("keywordCheckExecutor") TaskExecutor executor) {
        this.keywordRankService = keywordRankService;
        this.executor = executor;
    }

    /** Validates the request, enqueues it and returns the initial QUEUED view. */
    public KeywordCheckJobResponse submit(KeywordRankService.KeywordRankRequestValues values) {
        KeywordRankService.NormalizedKeyword normalized = keywordRankService.normalize(values);
        Job job = new Job(UUID.randomUUID(), normalized.keywordKey());
        jobs.put(job.id, job);
        evictCompletedJobs();
        KeywordCheckJobResponse queued = job.view();
        try {
            executor.execute(() -> run(job, values));
        } catch (RuntimeException rejected) {
            job.fail(ErrorCode.INTERNAL.name(), "The rank-check queue is full. Retry shortly.", null);
            throw new ApiException(ErrorCode.INTERNAL,
                    "The rank-check queue is full. Retry shortly.", null, rejected);
        }
        return queued;
    }

    public KeywordCheckJobResponse get(UUID jobId) {
        Job job = jobs.get(jobId);
        if (job == null) {
            throw ApiException.notFound("No rank-check job exists with id '" + jobId + "'.");
        }
        return job.view();
    }

    private void run(Job job, KeywordRankService.KeywordRankRequestValues values) {
        job.start();
        try {
            KeywordRankResponse result = keywordRankService.check(values);
            job.succeed(result);
        } catch (ApiException failure) {
            job.fail(failure.code().name(), failure.getMessage(), failure.details());
        } catch (RuntimeException failure) {
            log.error("Keyword check job failed jobId={} keywordKey={}", job.id, job.keywordKey, failure);
            job.fail(ErrorCode.INTERNAL.name(), "The rank check failed unexpectedly.", null);
        }
    }

    private void evictCompletedJobs() {
        if (jobs.size() <= MAX_RETAINED_JOBS) {
            return;
        }
        List<UUID> completed = jobs.entrySet().stream()
                .filter(entry -> entry.getValue().isTerminal())
                .sorted(Comparator.comparing(entry -> entry.getValue().createdAt))
                .map(Map.Entry::getKey)
                .toList();
        for (UUID id : completed) {
            if (jobs.size() <= MAX_RETAINED_JOBS) {
                break;
            }
            jobs.remove(id);
        }
    }

    private static final class Job {
        private final UUID id;
        private final String keywordKey;
        private final Instant createdAt;
        private volatile String status;
        private volatile Instant startedAt;
        private volatile Instant completedAt;
        private volatile KeywordRankResponse result;
        private volatile KeywordCheckJobResponse.JobError error;

        private Job(UUID id, String keywordKey) {
            this.id = id;
            this.keywordKey = keywordKey;
            this.createdAt = Instant.now();
            this.status = "QUEUED";
        }

        private void start() {
            startedAt = Instant.now();
            status = "RUNNING";
        }

        private void succeed(KeywordRankResponse result) {
            this.result = result;
            completedAt = Instant.now();
            status = "SUCCEEDED";
        }

        private void fail(String code, String message, Map<String, Object> details) {
            this.error = new KeywordCheckJobResponse.JobError(code, message, details);
            completedAt = Instant.now();
            status = "FAILED";
        }

        private boolean isTerminal() {
            return "SUCCEEDED".equals(status) || "FAILED".equals(status);
        }

        private KeywordCheckJobResponse view() {
            return new KeywordCheckJobResponse(id, status, keywordKey, createdAt, startedAt,
                    completedAt, result, error);
        }
    }
}
