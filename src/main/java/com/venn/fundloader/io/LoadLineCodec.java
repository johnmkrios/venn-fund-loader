package com.venn.fundloader.io;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.venn.fundloader.domain.FundLoad;
import com.venn.fundloader.domain.LoadDecision;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.Instant;

@Component
public class LoadLineCodec {
    private final ObjectMapper mapper;

    public LoadLineCodec(ObjectMapper mapper) {
        this.mapper = mapper;
    }

    public FundLoad read(String line) throws JsonProcessingException {
        ObjectNode node = (ObjectNode) mapper.readTree(line);
        return new FundLoad(
                node.path("id").asText(),
                node.path("customer_id").asText(),
                parseAmount(node.path("load_amount").asText()),
                Instant.parse(node.path("time").asText()));
    }

    public String write(LoadDecision decision) throws JsonProcessingException {
        ObjectNode node = mapper.createObjectNode();
        node.put("id", decision.id());
        node.put("customer_id", decision.customerId());
        node.put("accepted", decision.accepted());
        return mapper.writeValueAsString(node);
    }

    private BigDecimal parseAmount(String value) {
        if (value == null || value.length() < 2 || value.charAt(0) != '$') {
            throw new IllegalArgumentException("Invalid load amount: " + value);
        }
        return new BigDecimal(value.substring(1));
    }
}
