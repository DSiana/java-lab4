package ua.kpi.comsys.vthreads;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.*;

public final class CompletableFutureScoringEngine implements FinancialScoringEngine, AutoCloseable {
    private final List<ScoringAgency> agencies;
    private final ExecutorService executor = Executors.newFixedThreadPool(100);

    public CompletableFutureScoringEngine() {
        this(SimulatedAgencies.create());
    }

    public CompletableFutureScoringEngine(List<ScoringAgency> agencies) {
        this.agencies = ScoringSupport.validateAgencies(agencies);
    }

    public CompletableFuture<ScoringVerdict> evaluateAsync(CreditRequest request) {
        ScoringSupport.validateRequest(request);
        long start = System.nanoTime();
        List<Future<?>> submitted = new ArrayList<>();
        List<CompletableFuture<RiskScore>> results = new ArrayList<>();
        try {
            for (ScoringAgency agency : agencies) {
                CompletableFuture<RiskScore> result = new CompletableFuture<>();
                results.add(result);
                submitted.add(executor.submit(() -> {
                    try {
                        result.complete(agency.assess(request));
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                        result.completeExceptionally(e);
                    } catch (Exception e) {
                        result.completeExceptionally(e);
                    }
                }));
            }
        } catch (RuntimeException e) {
            submitted.forEach(task -> task.cancel(true));
            throw e;
        }
        CompletableFuture<ScoringVerdict> combined = CompletableFuture
                .allOf(results.toArray(CompletableFuture[]::new))
                .thenApply(ignored -> ScoringSupport.verdict(request,
                        results.stream().map(CompletableFuture::join).toList(), start));
        combined.whenComplete((value, error) -> {
            if (error != null) {
                submitted.forEach(task -> task.cancel(true));
            }
        });
        return combined;
    }

    @Override
    public ScoringVerdict evaluateRequest(CreditRequest request) {
        CompletableFuture<ScoringVerdict> result = evaluateAsync(request);
        try {
            return result.get();
        } catch (InterruptedException e) {
            result.cancel(true);
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Scoring interrupted", e);
        } catch (ExecutionException e) {
            throw new IllegalStateException("Agency failed", e.getCause());
        }
    }

    @Override
    public void close() {
        executor.close();
    }
}
