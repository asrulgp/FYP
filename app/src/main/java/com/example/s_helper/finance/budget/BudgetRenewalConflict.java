package com.example.s_helper.finance.budget;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.Objects;

public final class BudgetRenewalConflict {

    // Recurring budget whose future renewal is affected
    private final BudgetPlan recurringBudget;

    // Identity of the budget that blocks the renewal cycle
    private final String blockingBudgetId;

    // First projected renewal cycle that overlaps the blocking budget
    private final LocalDate conflictingCycleStartDate;
    private final LocalDate conflictingCycleEndDate;

    // Blocking budget period
    private final LocalDate proposedStartDate;
    private final LocalDate proposedEndDate;

    // Maintain compatibility with existing conflict detection calls
    public BudgetRenewalConflict(
            BudgetPlan recurringBudget,
            LocalDate conflictingCycleStartDate,
            LocalDate conflictingCycleEndDate,
            LocalDate proposedStartDate,
            LocalDate proposedEndDate
    ) {
        this(
                recurringBudget,
                conflictingCycleStartDate,
                conflictingCycleEndDate,
                proposedStartDate,
                proposedEndDate,
                null
        );
    }

    // Initialize a renewal conflict with blocking budget identification
    public BudgetRenewalConflict(
            BudgetPlan recurringBudget,
            LocalDate conflictingCycleStartDate,
            LocalDate conflictingCycleEndDate,
            LocalDate proposedStartDate,
            LocalDate proposedEndDate,
            String blockingBudgetId
    ) {

        this.recurringBudget = Objects.requireNonNull(
                recurringBudget, "Recurring budget is required");

        // Validate the blocking budget identity
        if (blockingBudgetId != null) {

            if (blockingBudgetId.trim().isEmpty()) {
                throw new IllegalArgumentException(
                        "Blocking budget ID cannot be empty");
            }

            if (blockingBudgetId.equals(
                    recurringBudget.getBudgetId())) {

                throw new IllegalArgumentException(
                        "A budget cannot block its own renewal");
            }
        }

        // Initialize the blocking budget identity
        this.blockingBudgetId = blockingBudgetId;

        this.conflictingCycleStartDate = Objects.requireNonNull(
                conflictingCycleStartDate,
                "Conflicting cycle start date is required");

        this.conflictingCycleEndDate = Objects.requireNonNull(
                conflictingCycleEndDate,
                "Conflicting cycle end date is required");

        this.proposedStartDate = Objects.requireNonNull(
                proposedStartDate,
                "Proposed start date is required");

        this.proposedEndDate = Objects.requireNonNull(
                proposedEndDate,
                "Proposed end date is required");

        // Only open recurring budgets can generate future renewals
        if (!recurringBudget.isOpen()
                || !recurringBudget.isRecurring()
                || recurringBudget.getPeriodType()
                == BudgetPlan.BudgetPeriodType.CUSTOM) {

            throw new IllegalArgumentException(
                    "An open recurring budget is required");
        }

        // Validate both date ranges
        if (conflictingCycleEndDate.isBefore(
                conflictingCycleStartDate)
                || proposedEndDate.isBefore(proposedStartDate)) {

            throw new IllegalArgumentException(
                    "Invalid renewal conflict date range");
        }

        // Ensure the conflicting cycle is a future renewal
        if (!conflictingCycleStartDate.isAfter(
                recurringBudget.getEndDate())) {

            throw new IllegalArgumentException(
                    "The conflicting cycle must be a future renewal");
        }

        // Ensure that an actual date overlap exists
        if (conflictingCycleEndDate.isBefore(proposedStartDate)
                || proposedEndDate.isBefore(
                conflictingCycleStartDate)) {

            throw new IllegalArgumentException(
                    "The renewal cycle does not overlap the proposed budget");
        }
    }

    // Retrieve the affected recurring budget
    public BudgetPlan getRecurringBudget() {
        return recurringBudget;
    }

    // Retrieve the recurring budget ID
    public String getRecurringBudgetId() {
        return recurringBudget.getBudgetId();
    }

    // Retrieve the budget ID that blocks the renewal
    public String getBlockingBudgetId() {
        return blockingBudgetId;
    }

    // Retrieve the first conflicting renewal cycle start date
    public LocalDate getConflictingCycleStartDate() {
        return conflictingCycleStartDate;
    }

    // Retrieve the first conflicting renewal cycle end date
    public LocalDate getConflictingCycleEndDate() {
        return conflictingCycleEndDate;
    }

    // Retrieve the blocking budget start date
    public LocalDate getProposedStartDate() {
        return proposedStartDate;
    }

    // Retrieve the blocking budget end date
    public LocalDate getProposedEndDate() {
        return proposedEndDate;
    }

    // Retrieve the first overlapping date
    public LocalDate getOverlapStartDate() {

        return conflictingCycleStartDate.isAfter(proposedStartDate)
                ? conflictingCycleStartDate
                : proposedStartDate;
    }

    // Retrieve the last overlapping date
    public LocalDate getOverlapEndDate() {

        return conflictingCycleEndDate.isBefore(proposedEndDate)
                ? conflictingCycleEndDate
                : proposedEndDate;
    }

    // Calculate the number of overlapping days inclusively
    public long getOverlappingDays() {

        return ChronoUnit.DAYS.between(
                getOverlapStartDate(),
                getOverlapEndDate()
        ) + 1;
    }

    // Retrieve the end date of the last permitted budget cycle
    public LocalDate getLastAllowedBudgetEndDate() {

        return conflictingCycleStartDate.minusDays(1);
    }

    // Calculate the projected gap before the blocking budget begins
    public long getBudgetGapDays() {

        return Math.max(
                0L,
                ChronoUnit.DAYS.between(
                        conflictingCycleStartDate,
                        proposedStartDate
                )
        );
    }

    // Check whether a projected budget gap exists
    public boolean hasBudgetGap() {

        return getBudgetGapDays() > 0;
    }

}
