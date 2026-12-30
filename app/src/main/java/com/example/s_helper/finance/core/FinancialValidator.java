package com.example.s_helper.finance.core;

import java.time.LocalDate;

/**
 * Provides shared financial validation operations for the
 * Financial Management module.
 *
 * Validation rules are applied according to the financial
 * context without directly modifying financial records.
 */
public final class FinancialValidator {

    private FinancialValidator() {
        // Prevent instantiation of this utility class.
    }

    /**
     * Validates that a required text value is not null or blank.
     *
     * @param value text value to validate
     * @param fieldName descriptive name of the required field
     * @throws IllegalArgumentException if the value is missing
     */
    public static void validateRequiredText(
            String value,
            String fieldName
    ) {
        if (value == null || value.trim().isEmpty()) {
            throw new IllegalArgumentException(
                    fieldName + " is required."
            );
        }
    }

    /**
     * Validates that a monetary amount is strictly positive.
     *
     * @param amountSen monetary amount in sen
     * @throws IllegalArgumentException if the amount is zero or negative
     */
    public static void validatePositiveAmount(long amountSen) {
        validatePositiveAmount(
                amountSen,
                "Amount must be greater than zero."
        );
    }

    /**
     * Validates a positive monetary amount using a
     * context-specific error message.
     *
     * @param amountSen monetary amount in sen
     * @param errorMessage message for an invalid amount
     * @throws IllegalArgumentException if the amount is zero or negative
     */
    public static void validatePositiveAmount(
            long amountSen,
            String errorMessage
    ) {
        if (amountSen <= 0) {
            throw new IllegalArgumentException(errorMessage);
        }
    }

    /**
     * Validates that a monetary amount is zero or positive.
     *
     * @param amountSen monetary amount in sen
     * @throws IllegalArgumentException if the amount is negative
     */
    public static void validateNonNegativeAmount(long amountSen) {
        validateNonNegativeAmount(
                amountSen,
                "Amount cannot be negative."
        );
    }

    /**
     * Validates a non-negative monetary amount using a
     * context-specific error message.
     *
     * @param amountSen monetary amount in sen
     * @param errorMessage message for an invalid amount
     * @throws IllegalArgumentException if the amount is negative
     */
    public static void validateNonNegativeAmount(
            long amountSen,
            String errorMessage
    ) {
        if (amountSen < 0) {
            throw new IllegalArgumentException(errorMessage);
        }
    }

    /**
     * Validates that a signed monetary amount is not zero.
     *
     * @param amountSen signed monetary amount in sen
     * @throws IllegalArgumentException if the amount is zero
     */
    public static void validateNonZeroAmount(long amountSen) {
        if (amountSen == 0) {
            throw new IllegalArgumentException(
                    "Amount cannot be zero."
            );
        }
    }

    /**
     * Validates that a financial activity type is provided.
     *
     * @param activityType financial activity type
     * @throws IllegalArgumentException if the activity type is missing
     */
    public static void validateActivityType(
            FinancialActivityType activityType
    ) {
        if (activityType == null) {
            throw new IllegalArgumentException(
                    "Financial activity type is required."
            );
        }
    }

    /**
     * Validates a monetary amount according to its financial activity.
     *
     * Opening balance validation requires a separate account-specific
     * business rule.
     *
     * @param activityType financial activity type
     * @param amountSen monetary amount in sen
     * @throws IllegalArgumentException if the input is invalid
     */
    public static void validateActivityAmount(
            FinancialActivityType activityType,
            long amountSen
    ) {
        validateActivityType(activityType);

        switch (activityType) {
            case INCOME:
            case EXPENSE:
            case TRANSFER:
            case BORROWING:
            case LENDING:
            case DEBT_REPAYMENT:
            case RECEIVABLE_COLLECTION:
            case REFUND:
                validatePositiveAmount(amountSen);
                break;

            case BALANCE_ADJUSTMENT:
                validateNonZeroAmount(amountSen);
                break;

            case OPENING_BALANCE:
                throw new IllegalArgumentException(
                        "Opening balance requires account-specific validation."
                );

            default:
                throw new IllegalArgumentException(
                        "Unsupported financial activity type."
                );
        }
    }

    /**
     * Validates that a required account reference is provided.
     *
     * @param accountId identifier of the account
     * @throws IllegalArgumentException if the reference is missing
     */
    public static void validateAccountReference(String accountId) {
        validateRequiredText(accountId, "Account");
    }

    /**
     * Validates the required account references for an internal transfer.
     *
     * @param sourceAccountId identifier of the source account
     * @param destinationAccountId identifier of the destination account
     * @throws IllegalArgumentException if either reference is missing
     *         or both references identify the same account
     */
    public static void validateTransferAccounts(
            String sourceAccountId,
            String destinationAccountId
    ) {
        validateRequiredText(sourceAccountId, "Source account");
        validateRequiredText(destinationAccountId, "Destination account");

        if (sourceAccountId.equals(destinationAccountId)) {
            throw new IllegalArgumentException(
                    "Source and destination accounts must be different."
            );
        }
    }

    /**
     * Validates the basic inputs required for an internal transfer.
     *
     * This validation does not verify account existence, ownership,
     * account status, available balance or transaction persistence.
     *
     * @param sourceAccountId identifier of the source account
     * @param destinationAccountId identifier of the destination account
     * @param amountSen transfer amount in sen
     * @throws IllegalArgumentException if any basic input is invalid
     */
    public static void validateTransfer(
            String sourceAccountId,
            String destinationAccountId,
            long amountSen
    ) {
        validateTransferAccounts(
                sourceAccountId,
                destinationAccountId
        );

        validateActivityAmount(
                FinancialActivityType.TRANSFER,
                amountSen
        );
    }

    /**
     * Validates that a required financial date is provided.
     *
     * @param date financial date to validate
     * @param fieldName descriptive name of the required date field
     * @throws IllegalArgumentException if the date is missing
     */
    public static void validateRequiredDate(
            LocalDate date,
            String fieldName
    ) {
        if (date == null) {
            throw new IllegalArgumentException(
                    fieldName + " is required."
            );
        }
    }

    /**
     * Validates that a financial date is not after an allowed
     * maximum date.
     *
     * @param date financial date to validate
     * @param maximumDate latest permitted date
     * @param fieldName descriptive name of the date field
     * @throws IllegalArgumentException if the input is invalid
     */
    public static void validateDateNotAfter(
            LocalDate date,
            LocalDate maximumDate,
            String fieldName
    ) {
        validateRequiredDate(date, fieldName);
        validateRequiredDate(maximumDate, "Maximum date");

        if (date.isAfter(maximumDate)) {
            throw new IllegalArgumentException(
                    fieldName + " cannot be after " + maximumDate + "."
            );
        }
    }

    /**
     * Validates that a financial date is not before an allowed
     * minimum date.
     *
     * @param date financial date to validate
     * @param minimumDate earliest permitted date
     * @param fieldName descriptive name of the date field
     * @throws IllegalArgumentException if the input is invalid
     */
    public static void validateDateNotBefore(
            LocalDate date,
            LocalDate minimumDate,
            String fieldName
    ) {
        validateRequiredDate(date, fieldName);
        validateRequiredDate(minimumDate, "Minimum date");

        if (date.isBefore(minimumDate)) {
            throw new IllegalArgumentException(
                    fieldName + " cannot be before " + minimumDate + "."
            );
        }
    }
}