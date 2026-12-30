package com.example.s_helper.finance.budget;

import java.time.LocalDate;
import java.util.Map;
import java.util.LinkedHashMap;
import java.util.Collections;
import java.util.Objects;
import java.util.UUID;

import com.example.s_helper.finance.core.FinancialDateUtils;
import com.example.s_helper.finance.core.FinancialValidator;

public class BudgetPlan {

    // Supported budget period types
    public enum BudgetPeriodType {
        WEEKLY,
        MONTHLY,
        CUSTOM
    }

    // Supported budget lifecycle statuses
    public enum BudgetStatus {
        SCHEDULED,
        ACTIVE,
        ARCHIVED
    }

    // Supported reasons for archiving a budget
    public enum BudgetArchiveReason {
        EXPIRED,
        ENDED_MANUALLY,
        PERIOD_CHANGED
    }

    // Default spending alert thresholds
    public static final int DEFAULT_WARNING_THRESHOLD = 80;
    public static final int DEFAULT_CRITICAL_THRESHOLD = 100;

    // Budget identification
    private final String budgetId;
    private final String renewalSeriesId;

    // Budget limits stored in sen
    private final Long overallLimitSen;
    private final Map<String, Long> categoryLimitsSen;

    // Budget period configuration
    private final BudgetPeriodType periodType;
    private final LocalDate startDate;
    private final LocalDate endDate;

    // Budget settings
    private final boolean recurring;
    private final boolean notificationsEnabled;

    // Customised spending alert thresholds
    private final int warningThreshold;
    private final int criticalThreshold;

    // Budget lifecycle information
    private final BudgetStatus status;
    private final long createdAt;
    private final long updatedAt;

    // Budget archive information
    private final BudgetArchiveReason archiveReason;
    private final LocalDate actualEndDate;
    private final Long archivedAt;

    // Initialize a budget plan with validated data
    public BudgetPlan(
            String budgetId,
            Long overallLimitSen,
            Map<String, Long> categoryLimitsSen,
            BudgetPeriodType periodType,
            LocalDate startDate,
            LocalDate endDate,
            boolean recurring,
            boolean notificationsEnabled,
            BudgetStatus status,
            long createdAt,
            long updatedAt
    ) {
        this(
                budgetId,
                overallLimitSen,
                categoryLimitsSen,
                periodType,
                startDate,
                endDate,
                recurring,
                notificationsEnabled,
                status,
                createdAt,
                updatedAt,
                null,
                null,
                null
        );
    }

    // Initialize a budget plan using default alert thresholds
    public BudgetPlan(
            String budgetId,
            Long overallLimitSen,
            Map<String, Long> categoryLimitsSen,
            BudgetPeriodType periodType,
            LocalDate startDate,
            LocalDate endDate,
            boolean recurring,
            boolean notificationsEnabled,
            BudgetStatus status,
            long createdAt,
            long updatedAt,
            BudgetArchiveReason archiveReason,
            LocalDate actualEndDate,
            Long archivedAt
    ) {
        this(
                budgetId,
                overallLimitSen,
                categoryLimitsSen,
                periodType,
                startDate,
                endDate,
                recurring,
                notificationsEnabled,
                status,
                createdAt,
                updatedAt,
                archiveReason,
                actualEndDate,
                archivedAt,
                DEFAULT_WARNING_THRESHOLD,
                DEFAULT_CRITICAL_THRESHOLD
        );
    }

    // Maintain compatibility with existing budget creation calls
    public BudgetPlan(
            String budgetId,
            Long overallLimitSen,
            Map<String, Long> categoryLimitsSen,
            BudgetPeriodType periodType,
            LocalDate startDate,
            LocalDate endDate,
            boolean recurring,
            boolean notificationsEnabled,
            BudgetStatus status,
            long createdAt,
            long updatedAt,
            BudgetArchiveReason archiveReason,
            LocalDate actualEndDate,
            Long archivedAt,
            int warningThreshold,
            int criticalThreshold
    ) {

        this(
                budgetId,
                overallLimitSen,
                categoryLimitsSen,
                periodType,
                startDate,
                endDate,
                recurring,
                notificationsEnabled,
                status,
                createdAt,
                updatedAt,
                archiveReason,
                actualEndDate,
                archivedAt,
                warningThreshold,
                criticalThreshold,
                budgetId
        );
    }

