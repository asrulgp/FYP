package com.example.s_helper.finance.budget;

import org.junit.Before;
import org.junit.Test;

import java.lang.reflect.Constructor;
import java.time.LocalDate;
import java.util.Collections;

import static org.junit.Assert.*;

public class BudgetRepositoryTest {

    private BudgetRepository repository;

    // Initialize an isolated repository before each test
    @Before
    public void setUp() throws Exception {

        Constructor<BudgetRepository> constructor =
                BudgetRepository.class.getDeclaredConstructor();

        constructor.setAccessible(true);

        repository = constructor.newInstance();
    }

    // Verify scheduled activation and natural budget expiration
    @Test
    public void scheduledBudgetActivatesAndExpiresCorrectly() {

        LocalDate startDate = LocalDate.now().plusDays(1);
        LocalDate endDate = startDate.plusDays(6);

        BudgetPlan budget = BudgetPlan.create(
                50000L,
                Collections.emptyMap(),
                BudgetPlan.BudgetPeriodType.WEEKLY,
                startDate,
                endDate,
                false,
                false
        );

        repository.saveBudget(budget);

        // Verify the initial scheduled status
        assertEquals(1, repository.getScheduledBudgets().size());
        assertTrue(repository.getActiveBudgets().isEmpty());

        // Simulate the budget start date
        repository.processBudgetLifecycle(startDate);

        assertTrue(repository.getScheduledBudgets().isEmpty());
        assertEquals(1, repository.getActiveBudgets().size());

        // Verify the budget remains active on its final day
        repository.processBudgetLifecycle(endDate);

        assertEquals(1, repository.getActiveBudgets().size());
        assertTrue(repository.getArchivedBudgets().isEmpty());

        // Simulate the day after the budget ends
        repository.processBudgetLifecycle(endDate.plusDays(1));

        assertTrue(repository.getActiveBudgets().isEmpty());
        assertEquals(1, repository.getArchivedBudgets().size());

        BudgetPlan archivedBudget =
                repository.getBudgetById(budget.getBudgetId());

        assertEquals(
                BudgetPlan.BudgetArchiveReason.EXPIRED,
                archivedBudget.getArchiveReason()
        );

        assertEquals(endDate, archivedBudget.getActualEndDate());

        // Verify that disabled renewal does not create another cycle
        assertEquals(1, repository.getBudgetCount());
    }

    // Verify automatic renewal and configuration inheritance
    @Test
    public void recurringBudgetInheritsLatestConfiguration() {

        LocalDate startDate = LocalDate.now();
        LocalDate endDate = startDate.plusDays(6);

        BudgetPlan originalBudget = BudgetPlan.create(
                50000L,
                Collections.singletonMap("Food & Drinks", 20000L),
                BudgetPlan.BudgetPeriodType.WEEKLY,
                startDate,
                endDate,
                true,
                true,
                75,
                95
        );

        repository.saveBudget(originalBudget);

        // Update the overall budget before renewal
        repository.updateActiveBudgetOverallLimit(
                originalBudget.getBudgetId(),
                60000L
        );

        // Simulate the beginning of the next budget cycle
        LocalDate renewalDate = endDate.plusDays(1);

        repository.processBudgetLifecycle(renewalDate);

        // Verify lifecycle results
        assertEquals(1, repository.getArchivedBudgets().size());
        assertEquals(1, repository.getActiveBudgets().size());
        assertEquals(2, repository.getBudgetCount());

        BudgetPlan archivedBudget =
                repository.getBudgetById(
                        originalBudget.getBudgetId());

        BudgetPlan renewedBudget =
                repository.getActiveBudgets().get(0);

        // Verify budget identities
        assertNotEquals(
                originalBudget.getBudgetId(),
                renewedBudget.getBudgetId()
        );

        assertEquals(
                originalBudget.getRenewalSeriesId(),
                renewedBudget.getRenewalSeriesId()
        );

        // Verify the renewed period
        assertEquals(
                renewalDate,
                renewedBudget.getStartDate()
        );

        assertEquals(
                renewalDate.plusDays(6),
                renewedBudget.getEndDate()
        );

        assertEquals(
                BudgetPlan.BudgetPeriodType.WEEKLY,
                renewedBudget.getPeriodType()
        );

        // Verify the latest budget configuration
        assertEquals(
                Long.valueOf(60000L),
                renewedBudget.getOverallLimitSen()
        );

        assertEquals(
                Long.valueOf(60000L),
                archivedBudget.getOverallLimitSen()
        );

        assertEquals(
                originalBudget.getCategoryLimitsSen(),
                renewedBudget.getCategoryLimitsSen()
        );

        assertTrue(renewedBudget.isRecurring());
        assertTrue(renewedBudget.isNotificationsEnabled());

        assertEquals(75, renewedBudget.getWarningThreshold());
        assertEquals(95, renewedBudget.getCriticalThreshold());

        // Verify natural expiration of the previous cycle
        assertEquals(
                BudgetPlan.BudgetArchiveReason.EXPIRED,
                archivedBudget.getArchiveReason()
        );

        assertEquals(
                endDate,
                archivedBudget.getActualEndDate()
        );
    }

