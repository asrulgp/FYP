package com.example.s_helper.finance.budget;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import com.example.s_helper.finance.core.FinancialDateUtils;

public class BudgetRepository {

    // Shared repository instance for the current application process
    private static final BudgetRepository INSTANCE =
            new BudgetRepository();

    // Store all active, scheduled and archived budget plans
    private final Map<String, BudgetPlan> budgetPlans =
            new LinkedHashMap<>();

    // Store recoverable deleted budget plans
    private final Map<String, BudgetPlan> deletedBudgetPlans =
            new LinkedHashMap<>();

    // Store deletion timestamps for recovery management
    private final Map<String, Long> budgetDeletionTimestamps =
            new LinkedHashMap<>();

    // Store renewal stop rules grouped by blocking budget identity
    private final Map<String, List<BudgetRenewalStopRule>> renewalStopRules =
            new LinkedHashMap<>();

    // Prevent external creation of repository instances
    private BudgetRepository() {
    }

    // Provide access to the shared budget repository
    public static BudgetRepository getInstance() {
        return INSTANCE;
    }

    // Retrieve a budget plan using its unique budget ID
    public BudgetPlan getBudgetById(String budgetId) {

        Objects.requireNonNull(
                budgetId, "Budget ID is required");

        return budgetPlans.get(budgetId);
    }

    // Check whether a budget plan exists
    public boolean containsBudget(String budgetId) {

        Objects.requireNonNull(
                budgetId, "Budget ID is required");

        return budgetPlans.containsKey(budgetId);
    }

    // Retrieve a read-only snapshot of deleted budget plans
    public List<BudgetPlan> getDeletedBudgets() {

        return Collections.unmodifiableList(
                new ArrayList<>(deletedBudgetPlans.values()));
    }

    // Retrieve the deletion timestamp of a budget
    public Long getBudgetDeletionTimestamp(String budgetId) {

        Objects.requireNonNull(
                budgetId, "Budget ID is required");

        return budgetDeletionTimestamps.get(budgetId);
    }

    // Retrieve a read-only snapshot of all budget plans
    public List<BudgetPlan> getAllBudgets() {

        return Collections.unmodifiableList(
                new ArrayList<>(budgetPlans.values()));
    }

    // Retrieve the total number of stored budget plans
    public int getBudgetCount() {
        return budgetPlans.size();
    }

    // Check whether the repository contains any budget plans
    public boolean isEmpty() {
        return budgetPlans.isEmpty();
    }

    // Retrieve budget plans matching the specified status
    private List<BudgetPlan> getBudgetsByStatus(
            BudgetPlan.BudgetStatus status
    ) {

        Objects.requireNonNull(
                status, "Budget status is required");

        List<BudgetPlan> matchingBudgets = new ArrayList<>();

        for (BudgetPlan budgetPlan : budgetPlans.values()) {

            if (budgetPlan.getStatus() == status) {
                matchingBudgets.add(budgetPlan);
            }
        }

        return Collections.unmodifiableList(matchingBudgets);
    }

    // Retrieve all active budget plans
    public List<BudgetPlan> getActiveBudgets() {

        return getBudgetsByStatus(
                BudgetPlan.BudgetStatus.ACTIVE);
    }

    // Retrieve all scheduled budget plans
    public List<BudgetPlan> getScheduledBudgets() {

        return getBudgetsByStatus(
                BudgetPlan.BudgetStatus.SCHEDULED);
    }

    // Retrieve all archived budget plans
    public List<BudgetPlan> getArchivedBudgets() {

        return getBudgetsByStatus(
                BudgetPlan.BudgetStatus.ARCHIVED);
    }

    // Retrieve all budgets that are not archived
    public List<BudgetPlan> getOpenBudgets() {

        List<BudgetPlan> openBudgets = new ArrayList<>();

        for (BudgetPlan budgetPlan : budgetPlans.values()) {

            if (budgetPlan.isOpen()) {
                openBudgets.add(budgetPlan);
            }
        }

        return Collections.unmodifiableList(openBudgets);
    }

    // Generate a stop rule from a confirmed bidirectional renewal conflict
    private BudgetRenewalStopRule createRenewalStopRule(
            BudgetPlan proposedBudget,
            BudgetRenewalConflict conflict
    ) {

        Objects.requireNonNull(
                proposedBudget,
                "Proposed budget is required");

        Objects.requireNonNull(
                conflict,
                "Renewal conflict is required");

        // Retrieve and validate the blocking budget identity
        String blockingBudgetId = Objects.requireNonNull(
                conflict.getBlockingBudgetId(),
                "Blocking budget ID is required");

        String proposedBudgetId = proposedBudget.getBudgetId();

        BudgetPlan blockingBudget;
        BudgetPlan recurringBudget;

        // Direction A: the proposed budget blocks an existing renewal
        if (proposedBudgetId.equals(blockingBudgetId)) {

            blockingBudget = proposedBudget;

            recurringBudget = budgetPlans.get(
                    conflict.getRecurringBudgetId());

            // Direction B: an existing budget blocks the proposed renewal
        } else if (proposedBudgetId.equals(
                conflict.getRecurringBudgetId())) {

            blockingBudget = budgetPlans.get(blockingBudgetId);
            recurringBudget = proposedBudget;

        } else {

            throw new IllegalArgumentException(
                    "The conflict does not involve the proposed budget");
        }

        // Ensure both budgets exist and remain open
        if (blockingBudget == null
                || recurringBudget == null
                || !blockingBudget.isOpen()
                || !recurringBudget.isOpen()) {

            throw new IllegalStateException(
                    "The budgets involved in the conflict are no longer available");
        }

        // Ensure the blocking budget period matches the confirmed conflict
        if (!blockingBudget.getStartDate().equals(
                conflict.getProposedStartDate())
                || !blockingBudget.getEndDate().equals(
                conflict.getProposedEndDate())) {

            throw new IllegalStateException(
                    "The blocking budget period has changed");
        }

        // Revalidate the projected renewal conflict
        BudgetRenewalConflict currentConflict =
                detectRenewalConflict(
                        recurringBudget,
                        blockingBudget.getStartDate(),
                        blockingBudget.getEndDate()
                );

        if (currentConflict == null
                || !currentConflict.getConflictingCycleStartDate().equals(
                conflict.getConflictingCycleStartDate())
                || !currentConflict.getConflictingCycleEndDate().equals(
                conflict.getConflictingCycleEndDate())) {

            throw new IllegalStateException(
                    "The renewal conflict has changed");
        }

        // Generate the confirmed renewal stop rule
        return new BudgetRenewalStopRule(
                recurringBudget.getRenewalSeriesId(),
                blockingBudgetId,
                conflict.getConflictingCycleStartDate(),
                System.currentTimeMillis()
        );
    }

