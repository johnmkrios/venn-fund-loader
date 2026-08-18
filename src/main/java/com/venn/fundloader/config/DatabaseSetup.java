package com.venn.fundloader.config;

import jakarta.annotation.PostConstruct;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

@Component
public class DatabaseSetup {
    private final JdbcTemplate jdbc;

    public DatabaseSetup(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @PostConstruct
    void createTables() {
        jdbc.execute("""
                create table if not exists customer_day (
                    customer_id varchar(64) not null,
                    load_date date not null,
                    day_total decimal(19,2) not null,
                    day_load_count integer not null,
                    primary key (customer_id, load_date)
                )
                """);

        jdbc.execute("""
                create table if not exists customer_week (
                    customer_id varchar(64) not null,
                    week_start date not null,
                    week_total decimal(19,2) not null,
                    primary key (customer_id, week_start)
                )
                """);

        jdbc.execute("""
                create table if not exists seen_load (
                    customer_id varchar(64) not null,
                    load_id varchar(64) not null,
                    primary key (customer_id, load_id)
                )
                """);
    }
}
