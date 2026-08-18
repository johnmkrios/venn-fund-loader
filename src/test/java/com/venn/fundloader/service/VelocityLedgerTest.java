package com.venn.fundloader.service;

import com.venn.fundloader.domain.FundLoad;
import com.venn.fundloader.domain.LoadDecision;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

import java.math.BigDecimal;
import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@ActiveProfiles("test")
class VelocityLedgerTest {

    @Autowired
    private VelocityLedger ledger;

    @Autowired
    private JdbcTemplate jdbc;

    @BeforeEach
    void clearLedger() {
        jdbc.update("delete from seen_load");
        jdbc.update("delete from customer_day");
        jdbc.update("delete from customer_week");
    }

    @Test
    void whenDailyTotalReachesFiveThousand_ShouldRejectNextLoad() {
        LoadDecision first = ledger.review(
                load("a", "c1", "3000.00", "2024-01-03T10:00:00Z"));

        LoadDecision second = ledger.review(
                load("b", "c1", "2000.00", "2024-01-03T11:00:00Z"));

        LoadDecision third = ledger.review(
                load("c", "c1", "0.01", "2024-01-03T12:00:00Z"));

        assertThat(first.accepted()).isTrue();
        assertThat(second.accepted()).isTrue();
        assertThat(third.accepted()).isFalse();
    }

    @Test
    void whenLoadIsOverDailyLimit_ShouldNotCountTowardDailyLoadLimit() {
        LoadDecision tooLarge = ledger.review(
                load("a", "c2", "5000.01", "2024-01-04T10:00:00Z"));

        LoadDecision first = ledger.review(
                load("b", "c2", "1.00", "2024-01-04T11:00:00Z"));

        LoadDecision second = ledger.review(
                load("c", "c2", "1.00", "2024-01-04T12:00:00Z"));

        LoadDecision third = ledger.review(
                load("d", "c2", "1.00", "2024-01-04T13:00:00Z"));

        LoadDecision fourth = ledger.review(
                load("e", "c2", "1.00", "2024-01-04T14:00:00Z"));

        assertThat(tooLarge.accepted()).isFalse();
        assertThat(first.accepted()).isTrue();
        assertThat(second.accepted()).isTrue();
        assertThat(third.accepted()).isTrue();
        assertThat(fourth.accepted()).isFalse();
    }

    @Test
    void whenWeeklyLimitIsReachedAcrossSeveralDays_ShouldRejectLoadThatExceedsIt() {
        LoadDecision monday = ledger.review(
                load("a", "c5", "4999.00", "2024-01-01T10:00:00Z"));

        LoadDecision tuesday = ledger.review(
                load("b", "c5", "4999.00", "2024-01-02T10:00:00Z"));

        LoadDecision wednesday = ledger.review(
                load("c", "c5", "10002.00", "2024-01-03T10:00:00Z"));

        LoadDecision last = ledger.review(
                load("d", "c5", "1.00", "2024-01-03T11:00:00Z"));

        assertThat(monday.accepted()).isTrue();
        assertThat(tuesday.accepted()).isTrue();
        assertThat(wednesday.accepted()).isFalse();
        assertThat(last.accepted()).isTrue();
    }

    @Test
    void whenSameLoadIdIsUsedByDifferentCustomers_ShouldAcceptBothLoads() {
        LoadDecision firstCustomer = ledger.review(
                load("same", "c6", "10.00", "2024-01-06T10:00:00Z"));

        LoadDecision secondCustomer = ledger.review(
                load("same", "c7", "10.00", "2024-01-06T10:01:00Z"));

        assertThat(firstCustomer.accepted()).isTrue();
        assertThat(secondCustomer.accepted()).isTrue();
    }

    @Test
    void whenLoadCrossesUtcMidnight_ShouldStartWithFreshDailyLimit() {
        LoadDecision first = ledger.review(
                load("a", "c3", "4999.00", "2024-01-05T23:59:59Z"));

        LoadDecision second = ledger.review(
                load("b", "c3", "1.00", "2024-01-06T00:00:00Z"));

        assertThat(first.accepted()).isTrue();
        assertThat(second.accepted()).isTrue();
    }

