package ua.kpi.comsys.vthreads;

import java.util.List;
import java.util.UUID;

final class ScoringSupport {
    private ScoringSupport() {}

    static List<ScoringAgency> validateAgencies(List<ScoringAgency> agencies) {
        if (agencies == null || agencies.size() != 3 || agencies.stream().anyMatch(java.util.Objects::isNull)) {
            throw new IllegalArgumentException("Exactly three non-null agencies are required");
        }
        return List.copyOf(agencies);
    }

    static void validateRequest(CreditRequest request) {
        if (request == null) {
            throw new IllegalArgumentException("request cannot be null");
        }
    }

    static ScoringVerdict verdict(CreditRequest request, List<RiskScore> scores, long start) {
        boolean blacklisted = scores.stream().anyMatch(RiskScore::isBlacklisted);
        int score = blacklisted ? 0 : scores.stream().mapToInt(RiskScore::score).sum() / 3;
        return new ScoringVerdict("TRACE-FIN-" + UUID.randomUUID(), request, score,
                !blacklisted && score >= 650, (System.nanoTime() - start) / 1_000_000);
    }
}