    // Verify missed renewal cycles and duplicate prevention
    @Test
    public void missedBudgetCyclesAreRecoveredWithoutDuplicates() {

        LocalDate startDate = LocalDate.now();
        LocalDate endDate = startDate.plusDays(6);

        BudgetPlan originalBudget = BudgetPlan.create(
                50000L,
                Collections.emptyMap(),
                BudgetPlan.BudgetPeriodType.WEEKLY,
                startDate,
                endDate,
                true,
                false
        );

        repository.saveBudget(originalBudget);

        // Simulate returning after four complete weekly cycles
        LocalDate returnDate = startDate.plusDays(28);

        repository.processBudgetLifecycle(returnDate);

        // Verify all missed cycles have been recovered
        assertEquals(5, repository.getBudgetCount());
        assertEquals(4, repository.getArchivedBudgets().size());
        assertEquals(1, repository.getActiveBudgets().size());
        assertTrue(repository.getScheduledBudgets().isEmpty());

        // Verify every expected budget period
        for (int cycle = 0; cycle < 5; cycle++) {

            LocalDate expectedStartDate =
                    startDate.plusDays(cycle * 7L);

            LocalDate expectedEndDate =
                    expectedStartDate.plusDays(6);

            int matchingCycles = 0;

            for (BudgetPlan budget : repository.getAllBudgets()) {

                if (!budget.getStartDate().equals(
                        expectedStartDate)) {
                    continue;
                }

                matchingCycles++;

                assertEquals(
                        expectedEndDate,
                        budget.getEndDate()
                );

                assertEquals(
                        originalBudget.getRenewalSeriesId(),
                        budget.getRenewalSeriesId()
                );

                assertEquals(
                        Long.valueOf(50000L),
                        budget.getOverallLimitSen()
                );

                if (cycle < 4) {

                    assertTrue(budget.isArchived());

                    assertEquals(
                            BudgetPlan.BudgetArchiveReason.EXPIRED,
                            budget.getArchiveReason()
                    );

                    assertEquals(
                            expectedEndDate,
                            budget.getActualEndDate()
                    );

                } else {

                    assertTrue(budget.isActive());
                }
            }

            // Each period must contain exactly one budget
            assertEquals(1, matchingCycles);
        }

        String activeBudgetId =
                repository.getActiveBudgets().get(0).getBudgetId();

        // Repeat lifecycle processing for the same date
        repository.processBudgetLifecycle(returnDate);
        repository.processBudgetLifecycle(returnDate);

        // Verify that no duplicate cycles are generated
        assertEquals(5, repository.getBudgetCount());
        assertEquals(4, repository.getArchivedBudgets().size());
        assertEquals(1, repository.getActiveBudgets().size());

        assertEquals(
                activeBudgetId,
                repository.getActiveBudgets().get(0).getBudgetId()
        );
    }

    // Verify scheduled budget priority over automatic renewal
    @Test
    public void scheduledBudgetOverridesConflictingRenewal() {

        LocalDate today = LocalDate.now();

        // Create the original recurring weekly budget
        BudgetPlan recurringBudget = BudgetPlan.create(
                50000L,
                Collections.emptyMap(),
                BudgetPlan.BudgetPeriodType.WEEKLY,
                today,
                today.plusDays(6),
                true,
                false
        );

        repository.saveBudget(recurringBudget);

        // Create a scheduled budget that conflicts with renewal
        BudgetPlan scheduledBudget = BudgetPlan.create(
                30000L,
                Collections.emptyMap(),
                BudgetPlan.BudgetPeriodType.WEEKLY,
                today.plusDays(7),
                today.plusDays(13),
                false,
                false
        );

        // Verify that a renewal conflict is detected
        assertFalse(
                repository.checkBudgetCreation(
                        scheduledBudget
                ).isEmpty()
        );

        // Verify that saving without confirmation is rejected
        boolean confirmationRequired = false;

        try {

            repository.saveBudget(scheduledBudget);

        } catch (IllegalStateException exception) {

            confirmationRequired = true;
        }

        assertTrue(confirmationRequired);
        assertEquals(1, repository.getBudgetCount());

        // Simulate student confirmation of the renewal conflict
        repository.saveBudgetWithConfirmedRenewalConflicts(
                scheduledBudget,
                repository.checkBudgetCreation(scheduledBudget)
        );

        assertEquals(2, repository.getBudgetCount());
        assertEquals(1, repository.getActiveBudgets().size());
        assertEquals(1, repository.getScheduledBudgets().size());

        // Simulate the scheduled budget start date
        repository.processBudgetLifecycle(today.plusDays(7));

        // Verify that the scheduled budget takes priority
        assertEquals(2, repository.getBudgetCount());
        assertEquals(1, repository.getArchivedBudgets().size());
        assertEquals(1, repository.getActiveBudgets().size());
        assertTrue(repository.getScheduledBudgets().isEmpty());

        assertEquals(
                scheduledBudget.getBudgetId(),
                repository.getActiveBudgets().get(0).getBudgetId()
        );

        assertTrue(
                repository.getBudgetById(
                        recurringBudget.getBudgetId()
                ).isArchived()
        );

        // Simulate expiration of the scheduled budget
        repository.processBudgetLifecycle(today.plusDays(14));

        // Verify that the original renewal does not resume
        assertEquals(2, repository.getBudgetCount());
        assertEquals(2, repository.getArchivedBudgets().size());
        assertTrue(repository.getActiveBudgets().isEmpty());
        assertTrue(repository.getScheduledBudgets().isEmpty());
    }
}