    // Register a confirmed renewal stop rule
    private void registerRenewalStopRule(
            BudgetRenewalStopRule stopRule
    ) {

        Objects.requireNonNull(
                stopRule,
                "Renewal stop rule is required");

        String blockingBudgetId =
                stopRule.getBlockingBudgetId();

        // Ensure the blocking budget exists and remains open
        BudgetPlan blockingBudget =
                budgetPlans.get(blockingBudgetId);

        if (blockingBudget == null
                || !blockingBudget.isOpen()) {

            throw new IllegalStateException(
                    "The blocking budget is no longer available");
        }

        List<BudgetRenewalStopRule> existingRules =
                renewalStopRules.get(blockingBudgetId);

        // Validate existing rules before modifying storage
        if (existingRules != null) {

            for (BudgetRenewalStopRule existingRule : existingRules) {

                if (existingRule.appliesToSeries(
                        stopRule.getRenewalSeriesId())) {

                    throw new IllegalStateException(
                            "A stop rule already exists for this renewal series");
                }
            }

            existingRules.add(stopRule);

        } else {

            // Create a new entry only after validation succeeds
            List<BudgetRenewalStopRule> newRules =
                    new ArrayList<>();

            newRules.add(stopRule);

            renewalStopRules.put(
                    blockingBudgetId,
                    newRules);
        }
    }

    // Retrieve the earliest stop rule for a renewal series
    private BudgetRenewalStopRule findEarliestRenewalStopRule(
            String renewalSeriesId
    ) {

        return findEarliestRenewalStopRule(
                renewalSeriesId, null);
    }

    // Retrieve the earliest stop rule with optional budget exclusion
    private BudgetRenewalStopRule findEarliestRenewalStopRule(
            String renewalSeriesId,
            String excludedBlockingBudgetId
    ) {

        Objects.requireNonNull(
                renewalSeriesId,
                "Renewal series ID is required");

        BudgetRenewalStopRule earliestRule = null;

        for (List<BudgetRenewalStopRule> rules :
                renewalStopRules.values()) {

            for (BudgetRenewalStopRule stopRule : rules) {

                // Exclude rules belonging to the specified blocking budget
                if (excludedBlockingBudgetId != null
                        && excludedBlockingBudgetId.equals(
                        stopRule.getBlockingBudgetId())) {
                    continue;
                }

                if (!stopRule.appliesToSeries(renewalSeriesId)) {
                    continue;
                }

                if (earliestRule == null
                        || stopRule.getBlockedRenewalStartDate().isBefore(
                        earliestRule.getBlockedRenewalStartDate())) {
                    earliestRule = stopRule;
                }
            }
        }

        return earliestRule;
    }

    // Determine whether a proposed budget renewal is blocked
    private boolean isRenewalBlocked(
            String renewalSeriesId,
            LocalDate proposedRenewalStartDate
    ) {

        Objects.requireNonNull(
                proposedRenewalStartDate,
                "Proposed renewal start date is required");

        BudgetRenewalStopRule stopRule =
                findEarliestRenewalStopRule(renewalSeriesId);

        return stopRule != null
                && stopRule.blocksRenewal(
                renewalSeriesId,
                proposedRenewalStartDate);
    }

    // Determine whether a renewal stop rule can be safely released
    private boolean canReleaseRenewalStopRule(
            BudgetRenewalStopRule stopRule,
            String excludedBlockingBudgetId,
            LocalDate today
    ) {

        LocalDate recoveryStartDate =
                stopRule.getBlockedRenewalStartDate();

        // Never automatically resume a renewal that has already stopped
        if (!recoveryStartDate.isAfter(today)) {
            return false;
        }

        BudgetPlan recurringBudget = null;

        // Find the remaining open budget belonging to the renewal series
        for (BudgetPlan budget : getOpenBudgets()) {

            if (!excludedBlockingBudgetId.equals(budget.getBudgetId())
                    && stopRule.appliesToSeries(budget.getRenewalSeriesId())
                    && budget.isRecurring()
                    && !budget.hasPeriodEnded(today)) {

                recurringBudget = budget;
                break;
            }
        }

        // Do not revive an ended or unavailable budget
        if (recurringBudget == null) {
            return false;
        }

        // Identify any remaining renewal stop rule
        BudgetRenewalStopRule remainingRule =
                findEarliestRenewalStopRule(
                        stopRule.getRenewalSeriesId(),
                        excludedBlockingBudgetId);

        // No additional renewal will occur if an earlier stop remains
        if (remainingRule != null
                && !remainingRule.getBlockedRenewalStartDate()
                .isAfter(recoveryStartDate)) {

            return true;
        }

        LocalDate recoveryEndDate = remainingRule == null
                ? LocalDate.MAX
                : remainingRule.getBlockedRenewalStartDate().minusDays(1);

        // Check existing budget periods and potential future renewals
        for (BudgetPlan budget : getOpenBudgets()) {

            if (excludedBlockingBudgetId.equals(budget.getBudgetId())
                    || recurringBudget.getBudgetId()
                    .equals(budget.getBudgetId())) {
                continue;
            }

            if (doDateRangesOverlap(
                    recoveryStartDate,
                    recoveryEndDate,
                    budget.getStartDate(),
                    budget.getEndDate())) {

                return false;
            }

            if (budget.isRecurring()) {

                LocalDate otherRenewalStart =
                        budget.getNextRenewalStartDate();

                BudgetRenewalStopRule otherStopRule =
                        findEarliestRenewalStopRule(
                                budget.getRenewalSeriesId(),
                                excludedBlockingBudgetId);

                LocalDate otherRenewalEnd = otherStopRule == null
                        ? LocalDate.MAX
                        : otherStopRule.getBlockedRenewalStartDate()
                        .minusDays(1);

                if (!otherRenewalEnd.isBefore(otherRenewalStart)
                        && doDateRangesOverlap(
                        recoveryStartDate,
                        recoveryEndDate,
                        otherRenewalStart,
                        otherRenewalEnd)) {

                    return false;
                }
            }
        }

        return true;
    }

