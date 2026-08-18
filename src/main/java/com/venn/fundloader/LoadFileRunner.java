package com.venn.fundloader;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.venn.fundloader.domain.FundLoad;
import com.venn.fundloader.domain.LoadDecision;
import com.venn.fundloader.io.LoadLineCodec;
import com.venn.fundloader.service.VelocityLedger;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.nio.file.Files;
import java.nio.file.Path;

@Component
@Profile("!test")
public class LoadFileRunner implements CommandLineRunner {
    private static final Logger log = LoggerFactory.getLogger(LoadFileRunner.class);

    private final LoadLineCodec codec;
    private final VelocityLedger ledger;

    public LoadFileRunner(LoadLineCodec codec, VelocityLedger ledger) {
        this.codec = codec;
        this.ledger = ledger;
    }

    @Override
    public void run(String... args) throws Exception {
        Path input = Path.of(args.length > 0 ? args[0] : "./sample-data/input.txt");
        Path output = Path.of(args.length > 1 ? args[1] : "./sample-data/output.txt");

        if (!Files.exists(input)) {
            throw new IllegalArgumentException("Input file not found: " + input.toAbsolutePath());
        }

        int processed = 0;
        int skipped = 0;

        try (BufferedReader reader = Files.newBufferedReader(input);
             BufferedWriter writer = Files.newBufferedWriter(output)) {
            String line;
            int lineNumber = 0;
            while ((line = reader.readLine()) != null) {
                lineNumber++;
                if (line.isBlank()) {
                    continue;
                }

                try {
                    FundLoad load = codec.read(line);
                    LoadDecision decision = ledger.review(load);
                    if (decision == null) {
                        skipped++;
                        continue;
                    }
                    writer.write(codec.write(decision));
                    writer.newLine();
                    processed++;
                } catch (RuntimeException | JsonProcessingException e) {
                    log.error("Could not process input line {}", lineNumber, e);
                    throw new IllegalArgumentException("Invalid input on line " + lineNumber, e);
                }
            }
        }

        log.info("Load processing completed successfully: {} responses generated, {} duplicate loads skipped", processed, skipped);
    }
}
