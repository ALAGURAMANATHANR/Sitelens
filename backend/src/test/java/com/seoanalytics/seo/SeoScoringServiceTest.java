package com.seoanalytics.seo;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class SeoScoringServiceTest {

    private final SeoScoringService scoring = new SeoScoringService();

    private static SeoFinding finding(SeoCategory category, Severity severity, int weight) {
        return new SeoFinding("id-" + category + "-" + severity, category.key(), "label", severity,
                "message", null, null, null, SeoFinding.SOURCE_STATIC_HTML, SeoFinding.REQUIRES_NONE, weight);
    }

    @Test
    void allPassingChecksScoreOneHundred() {
        List<SeoFinding> findings = new ArrayList<>();
        for (SeoCategory category : SeoCategory.values()) {
            findings.add(finding(category, Severity.PASSED, 3));
        }
        SeoScoringService.ScoreResult result = scoring.score(findings);
        assertThat(result.overall()).isEqualTo(100);
        assertThat(result.categories()).hasSize(SeoCategory.values().length);
    }

    @Test
    void allFailingChecksScoreZero() {
        List<SeoFinding> findings = new ArrayList<>();
        for (SeoCategory category : SeoCategory.values()) {
            findings.add(finding(category, Severity.CRITICAL, 3));
        }
        assertThat(scoring.score(findings).overall()).isZero();
    }

    @Test
    void scoreIsWithinRangeAndMonotonic() {
        List<SeoFinding> worse = List.of(
                finding(SeoCategory.TITLES, Severity.CRITICAL, 3),
                finding(SeoCategory.TITLES, Severity.CRITICAL, 3),
                finding(SeoCategory.METADATA, Severity.CRITICAL, 3));
        List<SeoFinding> better = List.of(
                finding(SeoCategory.TITLES, Severity.PASSED, 3),
                finding(SeoCategory.TITLES, Severity.CRITICAL, 3),
                finding(SeoCategory.METADATA, Severity.CRITICAL, 3));

        int worseScore = scoring.score(worse).overall();
        int betterScore = scoring.score(better).overall();
        assertThat(worseScore).isBetween(0, 100);
        assertThat(betterScore).isGreaterThan(worseScore);
    }

    @Test
    void unavailableAndInfoChecksDoNotAffectTheScore() {
        List<SeoFinding> baseline = List.of(
                finding(SeoCategory.PERFORMANCE, Severity.PASSED, 3));
        List<SeoFinding> withUnavailable = List.of(
                finding(SeoCategory.PERFORMANCE, Severity.PASSED, 3),
                finding(SeoCategory.PERFORMANCE, Severity.UNAVAILABLE, 3),
                finding(SeoCategory.PERFORMANCE, Severity.INFO, 3));

        assertThat(scoring.score(baseline).overall()).isEqualTo(100);
        assertThat(scoring.score(withUnavailable).overall()).isEqualTo(100);
        assertThat(scoring.score(withUnavailable).summary().unavailable()).isEqualTo(1);
    }

    @Test
    void errorsPenaliseMoreThanWarningsAndNoticesNeverPenalise() {
        List<SeoFinding> warning = List.of(
                finding(SeoCategory.TITLES, Severity.WARNING, 3),
                finding(SeoCategory.METADATA, Severity.PASSED, 3));
        List<SeoFinding> error = List.of(
                finding(SeoCategory.TITLES, Severity.CRITICAL, 3),
                finding(SeoCategory.METADATA, Severity.PASSED, 3));
        List<SeoFinding> withNotice = List.of(
                finding(SeoCategory.TITLES, Severity.PASSED, 3),
                finding(SeoCategory.METADATA, Severity.PASSED, 3),
                finding(SeoCategory.TITLES, Severity.INFO, 3));

        int warningScore = scoring.score(warning).overall();
        int errorScore = scoring.score(error).overall();
        assertThat(warningScore).isBetween(1, 99);
        assertThat(errorScore).isLessThan(warningScore);
        assertThat(scoring.score(withNotice).overall()).isEqualTo(100);
    }

    @Test
    void emptyFindingsProduceZeroScoreWithoutErrors() {
        SeoScoringService.ScoreResult result = scoring.score(List.of());
        assertThat(result.overall()).isZero();
        assertThat(result.categories()).isEmpty();
    }
}