    // Remove the stop rule associated with a blocking budget
    private void removeRenewalStopRule(
            String blockingBudgetId
    ) {

        Objects.requireNonNull(
                blockingBudgetId,
                "Blocking budget ID is required");

        renewalStopRules.remove(blockingBudgetId);
    }

    // Remove only a specific stop rule during rollback
    private void removeRegisteredRenewalStopRule(
            BudgetRenewalStopRule stopRule
    ) {

        Objects.requireNonNull(
                stopRule,
                "Renewal stop rule is required");

        String blockingBudgetId =
                stopRule.getBlockingBudgetId();

        List<BudgetRenewalStopRule> existingRules =
                renewalStopRules.get(blockingBudgetId);

        // Nothing needs to be removed
        if (existingRules == null) {
            return;
        }

        // Remove only the exact registered rule
        for (int i = 0; i < existingRules.size(); i++) {

            if (existingRules.get(i) == stopRule) {

                existingRules.remove(i);
                break;
            }
        }

        // Remove the map entry only when no rules remain
        if (existingRules.isEmpty()) {
            renewalStopRules.remove(blockingBudgetId);
        }
    }

    // Register a new budget plan in the repository

    // Register a validated budget plan
    private void registerBudget(
            BudgetPlan budgetPlan
    ) {

        validateNewBudget(budgetPlan);

        budgetPlans.put(
                budgetPlan.getBudgetId(),
                budgetPlan);
    }

    // Check a proposed budget for renewal conflicts in both directions
    public List<BudgetRenewalConflict> checkBudgetCreation(
            BudgetPlan proposedBudget
    ) {

        // Validate the proposed budget
        validateNewBudget(proposedBudget);

        return findBudgetCreationRenewalConflicts(proposedBudget);
    }

    // Reuse renewal conflict detection for validated budget operations
    private List<BudgetRenewalConflict> findBudgetCreationRenewalConflicts(
            BudgetPlan proposedBudget
    ) {

        List<BudgetRenewalConflict> renewalConflicts =
                new ArrayList<>();

        // Check both renewal conflict directions
        for (BudgetPlan existingBudget : getOpenBudgets()) {

            // Direction A:
            // Existing recurring budget versus proposed budget
            BudgetRenewalConflict forwardConflict =
                    detectRenewalConflict(
                            existingBudget,
                            proposedBudget.getStartDate(),
                            proposedBudget.getEndDate()
                    );

            if (forwardConflict != null) {

                renewalConflicts.add(
                        new BudgetRenewalConflict(
                                existingBudget,
                                forwardConflict.getConflictingCycleStartDate(),
                                forwardConflict.getConflictingCycleEndDate(),
                                proposedBudget.getStartDate(),
                                proposedBudget.getEndDate(),
                                proposedBudget.getBudgetId()
                        )
                );
            }

            // Direction B:
            // Proposed recurring budget versus existing budget
            BudgetRenewalConflict reverseConflict =
                    detectRenewalConflict(
                            proposedBudget,
                            existingBudget.getStartDate(),
                            existingBudget.getEndDate()
                    );

            if (reverseConflict != null) {

                renewalConflicts.add(
                        new BudgetRenewalConflict(
                                proposedBudget,
                                reverseConflict.getConflictingCycleStartDate(),
                                reverseConflict.getConflictingCycleEndDate(),
                                existingBudget.getStartDate(),
                                existingBudget.getEndDate(),
                                existingBudget.getBudgetId()
                        )
                );
            }
        }

        // Sort conflicts by their projected renewal start dates
        renewalConflicts.sort((first, second) ->
                first.getConflictingCycleStartDate().compareTo(
                        second.getConflictingCycleStartDate()
                )
        );

        // Return a read-only snapshot
        return Collections.unmodifiableList(renewalConflicts);
    }

    // Save a budget that does not require renewal confirmation
    public void saveBudget(
            BudgetPlan proposedBudget
    ) {

        List<BudgetRenewalConflict> renewalConflicts =
                checkBudgetCreation(proposedBudget);

        // Prevent saving without the required confirmation
        if (!renewalConflicts.isEmpty()) {

            throw new IllegalStateException(
                    "Renewal conflict confirmation is required");
        }

        // Register the validated budget
        registerBudget(proposedBudget);
    }

    // Save a budget after the student confirms its renewal conflicts
    public void saveBudgetWithConfirmedRenewalConflicts(
            BudgetPlan proposedBudget,
            List<BudgetRenewalConflict> confirmedConflicts
    ) {

        Objects.requireNonNull(
                confirmedConflicts,
                "Confirmed renewal conflicts are required");

        // Revalidate the budget and retrieve the latest conflicts
        List<BudgetRenewalConflict> currentConflicts =
                checkBudgetCreation(proposedBudget);

        // Ensure the confirmed conflict list is still valid
        if (currentConflicts.size() != confirmedConflicts.size()) {

            throw new IllegalStateException(
                    "Renewal conflicts have changed. Please review them again");
        }

        // Verify that every current conflict was confirmed
        for (BudgetRenewalConflict currentConflict : currentConflicts) {

            boolean matched = false;

            for (BudgetRenewalConflict confirmedConflict :
                    confirmedConflicts) {

                if (confirmedConflict == null) {
                    continue;
                }

                if (currentConflict.getRecurringBudgetId().equals(
                        confirmedConflict.getRecurringBudgetId())
                        && Objects.equals(
                        currentConflict.getBlockingBudgetId(),
                        confirmedConflict.getBlockingBudgetId())
                        && currentConflict.getConflictingCycleStartDate().equals(
                        confirmedConflict.getConflictingCycleStartDate())
                        && currentConflict.getConflictingCycleEndDate().equals(
                        confirmedConflict.getConflictingCycleEndDate())
                        && currentConflict.getProposedStartDate().equals(
                        confirmedConflict.getProposedStartDate())
                        && currentConflict.getProposedEndDate().equals(
                        confirmedConflict.getProposedEndDate())) {

                    matched = true;
                    break;
                }
            }

            if (!matched) {

                throw new IllegalStateException(
                        "Renewal conflicts have changed. Please review them again");
            }
        }

        // Prepare all stop rules before modifying repository storage
        List<BudgetRenewalStopRule> preparedRules =
                new ArrayList<>();

        for (BudgetRenewalConflict conflict : currentConflicts) {

            preparedRules.add(
                    createRenewalStopRule(proposedBudget, conflict));
        }

        String budgetId = proposedBudget.getBudgetId();

// Track only the stop rules registered by this operation
        List<BudgetRenewalStopRule> registeredRules =
                new ArrayList<>();

        boolean budgetRegistered = false;

        try {

            // Register the validated budget
            registerBudget(proposedBudget);
            budgetRegistered = true;

            // Register all confirmed renewal stop rules
            for (BudgetRenewalStopRule stopRule : preparedRules) {

                registerRenewalStopRule(stopRule);

                registeredRules.add(stopRule);
            }

        } catch (RuntimeException exception) {

            // Roll back only the newly registered stop rules
            for (int i = registeredRules.size() - 1; i >= 0; i--) {

                removeRegisteredRenewalStopRule(
                        registeredRules.get(i));
            }

            // Remove the new budget only if registration succeeded
            if (budgetRegistered) {
                budgetPlans.remove(budgetId);
            }

            // Preserve the original saving exception
            throw exception;
        }
    }