    // Initialize a budget plan with archive information
    public BudgetPlan(
            String budgetId,
            Long overallLimitSen,
            Map<String, Long> categoryLimitsSen,
            BudgetPeriodType periodType,
            LocalDate startDate,
            LocalDate endDate,
            boolean recurring,
            boolean notificationsEnabled,
            BudgetStatus status,
            long createdAt,
            long updatedAt,
            BudgetArchiveReason archiveReason,
            LocalDate actualEndDate,
            Long archivedAt,
            int warningThreshold,
            int criticalThreshold,
            String renewalSeriesId
    ) {
        this.budgetId = Objects.requireNonNull(budgetId);

        // Validate and initialize the renewal series identity
        Objects.requireNonNull(
                renewalSeriesId,
                "Renewal series ID is required");

        if (renewalSeriesId.trim().isEmpty()) {
            throw new IllegalArgumentException(
                    "Renewal series ID cannot be empty");
        }

        this.renewalSeriesId = renewalSeriesId;
        this.periodType = Objects.requireNonNull(periodType);
        this.startDate = Objects.requireNonNull(startDate);
        this.endDate = Objects.requireNonNull(endDate);
        this.status = Objects.requireNonNull(status);

        if (budgetId.trim().isEmpty()) {
            throw new IllegalArgumentException("Budget ID cannot be empty");
        }

        if (endDate.isBefore(startDate)) {
            throw new IllegalArgumentException("Invalid budget date range");
        }

        // Calculate the inclusive budget period duration
        long durationDays =
                FinancialDateUtils.calculateInclusiveDays(
                        startDate, endDate);

        // Validate duration according to the selected period type
        switch (periodType) {

            case WEEKLY:
                if (durationDays != 7L) {
                    throw new IllegalArgumentException(
                            "Weekly budgets must have a duration of 7 days");
                }
                break;

            case MONTHLY:
                if (durationDays != 30L) {
                    throw new IllegalArgumentException(
                            "Monthly budgets must have a duration of 30 days");
                }
                break;

            case CUSTOM:
                if (durationDays < 2L) {
                    throw new IllegalArgumentException(
                            "Custom budgets must have a minimum duration of 2 days");
                }
                break;

            default:
                throw new IllegalArgumentException(
                        "Unsupported budget period type");
        }

        if (overallLimitSen != null) {
            FinancialValidator.validatePositiveAmount(
                    overallLimitSen,
                    "Invalid overall budget limit"
            );
        }

        Map<String, Long> validatedLimits = new LinkedHashMap<>();
        long totalCategoryLimitSen = 0L;

        for (Map.Entry<String, Long> entry :
                Objects.requireNonNull(categoryLimitsSen).entrySet()) {

            String category = entry.getKey();
            Long limit = entry.getValue();

            if (category == null || category.trim().isEmpty()) {
                throw new IllegalArgumentException("Invalid budget category");
            }

            if (limit == null) {
                throw new IllegalArgumentException(
                        "Invalid category budget limit");
            }

            FinancialValidator.validatePositiveAmount(
                    limit,
                    "Invalid category budget limit"
            );

            totalCategoryLimitSen = Math.addExact(
                    totalCategoryLimitSen, limit);

            validatedLimits.put(category, limit);
        }

        if (overallLimitSen == null && validatedLimits.isEmpty()) {
            throw new IllegalArgumentException("At least one budget limit is required");
        }

        if (overallLimitSen != null
                && totalCategoryLimitSen > overallLimitSen) {
            throw new IllegalArgumentException(
                    "Category limits exceed overall budget");
        }

        this.overallLimitSen = overallLimitSen;
        this.categoryLimitsSen =
                Collections.unmodifiableMap(validatedLimits);

        this.recurring = recurring;
        this.notificationsEnabled = notificationsEnabled;

        // Validate spending alert threshold boundaries
        if (warningThreshold < 1 || warningThreshold > 100
                || criticalThreshold < 1 || criticalThreshold > 100) {

            throw new IllegalArgumentException(
                    "Alert thresholds must be between 1% and 100%");
        }

        // Validate the ascending threshold sequence
        if (warningThreshold >= criticalThreshold) {

            throw new IllegalArgumentException(
                    "Warning threshold must be lower than critical threshold");
        }

        // Initialize spending alert thresholds
        this.warningThreshold = warningThreshold;
        this.criticalThreshold = criticalThreshold;

        // Validate lifecycle timestamps
        if (createdAt <= 0L) {
            throw new IllegalArgumentException(
                    "Creation timestamp must be greater than zero");
        }

        if (updatedAt < createdAt) {
            throw new IllegalArgumentException(
                    "Update timestamp cannot precede creation time");
        }

        // Initialize lifecycle timestamps
        this.createdAt = createdAt;
        this.updatedAt = updatedAt;

        // Validate archive information based on budget status
        if (status == BudgetStatus.ACTIVE
                || status == BudgetStatus.SCHEDULED) {

            if (archiveReason != null
                    || actualEndDate != null
                    || archivedAt != null) {

                throw new IllegalArgumentException(
                        "Active and scheduled budgets cannot contain archive information");
            }

        } else if (status == BudgetStatus.ARCHIVED) {

            if (archiveReason == null
                    || actualEndDate == null
                    || archivedAt == null) {
                throw new IllegalArgumentException(
                        "Archived budgets require complete archive information");
            }

            if (!FinancialDateUtils.isDateWithinRange(
                    actualEndDate,
                    startDate,
                    endDate
            )) {
                throw new IllegalArgumentException(
                        "Actual end date must be within the budget period");
            }

            if (archiveReason == BudgetArchiveReason.EXPIRED
                    && !actualEndDate.equals(endDate)) {
                throw new IllegalArgumentException(
                        "Expired budgets must end on the scheduled end date");
            }

            // Validate archive timestamp boundaries
            if (archivedAt < createdAt) {
                throw new IllegalArgumentException(
                        "Archive timestamp cannot precede creation time");
            }

            if (archivedAt > updatedAt) {
                throw new IllegalArgumentException(
                        "Archive timestamp cannot exceed the last update time");
            }
        }

        // Initialize budget archive information
        this.archiveReason = archiveReason;
        this.actualEndDate = actualEndDate;
        this.archivedAt = archivedAt;
    }


