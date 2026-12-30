package com.example.s_helper.finance.core;

import java.math.BigDecimal;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.Locale;

/**
 * Provides shared monetary operations for the Financial Management module.
 *
 * Monetary values are represented as long integers in sen
 * to preserve calculation accuracy.
 */
public final class MoneyUtils {

    public static final int SEN_PER_RINGGIT = 100;
    public static final int DECIMAL_PLACES = 2;

    private MoneyUtils() {
        // Prevent instantiation of this utility class.
    }

    /**
     * Converts a plain Ringgit amount into sen without rounding.
     *
     * @param amountText Ringgit amount as a decimal string
     * @return exact monetary value in sen
     * @throws IllegalArgumentException if the input is invalid
     * @throws ArithmeticException if the amount exceeds the long range
     */
    public static long parseRinggitToSen(String amountText) {

        if (amountText == null || amountText.trim().isEmpty()) {
            throw new IllegalArgumentException("Amount is required.");
        }

        String normalizedAmount = amountText.trim();

        if (!normalizedAmount.matches("-?[0-9]+(\\.[0-9]{1,2})?")) {
            throw new IllegalArgumentException(
                    "Amount must be a valid number with up to two decimal places."
            );
        }

        BigDecimal amount = new BigDecimal(normalizedAmount);

        return amount.movePointRight(DECIMAL_PLACES).longValueExact();
    }

    /**
     * Converts a string of sen digits into a monetary value.
     * Empty input represents zero.
     *
     * @param senDigits monetary amount expressed in sen
     * @return exact monetary value in sen
     * @throws IllegalArgumentException if the input is invalid
     * @throws NumberFormatException if the amount exceeds the long range
     */
    public static long parseSenDigits(String senDigits) {

        if (senDigits == null) {
            throw new IllegalArgumentException("Amount is required.");
        }

        if (senDigits.isEmpty()) {
            return 0L;
        }

        if (!senDigits.matches("[0-9]+")) {
            throw new IllegalArgumentException(
                    "Amount must contain digits only."
            );
        }

        return Long.parseLong(senDigits);
    }

    /**
     * Formats a monetary value in sen as a Ringgit amount.
     *
     * @param amountSen monetary value in sen
     * @return formatted amount without the RM currency prefix
     */
    public static String formatRinggit(long amountSen) {

        BigDecimal amount = BigDecimal.valueOf(
                amountSen,
                DECIMAL_PLACES
        );

        DecimalFormatSymbols symbols =
                DecimalFormatSymbols.getInstance(Locale.US);

        DecimalFormat formatter =
                new DecimalFormat("#,##0.00", symbols);

        return formatter.format(amount);
    }

    /**
     * Formats a monetary value in sen with the RM currency prefix.
     *
     * @param amountSen monetary value in sen
     * @return formatted Malaysian Ringgit currency amount
     */
    public static String formatCurrency(long amountSen) {
        return "RM " + formatRinggit(amountSen);
    }

    /**
     * Adds two monetary values without allowing integer overflow.
     */
    public static long add(long firstAmountSen, long secondAmountSen) {
        return Math.addExact(firstAmountSen, secondAmountSen);
    }

    /**
     * Subtracts one monetary value from another without allowing
     * integer overflow or underflow.
     */
    public static long subtract(long firstAmountSen, long secondAmountSen) {
        return Math.subtractExact(firstAmountSen, secondAmountSen);
    }

    /**
     * Multiplies a monetary value by an integer quantity
     * without allowing integer overflow.
     */
    public static long multiply(long amountSen, long quantity) {
        return Math.multiplyExact(amountSen, quantity);
    }

    /**
     * Reverses the sign of a monetary value without allowing
     * integer overflow.
     */
    public static long negate(long amountSen) {
        return Math.negateExact(amountSen);
    }
}