    // Validate a new budget before registration
    private void validateNewBudget(
            BudgetPlan budgetPlan
    ) {

        Objects.requireNonNull(
                budgetPlan,
                "Budget plan is required");

        // New budgets must be active or scheduled
        if (!budgetPlan.isOpen()) {
            throw new IllegalArgumentException(
                    "A new budget must be active or scheduled");
        }

        // Revalidate the budget period against the current date
        LocalDate today = LocalDate.now();

        if (budgetPlan.getEndDate().isBefore(today)) {

            throw new IllegalArgumentException(
                    "The budget period has already expired");
        }

        // Determine the expected status using the current date
        BudgetPlan.BudgetStatus expectedStatus =
                budgetPlan.getStartDate().isAfter(today)
                        ? BudgetPlan.BudgetStatus.SCHEDULED
                        : BudgetPlan.BudgetStatus.ACTIVE;

        // Prevent saving a budget with an outdated status
        if (budgetPlan.getStatus() != expectedStatus) {

            throw new IllegalStateException(
                    "The budget status has changed. Please review the budget again");
        }

        // Prevent duplicate budget identities across all storage
        if (budgetPlans.containsKey(budgetPlan.getBudgetId())
                || deletedBudgetPlans.containsKey(budgetPlan.getBudgetId())
                || budgetDeletionTimestamps.containsKey(budgetPlan.getBudgetId())
                || renewalStopRules.containsKey(budgetPlan.getBudgetId())) {

            throw new IllegalStateException(
                    "A budget with this ID already exists");
        }

        // Prevent overlapping budget periods
        validateBudgetOverlap(budgetPlan, null);

        // Ensure only one budget is active at a time
        validateSingleActiveBudget(budgetPlan, null);
    }

    // Retrieve an active budget that is still editable
    private BudgetPlan requireEditableActiveBudget(String budgetId) {

        BudgetPlan existingBudget = getBudgetById(budgetId);

        if (existingBudget == null || !existingBudget.isActive()) {
            throw new IllegalStateException(
                    "An active budget is required");
        }

        LocalDate today = LocalDate.now();

        if (today.isBefore(existingBudget.getStartDate())
                || existingBudget.hasPeriodEnded(today)) {

            throw new IllegalStateException(
                    "This budget is no longer editable.");
        }

        return existingBudget;
    }

    // Manually end and archive an active budget
    public void endActiveBudget(String budgetId) {

        BudgetPlan activeBudget =
                requireEditableActiveBudget(budgetId);

        LocalDate today = LocalDate.now();

        // Preserve the budget with its actual ending date
        BudgetPlan archivedBudget = activeBudget.archive(
                BudgetPlan.BudgetArchiveReason.ENDED_MANUALLY,
                today,
                today
        );

        // Save the validated archived budget
        updateBudget(archivedBudget);
    }

    // Update the overall limit of an active budget
    public void updateActiveBudgetOverallLimit(
            String budgetId,
            long newOverallLimitSen
    ) {

        BudgetPlan existingBudget =
                requireEditableActiveBudget(budgetId);

        BudgetPlan updatedBudget = existingBudget.withUpdatedLimits(
                newOverallLimitSen,
                existingBudget.getCategoryLimitsSen()
        );

        updateBudget(updatedBudget);
    }

    // Update the category limits of an active budget
    public void updateActiveBudgetCategoryLimits(
            String budgetId,
            Map<String, Long> expectedCategoryLimits,
            Map<String, Long> newCategoryLimits
    ) {

        Objects.requireNonNull(
                expectedCategoryLimits,
                "Original category limits are required");

        Objects.requireNonNull(
                newCategoryLimits,
                "Updated category limits are required");

        BudgetPlan existingBudget =
                requireEditableActiveBudget(budgetId);

        // Prevent overwriting category changes made elsewhere
        if (!existingBudget.getCategoryLimitsSen()
                .equals(expectedCategoryLimits)) {

            throw new IllegalStateException(
                    "Category budgets have changed. Please reopen the editor.");
        }

        // Preserve the overall budget limit
        BudgetPlan updatedBudget = existingBudget.withUpdatedLimits(
                existingBudget.getOverallLimitSen(),
                newCategoryLimits
        );

        // Save only after all model validations succeed
        updateBudget(updatedBudget);
    }

    // Update the limits of a budget that has not started
    public void updateScheduledBudgetLimits(
            String budgetId,
            Long expectedOverallLimitSen,
            Map<String, Long> expectedCategoryLimits,
            Long newOverallLimitSen,
            Map<String, Long> newCategoryLimits
    ) {

        BudgetPlan existingBudget = getBudgetById(budgetId);

        // Ensure the budget exists and is scheduled
        if (existingBudget == null
                || !existingBudget.isScheduled()) {

            throw new IllegalStateException(
                    "A scheduled budget is required.");
        }

        // Prevent editing through an outdated scheduled budget state
        if (!existingBudget.getStartDate().isAfter(LocalDate.now())) {

            throw new IllegalStateException(
                    "This scheduled budget is no longer editable.");
        }

        // Prevent overwriting changes made elsewhere
        if (!Objects.equals(
                existingBudget.getOverallLimitSen(),
                expectedOverallLimitSen)
                || !existingBudget.getCategoryLimitsSen()
                .equals(expectedCategoryLimits)) {

            throw new IllegalStateException(
                    "Budget limits have changed. Please reopen the editor.");
        }

        // Preserve the original budget configuration
        BudgetPlan updatedBudget = existingBudget.withUpdatedLimits(
                newOverallLimitSen,
                newCategoryLimits
        );

        // Save the validated budget
        updateBudget(updatedBudget);
    }