    // Create a new budget plan with default alert thresholds
    public static BudgetPlan create(
            Long overallLimitSen,
            Map<String, Long> categoryLimitsSen,
            BudgetPeriodType periodType,
            LocalDate startDate,
            LocalDate endDate,
            boolean recurring,
            boolean notificationsEnabled
    ) {
        return create(
                overallLimitSen,
                categoryLimitsSen,
                periodType,
                startDate,
                endDate,
                recurring,
                notificationsEnabled,
                DEFAULT_WARNING_THRESHOLD,
                DEFAULT_CRITICAL_THRESHOLD
        );
    }

    // Create a new budget plan with customized alert thresholds
    public static BudgetPlan create(
            Long overallLimitSen,
            Map<String, Long> categoryLimitsSen,
            BudgetPeriodType periodType,
            LocalDate startDate,
            LocalDate endDate,
            boolean recurring,
            boolean notificationsEnabled,
            int warningThreshold,
            int criticalThreshold
    ) {

        // Ensure both budget dates are available
        Objects.requireNonNull(startDate, "Start date is required");
        Objects.requireNonNull(endDate, "End date is required");

        // Retrieve the current local date
        LocalDate today = LocalDate.now();

        // Reject an invalid budget date range
        if (endDate.isBefore(startDate)) {
            throw new IllegalArgumentException(
                    "Invalid budget date range");
        }

        // Reject a budget period that has already ended
        if (endDate.isBefore(today)) {
            throw new IllegalArgumentException(
                    "Cannot create an expired budget");
        }

        // Determine the initial budget lifecycle status
        BudgetStatus initialStatus =
                startDate.isAfter(today)
                        ? BudgetStatus.SCHEDULED
                        : BudgetStatus.ACTIVE;

        // Generate lifecycle timestamps
        long currentTime = System.currentTimeMillis();

        // Generate the initial budget and renewal series identity
        String budgetId = UUID.randomUUID().toString();

        return new BudgetPlan(
                budgetId,
                overallLimitSen,
                categoryLimitsSen,
                periodType,
                startDate,
                endDate,
                recurring,
                notificationsEnabled,
                initialStatus,
                currentTime,
                currentTime,
                null,
                null,
                null,
                warningThreshold,
                criticalThreshold,
                budgetId
        );

    }

