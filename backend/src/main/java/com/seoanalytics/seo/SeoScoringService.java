package com.seoanalytics.seo;

import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * Weighted scoring across the audit categories.
 *
 * <p>Semrush-style severity is applied at scoring time: an {@code ERROR} check can remove a
 * category's full weight, a {@code WARNING} removes one third of it, and a {@code NOTICE}
 * never lowers the score. Checks that could not be performed ({@code INFO} /
 * {@code UNAVAILABLE}) are also excluded from the score.</p>
 */
@Component
public class SeoScoringService {

    private static final double ERROR_MULTIPLIER = 3.0;
    private static final double WARNING_MULTIPLIER = 1.0;

    public record CategoryScore(String key, String label, Integer score, int weight,
                                int passed, int warning, int critical, int checks,
                                int notices, int unavailable) {
    }

    public record ScoreSummary(int critical, int warning, int passed, int info, int unavailable, int total,
                               int errors, int notices) {
    }

    public record ScoreResult(int overall, List<CategoryScore> categories, ScoreSummary summary) {
    }

    public ScoreResult score(List<SeoFinding> findings) {
        List<CategoryScore> categories = new ArrayList<>();
        long weightedSum = 0;
        long weightTotal = 0;

        for (SeoCategory category : SeoCategory.values()) {
            List<SeoFinding> categoryFindings = findings.stream()
                    .filter(f -> category.key().equals(f.category()))
                    .toList();
            if (categoryFindings.isEmpty()) {
                continue;
            }

            int scoredWeight = 0;
            double penalty = 0;
            int passed = 0;
            int warning = 0;
            int critical = 0;
            int notices = 0;
            int unavailable = 0;
            for (SeoFinding finding : categoryFindings) {
                switch (finding.severity()) {
                    case PASSED -> {
                        passed++;
                        scoredWeight += finding.weight();
                    }
                    case WARNING -> {
                        warning++;
                        scoredWeight += finding.weight();
                        penalty += finding.weight() * WARNING_MULTIPLIER;
                    }
                    case CRITICAL -> {
                        critical++;
                        scoredWeight += finding.weight();
                        penalty += finding.weight() * ERROR_MULTIPLIER;
                    }
                    case INFO -> notices++;
                    case UNAVAILABLE -> unavailable++;
                }
            }

            Integer score = scoredWeight == 0
                    ? null
                    : (int) Math.round(100.0 * Math.max(0.0, 1.0 - penalty / (scoredWeight * ERROR_MULTIPLIER)));
            categories.add(new CategoryScore(category.key(), category.label(), score, category.weight(),
                    passed, warning, critical, categoryFindings.size(), notices, unavailable));
            if (score != null) {
                weightedSum += (long) score * category.weight();
                weightTotal += category.weight();
            }
        }

        int overall = weightTotal == 0 ? 0 : (int) Math.round((double) weightedSum / weightTotal);
        int criticalCount = count(findings, Severity.CRITICAL);
        int warningCount = count(findings, Severity.WARNING);
        int passedCount = count(findings, Severity.PASSED);
        int infoCount = count(findings, Severity.INFO);
        int unavailableCount = count(findings, Severity.UNAVAILABLE);

        ScoreSummary summary = new ScoreSummary(criticalCount, warningCount, passedCount, infoCount,
                unavailableCount, findings.size(), criticalCount, infoCount);
        return new ScoreResult(overall, List.copyOf(categories), summary);
    }

    private static int count(List<SeoFinding> findings, Severity severity) {
        return (int) findings.stream().filter(f -> f.severity() == severity).count();
    }
}