    // Update an existing budget plan in the repository
    private void updateBudget(BudgetPlan updatedBudgetPlan) {

        Objects.requireNonNull(
                updatedBudgetPlan, "Updated budget plan is required");

        String budgetId = updatedBudgetPlan.getBudgetId();

        // Retrieve the existing budget plan
        BudgetPlan existingBudgetPlan = budgetPlans.get(budgetId);

        // Prevent updates to budgets that do not exist
        if (existingBudgetPlan == null) {
            throw new IllegalStateException(
                    "The budget does not exist");
        }

        // Validate the original budget identity and period
        validateBudgetIdentityAndPeriod(
                existingBudgetPlan, updatedBudgetPlan);

        // Validate the budget lifecycle status transition
        validateStatusTransition(
                existingBudgetPlan, updatedBudgetPlan);

        // Prevent conflicts with other open budget plans
        validateBudgetOverlap(
                updatedBudgetPlan, budgetId);

        // Ensure that no other active budget exists
        validateSingleActiveBudget(
                updatedBudgetPlan, budgetId);

        // Replace the existing budget with its updated version
        budgetPlans.put(budgetId, updatedBudgetPlan);
    }

    // Retrieve the earliest expired open budget
    private BudgetPlan findEarliestExpiredOpenBudget(
            Map<String, BudgetPlan> workingPlans,
            LocalDate currentDate
    ) {

        BudgetPlan earliestBudget = null;

        for (BudgetPlan budget : workingPlans.values()) {

            if (!budget.isOpen()
                    || !budget.hasPeriodEnded(currentDate)) {
                continue;
            }

            if (earliestBudget == null
                    || budget.getEndDate().isBefore(
                    earliestBudget.getEndDate())) {

                earliestBudget = budget;
            }
        }

        return earliestBudget;
    }

    // Determine whether an expired archived budget can renew
    private boolean canRenewArchivedBudget(
            BudgetPlan archivedBudget,
            LocalDate currentDate
    ) {

        if (!archivedBudget.isArchived()
                || archivedBudget.getArchiveReason()
                != BudgetPlan.BudgetArchiveReason.EXPIRED
                || !archivedBudget.isRecurring()
                || !archivedBudget.hasPeriodEnded(currentDate)) {

            return false;
        }

        return !isRenewalBlocked(
                archivedBudget.getRenewalSeriesId(),
                archivedBudget.getNextRenewalStartDate());
    }

    // Process budget lifecycle changes for the supplied date
    public void processBudgetLifecycle(LocalDate currentDate) {

        Objects.requireNonNull(
                currentDate, "Current date is required");

        // Prepare a working copy before changing repository storage
        Map<String, BudgetPlan> workingPlans =
                new LinkedHashMap<>(budgetPlans);

        // Process expired budgets in chronological order
        BudgetPlan expiredBudget;

        while ((expiredBudget = findEarliestExpiredOpenBudget(
                workingPlans, currentDate)) != null) {

            // Archive the expired budget
            BudgetPlan archivedBudget = expiredBudget.archive(
                    BudgetPlan.BudgetArchiveReason.EXPIRED,
                    expiredBudget.getEndDate(),
                    currentDate);

            workingPlans.put(
                    archivedBudget.getBudgetId(),
                    archivedBudget);

            // Skip renewal when disabled or blocked
            if (!canRenewArchivedBudget(
                    archivedBudget, currentDate)) {
                continue;
            }

            // Generate the next budget cycle
            BudgetPlan renewedBudget = BudgetPlan.createRenewal(
                    archivedBudget, currentDate);

            String renewedId = renewedBudget.getBudgetId();

            // Prevent duplicate budget identities
            if (workingPlans.containsKey(renewedId)
                    || deletedBudgetPlans.containsKey(renewedId)
                    || budgetDeletionTimestamps.containsKey(renewedId)
                    || renewalStopRules.containsKey(renewedId)) {

                throw new IllegalStateException(
                        "Duplicate renewed budget ID");
            }

            // Prevent overlapping budget periods
            for (BudgetPlan existingBudget : workingPlans.values()) {

                if (doDateRangesOverlap(
                        renewedBudget.getStartDate(),
                        renewedBudget.getEndDate(),
                        existingBudget.getStartDate(),
                        existingBudget.getEffectiveEndDate())) {

                    throw new IllegalStateException(
                            "The renewed budget overlaps with an existing budget");
                }
            }

            // Register the validated renewal in the working copy
            workingPlans.put(renewedId, renewedBudget);
        }

        // Activate scheduled budgets that have reached their start date
        for (Map.Entry<String, BudgetPlan> entry :
                workingPlans.entrySet()) {

            BudgetPlan budget = entry.getValue();

            if (budget.isReadyForActivation(currentDate)) {

                entry.setValue(budget.activate(currentDate));
            }
        }

        // Ensure only one active budget exists
        int activeCount = 0;

        for (BudgetPlan budget : workingPlans.values()) {

            if (budget.isActive()) {
                activeCount++;

                if (activeCount > 1) {

                    throw new IllegalStateException(
                            "Only one active budget is allowed at a time");
                }
            }
        }

        // Commit only after all lifecycle changes pass validation
        budgetPlans.putAll(workingPlans);
    }