    // Create the next budget cycle while preserving the renewal series
    static BudgetPlan createRenewal(
            BudgetPlan previousBudget,
            LocalDate currentDate
    ) {

        Objects.requireNonNull(
                previousBudget,
                "Previous budget is required");

        Objects.requireNonNull(
                currentDate,
                "Current date is required");

        // Only expired recurring budgets can generate a renewal
        if (!previousBudget.isArchived()
                || previousBudget.getArchiveReason()
                != BudgetArchiveReason.EXPIRED
                || !previousBudget.isRecurring()
                || !previousBudget.hasPeriodEnded(currentDate)) {

            throw new IllegalStateException(
                    "This budget is not eligible for renewal");
        }

        // Calculate the next budget period
        LocalDate renewalStartDate =
                previousBudget.getNextRenewalStartDate();

        LocalDate renewalEndDate =
                previousBudget.getNextRenewalEndDate();

        // Determine the status of the renewed budget
        BudgetStatus renewalStatus =
                renewalStartDate.isAfter(currentDate)
                        ? BudgetStatus.SCHEDULED
                        : BudgetStatus.ACTIVE;

        // Generate a new identity and lifecycle timestamps
        String newBudgetId = UUID.randomUUID().toString();

        long currentTime = System.currentTimeMillis();

        // Preserve the previous budget configuration and series identity
        return new BudgetPlan(
                newBudgetId,
                previousBudget.getOverallLimitSen(),
                previousBudget.getCategoryLimitsSen(),
                previousBudget.getPeriodType(),
                renewalStartDate,
                renewalEndDate,
                previousBudget.isRecurring(),
                previousBudget.isNotificationsEnabled(),
                renewalStatus,
                currentTime,
                currentTime,
                null,
                null,
                null,
                previousBudget.getWarningThreshold(),
                previousBudget.getCriticalThreshold(),
                previousBudget.getRenewalSeriesId()
        );
    }

    // Return budget identification
    public String getBudgetId() {
        return budgetId;
    }

    // Retrieve the shared identity of the budget renewal series
    public String getRenewalSeriesId() {
        return renewalSeriesId;
    }

    // Return budget limits
    public Long getOverallLimitSen() {
        return overallLimitSen;
    }

    public Map<String, Long> getCategoryLimitsSen() {
        return categoryLimitsSen;
    }

    // Return budget period configuration
    public BudgetPeriodType getPeriodType() {
        return periodType;
    }

    public LocalDate getStartDate() {
        return startDate;
    }

    public LocalDate getEndDate() {
        return endDate;
    }

    // Return budget settings
    public boolean isRecurring() {
        return recurring;
    }

    public boolean isNotificationsEnabled() {
        return notificationsEnabled;
    }

    // Return spending alert thresholds
    public int getWarningThreshold() {
        return warningThreshold;
    }

    public int getCriticalThreshold() {
        return criticalThreshold;
    }

    // Return budget lifecycle information
    public BudgetStatus getStatus() {
        return status;
    }

    public long getCreatedAt() {
        return createdAt;
    }

    public long getUpdatedAt() {
        return updatedAt;
    }

    // Return budget archive information
    public BudgetArchiveReason getArchiveReason() {
        return archiveReason;
    }

    public LocalDate getActualEndDate() {
        return actualEndDate;
    }

    public Long getArchivedAt() {
        return archivedAt;
    }

    // Check whether an overall budget is configured
    public boolean hasOverallBudget() {
        return overallLimitSen != null;
    }

    // Check whether category budgets are configured
    public boolean hasCategoryBudgets() {
        return !categoryLimitsSen.isEmpty();
    }

    // Return the budget limit for a specific category
    public Long getCategoryLimitSen(String category) {
        return categoryLimitsSen.get(category);
    }

    // Calculate the total allocated category budget
    public long getTotalAllocatedSen() {
        long total = 0L;

        for (Long limit : categoryLimitsSen.values()) {
            total = Math.addExact(total, limit);
        }

        return total;
    }

