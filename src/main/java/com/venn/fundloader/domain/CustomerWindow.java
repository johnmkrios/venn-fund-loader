package com.venn.fundloader.domain;

import java.math.BigDecimal;
import java.time.LocalDate;

public record CustomerWindow(
        String customerId,
        LocalDate load_date,
        LocalDate weekStart,
        BigDecimal dayTotal,
        BigDecimal weekTotal,
        int dayLoadCount) {
}
