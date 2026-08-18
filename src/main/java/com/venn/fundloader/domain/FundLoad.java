package com.venn.fundloader.domain;

import java.math.BigDecimal;
import java.time.Instant;

public record FundLoad(
    String id, 
    String customerId, 
    BigDecimal amount, 
    Instant occurredAt) {
}