    // Calculate the unallocated overall budget
    public Long getUnallocatedSen() {
        if (!hasOverallBudget()) {
            return null;
        }

        return overallLimitSen - getTotalAllocatedSen();
    }

    // Check whether the budget plan has active status
    public boolean isActive() {
        return status == BudgetStatus.ACTIVE;
    }

    // Check whether the budget plan is scheduled
    public boolean isScheduled() {
        return status == BudgetStatus.SCHEDULED;
    }

    // Check whether the budget plan is archived
    public boolean isArchived() {
        return status == BudgetStatus.ARCHIVED;
    }

    // Check whether the budget plan is still open
    public boolean isOpen() {
        return isActive() || isScheduled();
    }

    // Check whether the budget has reached the end of its period
    public boolean hasPeriodEnded(LocalDate currentDate) {
        Objects.requireNonNull(
                currentDate, "Current date is required");

        return currentDate.isAfter(endDate);
    }

    // Check whether the active budget is eligible for renewal
    public boolean isEligibleForRenewal(LocalDate currentDate) {
        Objects.requireNonNull(
                currentDate, "Current date is required");

        return isActive()
                && recurring
                && hasPeriodEnded(currentDate);
    }

    // Return the inclusive duration of the original budget period
    public long getPeriodDurationDays() {
        return FinancialDateUtils.calculateInclusiveDays(
                startDate, endDate);
    }

    // Calculate the start date of the next renewal period
    public LocalDate getNextRenewalStartDate() {

        if (!recurring) {
            throw new IllegalStateException(
                    "This budget does not support automatic renewal");
        }

        return endDate.plusDays(1);
    }

    // Calculate the end date of the next renewal period
    public LocalDate getNextRenewalEndDate() {

        LocalDate nextStartDate = getNextRenewalStartDate();

        return FinancialDateUtils.calculatePeriodEndDate(
                nextStartDate,
                getPeriodDurationDays()
        );
    }

    // Check whether a scheduled budget is ready for activation
    public boolean isReadyForActivation(LocalDate currentDate) {

        Objects.requireNonNull(
                currentDate, "Current date is required");

        return isScheduled()
                && FinancialDateUtils.isDateWithinRange(
                currentDate,
                startDate,
                endDate
        );
    }

    // Check whether an entire scheduled budget period was missed
    public boolean hasMissedScheduledPeriod(LocalDate currentDate) {

        Objects.requireNonNull(
                currentDate, "Current date is required");

        return isScheduled()
                && hasPeriodEnded(currentDate);
    }

    // Activate a scheduled budget when its period begins
    public BudgetPlan activate(LocalDate currentDate) {

        Objects.requireNonNull(
                currentDate, "Current date is required");

        // Only scheduled budgets can be activated
        if (!isScheduled()) {
            throw new IllegalStateException(
                    "Only scheduled budgets can be activated");
        }

        // Prevent activation before the budget start date
        if (currentDate.isBefore(startDate)) {
            throw new IllegalStateException(
                    "The budget period has not started yet");
        }

        // Prevent activation after the budget end date
        if (currentDate.isAfter(endDate)) {
            throw new IllegalStateException(
                    "The scheduled budget period has already ended");
        }

        // Preserve the original budget configuration
        return new BudgetPlan(
                budgetId,
                overallLimitSen,
                categoryLimitsSen,
                periodType,
                startDate,
                endDate,
                recurring,
                notificationsEnabled,
                BudgetStatus.ACTIVE,
                createdAt,
                System.currentTimeMillis(),
                null,
                null,
                null,
                warningThreshold,
                criticalThreshold,
                renewalSeriesId
        );
    }

    // Return the effective end date for budget calculations
    public LocalDate getEffectiveEndDate() {
        if (status == BudgetStatus.ARCHIVED) {
            return actualEndDate;
        }

        return endDate;
    }

    // Update budget limits while preserving the existing budget identity
    public BudgetPlan withUpdatedLimits(
            Long newOverallLimitSen,
            Map<String, Long> newCategoryLimitsSen
    ) {
        // Prevent archived budgets from being modified
        if (!isOpen()) {
            throw new IllegalStateException(
                    "Archived budgets cannot be modified");
        }

        return new BudgetPlan(
                budgetId,
                newOverallLimitSen,
                newCategoryLimitsSen,
                periodType,
                startDate,
                endDate,
                recurring,
                notificationsEnabled,
                status,
                createdAt,
                System.currentTimeMillis(),
                null,
                null,
                null,
                warningThreshold,
                criticalThreshold,
                renewalSeriesId
        );
    }

