package ua.kpi.comsys.vthreads;

@FunctionalInterface
public interface ScoringAgency {
    RiskScore assess(CreditRequest request) throws InterruptedException;
}
