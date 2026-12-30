package com.example.s_helper.finance.core;

/**
 * Defines the supported financial activity classifications
 * for the Financial Management module.
 *
 * Each activity type represents a distinct financial purpose.
 */
public enum FinancialActivityType {

    INCOME,
    EXPENSE,
    TRANSFER,
    BORROWING,
    LENDING,
    DEBT_REPAYMENT,
    RECEIVABLE_COLLECTION,
    REFUND,
    BALANCE_ADJUSTMENT,
    OPENING_BALANCE;

    /**
     * Determines whether this activity represents ordinary income.
     */
    public boolean isOrdinaryIncome() {
        return this == INCOME;
    }

    /**
     * Determines whether this activity represents ordinary expense.
     */
    public boolean isOrdinaryExpense() {
        return this == EXPENSE;
    }

    /**
     * Determines whether this activity represents an internal
     * movement of funds between owned accounts.
     */
    public boolean isInternalTransfer() {
        return this == TRANSFER;
    }

    /**
     * Determines whether this activity relates to a debt
     * or receivable obligation.
     */
    public boolean isObligationRelated() {
        return this == BORROWING
                || this == LENDING
                || this == DEBT_REPAYMENT
                || this == RECEIVABLE_COLLECTION;
    }

    /**
     * Determines whether this activity represents an expense refund.
     */
    public boolean isRefund() {
        return this == REFUND;
    }

    /**
     * Determines whether this activity represents a balance adjustment.
     */
    public boolean isBalanceAdjustment() {
        return this == BALANCE_ADJUSTMENT;
    }

    /**
     * Determines whether this activity establishes an opening balance.
     */
    public boolean isOpeningBalance() {
        return this == OPENING_BALANCE;
    }

    /**
     * Determines whether this activity represents an external
     * inflow when an actual movement of funds occurs.
     */
    public boolean isExternalInflow() {
        return this == INCOME
                || this == BORROWING
                || this == RECEIVABLE_COLLECTION
                || this == REFUND;
    }

    /**
     * Determines whether this activity represents an external
     * outflow when an actual movement of funds occurs.
     */
    public boolean isExternalOutflow() {
        return this == EXPENSE
                || this == LENDING
                || this == DEBT_REPAYMENT;
    }

    /**
     * Determines whether this activity contributes to ordinary
     * income calculations.
     */
    public boolean affectsIncome() {
        return isOrdinaryIncome();
    }

    /**
     * Determines whether this activity contributes to net
     * expense calculations.
     *
     * Expenses increase net expenses, while refunds reduce them.
     */
    public boolean affectsNetExpense() {
        return isOrdinaryExpense() || isRefund();
    }

    /**
     * Determines whether this activity affects an outstanding
     * debt obligation.
     */
    public boolean affectsDebt() {
        return this == BORROWING
                || this == DEBT_REPAYMENT;
    }

    /**
     * Determines whether this activity affects an outstanding
     * receivable obligation.
     */
    public boolean affectsReceivable() {
        return this == LENDING
                || this == RECEIVABLE_COLLECTION;
    }
}