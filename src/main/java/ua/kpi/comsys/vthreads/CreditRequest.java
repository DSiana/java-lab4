package ua.kpi.comsys.vthreads;

import java.math.BigDecimal;

public record CreditRequest(String taxId, BigDecimal requestedAmount, int termMonths) {
    public CreditRequest {
        if (taxId == null || !taxId.matches("[0-9]{10}")) {
            throw new IllegalArgumentException("taxId must contain exactly 10 digits");
        }
        if (requestedAmount == null || requestedAmount.compareTo(new BigDecimal("1000")) < 0
                || requestedAmount.compareTo(new BigDecimal("1000000")) > 0) {
            throw new IllegalArgumentException("Amount must be between 1000 and 1000000 UAH");
        }
        if (termMonths < 1 || termMonths > 120) {
            throw new IllegalArgumentException("termMonths must be between 1 and 120");
        }
    }
}
