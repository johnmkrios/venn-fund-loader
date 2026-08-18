package com.venn.fundloader.domain;

public record LoadDecision(
    String id, 
    String customerId, 
    boolean accepted) {
}
