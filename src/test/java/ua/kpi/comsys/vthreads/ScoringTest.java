package ua.kpi.comsys.vthreads;

import java.math.BigDecimal;
import java.util.List;
import java.util.concurrent.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import static org.junit.jupiter.api.Assertions.*;

@Timeout(5)
class ScoringTest {
    private CreditRequest request() {
        return new CreditRequest("0123456789", new BigDecimal("50000"), 24);
    }

    private List<FinancialScoringEngine> engines(List<ScoringAgency> agencies) {
        return List.of(new ThreadPoolScoringEngine(agencies),
                new CompletableFutureScoringEngine(agencies), new VirtualThreadScoringEngine(agencies));
    }

    private ScoringAgency agency(int score, boolean blacklisted) {
        return request -> new RiskScore("Test", score, blacklisted);
    }

    @Test
    void scoringThresholdRoundingAndBlacklist() throws Exception {
        for (int score : new int[]{649, 650, 850}) {
            for (boolean blacklisted : new boolean[]{false, true}) {
                for (var engine : engines(List.of(agency(score, false), agency(score, blacklisted),
                        agency(score + (score == 850 ? -1 : 1), false)))) {
                    try (var resource = (AutoCloseable) engine) {
                        var verdict = engine.evaluateRequest(request());
                        int expected = blacklisted ? 0 : (score * 3 + (score == 850 ? -1 : 1)) / 3;
                        assertEquals(expected, verdict.finalScore());
                        assertEquals(!blacklisted && expected >= 650, verdict.approved());
                        assertEquals(request(), verdict.request());
                        assertTrue(verdict.traceId().startsWith("TRACE-FIN-"));
                        assertTrue(verdict.processingTimeMs() >= 0);
                        assertThrows(IllegalArgumentException.class, () -> engine.evaluateRequest(null));
                    }
                }
            }
        }
    }

    @Test
    void agenciesRunInParallel() throws Exception {
        for (int mode = 0; mode < 3; mode++) {
            var arrived = new CountDownLatch(3);
            ScoringAgency blocking = request -> {
                arrived.countDown();
                if (!arrived.await(1, TimeUnit.SECONDS)) {
                    throw new IllegalStateException("Calls were not parallel");
                }
                return new RiskScore("Test", 700, false);
            };
            var agencies = List.of(blocking, blocking, blocking);
            FinancialScoringEngine engine = switch (mode) {
                case 0 -> new ThreadPoolScoringEngine(agencies);
                case 1 -> new CompletableFutureScoringEngine(agencies);
                default -> new VirtualThreadScoringEngine(agencies);
            };
            try (var resource = (AutoCloseable) engine) {
                assertTrue(engine.evaluateRequest(request()).approved());
            }
        }
    }

    @Test
    void failuresDoNotApproveCredit() throws Exception {
        ScoringAgency failing = request -> { throw new IllegalStateException("I/O failure"); };
        for (var engine : engines(List.of(failing, agency(850, false), agency(850, false)))) {
            try (var resource = (AutoCloseable) engine) {
                assertThrows(IllegalStateException.class, () -> engine.evaluateRequest(request()));
            }
        }
    }

    @Test
    void validatesBoundaryValues() {
        for (String taxId : new String[]{null, "", "123", "123456789X"}) {
            assertThrows(IllegalArgumentException.class,
                    () -> new CreditRequest(taxId, new BigDecimal("1000"), 1));
        }
        for (BigDecimal amount : new BigDecimal[]{null, new BigDecimal("999.99"), new BigDecimal("1000000.01")}) {
            assertThrows(IllegalArgumentException.class,
                    () -> new CreditRequest("0123456789", amount, 1));
        }
        for (int term : new int[]{0, 121}) {
            assertThrows(IllegalArgumentException.class,
                    () -> new CreditRequest("0123456789", new BigDecimal("1000"), term));
        }
        assertDoesNotThrow(() -> new CreditRequest("0123456789", new BigDecimal("1000"), 1));
        assertDoesNotThrow(() -> new CreditRequest("0123456789", new BigDecimal("1000000"), 120));
    }

    @Test
    void interruptionCancelsAgencyWork() throws Exception {
        for (int mode = 0; mode < 3; mode++) {
            var started = new CountDownLatch(3);
            var interrupted = new CountDownLatch(3);
            ScoringAgency sleeping = request -> {
                started.countDown();
                try {
                    Thread.sleep(60000);
                    return new RiskScore("Test", 700, false);
                } catch (InterruptedException e) {
                    interrupted.countDown();
                    throw e;
                }
            };
            var agencies = List.of(sleeping, sleeping, sleeping);
            FinancialScoringEngine engine = switch (mode) {
                case 0 -> new ThreadPoolScoringEngine(agencies);
                case 1 -> new CompletableFutureScoringEngine(agencies);
                default -> new VirtualThreadScoringEngine(agencies);
            };
            var restored = new java.util.concurrent.atomic.AtomicBoolean();
            Thread client = Thread.ofVirtual().start(() -> {
                try {
                    engine.evaluateRequest(request());
                } catch (IllegalStateException e) {
                    restored.set(Thread.currentThread().isInterrupted());
                }
            });
            try {
                assertTrue(started.await(1, TimeUnit.SECONDS));
                client.interrupt();
                client.join(1000);
                assertFalse(client.isAlive());
                assertTrue(restored.get());
                assertTrue(interrupted.await(1, TimeUnit.SECONDS));
            } finally {
                client.interrupt();
                ((AutoCloseable) engine).close();
            }
        }
    }

    @Test
    void asyncApiAndRealProviderRanges() throws Exception {
        try (var engine = new CompletableFutureScoringEngine(
                List.of(agency(700, false), agency(700, false), agency(700, false)))) {
            assertEquals(700, engine.evaluateAsync(request()).get().finalScore());
        }
        for (var agency : SimulatedAgencies.create()) {
            int score = agency.assess(request()).score();
            assertTrue(score >= 300 && score <= 850);
        }
    }
}
