package ua.kpi.comsys.vthreads;

import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

public final class SimulatedAgencies {
    private SimulatedAgencies() {}

    public static List<ScoringAgency> create() {
        return List.of(agency("Bureau CreditHistory"), agency("BankInternalScoring"),
                agency("BlacklistRegistry"));
    }

    private static ScoringAgency agency(String name) {
        return request -> {
            Thread.sleep(ThreadLocalRandom.current().nextInt(300, 701));
            // Stable responses make all three implementations evaluate identical applicants.
            int hash = (request.taxId() + name).hashCode();
            return new RiskScore(name, 300 + Math.floorMod(hash, 551),
                    Math.floorMod(hash, 20) == 0);
        };
    }
}