    // Move a scheduled budget into recently deleted storage
    public void deleteScheduledBudget(String budgetId) {

        BudgetPlan budget = getBudgetById(budgetId);

        // Ensure the budget exists and has not started
        if (budget == null
                || !budget.isScheduled()
                || !budget.getStartDate().isAfter(LocalDate.now())) {

            throw new IllegalStateException(
                    "Only budgets that have not started can be deleted here.");
        }

        // Prevent duplicate deletion records
        if (deletedBudgetPlans.containsKey(budgetId)
                || budgetDeletionTimestamps.containsKey(budgetId)) {

            throw new IllegalStateException(
                    "This budget already has a deletion record.");
        }

        // Identify renewal stop rules affected by this deletion
        List<BudgetRenewalStopRule> affectedRules =
                renewalStopRules.get(budgetId);

        List<BudgetRenewalStopRule> releasableRules =
                new ArrayList<>();

        LocalDate today = LocalDate.now();

        // Validate all potential renewal recoveries before changing storage
        if (affectedRules != null) {

            for (BudgetRenewalStopRule stopRule : affectedRules) {

                if (canReleaseRenewalStopRule(
                        stopRule, budgetId, today)) {

                    releasableRules.add(stopRule);
                }
            }
        }

        // Preserve the original budget and deletion timestamp
        deletedBudgetPlans.put(budgetId, budget);

        budgetDeletionTimestamps.put(
                budgetId, System.currentTimeMillis());

        // Remove the budget from normal budget management
        removeBudget(budgetId);

        // Release only renewal rules that have passed conflict validation
        for (BudgetRenewalStopRule stopRule : releasableRules) {

            removeRegisteredRenewalStopRule(stopRule);
        }

        // Recheck previously retained rules after another budget is deleted
        for (String blockingBudgetId :
                new ArrayList<>(renewalStopRules.keySet())) {

            // Only reconsider rules belonging to deleted budgets
            if (budgetPlans.containsKey(blockingBudgetId)
                    || budgetId.equals(blockingBudgetId)) {
                continue;
            }

            List<BudgetRenewalStopRule> retainedRules =
                    renewalStopRules.get(blockingBudgetId);

            if (retainedRules == null) {
                continue;
            }

            for (BudgetRenewalStopRule stopRule :
                    new ArrayList<>(retainedRules)) {

                if (canReleaseRenewalStopRule(
                        stopRule, blockingBudgetId, today)) {

                    removeRegisteredRenewalStopRule(stopRule);
                }
            }
        }
    }
    // Restore a deleted scheduled budget after validating its current state
    public BudgetPlan restoreDeletedBudget(
            String budgetId,
            boolean confirmedActiveRestore
    ) {

        Objects.requireNonNull(
                budgetId, "Budget ID is required");

        BudgetPlan deletedBudget = deletedBudgetPlans.get(budgetId);

        Long deletedAt = budgetDeletionTimestamps.get(budgetId);

        // Ensure the deleted budget and timestamp are available
        if (deletedBudget == null || deletedAt == null) {

            throw new IllegalStateException(
                    "The deleted budget is no longer available.");
        }

        // Validate the supported restoration type
        if (!deletedBudget.isScheduled()) {

            throw new IllegalStateException(
                    "This budget cannot be restored here.");
        }

        // Enforce the 30-day recovery period
        long currentTime = System.currentTimeMillis();

        long retentionPeriodMillis =
                30L * 24 * 60 * 60 * 1000;

        if (deletedAt <= 0 || deletedAt > currentTime) {

            throw new IllegalStateException(
                    "Unable to verify the budget deletion date.");
        }

        if (currentTime - deletedAt >= retentionPeriodMillis) {

            throw new IllegalStateException(
                    "The 30-day recovery period has expired.");
        }

        // Prevent overwriting an existing budget
        if (budgetPlans.containsKey(budgetId)) {

            throw new IllegalStateException(
                    "A budget with this ID already exists.");
        }

        LocalDate today = LocalDate.now();

        // Prevent restoring a budget whose period has ended
        if (deletedBudget.getEndDate().isBefore(today)) {

            throw new IllegalStateException(
                    "The original budget period has already ended.");
        }

        BudgetPlan restoredBudget = deletedBudget;

        // Require confirmation before restoring as an active budget
        if (!deletedBudget.getStartDate().isAfter(today)) {

            if (!confirmedActiveRestore) {

                throw new IllegalStateException(
                        "Confirmation is required to restore an active budget.");
            }

            restoredBudget = deletedBudget.activate(today);
        }

        // Prevent overlapping periods or multiple active budgets
        validateBudgetOverlap(restoredBudget, null);
        validateSingleActiveBudget(restoredBudget, null);

        // Prevent unconfirmed automatic renewal conflicts
        if (!findBudgetCreationRenewalConflicts(
                restoredBudget).isEmpty()) {

            throw new IllegalStateException(
                    "This budget conflicts with an automatic renewal.");
        }

        // Restore the validated budget
        budgetPlans.put(budgetId, restoredBudget);

        // Remove the corresponding recently deleted records
        deletedBudgetPlans.remove(budgetId);
        budgetDeletionTimestamps.remove(budgetId);

        return restoredBudget;
    }

    // Remove deleted budgets whose recovery period has expired
    public int purgeExpiredDeletedBudgets() {

        long currentTime = System.currentTimeMillis();

        long retentionPeriodMillis =
                30L * 24 * 60 * 60 * 1000;

        int purgedCount = 0;

        for (String budgetId :
                new ArrayList<>(budgetDeletionTimestamps.keySet())) {

            Long deletedAt = budgetDeletionTimestamps.get(budgetId);

            // Preserve records with missing or invalid timestamps
            if (deletedAt == null
                    || deletedAt <= 0
                    || deletedAt > currentTime) {
                continue;
            }

            // Remove records after the 30-day recovery period
            if (currentTime - deletedAt >= retentionPeriodMillis) {

                deletedBudgetPlans.remove(budgetId);
                budgetDeletionTimestamps.remove(budgetId);

                purgedCount++;
            }
        }

        return purgedCount;
    }

    // Permanently remove a budget plan from the repository
    private void removeBudget(String budgetId) {

        Objects.requireNonNull(
                budgetId, "Budget ID is required");

        // Prevent removal of a budget that does not exist
        if (!budgetPlans.containsKey(budgetId)) {
            throw new IllegalStateException(
                    "The budget does not exist");
        }

        // Remove only the budget record
        budgetPlans.remove(budgetId);
    }