    // Archive the budget while preserving its original configuration
    public BudgetPlan archive(
            BudgetArchiveReason reason,
            LocalDate actualEndDate
    ) {
        return archive(reason, actualEndDate, LocalDate.now());
    }

    public BudgetPlan archive(
            BudgetArchiveReason reason,
            LocalDate actualEndDate,
            LocalDate currentDate
    ) {

        // Ensure the archive reason and end date are available
        Objects.requireNonNull(
                reason, "Archive reason is required");

        Objects.requireNonNull(
                actualEndDate, "Actual end date is required");

        // Prevent an archived budget from being archived again
        if (isArchived()) {
            throw new IllegalStateException(
                    "Budget is already archived");
        }

        // Scheduled budgets can only be archived after expiry
        if (isScheduled()
                && reason != BudgetArchiveReason.EXPIRED) {

            throw new IllegalStateException(
                    "Scheduled budgets can only be archived after expiry");
        }

        // Use the supplied date for consistent lifecycle processing
        LocalDate today = Objects.requireNonNull(
                currentDate, "Current date is required");

        // Ensure the actual end date is within the original budget period
        if (!FinancialDateUtils.isDateWithinRange(
                actualEndDate,
                startDate,
                endDate
        )) {

            throw new IllegalArgumentException(
                    "Actual end date must be within the original budget period");
        }

        // Prevent budgets from being archived with a future actual end date
        if (actualEndDate.isAfter(today)) {
            throw new IllegalArgumentException(
                    "Actual end date cannot be in the future");
        }

        // Validate natural budget expiry
        if (reason == BudgetArchiveReason.EXPIRED) {

            if (!hasPeriodEnded(today)) {
                throw new IllegalStateException(
                        "The budget period has not ended yet");
            }

            if (!actualEndDate.equals(endDate)) {
                throw new IllegalArgumentException(
                        "Expired budgets must preserve the original end date");
            }
        }

        long currentTime = System.currentTimeMillis();

        return new BudgetPlan(
                budgetId,
                overallLimitSen,
                categoryLimitsSen,
                periodType,
                startDate,
                endDate,
                recurring,
                notificationsEnabled,
                BudgetStatus.ARCHIVED,
                createdAt,
                currentTime,
                reason,
                actualEndDate,
                currentTime,
                warningThreshold,
                criticalThreshold,
                renewalSeriesId
        );
    }

    // Update spending alert thresholds while preserving budget configuration
    public BudgetPlan withUpdatedThresholds(
            int newWarningThreshold,
            int newCriticalThreshold
    ) {

        // Prevent archived budget thresholds from being modified
        if (isArchived()) {
            throw new IllegalStateException(
                    "Archived budget thresholds cannot be modified");
        }

        // Create an updated budget while preserving existing information
        return new BudgetPlan(
                budgetId,
                overallLimitSen,
                categoryLimitsSen,
                periodType,
                startDate,
                endDate,
                recurring,
                notificationsEnabled,
                status,
                createdAt,
                System.currentTimeMillis(),
                null,
                null,
                null,
                newWarningThreshold,
                newCriticalThreshold,
                renewalSeriesId
        );
    }

    // Update budget settings while preserving the original configuration
    public BudgetPlan withUpdatedSettings(
            boolean newRecurring,
            boolean newNotificationsEnabled
    ) {
        // Prevent archived budget settings from being modified
        if (!isOpen()) {
            throw new IllegalStateException(
                    "Archived budget settings cannot be modified");
        }

        return new BudgetPlan(
                budgetId,
                overallLimitSen,
                categoryLimitsSen,
                periodType,
                startDate,
                endDate,
                newRecurring,
                newNotificationsEnabled,
                status,
                createdAt,
                System.currentTimeMillis(),
                null,
                null,
                null,
                warningThreshold,
                criticalThreshold,
                renewalSeriesId
        );
    }
}