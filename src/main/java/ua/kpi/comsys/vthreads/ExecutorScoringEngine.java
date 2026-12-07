package ua.kpi.comsys.vthreads;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.*;

abstract class ExecutorScoringEngine implements FinancialScoringEngine, AutoCloseable {
    private final List<ScoringAgency> agencies;
    private final ExecutorService executor;

    ExecutorScoringEngine(List<ScoringAgency> agencies, ExecutorService executor) {
        this.agencies = ScoringSupport.validateAgencies(agencies);
        this.executor = executor;
    }

    @Override
    public ScoringVerdict evaluateRequest(CreditRequest request) {
        ScoringSupport.validateRequest(request);
        long start = System.nanoTime();
        List<Future<RiskScore>> tasks = new ArrayList<>();
        try {
            for (ScoringAgency agency : agencies) {
                tasks.add(executor.submit(() -> agency.assess(request)));
            }
            List<RiskScore> scores = new ArrayList<>();
            for (Future<RiskScore> task : tasks) {
                scores.add(task.get());
            }
            return ScoringSupport.verdict(request, scores, start);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Scoring interrupted", e);
        } catch (ExecutionException e) {
            throw new IllegalStateException("Agency failed", e.getCause());
        } finally {
            tasks.forEach(task -> task.cancel(true));
        }
    }

    @Override
    public void close() {
        executor.close();
    }
}