    // Validate budget lifecycle status transitions
    private void validateStatusTransition(
            BudgetPlan existingBudget,
            BudgetPlan updatedBudget
    ) {

        BudgetPlan.BudgetStatus currentStatus =
                existingBudget.getStatus();

        BudgetPlan.BudgetStatus newStatus =
                updatedBudget.getStatus();

        // Archived budgets cannot be modified or reactivated
        if (currentStatus == BudgetPlan.BudgetStatus.ARCHIVED) {
            throw new IllegalStateException(
                    "Archived budgets cannot be modified");
        }

        // Allow updates that preserve the existing status
        if (currentStatus == newStatus) {
            return;
        }

        // Allow scheduled budgets to become active
        if (currentStatus == BudgetPlan.BudgetStatus.SCHEDULED
                && newStatus == BudgetPlan.BudgetStatus.ACTIVE) {
            return;
        }

        // Allow open budgets to be archived
        if (existingBudget.isOpen()
                && newStatus == BudgetPlan.BudgetStatus.ARCHIVED) {

            // Scheduled budgets can only be archived after expiry
            if (existingBudget.isScheduled()
                    && updatedBudget.getArchiveReason()
                    != BudgetPlan.BudgetArchiveReason.EXPIRED) {

                throw new IllegalStateException(
                        "Scheduled budgets can only be archived after expiry");
            }

            return;
        }

        // Reject all unsupported status transitions
        throw new IllegalStateException(
                "Invalid budget status transition: "
                        + currentStatus + " to " + newStatus);
    }

    // Protect the original budget identity and period
    private void validateBudgetIdentityAndPeriod(
            BudgetPlan existingBudget,
            BudgetPlan updatedBudget
    ) {

        // Preserve the original budget ID
        if (!existingBudget.getBudgetId().equals(
                updatedBudget.getBudgetId())) {

            throw new IllegalArgumentException(
                    "The original budget ID cannot be changed");
        }

        // Prevent the original renewal series identity from being changed
        if (!existingBudget.getRenewalSeriesId().equals(
                updatedBudget.getRenewalSeriesId())) {

            throw new IllegalArgumentException(
                    "The original renewal series ID cannot be changed");
        }

        // Preserve the original creation timestamp
        if (existingBudget.getCreatedAt()
                != updatedBudget.getCreatedAt()) {

            throw new IllegalArgumentException(
                    "The original creation timestamp cannot be changed");
        }

        // Preserve the original budget period type
        if (existingBudget.getPeriodType()
                != updatedBudget.getPeriodType()) {

            throw new IllegalArgumentException(
                    "The original budget period type cannot be changed");
        }

        // Preserve the original budget start date
        if (!existingBudget.getStartDate().equals(
                updatedBudget.getStartDate())) {

            throw new IllegalArgumentException(
                    "The original budget start date cannot be changed");
        }

        // Preserve the original budget end date
        if (!existingBudget.getEndDate().equals(
                updatedBudget.getEndDate())) {

            throw new IllegalArgumentException(
                    "The original budget end date cannot be changed");
        }
    }

    // Check whether two inclusive date ranges overlap
    private boolean doDateRangesOverlap(
            LocalDate firstStartDate,
            LocalDate firstEndDate,
            LocalDate secondStartDate,
            LocalDate secondEndDate
    ) {

        Objects.requireNonNull(
                firstStartDate, "First start date is required");

        Objects.requireNonNull(
                firstEndDate, "First end date is required");

        Objects.requireNonNull(
                secondStartDate, "Second start date is required");

        Objects.requireNonNull(
                secondEndDate, "Second end date is required");

        // Ensure both date ranges are valid
        if (firstEndDate.isBefore(firstStartDate)
                || secondEndDate.isBefore(secondStartDate)) {

            throw new IllegalArgumentException(
                    "Invalid budget date range");
        }

        // Detect overlap using inclusive start and end dates
        return FinancialDateUtils.doDateRangesOverlap(
                firstStartDate,
                firstEndDate,
                secondStartDate,
                secondEndDate
        );
    }

    // Retrieve overlapping budgets without excluding any budget
    public List<BudgetPlan> findOverlappingBudgets(
            LocalDate proposedStartDate,
            LocalDate proposedEndDate
    ) {

        return findOverlappingBudgets(
                proposedStartDate,
                proposedEndDate,
                null
        );
    }

    // Retrieve overlapping budgets with optional budget ID exclusion
    public List<BudgetPlan> findOverlappingBudgets(
            LocalDate proposedStartDate,
            LocalDate proposedEndDate,
            String excludedBudgetId
    ) {

        Objects.requireNonNull(
                proposedStartDate, "Proposed start date is required");

        Objects.requireNonNull(
                proposedEndDate, "Proposed end date is required");

        // Validate the proposed budget period
        if (proposedEndDate.isBefore(proposedStartDate)) {
            throw new IllegalArgumentException(
                    "Invalid proposed budget date range");
        }

        List<BudgetPlan> overlappingBudgets = new ArrayList<>();

        // Check all active, scheduled and archived budget plans
        for (BudgetPlan budgetPlan : getAllBudgets()) {

            // Exclude the budget currently being updated
            if (excludedBudgetId != null
                    && excludedBudgetId.equals(
                    budgetPlan.getBudgetId())) {

                continue;
            }

            boolean hasOverlap = doDateRangesOverlap(
                    proposedStartDate,
                    proposedEndDate,
                    budgetPlan.getStartDate(),
                    budgetPlan.getEffectiveEndDate()
            );

            if (hasOverlap) {
                overlappingBudgets.add(budgetPlan);
            }
        }

        // Return a read-only snapshot of conflicting budgets
        return Collections.unmodifiableList(overlappingBudgets);
    }

    // Prevent overlapping open budget periods
    private void validateBudgetOverlap(
            BudgetPlan proposedBudget,
            String excludedBudgetId
    ) {

        Objects.requireNonNull(
                proposedBudget, "Proposed budget is required");

        // Archived budgets do not participate in overlap validation
        if (proposedBudget.isArchived()) {
            return;
        }

        // Retrieve conflicting active and scheduled budgets
        List<BudgetPlan> conflictingBudgets =
                findOverlappingBudgets(
                        proposedBudget.getStartDate(),
                        proposedBudget.getEndDate(),
                        excludedBudgetId
                );

        // Reject the proposed budget if any conflict exists
        if (!conflictingBudgets.isEmpty()) {
            throw new IllegalStateException(
                    "The budget period overlaps with an existing budget");
        }
    }

    // Ensure that only one active budget exists at a time
    private void validateSingleActiveBudget(
            BudgetPlan proposedBudget,
            String excludedBudgetId
    ) {

        Objects.requireNonNull(
                proposedBudget, "Proposed budget is required");

        // Scheduled and archived budgets do not count as active
        if (!proposedBudget.isActive()) {
            return;
        }

        // Check whether another active budget already exists
        for (BudgetPlan activeBudget : getActiveBudgets()) {

            // Exclude the budget currently being updated
            if (excludedBudgetId != null
                    && excludedBudgetId.equals(
                    activeBudget.getBudgetId())) {

                continue;
            }

            // Reject multiple active budget plans
            throw new IllegalStateException(
                    "Only one active budget is allowed at a time");
        }
    }