    @Test
    void whenSameLoadIsSubmittedTwice_ShouldIgnoreTheDuplicate() {
        FundLoad original = load(
                "same",
                "c4",
                "100.00",
                "2024-01-08T09:00:00Z");

        LoadDecision first = ledger.review(original);

        LoadDecision duplicate = ledger.review(
                load("same", "c4", "100.00", "2024-01-08T10:00:00Z"));

        assertThat(first.accepted()).isTrue();
        assertThat(duplicate).isNull();
        assertThat(jdbc.queryForObject(
                "select count(*) from seen_load",
                Integer.class
        )).isEqualTo(1);
    }

    /*
     * Regression tests for the daily and weekly state reset bug.
     *
     * These tests are intentionally kept at the end because they cover
     * the database behavior that is easy to break when changing the
     * "create window if missing" logic.
     */

    @Test
    void whenCustomerAlreadyHasDailyActivity_ShouldKeepThatActivityForNextLoad() {
        LoadDecision first = ledger.review(
                load("first", "c10", "3318.47", "2024-01-01T00:00:00Z"));

        LoadDecision second = ledger.review(
                load("second", "c10", "2253.56", "2024-01-01T11:15:02Z"));

        assertThat(first.accepted()).isTrue();
        assertThat(second.accepted()).isFalse();

        BigDecimal dayTotal = jdbc.queryForObject(
                """
                select day_total
                from customer_day
                where customer_id = ? and load_date = ?
                """,
                BigDecimal.class,
                "c10",
                java.sql.Date.valueOf("2024-01-01")
        );

        assertThat(dayTotal).isEqualByComparingTo("3318.47");
    }

    @Test
    void whenSecondLoadWouldPushDailyTotalOverLimit_ShouldNotResetTheDailyTotal() {
        ledger.review(
                load("first", "c11", "3382.87", "2024-01-01T08:10:56Z"));

        LoadDecision second = ledger.review(
                load("second", "c11", "3643.24", "2024-01-01T15:20:30Z"));

        assertThat(second.accepted()).isFalse();

        BigDecimal dayTotal = jdbc.queryForObject(
                """
                select day_total
                from customer_day
                where customer_id = ? and load_date = ?
                """,
                BigDecimal.class,
                "c11",
                java.sql.Date.valueOf("2024-01-01")
        );

        assertThat(dayTotal).isEqualByComparingTo("3382.87");
    }

    @Test
    void whenCustomerHasWeeklyActivity_ShouldKeepItAcrossDays() {
        LoadDecision first = ledger.review(
                load("first", "c12", "4000.00", "2024-01-01T10:00:00Z"));

        LoadDecision second = ledger.review(
                load("second", "c12", "4000.00", "2024-01-02T10:00:00Z"));

        LoadDecision third = ledger.review(
                load("third", "c12", "4000.00", "2024-01-03T10:00:00Z"));

        LoadDecision fourth = ledger.review(
                load("fourth", "c12", "4000.00", "2024-01-04T10:00:00Z"));

        LoadDecision fifth = ledger.review(
                load("fifth", "c12", "4000.00", "2024-01-05T10:00:00Z"));

        LoadDecision sixth = ledger.review(
                load("sixth", "c12", "0.01", "2024-01-06T10:00:00Z"));

        assertThat(first.accepted()).isTrue();
        assertThat(second.accepted()).isTrue();
        assertThat(third.accepted()).isTrue();
        assertThat(fourth.accepted()).isTrue();
        assertThat(fifth.accepted()).isTrue();
        assertThat(sixth.accepted()).isFalse();
    }

    @Test
    void whenRejectedLoadFollowsAcceptedLoad_ShouldLeaveAcceptedDailyTotalUntouched() {
        ledger.review(
                load("first", "c13", "4000.00", "2024-01-10T10:00:00Z"));

        LoadDecision rejected = ledger.review(
                load("second", "c13", "1500.00", "2024-01-10T11:00:00Z"));

        assertThat(rejected.accepted()).isFalse();

        BigDecimal dayTotal = jdbc.queryForObject(
                """
                select day_total
                from customer_day
                where customer_id = ? and load_date = ?
                """,
                BigDecimal.class,
                "c13",
                java.sql.Date.valueOf("2024-01-10")
        );

        assertThat(dayTotal).isEqualByComparingTo("4000.00");
    }

    private FundLoad load(
            String id,
            String customerId,
            String dollars,
            String time) {

        return new FundLoad(
                id,
                customerId,
                new BigDecimal(dollars),
                Instant.parse(time)
        );
    }
}