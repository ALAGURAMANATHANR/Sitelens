# Feature: Rank checker

**Plain language:** Ask “where does this domain rank for this keyword?” using **measured** Google results (not AI guesses).

## Requirements

Needs `SERP_API_KEY` and/or DataForSEO credentials on the backend.

## Key files

`RankCheckerPage.tsx`, `components/PositionHistoryTable.tsx`, `components/SerpFeatureBadges.tsx`

API: `POST /api/keyword-rank` (+ optional jobs). Background refresh only if `KEYWORD_SCHEDULER_ENABLED=true`.