    // Calculate the projected renewal cycle containing the target date
    private LocalDate calculateProjectedRenewalStartDate(
            BudgetPlan recurringBudget,
            LocalDate targetDate
    ) {

        Objects.requireNonNull(
                recurringBudget, "Recurring budget is required");

        Objects.requireNonNull(
                targetDate, "Target date is required");

        // Only open recurring budgets support future renewal cycles
        if (!recurringBudget.isOpen()
                || !recurringBudget.isRecurring()) {

            throw new IllegalArgumentException(
                    "An open recurring budget is required");
        }

        // Retrieve the first future renewal start date
        LocalDate firstRenewalStartDate =
                recurringBudget.getNextRenewalStartDate();

        // Use the first renewal if the target date is earlier
        if (targetDate.isBefore(firstRenewalStartDate)) {
            return firstRenewalStartDate;
        }

        // Retrieve the original budget period duration
        long periodDurationDays =
                recurringBudget.getPeriodDurationDays();

        // Calculate the number of days from the first renewal
        long daysDifference = ChronoUnit.DAYS.between(
                firstRenewalStartDate,
                targetDate
        );

        // Determine the projected renewal cycle offset
        long cycleOffset =
                daysDifference / periodDurationDays;

        // Calculate the total number of days to advance
        long dayOffset = Math.multiplyExact(
                cycleOffset, periodDurationDays);

        // Return the projected renewal cycle start date
        return firstRenewalStartDate.plusDays(dayOffset);
    }

    // Calculate the inclusive end date of a projected renewal cycle
    private LocalDate calculateProjectedRenewalEndDate(
            BudgetPlan recurringBudget,
            LocalDate targetDate
    ) {

        // Resolve the projected renewal cycle start date
        LocalDate projectedStartDate =
                calculateProjectedRenewalStartDate(
                        recurringBudget,
                        targetDate
                );

        // Preserve the original budget period duration
        long periodDurationDays =
                recurringBudget.getPeriodDurationDays();

        // Calculate the inclusive renewal end date
        return FinancialDateUtils.calculatePeriodEndDate(
                projectedStartDate,
                periodDurationDays
        );
    }

    // Detect a projected renewal conflict for an individual budget
    private BudgetRenewalConflict detectRenewalConflict(
            BudgetPlan recurringBudget,
            LocalDate proposedStartDate,
            LocalDate proposedEndDate
    ) {

        Objects.requireNonNull(
                recurringBudget, "Recurring budget is required");

        Objects.requireNonNull(
                proposedStartDate, "Proposed start date is required");

        Objects.requireNonNull(
                proposedEndDate, "Proposed end date is required");

        // Validate the proposed date range
        if (proposedEndDate.isBefore(proposedStartDate)) {
            throw new IllegalArgumentException(
                    "Invalid proposed budget date range");
        }

        // Ignore budgets that cannot generate future renewals
        if (!recurringBudget.isOpen()
                || !recurringBudget.isRecurring()) {

            return null;
        }

        // Retrieve the first possible renewal date
        LocalDate firstRenewalStartDate =
                recurringBudget.getNextRenewalStartDate();

        // No future renewal can overlap this proposed period
        if (proposedEndDate.isBefore(firstRenewalStartDate)) {
            return null;
        }

        // Calculate the first potentially conflicting renewal cycle
        LocalDate projectedStartDate =
                calculateProjectedRenewalStartDate(
                        recurringBudget,
                        proposedStartDate
                );

        LocalDate projectedEndDate =
                calculateProjectedRenewalEndDate(
                        recurringBudget,
                        proposedStartDate
                );

        // Ignore projected renewals that are already blocked
        if (isRenewalBlocked(
                recurringBudget.getRenewalSeriesId(),
                projectedStartDate)) {

            return null;
        }

        // Confirm that the projected cycle actually overlaps
        boolean hasConflict = doDateRangesOverlap(
                projectedStartDate,
                projectedEndDate,
                proposedStartDate,
                proposedEndDate
        );

        if (!hasConflict) {
            return null;
        }

        // Return the detected renewal conflict information
        return new BudgetRenewalConflict(
                recurringBudget,
                projectedStartDate,
                projectedEndDate,
                proposedStartDate,
                proposedEndDate
        );
    }

    // Retrieve projected renewal conflicts without budget exclusion
    public List<BudgetRenewalConflict> findRenewalConflicts(
            LocalDate proposedStartDate,
            LocalDate proposedEndDate
    ) {

        return findRenewalConflicts(
                proposedStartDate,
                proposedEndDate,
                null
        );
    }

    // Retrieve projected renewal conflicts with optional ID exclusion
    public List<BudgetRenewalConflict> findRenewalConflicts(
            LocalDate proposedStartDate,
            LocalDate proposedEndDate,
            String excludedBudgetId
    ) {

        Objects.requireNonNull(
                proposedStartDate, "Proposed start date is required");

        Objects.requireNonNull(
                proposedEndDate, "Proposed end date is required");

        // Validate the proposed budget period
        if (proposedEndDate.isBefore(proposedStartDate)) {
            throw new IllegalArgumentException(
                    "Invalid proposed budget date range");
        }

        List<BudgetRenewalConflict> renewalConflicts =
                new ArrayList<>();

        // Check all active and scheduled budget plans
        for (BudgetPlan budgetPlan : getOpenBudgets()) {

            // Exclude the budget currently being updated
            if (excludedBudgetId != null
                    && excludedBudgetId.equals(
                    budgetPlan.getBudgetId())) {

                continue;
            }

            // Detect the first projected renewal conflict
            BudgetRenewalConflict conflict =
                    detectRenewalConflict(
                            budgetPlan,
                            proposedStartDate,
                            proposedEndDate
                    );

            if (conflict != null) {
                renewalConflicts.add(conflict);
            }
        }

        // Sort conflicts by their projected renewal start dates
        renewalConflicts.sort((first, second) ->
                first.getConflictingCycleStartDate().compareTo(
                        second.getConflictingCycleStartDate()
                )
        );

        // Return a read-only snapshot of detected conflicts
        return Collections.unmodifiableList(renewalConflicts);
    }

}
