package com.example.s_helper.finance.budget;

import java.time.LocalDate;
import java.util.Objects;

public final class BudgetRenewalStopRule {

    // Identify the recurring budget series
    private final String renewalSeriesId;

    // Identify the budget responsible for stopping renewal
    private final String blockingBudgetId;

    // First renewal cycle that must not be created
    private final LocalDate blockedRenewalStartDate;

    // Timestamp when the stop rule was created
    private final long createdAt;

    public BudgetRenewalStopRule(
            String renewalSeriesId,
            String blockingBudgetId,
            LocalDate blockedRenewalStartDate,
            long createdAt
    ) {

        this.renewalSeriesId = Objects.requireNonNull(
                renewalSeriesId,
                "Renewal series ID is required");

        this.blockingBudgetId = Objects.requireNonNull(
                blockingBudgetId,
                "Blocking budget ID is required");

        this.blockedRenewalStartDate = Objects.requireNonNull(
                blockedRenewalStartDate,
                "Blocked renewal start date is required");

        // Prevent empty identifiers
        if (renewalSeriesId.trim().isEmpty()) {
            throw new IllegalArgumentException(
                    "Renewal series ID cannot be empty");
        }

        if (blockingBudgetId.trim().isEmpty()) {
            throw new IllegalArgumentException(
                    "Blocking budget ID cannot be empty");
        }

        // Validate the rule creation timestamp
        if (createdAt <= 0) {
            throw new IllegalArgumentException(
                    "Invalid rule creation timestamp");
        }

        this.createdAt = createdAt;
    }

    // Retrieve the recurring budget series ID
    public String getRenewalSeriesId() {
        return renewalSeriesId;
    }

    // Retrieve the budget responsible for stopping renewal
    public String getBlockingBudgetId() {
        return blockingBudgetId;
    }

    // Retrieve the first blocked renewal start date
    public LocalDate getBlockedRenewalStartDate() {
        return blockedRenewalStartDate;
    }

    // Retrieve the stop rule creation timestamp
    public long getCreatedAt() {
        return createdAt;
    }

    // Retrieve the last permitted budget end date
    public LocalDate getLastAllowedBudgetEndDate() {

        return blockedRenewalStartDate.minusDays(1);
    }

    // Check whether this rule applies to the specified renewal series
    public boolean appliesToSeries(String proposedRenewalSeriesId) {

        Objects.requireNonNull(
                proposedRenewalSeriesId,
                "Proposed renewal series ID is required");

        return renewalSeriesId.equals(proposedRenewalSeriesId);
    }

    // Check whether the proposed renewal cycle must be blocked
    public boolean blocksRenewal(
            String proposedRenewalSeriesId,
            LocalDate proposedRenewalStartDate
    ) {

        Objects.requireNonNull(
                proposedRenewalStartDate,
                "Proposed renewal start date is required");

        // Ignore renewal cycles belonging to another series
        if (!appliesToSeries(proposedRenewalSeriesId)) {
            return false;
        }

        // Block renewals starting on or after the stop date
        return !proposedRenewalStartDate.isBefore(
                blockedRenewalStartDate);
    }

}