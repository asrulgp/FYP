package com.example.s_helper.finance;

import android.graphics.Color;
import android.os.Bundle;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;
import androidx.biometric.BiometricManager;
import androidx.biometric.BiometricPrompt;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import android.view.View;

import com.example.s_helper.R;
import com.google.android.material.bottomsheet.BottomSheetDialog;

import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.text.method.DigitsKeyListener;
import android.widget.EditText;

import java.time.LocalDate;
import java.math.BigDecimal;
import java.util.Locale;

import com.google.android.material.button.MaterialButtonToggleGroup;

import android.widget.ArrayAdapter;
import android.widget.ListView;
import androidx.appcompat.app.AlertDialog;

import java.util.Arrays;
import java.util.List;

import java.util.HashSet;
import java.util.Set;
import android.widget.Toast;

import com.example.s_helper.finance.budget.BudgetPlan;
import com.example.s_helper.finance.budget.BudgetRepository;
import com.example.s_helper.finance.budget.BudgetRenewalConflict;
import com.example.s_helper.finance.core.MoneyUtils;
import com.example.s_helper.finance.core.FinancialDateUtils;
import com.example.s_helper.finance.core.FinancialValidator;
import com.example.s_helper.finance.core.FinancialActivityType;

public class FinancialManagementActivity extends AppCompatActivity {
    // Financial balance information
    private TextView tvFinanceTotalBalance, tvFinanceIncome, tvFinanceExpenses;

    // Balance visibility button
    private ImageButton btnFinanceVisibility;

    // Balance visibility status
    private boolean isBalanceVisible = false;

    // Track authentication during the current Finance visit
    public static class FinanceVisit extends androidx.lifecycle.ViewModel {

        boolean verified = false;

        // Open transaction history after successful authentication
        boolean openHistoryAfterUnlock = false;

        // Store the selected transaction while awaiting authentication
        FinanceTransaction pendingDetailsTransaction = null;
    }

    private FinanceVisit financeVisit;

    // Preserve financial data during the current app process
    private static final class FinanceSessionRepository {

        private static long totalBalanceSen = 0L;
        private static long incomeSen = 0L;
        private static long expensesSen = 0L;

        private static final java.util.Map<String, Long> existingAccounts =
                new java.util.LinkedHashMap<>();

        private static final java.util.List<FinanceTransaction> transactionHistory =
                new java.util.ArrayList<>();
    }

    // Financial amounts stored in sen
    private long totalBalanceSen =
            FinanceSessionRepository.totalBalanceSen;

    private long incomeSen =
            FinanceSessionRepository.incomeSen;

    private long expensesSen =
            FinanceSessionRepository.expensesSen;

    // Track accounts to prevent duplicate entries
    // Store account identifiers and balances in sen
    private final java.util.Map<String, Long> existingAccounts =
            FinanceSessionRepository.existingAccounts;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        WindowCompat.enableEdgeToEdge(getWindow());
        setContentView(R.layout.activity_financial_management);

        // Protect financial information in Recent Apps
        if (android.os.Build.VERSION.SDK_INT >= 33) {

            // Prevent financial screen previews in Recent Apps
            setRecentsScreenshotEnabled(false);

            // Configure white privacy background
            setTaskDescription(
                    new android.app.ActivityManager.TaskDescription.Builder()
                            .setBackgroundColor(android.graphics.Color.WHITE)
                            .build()
            );
        }

        // Connect Finance dashboard components
        View dashboard =
                findViewById(R.id.financeScrollView);

        View bottomNavigation =
                findViewById(R.id.financeBottomNavigation);

        View historyPage =
                findViewById(R.id.financeTransactionHistoryPage);

        // Connect the account details page
        View accountDetailsPage =
                findViewById(R.id.financeAccountDetailsPage);

        // Connect the account details scroll container
        android.widget.ScrollView accountDetailsScroll =
                findViewById(R.id.financeAccountDetailsScrollView);

        android.widget.ScrollView historyScroll =
                findViewById(R.id.financeHistoryScrollView);

        // Connect Budget Management page components
        View budgetPage =
                findViewById(R.id.financeBudgetManagementPage);

        // Connect Analytics page components
        View analyticsPage =
                findViewById(R.id.financeAnalyticsPage);

        // Connect More page components
        View morePage =
                findViewById(R.id.financeMorePage);

        // Connect bottom navigation destinations
        View navOverview =
                findViewById(R.id.btnFinanceNavOverview);

        View navBudget =
                findViewById(R.id.btnFinanceNavBudget);

        View navAnalytics =
                findViewById(R.id.btnFinanceNavAnalytics);

        View navMore =
                findViewById(R.id.btnFinanceNavMore);

        // Connect Quick Add action
        View navAdd =
                findViewById(R.id.btnFinanceNavAdd);

        // Connect navigation labels
        TextView navOverviewLabel =
                findViewById(R.id.tvFinanceNavOverview);

        TextView navBudgetLabel =
                findViewById(R.id.tvFinanceNavBudget);

        TextView navAnalyticsLabel =
                findViewById(R.id.tvFinanceNavAnalytics);

        TextView navMoreLabel =
                findViewById(R.id.tvFinanceNavMore);

        // Manage bottom navigation selected state
        java.util.function.Consumer<View> updateFinanceNavigationSelection =
                selectedDestination -> {

                    // Update navigation destination states
                    navOverview.setSelected(
                            selectedDestination == navOverview);

                    navBudget.setSelected(
                            selectedDestination == navBudget);

                    navAnalytics.setSelected(
                            selectedDestination == navAnalytics);

                    navMore.setSelected(
                            selectedDestination == navMore);

                    // Quick Add is an action, not a destination
                    navAdd.setSelected(false);

                    // Update navigation label weights
                    navOverviewLabel.setTypeface(
                            android.graphics.Typeface.DEFAULT,
                            navOverview.isSelected()
                                    ? android.graphics.Typeface.BOLD
                                    : android.graphics.Typeface.NORMAL);

                    navBudgetLabel.setTypeface(
                            android.graphics.Typeface.DEFAULT,
                            navBudget.isSelected()
                                    ? android.graphics.Typeface.BOLD
                                    : android.graphics.Typeface.NORMAL);

                    navAnalyticsLabel.setTypeface(
                            android.graphics.Typeface.DEFAULT,
                            navAnalytics.isSelected()
                                    ? android.graphics.Typeface.BOLD
                                    : android.graphics.Typeface.NORMAL);

                    navMoreLabel.setTypeface(
                            android.graphics.Typeface.DEFAULT,
                            navMore.isSelected()
                                    ? android.graphics.Typeface.BOLD
                                    : android.graphics.Typeface.NORMAL);
                };

        // Initialize Budget Management empty state
        findViewById(R.id.financeBudgetManagementEmptyState)
                .setVisibility(View.VISIBLE);

        // Restore the primary financial Overview destination
        Runnable restoreFinanceOverview = () -> {

            // Hide all non-Overview pages
            historyPage.setVisibility(View.GONE);
            accountDetailsPage.setVisibility(View.GONE);
            budgetPage.setVisibility(View.GONE);
            analyticsPage.setVisibility(View.GONE);
            morePage.setVisibility(View.GONE);

            // Clear the selected account
            selectedFinanceAccountKey = null;

            // Clear previously displayed account information
            updateFinanceAccountDetailsSummary();
            updateFinanceAccountDetailsTransactions();

            // Restore Overview and bottom navigation
            dashboard.setVisibility(View.VISIBLE);
            bottomNavigation.setVisibility(View.VISIBLE);

            // Restore Overview navigation selection
            updateFinanceNavigationSelection.accept(navOverview);
        };

        // Handle system back navigation from Transaction History
        androidx.activity.OnBackPressedCallback historyBackCallback =
                new androidx.activity.OnBackPressedCallback(false) {

                    @Override
                    public void handleOnBackPressed() {

                        // Disable history back handling
                        setEnabled(false);

                        // Restore Overview
                        restoreFinanceOverview.run();
                    }
                };

        // Register system back callback
        getOnBackPressedDispatcher().addCallback(
                this, historyBackCallback);

        // Handle system back navigation from primary financial pages
        androidx.activity.OnBackPressedCallback primaryPageBackCallback =
                new androidx.activity.OnBackPressedCallback(false) {

                    @Override
                    public void handleOnBackPressed() {

                        // Return from scheduled budget details
                        if (findViewById(
                                R.id.financeScheduledBudgetDetailsPage)
                                .getVisibility() == View.VISIBLE) {

                            closeScheduledBudgetDetails();
                            return;
                        }

                        // Return from Recently Deleted to More
                        if (findViewById(R.id.financeRecentlyDeletedPage)
                                .getVisibility() == View.VISIBLE) {

                            closeRecentlyDeletedPage();
                            return;
                        }

                        // Return from historical budget details
                        if (findViewById(
                                R.id.financeBudgetHistoryDetailsPage)
                                .getVisibility() == View.VISIBLE) {

                            closeBudgetHistoryDetails();
                            return;
                        }

                        // Return from Budget History to Budget
                        if (findViewById(R.id.financeBudgetHistoryPage)
                                .getVisibility() == View.VISIBLE) {

                            closeBudgetHistoryPage();
                            return;
                        }

                        // Disable primary page back handling
                        setEnabled(false);
                        historyBackCallback.setEnabled(false);

                        // Restore Overview
                        restoreFinanceOverview.run();
                    }
                };

        // Register primary financial page back callback
        getOnBackPressedDispatcher().addCallback(
                this, primaryPageBackCallback);

        // Handle system back navigation from Account Details
        androidx.activity.OnBackPressedCallback accountDetailsBackCallback =
                new androidx.activity.OnBackPressedCallback(false) {

                    @Override
                    public void handleOnBackPressed() {

                        // Disable account details back handling
                        setEnabled(false);

                        // Restore Overview
                        restoreFinanceOverview.run();
                    }
                };

        // Register account details back callback
        getOnBackPressedDispatcher().addCallback(
                this, accountDetailsBackCallback);

        // Manage primary financial navigation destinations
        java.util.function.Consumer<View> showFinanceDestination =
                destination -> {

                    // Validate navigation destination
                    if (destination != navOverview
                            && destination != navBudget
                            && destination != navAnalytics
                            && destination != navMore) {
                        return;
                    }

                    // Disable previous subpage back handling
                    historyBackCallback.setEnabled(false);
                    primaryPageBackCallback.setEnabled(false);
                    accountDetailsBackCallback.setEnabled(false);

                    // Hide all financial page containers
                    dashboard.setVisibility(View.GONE);
                    budgetPage.setVisibility(View.GONE);
                    analyticsPage.setVisibility(View.GONE);
                    morePage.setVisibility(View.GONE);
                    historyPage.setVisibility(View.GONE);
                    accountDetailsPage.setVisibility(View.GONE);

                    findViewById(R.id.financeScheduledBudgetDetailsPage)
                            .setVisibility(View.GONE);

                    findViewById(R.id.financeRecentlyDeletedPage)
                            .setVisibility(View.GONE);

                    findViewById(R.id.financeBudgetHistoryPage)
                            .setVisibility(View.GONE);

                    findViewById(R.id.financeBudgetHistoryDetailsPage)
                            .setVisibility(View.GONE);

                    selectedHistoryBudgetId = null;
                    budgetHistoryScrollPosition = 0;

                    selectedScheduledBudgetId = null;

                    // Clear the selected account
                    selectedFinanceAccountKey = null;

                    // Clear previously displayed account information
                    updateFinanceAccountDetailsSummary();
                    updateFinanceAccountDetailsTransactions();

                    // Keep bottom navigation visible
                    bottomNavigation.setVisibility(View.VISIBLE);

                    // Display the selected destination
                    if (destination == navOverview) {

                        dashboard.setVisibility(View.VISIBLE);

                    } else if (destination == navBudget) {

                        // Refresh budget data before displaying the page
                        refreshBudgetManagementUI();

                        budgetPage.setVisibility(View.VISIBLE);

                    } else if (destination == navAnalytics) {

                        analyticsPage.setVisibility(View.VISIBLE);

                    } else if (destination == navMore) {

                        morePage.setVisibility(View.VISIBLE);
                    }

                    // Enable back handling for non-Overview destinations
                    primaryPageBackCallback.setEnabled(
                            destination != navOverview);

                    // Synchronize navigation selected state
                    updateFinanceNavigationSelection.accept(
                            destination);
                };

        // Handle bottom navigation destination clicks
        navOverview.setOnClickListener(v ->
                showFinanceDestination.accept(navOverview));

        navBudget.setOnClickListener(v ->
                showFinanceDestination.accept(navBudget));

        navAnalytics.setOnClickListener(v ->
                showFinanceDestination.accept(navAnalytics));

        navMore.setOnClickListener(v ->
                showFinanceDestination.accept(navMore));

        // Initialize Overview as the default financial destination
        showFinanceDestination.accept(navOverview);

        // Open transaction history after financial authentication
        Runnable openTransactionHistory = () -> {

            // Synchronize the parent navigation destination
            showFinanceDestination.accept(navOverview);

            // Hide Overview and bottom navigation
            dashboard.setVisibility(View.GONE);
            bottomNavigation.setVisibility(View.GONE);

            // Display transaction history page
            historyPage.setVisibility(View.VISIBLE);

            // Enable history back handling
            historyBackCallback.setEnabled(true);

            // Refresh transaction information
            updateRecentTransactions();

            // Return to the top of transaction history
            historyScroll.scrollTo(0, 0);
        };

        // Open the selected financial account details
        openFinanceAccountDetails = accountKey -> {

            // Validate the selected account
            if (accountKey == null
                    || !existingAccounts.containsKey(accountKey)) {
                return;
            }

            // Synchronize the parent navigation destination
            showFinanceDestination.accept(navOverview);

            // Store the selected account
            selectedFinanceAccountKey = accountKey;

            // Refresh the selected account summary
            updateFinanceAccountDetailsSummary();

            // Refresh the selected account transactions
            updateFinanceAccountDetailsTransactions();

            // Hide Overview and bottom navigation
            dashboard.setVisibility(View.GONE);
            bottomNavigation.setVisibility(View.GONE);

            // Display the account details page
            accountDetailsPage.setVisibility(View.VISIBLE);

            // Enable account details back handling
            accountDetailsBackCallback.setEnabled(true);

            // Return to the top of the account details page
            accountDetailsScroll.scrollTo(0, 0);
        };

        // Handle transaction history back arrow
        findViewById(R.id.btnFinanceHistoryBack)
                .setOnClickListener(v ->
                        showFinanceDestination.accept(navOverview));

        // Handle account details back arrow
        findViewById(R.id.btnFinanceAccountDetailsBack)
                .setOnClickListener(v ->
                        showFinanceDestination.accept(navOverview));

        // Handle Budget Management back arrow
        findViewById(R.id.btnFinanceBudgetBack)
                .setOnClickListener(v ->
                        showFinanceDestination.accept(navOverview));

        // Return from scheduled budget details
        findViewById(R.id.btnFinanceScheduledDetailsBack)
                .setOnClickListener(v ->
                        closeScheduledBudgetDetails());

        // Edit the selected scheduled budget
        findViewById(R.id.btnFinanceScheduledDetailsEdit)
                .setOnClickListener(v -> {

                    if (selectedScheduledBudgetId == null) {
                        return;
                    }

                    BudgetPlan selectedBudget =
                            budgetRepository.getBudgetById(
                                    selectedScheduledBudgetId);

                    if (selectedBudget != null) {

                        showScheduledBudgetOptionsMenu(
                                v, selectedBudget);
                    }
                });

        // Open Budget History from the Budget page
        findViewById(R.id.btnFinanceBudgetHistory)
                .setOnClickListener(v ->
                        openBudgetHistoryPage());

        // Return from Budget History
        findViewById(R.id.btnFinanceBudgetHistoryBack)
                .setOnClickListener(v ->
                        closeBudgetHistoryPage());

        // Return from historical budget details
        findViewById(R.id.btnFinanceHistoryDetailsBack)
                .setOnClickListener(v ->
                        closeBudgetHistoryDetails());

        // Open the Budget History time filter
        findViewById(R.id.btnFinanceBudgetHistoryTimeFilter)
                .setOnClickListener(v ->
                        showBudgetHistoryTimeFilter());

        // Open the Budget History type filter
        findViewById(R.id.btnFinanceBudgetHistoryTypeFilter)
                .setOnClickListener(v ->
                        showBudgetHistoryTypeFilter());

        // Clear all Budget History filters
        findViewById(R.id.btnFinanceBudgetHistoryClearFilters)
                .setOnClickListener(v ->
                        applyBudgetHistoryFilters(null, null));

        // Open Recently Deleted from the More page
        findViewById(R.id.btnFinanceOpenRecentlyDeleted)
                .setOnClickListener(v ->
                        openRecentlyDeletedPage());

        // Connect Recently Deleted back navigation
        findViewById(R.id.btnFinanceRecentlyDeletedBack)
                .setOnClickListener(v ->
                        closeRecentlyDeletedPage());

        // Connect scheduled budget deletion action
        findViewById(R.id.btnFinanceScheduledDetailsDelete)
                .setOnClickListener(v ->
                        showScheduledBudgetDeleteConfirmation());

        // Open Create Budget dialog from the Budget Management page
        findViewById(R.id.btnFinanceCreateBudgetFromPage)
                .setOnClickListener(v -> showCreateBudgetDialog());

        // Connect the Budget Management options button
        findViewById(R.id.btnFinanceBudgetOptions)
                .setOnClickListener(v -> showBudgetOptionsMenu(v));

        // Connect overall budget management actions
        findViewById(R.id.btnFinanceEditOverallBudget)
                .setOnClickListener(v ->
                        showOverallBudgetEditDialog());

        findViewById(R.id.btnFinanceAddOverallBudget)
                .setOnClickListener(v ->
                        showOverallBudgetEditDialog());

        // Connect the add category budget action
        findViewById(R.id.btnFinanceAddCategoryBudget)
                .setOnClickListener(v -> {

                    java.util.List<BudgetPlan> activeBudgets =
                            budgetRepository.getActiveBudgets();

                    if (!activeBudgets.isEmpty()) {
                        showCategoryBudgetEditor(
                                activeBudgets.get(0), null);
                    }
                });

        // Initialize Finance authentication session
        financeVisit = new androidx.lifecycle.ViewModelProvider(this)
                .get(FinanceVisit.class);

        // Reuse the global Add action for the first transaction
        findViewById(R.id.btnFinanceAddFirstTransaction)
                .setOnClickListener(v -> navAdd.performClick());

        // Handle global Add transaction action
        navAdd.setOnClickListener(v -> {

            String[] transactionOptions = {
                    "Income",
                    "Expense",
                    "Transfer"
            };

            new AlertDialog.Builder(this)
                    .setTitle("Add transaction")
                    .setItems(transactionOptions, (dialog, which) -> {

                        switch (which) {

                            case 0:
                                showIncomeBottomSheet();
                                break;

                            case 1:
                                showTransactionBottomSheet(
                                        TransactionType.EXPENSE);
                                break;

                            case 2:
                                showTransferBottomSheet();
                                break;
                        }
                    })
                    .setNegativeButton("Cancel", null)
                    .show();
        });

        // Shared listener for opening the Add Account bottom sheet
        View.OnClickListener addAccountListener = v -> {

            BottomSheetDialog dialog = new BottomSheetDialog(this);

            dialog.setContentView(R.layout.bottom_sheet_finance_add_account);

            // Connect account type buttons
            MaterialButtonToggleGroup accountTypeGroup =
                    dialog.findViewById(R.id.toggleFinanceAccountType);

            // Connect account selection components
            View accountSelectionLayout =
                    dialog.findViewById(R.id.layoutFinanceAccountSelection);

            TextView selectionLabel =
                    dialog.findViewById(R.id.tvFinanceSelectionLabel);

            TextView selectedAccount =
                    dialog.findViewById(R.id.tvFinanceSelectedAccount);

            // Connect account selection button
            View btnSelectAccount =
                    dialog.findViewById(R.id.btnFinanceSelectAccount);

            // Open account selection dialog
            btnSelectAccount.setOnClickListener(button -> {

                int selectedType = accountTypeGroup.getCheckedButtonId();

                // Open bank selection
                if (selectedType == R.id.btnFinanceTypeBank) {

                    showAccountSelectionDialog(
                            selectedAccount,
                            R.array.finance_bank_list,
                            "bank"
                    );
                }

                // Open e-wallet selection
                else if (selectedType == R.id.btnFinanceTypeWallet) {

                    showAccountSelectionDialog(
                            selectedAccount,
                            R.array.finance_ewallet_list,
                            "e-wallet"
                    );
                }
            });

            // Handle account type changes
            accountTypeGroup.addOnButtonCheckedListener(
                    (group, checkedId, isChecked) -> {

                        // Ignore unchecked buttons
                        if (!isChecked) {
                            return;
                        }

                        // Bank account selected
                        if (checkedId == R.id.btnFinanceTypeBank) {

                            accountSelectionLayout.setVisibility(View.VISIBLE);

                            selectionLabel.setText("Bank");
                            selectedAccount.setText("Select bank");

                        }

                        // E-wallet selected
                        else if (checkedId == R.id.btnFinanceTypeWallet) {

                            accountSelectionLayout.setVisibility(View.VISIBLE);

                            selectionLabel.setText("E-wallet");
                            selectedAccount.setText("Select e-wallet");

                        }

                        // Cash selected
                        else if (checkedId == R.id.btnFinanceTypeCash) {

                            accountSelectionLayout.setVisibility(View.GONE);

                        }
                    });

            // Connect amount input field
            EditText amount = dialog.findViewById(
                    R.id.etFinanceAccountAmount);

            setupFinanceAmountInput(amount);

            // Connect Save Account button
            View saveButton = dialog.findViewById(
                    R.id.btnFinanceSaveAccount);

            // Retrieve available bank names
            List<String> banks = Arrays.asList(
                    getResources().getStringArray(
                            R.array.finance_bank_list));

            // Retrieve available e-wallet names
            List<String> wallets = Arrays.asList(
                    getResources().getStringArray(
                            R.array.finance_ewallet_list));

            // Validate account information
            Runnable validateForm = () -> {

                int type = accountTypeGroup.getCheckedButtonId();

                String name = selectedAccount.getText().toString();

                // Validate account selection
                boolean accountReady =
                        type == R.id.btnFinanceTypeCash
                                || (type == R.id.btnFinanceTypeBank
                                && banks.contains(name))
                                || (type == R.id.btnFinanceTypeWallet
                                && wallets.contains(name));

                // Retrieve formatted financial amount
                String value = amount.getText().toString();

                boolean amountReady = false;

                // Validate amount format
                if (value.matches("[0-9]{1,3}(,[0-9]{3})*\\.[0-9]{2}")) {

                    try {

                        // Convert formatted amount into sen
                        long sen = MoneyUtils.parseRinggitToSen(
                                value.replace(",", ""));
                        amountReady = sen >= 0;

                    } catch (IllegalArgumentException | ArithmeticException e) {

                        amountReady = false;
                    }
                }

                // Determine whether saving is allowed
                boolean ready = accountReady && amountReady;

                // Update Save Account button appearance
                saveButton.setEnabled(ready);
                saveButton.setAlpha(ready ? 1f : 0.5f);
            };

            // Monitor changes in account information
            TextWatcher formWatcher = new TextWatcher() {

                @Override
                public void beforeTextChanged(
                        CharSequence s,
                        int start,
                        int count,
                        int after) {
                }

                @Override
                public void onTextChanged(
                        CharSequence s,
                        int start,
                        int before,
                        int count) {
                }

                @Override
                public void afterTextChanged(Editable s) {

                    validateForm.run();
                }
            };

            // Monitor amount and account selection
            amount.addTextChangedListener(formWatcher);
            selectedAccount.addTextChangedListener(formWatcher);

            // Monitor account type changes
            accountTypeGroup.addOnButtonCheckedListener(
                    (group, id, checked) -> {

                        if (checked) {
                            validateForm.run();
                        }
                    });

            // Apply initial validation
            validateForm.run();

            // Handle Save Account button
            saveButton.setOnClickListener(clickedView -> {

                // Recheck input validation
                validateForm.run();

                if (!saveButton.isEnabled()) {
                    return;
                }

                int type = accountTypeGroup.getCheckedButtonId();

                String accountName;
                String accountKey;

                // Identify cash account
                if (type == R.id.btnFinanceTypeCash) {

                    accountName = "Cash";
                    accountKey = "CASH";

                }

                // Identify bank account
                else if (type == R.id.btnFinanceTypeBank) {

                    accountName = selectedAccount.getText()
                            .toString().trim();

                    accountKey = "BANK_" + accountName;

                }

                // Identify e-wallet account
                else if (type == R.id.btnFinanceTypeWallet) {

                    accountName = selectedAccount.getText()
                            .toString().trim();

                    accountKey = "EWALLET_" + accountName;

                } else {
                    return;
                }

                // Prevent duplicate accounts
                if (existingAccounts.containsKey(accountKey)) {

                    Toast.makeText(
                            FinancialManagementActivity.this,
                            accountName + " already exists.",
                            Toast.LENGTH_SHORT
                    ).show();

                    return;
                }

                // Prepare financial amounts in sen
                final long openingSen;
                final long newTotalSen;

                try {

                    // Remove thousand separators
                    String input = amount.getText().toString()
                            .replace(",", "");

                    // Convert Malaysian Ringgit into sen
                    openingSen = MoneyUtils.parseRinggitToSen(input);

                    // Calculate total assets with overflow protection
                    newTotalSen = Math.addExact(totalBalanceSen, openingSen);

                } catch (IllegalArgumentException | ArithmeticException e) {

                    amount.setError("Check the amount and try again");
                    return;
                }

                // Store account identifier and opening balance
                existingAccounts.put(accountKey, openingSen);

                // Update total assets
                totalBalanceSen = newTotalSen;

                // Preserve updated financial totals
                saveFinanceSession();

                // Refresh dashboard while respecting visibility settings
                updateBalanceVisibility();

                // Temporary confirmation for testing
                Toast.makeText(
                        FinancialManagementActivity.this,
                        accountName + " added for testing.",
                        Toast.LENGTH_SHORT
                ).show();

                // Close bottom sheet
                dialog.dismiss();
            });

            dialog.show();
        };

        // Connect the empty state Add Account button
        findViewById(R.id.btnFinanceAddFirstAccount)
                .setOnClickListener(addAccountListener);

        // Connect the My Accounts header Add button
        findViewById(R.id.btnFinanceAddAccountHeader)
                .setOnClickListener(addAccountListener);

        // Preserve rounded corners for the balance card
        findViewById(R.id.financeBalanceCard).setClipToOutline(true);

        // Connect financial balance components
        tvFinanceTotalBalance = findViewById(R.id.tvFinanceTotalBalance);
        tvFinanceIncome = findViewById(R.id.tvFinanceIncome);
        tvFinanceExpenses = findViewById(R.id.tvFinanceExpenses);

        // Connect balance visibility button
        btnFinanceVisibility = findViewById(R.id.btnFinanceVisibility);

        // Initialize financial authentication prompt
        BiometricPrompt financePrompt = new BiometricPrompt(
                this,
                ContextCompat.getMainExecutor(this),
                new BiometricPrompt.AuthenticationCallback() {

                    @Override
                    public void onAuthenticationSucceeded(
                            BiometricPrompt.AuthenticationResult result) {

                        // Retrieve requested navigation action
                        boolean shouldOpenHistory =
                                financeVisit.openHistoryAfterUnlock;

                        // Retrieve selected transaction
                        FinanceTransaction selectedTransaction =
                                financeVisit.pendingDetailsTransaction;

                        // Clear pending actions
                        financeVisit.openHistoryAfterUnlock = false;
                        financeVisit.pendingDetailsTransaction = null;

                        // Ignore authentication after Finance has stopped
                        if (!getLifecycle().getCurrentState().isAtLeast(
                                androidx.lifecycle.Lifecycle.State.STARTED)) {
                            return;
                        }

                        // Remember authentication for this visit
                        financeVisit.verified = true;

                        // Reveal all financial amounts
                        isBalanceVisible = true;
                        updateBalanceVisibility();

                        // Open selected transaction details
                        if (selectedTransaction != null) {

                            showFinanceTransactionDetails(
                                    selectedTransaction);

                        } else if (shouldOpenHistory) {

                            // Open complete transaction history
                            openTransactionHistory.run();
                        }
                    }

                    @Override
                    public void onAuthenticationError(
                            int errorCode,
                            CharSequence errString) {

                        // Cancel all pending navigation actions
                        financeVisit.openHistoryAfterUnlock = false;
                        financeVisit.pendingDetailsTransaction = null;

                        // Keep financial amounts hidden
                        isBalanceVisible = false;
                        updateBalanceVisibility();
                    }
                }
        );

        // Hide financial amounts by default
        isBalanceVisible = false;
        updateBalanceVisibility();

        // Handle balance visibility button
        // Configure supported authentication methods
        int biometricType =
                android.os.Build.VERSION.SDK_INT >= 30
                        ? BiometricManager.Authenticators.BIOMETRIC_STRONG
                        : BiometricManager.Authenticators.BIOMETRIC_WEAK;

        int allowedMethods = biometricType
                | BiometricManager.Authenticators.DEVICE_CREDENTIAL;

        // Configure financial authentication dialog
        BiometricPrompt.PromptInfo financePromptInfo =
                new BiometricPrompt.PromptInfo.Builder()
                        .setTitle("Show financial amounts")
                        .setSubtitle("Verify your identity to view your balances")
                        .setAllowedAuthenticators(allowedMethods)
                        .build();

        // Handle balance visibility button
        // Shared authentication for all financial entry points
        requestFinanceAuthentication = () -> {

            // Check available authentication methods
            BiometricManager biometricManager =
                    BiometricManager.from(this);

            int status =
                    biometricManager.canAuthenticate(allowedMethods);

            if (status == BiometricManager.BIOMETRIC_SUCCESS) {

                // Request financial authentication
                financePrompt.authenticate(financePromptInfo);

            } else {

                // Clear all pending actions
                financeVisit.openHistoryAfterUnlock = false;
                financeVisit.pendingDetailsTransaction = null;

                Toast.makeText(
                        this,
                        "Authentication unavailable. Please check your screen lock settings.",
                        Toast.LENGTH_LONG
                ).show();
            }
        };

// Handle balance visibility and View All
        View.OnClickListener financeAccessListener = v -> {

            // Identify requested action
            boolean wantsHistory =
                    v.getId() == R.id.btnFinanceViewAll;

            // Clear previous transaction selection
            financeVisit.pendingDetailsTransaction = null;
            financeVisit.openHistoryAfterUnlock = false;

            // Request authentication if not yet verified
            if (!financeVisit.verified) {

                // Remember requested navigation
                financeVisit.openHistoryAfterUnlock = wantsHistory;

                // Use shared authentication request
                requestFinanceAuthentication.run();

                return;
            }

            // Reuse existing authentication
            if (wantsHistory) {

                // Reveal all financial amounts
                isBalanceVisible = true;
                updateBalanceVisibility();

                // Open transaction history
                openTransactionHistory.run();

            } else {

                // Toggle financial amount visibility
                isBalanceVisible = !isBalanceVisible;
                updateBalanceVisibility();
            }
        };

        // Connect balance visibility button
        btnFinanceVisibility.setOnClickListener(
                financeAccessListener);

        // Connect account details visibility button
        findViewById(R.id.btnFinanceAccountDetailsVisibility)
                .setOnClickListener(financeAccessListener);

        // Connect budget visibility button
        findViewById(R.id.btnFinanceBudgetVisibility)
                .setOnClickListener(financeAccessListener);

        // Connect scheduled budget details visibility button
        findViewById(R.id.btnFinanceScheduledDetailsVisibility)
                .setOnClickListener(financeAccessListener);

        // Connect Recently Deleted visibility button
        findViewById(R.id.btnFinanceRecentlyDeletedVisibility)
                .setOnClickListener(financeAccessListener);

        // Connect Budget History visibility button
        findViewById(R.id.btnFinanceBudgetHistoryVisibility)
                .setOnClickListener(financeAccessListener);

        // Connect historical budget details visibility button
        findViewById(R.id.btnFinanceHistoryDetailsVisibility)
                .setOnClickListener(financeAccessListener);

        // Connect View All button
        findViewById(R.id.btnFinanceViewAll)
                .setOnClickListener(financeAccessListener);

        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main), (v, insets) -> {
            Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom);
            return insets;
        });
    }

    private static void setupFinanceAmountInput(EditText amount) {
        // Use numeric keyboard
        amount.setKeyListener(
                DigitsKeyListener.getInstance("0123456789.,"));

        amount.setRawInputType(InputType.TYPE_CLASS_NUMBER);

        // Keep cursor at the end
        amount.setOnClickListener(view ->
                amount.setSelection(amount.length()));

        // Automatically format financial amounts
        amount.addTextChangedListener(new TextWatcher() {

            private boolean formatting = false;
            private boolean deleting = false;

            @Override
            public void beforeTextChanged(CharSequence s,
                                          int start,
                                          int count,
                                          int after) {

                deleting = count > 0 && after == 0;
            }

            @Override
            public void onTextChanged(CharSequence s,
                                      int start,
                                      int before,
                                      int count) {
            }

            @Override
            public void afterTextChanged(Editable s) {

                if (formatting || s.length() == 0) {
                    return;
                }

                // Extract digits only
                String digits = s.toString()
                        .replaceAll("[^0-9]", "");

                String value = "";

                // Convert sen into Malaysian Ringgit
                if (!digits.isEmpty()
                        && !(deleting && digits.matches("0+"))) {

                    value = String.format(
                            Locale.US,
                            "%,.2f",
                            new BigDecimal(digits).movePointLeft(2)
                    );
                }

                // Prevent recursive formatting
                formatting = true;

                try {
                    s.replace(0, s.length(), value);
                    amount.setSelection(s.length());
                } finally {
                    formatting = false;
                }
            }
        });
    }

    // Display searchable account selection dialog
    private void showAccountSelectionDialog(
            TextView selectedAccount,
            int accountListResource,
            String accountType) {

        // Create dialog
        AlertDialog.Builder builder =
                new AlertDialog.Builder(this);

        // Load selection layout
        View dialogView = getLayoutInflater().inflate(
                R.layout.dialog_finance_select_account,
                null
        );

        // Connect dialog components
        TextView title = dialogView.findViewById(
                R.id.tvFinanceDialogTitle);

        EditText searchInput = dialogView.findViewById(
                R.id.etFinanceSearchAccount);

        ListView accountList = dialogView.findViewById(
                R.id.lvFinanceAccountList);

        TextView noResults = dialogView.findViewById(
                R.id.tvFinanceNoResults);

        // Set dialog title and search hint
        title.setText("Select " + accountType);
        searchInput.setHint("Search " + accountType);

        // Retrieve account names from XML
        String[] accounts = getResources()
                .getStringArray(accountListResource);

        // Create account list adapter
        ArrayAdapter<String> adapter = new ArrayAdapter<>(
                this,
                android.R.layout.simple_list_item_1
        );

        // Load all available accounts
        adapter.addAll(accounts);

        accountList.setAdapter(adapter);
        accountList.setEmptyView(noResults);

        // Create popup window
        builder.setView(dialogView);
        builder.setNegativeButton("Cancel", null);

        AlertDialog selectionDialog = builder.create();

        // Handle account selection
        accountList.setOnItemClickListener(
                (parent, view, position, id) -> {

                    String accountName = adapter.getItem(position);

                    selectedAccount.setText(accountName);

                    selectionDialog.dismiss();
                });

        // Real-time search
        searchInput.addTextChangedListener(new TextWatcher() {

            @Override
            public void beforeTextChanged(
                    CharSequence s,
                    int start,
                    int count,
                    int after) {
            }

            @Override
            public void onTextChanged(
                    CharSequence s,
                    int start,
                    int before,
                    int count) {
            }

            @Override
            public void afterTextChanged(Editable s) {

                String keyword = s.toString()
                        .trim()
                        .toLowerCase(Locale.ROOT);

                adapter.setNotifyOnChange(false);
                adapter.clear();

                // Filter matching accounts
                for (String account : accounts) {

                    if (account.toLowerCase(Locale.ROOT)
                            .contains(keyword)) {

                        adapter.add(account);
                    }
                }

                // Refresh search results
                adapter.notifyDataSetChanged();
            }
        });

        selectionDialog.show();
    }

    // Synchronize financial totals with the session repository
    private void saveFinanceSession() {

        FinanceSessionRepository.totalBalanceSen = totalBalanceSen;
        FinanceSessionRepository.incomeSen = incomeSen;
        FinanceSessionRepository.expensesSen = expensesSen;
    }

    // Synchronize financial data when returning to the foreground
    @Override
    protected void onResume() {

        super.onResume();

        // Process budget lifecycle changes
        try {

            budgetRepository.processBudgetLifecycle(
                    LocalDate.now());

            // Remove deleted budgets after the retention period
            budgetRepository.purgeExpiredDeletedBudgets();

        } catch (IllegalStateException
                 | IllegalArgumentException e) {

            android.util.Log.e(
                    "FinanceBudget",
                    "Unable to synchronize budget lifecycle",
                    e);

            Toast.makeText(
                    this,
                    "Unable to update budget status.",
                    Toast.LENGTH_LONG
            ).show();
        }

        // Refresh financial information
        updateBalanceVisibility();
    }

    // Automatically hide financial amounts when paused
    @Override
    protected void onPause() {

        super.onPause();

        dismissProtectedBudgetDialogs();

        isBalanceVisible = false;

        updateBalanceVisibility();
    }

    // Reset authentication when leaving Finance
    @Override
    protected void onStop() {

        // Preserve authentication during screen rotation
        if (!isChangingConfigurations()) {
            financeVisit.verified = false;
        }

        // Hide financial amounts
        isBalanceVisible = false;
        updateBalanceVisibility();

        super.onStop();
    }

    // Synchronize My Accounts header and empty state
    private void updateFinanceAccountHeader() {

        // Connect the redesigned account components
        View header =
                findViewById(R.id.financeAccountsHeader);

        TextView title =
                findViewById(R.id.tvFinanceAccountsHeaderTitle);

        View addHeaderButton =
                findViewById(R.id.btnFinanceAddAccountHeader);

        View addFirstAccountButton =
                findViewById(R.id.btnFinanceAddFirstAccount);

        View accountList =
                findViewById(R.id.financeAccountList);

        // Determine the current account state
        int accountCount = existingAccounts.size();

        boolean hasAccounts = accountCount > 0;

        // Keep the section header visible
        header.setVisibility(View.VISIBLE);

        // Update the account count
        title.setText(
                hasAccounts
                        ? "My Accounts (" + accountCount + ")"
                        : "My Accounts"
        );

        // Display only the appropriate Add Account entry
        addHeaderButton.setVisibility(
                hasAccounts ? View.VISIBLE : View.GONE);

        addFirstAccountButton.setVisibility(
                hasAccounts ? View.GONE : View.VISIBLE);

        // Display the adaptive account list when available
        accountList.setVisibility(
                hasAccounts ? View.VISIBLE : View.GONE);
    }

    // Represent an individual financial transaction
    private static final class FinanceTransaction {

        final TransactionType type;
        final String accountKey;
        final String category;
        final long amountSen;
        final long timestampMillis;
        final String notes;

        // Additional transfer information
        final String destinationAccountKey;
        final long transferFeeSen;

        // Initialize income and expense transactions
        FinanceTransaction(
                TransactionType type,
                String accountKey,
                String category,
                long amountSen,
                long timestampMillis,
                String notes) {

            this(
                    type,
                    accountKey,
                    category,
                    amountSen,
                    timestampMillis,
                    notes,
                    null,
                    0L
            );
        }

        // Initialize transaction with transfer information
        FinanceTransaction(
                TransactionType type,
                String accountKey,
                String category,
                long amountSen,
                long timestampMillis,
                String notes,
                String destinationAccountKey,
                long transferFeeSen) {

            this.type = type;
            this.accountKey = accountKey;
            this.category = category;
            this.amountSen = amountSen;
            this.timestampMillis = timestampMillis;
            this.notes = notes;
            this.destinationAccountKey = destinationAccountKey;
            this.transferFeeSen = transferFeeSen;
        }
    }

    // Retrieve transaction history from the session repository
    private final java.util.List<FinanceTransaction>
            transactionHistory = FinanceSessionRepository.transactionHistory;

    // Define supported transaction types
    private enum TransactionType {
        INCOME(FinancialActivityType.INCOME),
        EXPENSE(FinancialActivityType.EXPENSE),
        TRANSFER(FinancialActivityType.TRANSFER);

        private final FinancialActivityType activityType;

        TransactionType(FinancialActivityType activityType) {
            this.activityType = activityType;
        }

        public FinancialActivityType getActivityType() {
            return activityType;
        }
    }

    // Display Add Income bottom sheet
    private void showIncomeBottomSheet() {
        showTransactionBottomSheet(TransactionType.INCOME);
    }

    // Shared transaction bottom sheet
    private void showTransactionBottomSheet(TransactionType type) {
        showTransactionBottomSheet(type, null);
    }

    // Support adding and editing income or expense transactions
    private void showTransactionBottomSheet(
            TransactionType type,
            FinanceTransaction editingTransaction) {

        // Determine whether the form is in edit mode
        final boolean isEditMode = editingTransaction != null;

        // Identify transaction type
        boolean isExpense = type == TransactionType.EXPENSE;

        BottomSheetDialog dialog =
                new BottomSheetDialog(this);

        dialog.setContentView(
                R.layout.bottom_sheet_finance_transaction);

        // Connect transaction labels
        TextView accountLabel = dialog.findViewById(
                R.id.tvFinanceTransactionAccountLabel);

        TextView categoryLabel = dialog.findViewById(
                R.id.tvFinanceTransactionCategoryLabel);

        // Connect transaction form title
        TextView title = dialog.findViewById(
                R.id.tvFinanceTransactionTitle);

        // Configure transaction form appearance
        if (isExpense) {

            title.setText(isEditMode
                    ? R.string.finance_edit_expense
                    : R.string.finance_add_expense);

            accountLabel.setText(R.string.finance_pay_from);

            categoryLabel.setText(R.string.finance_expense_category);

        } else if (isEditMode) {

            title.setText(R.string.finance_edit_income);
        }

        // Connect transaction amount input
        EditText transactionAmount = dialog.findViewById(
                R.id.etFinanceTransactionAmount);

        // Apply automatic currency formatting
        setupFinanceAmountInput(transactionAmount);

        // Populate original amount when editing
        if (isEditMode) {

            transactionAmount.setText(
                    String.valueOf(editingTransaction.amountSen));
        }

        // Connect transaction account selection
        View transactionAccountButton =
                dialog.findViewById(R.id.btnFinanceTransactionAccount);

        TextView transactionAccountName =
                dialog.findViewById(R.id.tvFinanceTransactionAccount);

        // Populate original account when editing
        if (isEditMode) {

            // Restore original account identifier
            transactionAccountName.setTag(
                    editingTransaction.accountKey);

            // Display original account name
            transactionAccountName.setText(
                    getFinanceAccountDisplayName(
                            editingTransaction.accountKey));

            // Apply selected account text color
            transactionAccountName.setTextColor(
                    android.graphics.Color.parseColor("#172B43"));
        }

        // Handle account selection
        transactionAccountButton.setOnClickListener(v -> {

            // Check whether any accounts exist
            if (existingAccounts.isEmpty()) {

                Toast.makeText(
                        this,
                        "Please add an account first.",
                        Toast.LENGTH_SHORT
                ).show();

                return;
            }

            // Retrieve existing account identifiers
            String[] accountKeys =
                    existingAccounts.keySet().toArray(new String[0]);

            // Prepare account display names
            String[] accountNames = new String[accountKeys.length];

            for (int i = 0; i < accountKeys.length; i++) {

                String key = accountKeys[i];

                if (key.startsWith("BANK_")) {

                    accountNames[i] =
                            key.substring("BANK_".length());

                } else if (key.startsWith("EWALLET_")) {

                    accountNames[i] =
                            key.substring("EWALLET_".length());

                } else if (key.equals("CASH")) {

                    accountNames[i] = "Cash";

                } else {

                    accountNames[i] = key;
                }
            }

            // Retrieve previously selected account
            int selectedIndex = Arrays.asList(accountKeys)
                    .indexOf(transactionAccountName.getTag());

            // Display account selection dialog
            new AlertDialog.Builder(this)
                    .setTitle(accountLabel.getText())
                    .setSingleChoiceItems(
                            accountNames,
                            selectedIndex,
                            (selectionDialog, which) -> {

                                // Store selected account identifier
                                transactionAccountName.setTag(
                                        accountKeys[which]);

                                // Display selected account name
                                transactionAccountName.setText(
                                        accountNames[which]);

                                // Update selected text color
                                transactionAccountName.setTextColor(
                                        android.graphics.Color.parseColor(
                                                "#172B43"));

                                // Close selection dialog
                                selectionDialog.dismiss();
                            })
                    .setNegativeButton("Cancel", null)
                    .show();
        });

        // Connect transaction category selection
        View transactionCategoryButton =
                dialog.findViewById(R.id.btnFinanceTransactionCategory);

        TextView transactionCategoryName =
                dialog.findViewById(R.id.tvFinanceTransactionCategory);

        // Populate original category when editing
        if (isEditMode) {

            // Restore original category selection
            transactionCategoryName.setTag(
                    editingTransaction.category);

            // Display original category name
            transactionCategoryName.setText(
                    editingTransaction.category);

            // Apply selected category text color
            transactionCategoryName.setTextColor(
                    android.graphics.Color.parseColor("#172B43"));
        }

        // Retrieve categories based on transaction type
        String[] incomeCategories =
                getResources().getStringArray(
                        isExpense
                                ? R.array.finance_expense_categories
                                : R.array.finance_income_categories
                );

// Handle income category selection
        transactionCategoryButton.setOnClickListener(v -> {

            // Retrieve previously selected category
            int selectedIndex = Arrays.asList(incomeCategories)
                    .indexOf(transactionCategoryName.getTag());

            // Display income category selection dialog
            new AlertDialog.Builder(this)
                    .setTitle(categoryLabel.getText())
                    .setSingleChoiceItems(
                            incomeCategories,
                            selectedIndex,
                            (categoryDialog, which) -> {

                                // Store selected category
                                transactionCategoryName.setTag(
                                        incomeCategories[which]);

                                // Display selected category
                                transactionCategoryName.setText(
                                        incomeCategories[which]);

                                // Update selected text color
                                transactionCategoryName.setTextColor(
                                        android.graphics.Color.parseColor(
                                                "#172B43"));

                                // Close category selection dialog
                                categoryDialog.dismiss();
                            })
                    .setNegativeButton("Cancel", null)
                    .show();
        });

        // Connect date and time buttons
        TextView dateButton =
                dialog.findViewById(R.id.btnFinanceTransactionDate);

        TextView timeButton =
                dialog.findViewById(R.id.btnFinanceTransactionTime);

        // Retrieve current date and time
        java.util.Calendar selectedDateTime =
                java.util.Calendar.getInstance();

        // Restore original date and time when editing
        if (isEditMode) {

            selectedDateTime.setTimeInMillis(
                    editingTransaction.timestampMillis);
        }

        // Configure date format
        java.text.SimpleDateFormat dateFormat =
                new java.text.SimpleDateFormat(
                        "dd MMM yyyy",
                        java.util.Locale.ENGLISH
                );

        // Follow user's device time format
        java.text.DateFormat timeFormat =
                android.text.format.DateFormat.getTimeFormat(this);

        // Display current date
        dateButton.setText(
                dateFormat.format(selectedDateTime.getTime()));

        // Display current time
        timeButton.setText(
                timeFormat.format(selectedDateTime.getTime()));

        // Handle transaction date selection
        dateButton.setOnClickListener(v -> {

            android.app.DatePickerDialog datePicker =
                    new android.app.DatePickerDialog(
                            this,
                            (view, year, month, dayOfMonth) -> {

                                // Update selected date
                                selectedDateTime.set(
                                        year,
                                        month,
                                        dayOfMonth
                                );

                                // Refresh displayed date
                                dateButton.setText(
                                        dateFormat.format(
                                                selectedDateTime.getTime()));
                            },
                            selectedDateTime.get(java.util.Calendar.YEAR),
                            selectedDateTime.get(java.util.Calendar.MONTH),
                            selectedDateTime.get(java.util.Calendar.DAY_OF_MONTH)
                    );

            datePicker.show();
        });

        // Handle transaction time selection
        timeButton.setOnClickListener(v -> {

            android.app.TimePickerDialog timePicker =
                    new android.app.TimePickerDialog(
                            this,
                            (view, hourOfDay, minute) -> {

                                // Update selected time
                                selectedDateTime.set(
                                        java.util.Calendar.HOUR_OF_DAY,
                                        hourOfDay
                                );

                                selectedDateTime.set(
                                        java.util.Calendar.MINUTE,
                                        minute
                                );

                                // Refresh displayed time
                                timeButton.setText(
                                        timeFormat.format(
                                                selectedDateTime.getTime()));
                            },
                            selectedDateTime.get(
                                    java.util.Calendar.HOUR_OF_DAY),
                            selectedDateTime.get(
                                    java.util.Calendar.MINUTE),
                            android.text.format.DateFormat
                                    .is24HourFormat(this)
                    );

            timePicker.show();
        });

        // Connect optional transaction notes
        EditText transactionNotes =
                dialog.findViewById(
                        R.id.etFinanceTransactionNotes);

        // Populate original notes when editing
        if (isEditMode) {
            transactionNotes.setText(
                    editingTransaction.notes);
        }

        // Connect Save Transaction button
        com.google.android.material.button.MaterialButton saveTransactionButton =
                dialog.findViewById(R.id.btnFinanceSaveTransaction);

        // Configure Save button based on transaction type
        if (isExpense) {

            // Display expense button text
            saveTransactionButton.setText(
                    R.string.finance_save_expense);

            // Apply expense button color
            saveTransactionButton.setBackgroundTintList(
                    ContextCompat.getColorStateList(
                            this,
                            R.color.finance_expense_save_tint
                    )
            );
        }

        // Display Save Changes button in edit mode
        if (isEditMode) {

            saveTransactionButton.setText(
                    R.string.finance_save_changes);
        }

        // Validate income and expense transaction information
        Runnable validateIncomeForm = () -> {

            // Retrieve formatted transaction amount
            String amountText = transactionAmount.getText()
                    .toString()
                    .replace(",", "")
                    .trim();

            long amountSen = 0L;

            // Convert Malaysian Ringgit into sen
            if (!amountText.isEmpty()) {

                try {

                    amountSen = MoneyUtils.parseRinggitToSen(amountText);

                } catch (IllegalArgumentException |
                         ArithmeticException e) {

                    amountSen = 0L;
                }
            }

            // Transaction amount must be greater than zero
            boolean amountValid = amountSen > 0;

            // Retrieve selected account balance
            Long accountBalanceSen = existingAccounts.get(
                    transactionAccountName.getTag());

            // Validate selected account
            boolean accountValid = accountBalanceSen != null;

            // Validate selected transaction category
            boolean categoryValid =
                    Arrays.asList(incomeCategories).contains(
                            transactionCategoryName.getTag());

            // Determine available balance for expense validation
            long availableBalanceSen =
                    accountValid ? accountBalanceSen : 0L;

            boolean balanceCalculationValid = true;

            // Restore original expense amount for validation
            if (isEditMode
                    && isExpense
                    && accountValid
                    && editingTransaction.accountKey.equals(
                    transactionAccountName.getTag())) {

                try {

                    availableBalanceSen = Math.addExact(
                            availableBalanceSen,
                            editingTransaction.amountSen);

                } catch (ArithmeticException e) {

                    balanceCalculationValid = false;
                }
            }

            // Check sufficient balance for expenses
            boolean insufficientBalance =
                    isExpense
                            && accountValid
                            && amountValid
                            && (!balanceCalculationValid
                            || amountSen > availableBalanceSen);

            // Validate balance when editing income
            boolean invalidIncomeEdit = false;

            if (isEditMode
                    && !isExpense
                    && accountValid
                    && amountValid) {

                Long originalAccountBalance =
                        existingAccounts.get(
                                editingTransaction.accountKey);

                if (originalAccountBalance == null) {

                    invalidIncomeEdit = true;

                } else {

                    try {

                        // Determine whether the account remains unchanged
                        boolean sameAccount =
                                editingTransaction.accountKey.equals(
                                        transactionAccountName.getTag());

                        if (sameAccount) {

                            // Calculate the difference between both amounts
                            long incomeDifference = Math.subtractExact(
                                    amountSen,
                                    editingTransaction.amountSen);

                            // Calculate the resulting account balance
                            long resultingBalance = Math.addExact(
                                    originalAccountBalance,
                                    incomeDifference);

                            invalidIncomeEdit = resultingBalance < 0;

                        } else {

                            // Ensure original income can be removed
                            invalidIncomeEdit =
                                    originalAccountBalance
                                            < editingTransaction.amountSen;
                        }

                    } catch (ArithmeticException e) {

                        invalidIncomeEdit = true;
                    }
                }
            }

            // Display insufficient balance warning
            if (insufficientBalance || invalidIncomeEdit) {

                transactionAmount.setError(
                        getString(R.string.finance_insufficient_funds));

            } else if (transactionAmount.getError() != null) {

                // Clear previous warning
                transactionAmount.setError(null);
            }

            // Check all required conditions
            boolean formValid =
                    amountValid
                            && accountValid
                            && categoryValid
                            && !insufficientBalance
                            && !invalidIncomeEdit;

            // Enable or disable Save button
            saveTransactionButton.setEnabled(formValid);

            // Update Save button appearance
            saveTransactionButton.setAlpha(
                    formValid ? 1.0f : 0.5f);
        };

        // Monitor transaction input changes
        TextWatcher incomeFormWatcher = new TextWatcher() {

            @Override
            public void beforeTextChanged(
                    CharSequence s,
                    int start,
                    int count,
                    int after) {
            }

            @Override
            public void onTextChanged(
                    CharSequence s,
                    int start,
                    int before,
                    int count) {
            }

            @Override
            public void afterTextChanged(Editable s) {

                // Revalidate transaction information
                validateIncomeForm.run();
            }
        };

        // Monitor amount, account and category changes
        transactionAmount.addTextChangedListener(
                incomeFormWatcher);

        transactionAccountName.addTextChangedListener(
                incomeFormWatcher);

        transactionCategoryName.addTextChangedListener(
                incomeFormWatcher);

        // Apply initial validation
        validateIncomeForm.run();

        // Handle Save Income and Expense button
        saveTransactionButton.setOnClickListener(v -> {

            // Prevent repeated submissions
            if (!dialog.isShowing() || !v.isEnabled()) {
                return;
            }

            // Recheck transaction validation
            validateIncomeForm.run();

            if (!v.isEnabled()) {
                return;
            }

            // Retrieve selected account identifier
            String key = (String) transactionAccountName.getTag();

            // Retrieve current account balance
            Long balance = existingAccounts.get(key);

            if (balance == null) {
                return;
            }

            // Handle editing separately from adding transactions
            if (isEditMode) {

                try {

                    // Retrieve edited transaction amount
                    String input = transactionAmount.getText()
                            .toString()
                            .replace(",", "")
                            .trim();

                    // Convert Malaysian Ringgit into sen
                    long amountSen = MoneyUtils.parseRinggitToSen(input);

                    // Validate the edited amount according to the financial activity
                    FinancialValidator.validateActivityAmount(
                            type.getActivityType(),
                            amountSen
                    );

                    // Create updated transaction record
                    FinanceTransaction updatedTransaction =
                            new FinanceTransaction(
                                    type,
                                    key,
                                    transactionCategoryName.getText()
                                            .toString(),
                                    amountSen,
                                    selectedDateTime.getTimeInMillis(),
                                    transactionNotes.getText()
                                            .toString()
                                            .trim()
                            );

                    // Safely replace original transaction
                    boolean updated = replaceFinanceTransaction(
                            editingTransaction,
                            updatedTransaction);

                    // Reject unsuccessful modifications
                    if (!updated) {

                        Toast.makeText(
                                this,
                                "Unable to update transaction. Please check the amount and account balances.",
                                Toast.LENGTH_LONG
                        ).show();

                        return;
                    }

                    // Prevent duplicate submission
                    v.setEnabled(false);

                    // Refresh financial dashboard and history
                    updateBalanceVisibility();

                    // Close editing form
                    dialog.dismiss();

                    // Display successful update confirmation
                    Toast.makeText(
                            this,
                            "Transaction updated successfully.",
                            Toast.LENGTH_SHORT
                    ).show();

                } catch (IllegalArgumentException |
                         ArithmeticException e) {

                    transactionAmount.setError(
                            "Please check the amount");
                }

                // Prevent execution of the Add Transaction logic
                return;
            }

            // Prepare updated financial balances
            final long newBalance;
            final long newAssets;
            long newIncome = incomeSen;
            long newExpenses = expensesSen;

            try {

                // Remove thousands separators
                String input = transactionAmount.getText()
                        .toString()
                        .replace(",", "")
                        .trim();

                // Convert Malaysian Ringgit into sen
                long amountSen = MoneyUtils.parseRinggitToSen(input);

                // Validate the amount according to the financial activity
                FinancialValidator.validateActivityAmount(
                        type.getActivityType(),
                        amountSen
                );

                if (isExpense) {

                    // Recheck available account balance
                    if (amountSen > balance) {

                        transactionAmount.setError(
                                getString(R.string.finance_insufficient_funds));

                        return;
                    }

                    // Deduct expense from selected account
                    newBalance = Math.subtractExact(
                            balance, amountSen);

                    // Deduct expense from total assets
                    newAssets = Math.subtractExact(
                            totalBalanceSen, amountSen);

                    // Increase total expenses
                    newExpenses = Math.addExact(
                            expensesSen, amountSen);

                } else {

                    // Add income to selected account
                    newBalance = Math.addExact(
                            balance, amountSen);

                    // Increase total assets
                    newAssets = Math.addExact(
                            totalBalanceSen, amountSen);

                    // Increase total income
                    newIncome = Math.addExact(
                            incomeSen, amountSen);
                }

                // Create a transaction record
                FinanceTransaction transaction =
                        new FinanceTransaction(
                                type,
                                key,
                                transactionCategoryName.getText()
                                        .toString(),
                                amountSen,
                                selectedDateTime.getTimeInMillis(),
                                transactionNotes.getText()
                                        .toString()
                                        .trim()
                        );

                // Store the transaction in memory
                transactionHistory.add(transaction);

            } catch (IllegalArgumentException |
                     ArithmeticException e) {

                transactionAmount.setError(
                        "Please check the amount");

                return;
            }

            // Prevent duplicate submission
            v.setEnabled(false);

            // Update selected account balance
            existingAccounts.put(key, newBalance);

            // Update all financial totals
            totalBalanceSen = newAssets;
            incomeSen = newIncome;
            expensesSen = newExpenses;

            // Preserve updated financial totals
            saveFinanceSession();

            // Refresh dashboard and individual accounts
            updateBalanceVisibility();

            // Close transaction bottom sheet
            dialog.dismiss();

            // Display transaction confirmation
            Toast.makeText(
                    this,
                    isExpense
                            ? getString(R.string.finance_expense_added)
                            : "Income added",
                    Toast.LENGTH_SHORT
            ).show();
        });

        // Expand bottom sheet
        dialog.getBehavior().setState(
                com.google.android.material.bottomsheet
                        .BottomSheetBehavior.STATE_EXPANDED);

        // Display bottom sheet
        dialog.show();
    }

    // Track the currently selected financial account
    private String selectedFinanceAccountKey = null;

    // Handle navigation to the selected account details
    private java.util.function.Consumer<String> openFinanceAccountDetails;

    // Preserve account group expansion states during UI refresh
    private final java.util.Set<String> expandedFinanceAccountGroups =
            new java.util.HashSet<>();

    // Retrieve account keys belonging to the selected account type
    private java.util.List<String> getFinanceAccountKeysByType(
            String accountType) {

        java.util.List<String> accountKeys =
                new java.util.ArrayList<>();

        for (String key : existingAccounts.keySet()) {

            boolean matchesType;

            switch (accountType) {

                case "BANK":
                    matchesType = key.startsWith("BANK_");
                    break;

                case "EWALLET":
                    matchesType = key.startsWith("EWALLET_");
                    break;

                case "CASH":
                    matchesType = key.equals("CASH");
                    break;

                default:
                    throw new IllegalArgumentException(
                            "Unsupported account type: " + accountType);
            }

            if (matchesType) {
                accountKeys.add(key);
            }
        }

        return accountKeys;
    }

    // Refresh transactions belonging to the selected account
    private void updateFinanceAccountDetailsTransactions() {

        // Connect account transaction list
        android.widget.LinearLayout transactionList =
                findViewById(
                        R.id.financeAccountDetailsTransactionsList);

        // Connect account transaction empty state
        TextView emptyMessage =
                findViewById(R.id.tvFinanceAccountDetailsEmpty);

        // Clear the transaction area when no valid account is selected
        if (selectedFinanceAccountKey == null
                || !existingAccounts.containsKey(
                selectedFinanceAccountKey)) {

            transactionList.removeAllViews();
            transactionList.setVisibility(View.GONE);
            emptyMessage.setVisibility(View.GONE);

            return;
        }

        // Protect detailed account transactions before authentication
        if (financeVisit == null || !financeVisit.verified) {

            transactionList.removeAllViews();
            transactionList.setVisibility(View.GONE);

            emptyMessage.setText(
                    "Verify your identity to view transactions");
            emptyMessage.setVisibility(View.VISIBLE);

            return;
        }

        // Retrieve transactions associated with the selected account
        List<FinanceTransaction> accountTransactions =
                getFinanceAccountTransactions(
                        selectedFinanceAccountKey);

        // Determine whether the account has transactions
        boolean hasTransactions =
                !accountTransactions.isEmpty();

        // Restore the standard transaction empty state
        emptyMessage.setText("No transactions yet");

        // Synchronize empty state visibility
        emptyMessage.setVisibility(
                hasTransactions ? View.GONE : View.VISIBLE);

        // Synchronize transaction list visibility
        transactionList.setVisibility(
                hasTransactions ? View.VISIBLE : View.GONE);

        // Render all transactions using the selected account context
        displayFinanceTransactions(
                transactionList,
                accountTransactions.size(),
                accountTransactions,
                selectedFinanceAccountKey);
    }

    // Refresh the selected account name and current balance
    private void updateFinanceAccountDetailsSummary() {

        // Connect account details summary components
        TextView accountName =
                findViewById(R.id.tvFinanceAccountDetailsName);

        TextView accountBalance =
                findViewById(R.id.tvFinanceAccountDetailsBalance);

        // Validate the currently selected account
        if (selectedFinanceAccountKey == null
                || !existingAccounts.containsKey(selectedFinanceAccountKey)) {

            // Clear stale account information
            accountName.setText("");
            accountBalance.setText("RM ••••••");

            return;
        }

        // Retrieve the selected account key
        String key = selectedFinanceAccountKey;

        // Determine the account display name
        String displayName;

        if (key.startsWith("BANK_")) {
            displayName = key.substring("BANK_".length());
        } else if (key.startsWith("EWALLET_")) {
            displayName = key.substring("EWALLET_".length());
        } else if (key.equals("CASH")) {
            displayName = "Cash";
        } else {
            displayName = key;
        }

        // Retrieve the current recorded account balance
        long balanceSen = existingAccounts.get(key);

        // Display account name
        accountName.setText(displayName);

        // Apply the shared financial privacy state
        accountBalance.setText(
                isBalanceVisible
                        ? formatAmount(balanceSen)
                        : "RM ••••••"
        );

        // Synchronize account details visibility icon
        ImageButton visibilityButton =
                findViewById(R.id.btnFinanceAccountDetailsVisibility);

        visibilityButton.setImageResource(
                isBalanceVisible
                        ? R.drawable.ic_finance_visibility
                        : R.drawable.ic_finance_visibility_off
        );

        // Synchronize accessibility description
        visibilityButton.setContentDescription(
                isBalanceVisible
                        ? "Hide financial amounts"
                        : "Show financial amounts"
        );
    }

    // Create a reusable individual account row
    private View createFinanceAccountRow(
            String key,
            long balanceSen,
            android.widget.LinearLayout parent) {

        // Inflate individual account layout
        View row = getLayoutInflater().inflate(
                R.layout.item_finance_account,
                parent,
                false
        );

        // Connect account row components
        android.widget.ImageView icon =
                row.findViewById(R.id.ivFinanceAccountIcon);

        TextView name =
                row.findViewById(R.id.tvFinanceAccountName);

        TextView balance =
                row.findViewById(R.id.tvFinanceAccountBalance);

        // Configure bank account
        if (key.startsWith("BANK_")) {

            name.setText(key.substring("BANK_".length()));

            icon.setImageResource(
                    R.drawable.ic_finance_bank);

            icon.setBackgroundTintList(
                    getColorStateList(
                            R.color.finance_bank_light));

            // Configure e-wallet account
        } else if (key.startsWith("EWALLET_")) {

            name.setText(key.substring("EWALLET_".length()));

            icon.setImageResource(
                    R.drawable.ic_finance_wallet);

            icon.setBackgroundTintList(
                    getColorStateList(
                            R.color.finance_wallet_light));

            // Configure cash account
        } else if (key.equals("CASH")) {

            name.setText("Cash");

            icon.setImageResource(
                    R.drawable.ic_finance_cash);

            icon.setBackgroundTintList(
                    getColorStateList(
                            R.color.finance_cash_light));

        } else {

            // Preserve the account name for unknown types
            name.setText(key);
        }

        // Apply financial amount privacy
        balance.setText(
                isBalanceVisible
                        ? formatAmount(balanceSen)
                        : "RM ••••••"
        );

        // Open details for the selected financial account
        row.setOnClickListener(v -> {
            if (openFinanceAccountDetails != null) {
                openFinanceAccountDetails.accept(key);
            }
        });

        return row;
    }

    // Create an expandable account group
    private View createFinanceAccountGroup(
            String groupName,
            int iconResId,
            int iconBackgroundResId,
            java.util.List<String> accountKeys,
            android.widget.LinearLayout parent) {

        // Inflate reusable account group layout
        View group = getLayoutInflater().inflate(
                R.layout.item_finance_account_group,
                parent,
                false
        );

        // Connect group header components
        View groupHeader =
                group.findViewById(
                        R.id.btnFinanceAccountGroup);

        android.widget.ImageView groupIcon =
                group.findViewById(
                        R.id.ivFinanceAccountGroupIcon);

        TextView groupTitle =
                group.findViewById(
                        R.id.tvFinanceAccountGroupName);

        TextView groupBalance =
                group.findViewById(
                        R.id.tvFinanceAccountGroupBalance);

        android.widget.ImageView expandIcon =
                group.findViewById(
                        R.id.ivFinanceAccountGroupExpand);

        android.widget.LinearLayout groupChildren =
                group.findViewById(
                        R.id.financeAccountGroupChildren);

        // Configure group title and icon
        groupTitle.setText(groupName);

        groupIcon.setImageResource(iconResId);

        groupIcon.setBackgroundTintList(
                getColorStateList(iconBackgroundResId));

        // Calculate the combined account balance
        long groupBalanceSen = 0L;

        for (String key : accountKeys) {

            long accountBalanceSen =
                    existingAccounts.get(key);

            groupBalanceSen = Math.addExact(
                    groupBalanceSen,
                    accountBalanceSen);

            // Reuse the individual account row
            View accountRow = createFinanceAccountRow(
                    key,
                    accountBalanceSen,
                    groupChildren
            );

            groupChildren.addView(accountRow);
        }

        // Apply financial amount privacy
        groupBalance.setText(
                isBalanceVisible
                        ? formatAmount(groupBalanceSen)
                        : "RM ••••••"
        );

        // Restore the previous group expansion state
        boolean initiallyExpanded =
                expandedFinanceAccountGroups.contains(groupName);

        groupChildren.setVisibility(
                initiallyExpanded ? View.VISIBLE : View.GONE);

        expandIcon.setRotation(
                initiallyExpanded ? 180f : 0f);

        // Announce the initial group expansion state
        ViewCompat.setStateDescription(
                groupHeader,
                initiallyExpanded ? "Expanded" : "Collapsed");

        // Handle group expansion and collapse
        groupHeader.setOnClickListener(v -> {

            boolean expanded =
                    expandedFinanceAccountGroups.contains(groupName);

            // Update the stored expansion state
            if (expanded) {

                expandedFinanceAccountGroups.remove(groupName);

            } else {

                expandedFinanceAccountGroups.add(groupName);
            }

            // Update group visibility
            groupChildren.setVisibility(
                    expanded ? View.GONE : View.VISIBLE);

            // Update expansion indicator
            expandIcon.setRotation(
                    expanded ? 0f : 180f);

            // Announce the updated group expansion state
            ViewCompat.setStateDescription(
                    groupHeader,
                    expanded ? "Collapsed" : "Expanded");
        });

        return group;
    }

    // Dynamically generate adaptive account list
    private void updateFinanceAccountList() {

        android.widget.LinearLayout accountList =
                findViewById(R.id.financeAccountList);

        // Clear previous rows to prevent duplication
        accountList.removeAllViews();

        // Retrieve accounts by type
        java.util.List<String> bankAccounts =
                getFinanceAccountKeysByType("BANK");

        java.util.List<String> cashAccounts =
                getFinanceAccountKeysByType("CASH");

        java.util.List<String> walletAccounts =
                getFinanceAccountKeysByType("EWALLET");

        // Render bank accounts
        if (bankAccounts.size() == 1) {

            String key = bankAccounts.get(0);

            accountList.addView(
                    createFinanceAccountRow(
                            key,
                            existingAccounts.get(key),
                            accountList));

        } else if (bankAccounts.size() > 1) {

            accountList.addView(
                    createFinanceAccountGroup(
                            "Bank Accounts",
                            R.drawable.ic_finance_bank,
                            R.color.finance_bank_light,
                            bankAccounts,
                            accountList));
        }

        // Render cash accounts
        for (String key : cashAccounts) {

            accountList.addView(
                    createFinanceAccountRow(
                            key,
                            existingAccounts.get(key),
                            accountList));
        }

        // Render e-wallet accounts
        if (walletAccounts.size() == 1) {

            String key = walletAccounts.get(0);

            accountList.addView(
                    createFinanceAccountRow(
                            key,
                            existingAccounts.get(key),
                            accountList));

        } else if (walletAccounts.size() > 1) {

            accountList.addView(
                    createFinanceAccountGroup(
                            "e-Wallet Accounts",
                            R.drawable.ic_finance_wallet,
                            R.color.finance_wallet_light,
                            walletAccounts,
                            accountList));
        }

        // Preserve accounts with unrecognized types
        for (String key : existingAccounts.keySet()) {

            if (!bankAccounts.contains(key)
                    && !cashAccounts.contains(key)
                    && !walletAccounts.contains(key)) {

                accountList.addView(
                        createFinanceAccountRow(
                                key,
                                existingAccounts.get(key),
                                accountList));
            }
        }
    }


    // Display financial transaction records
    private void displayFinanceTransactions(
            android.widget.LinearLayout container,
            int limit) {

        displayFinanceTransactions(
                container,
                limit,
                transactionHistory);
    }


    // Display transactions from a specified transaction list
    private void displayFinanceTransactions(
            android.widget.LinearLayout container,
            int limit,
            List<FinanceTransaction> transactions) {

        displayFinanceTransactions(
                container,
                limit,
                transactions,
                null);
    }

    // Display transactions with an optional account context
    private void displayFinanceTransactions(
            android.widget.LinearLayout container,
            int limit,
            List<FinanceTransaction> transactions,
            String accountContextKey) {

        // Clear previous rows to prevent duplication
        container.removeAllViews();


        // Create a copy of the supplied transactions
        List<FinanceTransaction> sortedTransactions =
                new java.util.ArrayList<>(transactions);


        // Prioritize recently recorded transactions
        java.util.Collections.reverse(sortedTransactions);

        // Sort transactions by date and time, newest first
        java.util.Collections.sort(
                sortedTransactions,
                (a, b) -> Long.compare(
                        b.timestampMillis,
                        a.timestampMillis)
        );

        // Follow user's device time format
        java.text.DateFormat timeFormat =
                android.text.format.DateFormat.getTimeFormat(this);

        // Determine number of transactions to display
        int count = Math.min(limit, sortedTransactions.size());

        // Track the date of the previous transaction group
        java.time.LocalDate previousTransactionDate = null;

        // Use the device time zone for transaction date grouping
        java.time.ZoneId transactionZone =
                java.time.ZoneId.systemDefault();

        // Generate transaction rows
        for (int i = 0; i < count; i++) {

            FinanceTransaction transaction =
                    sortedTransactions.get(i);

            // Determine the local date of the current transaction
            java.time.LocalDate currentTransactionDate =
                    java.time.Instant
                            .ofEpochMilli(transaction.timestampMillis)
                            .atZone(transactionZone)
                            .toLocalDate();

            // Insert a header when a new date group begins
            if (!currentTransactionDate.equals(previousTransactionDate)) {

                TextView dateHeader =
                        (TextView) getLayoutInflater().inflate(
                                R.layout.item_finance_transaction_date_header,
                                container,
                                false
                        );

                dateHeader.setText(
                        formatFinanceTransactionDateHeader(
                                currentTransactionDate));

                // Identify the date header for accessibility services
                androidx.core.view.ViewCompat.setAccessibilityHeading(
                        dateHeader, true);

                // Add the date header before its transaction rows
                container.addView(dateHeader);

                // Update the current date group
                previousTransactionDate = currentTransactionDate;
            }

            // Inflate transaction row layout
            View row = getLayoutInflater().inflate(
                    R.layout.item_finance_transaction,
                    container,
                    false
            );

            // Connect transaction row components
            android.widget.ImageView icon =
                    row.findViewById(R.id.ivFinanceHistoryIcon);

            TextView category =
                    row.findViewById(R.id.tvFinanceHistoryCategory);

            TextView account =
                    row.findViewById(R.id.tvFinanceHistoryAccount);

            TextView amount =
                    row.findViewById(R.id.tvFinanceHistoryAmount);

            TextView dateTime =
                    row.findViewById(R.id.tvFinanceHistoryDateTime);

            // Identify transaction type
            boolean isExpense =
                    transaction.type == TransactionType.EXPENSE;

            boolean isTransfer =
                    transaction.type == TransactionType.TRANSFER;

            // Retrieve source account display name
            String accountName = transaction.accountKey;

            if (accountName.startsWith("BANK_")) {

                accountName = accountName.substring(
                        "BANK_".length());

            } else if (accountName.startsWith("EWALLET_")) {

                accountName = accountName.substring(
                        "EWALLET_".length());

            } else if (accountName.equals("CASH")) {

                accountName = "Cash";
            }

            // Display transfer transaction
            if (isTransfer) {

                // Display transfer label according to account context
                if (accountContextKey == null) {

                    category.setText("Transfer");

                } else if (accountContextKey.equals(
                        transaction.accountKey)) {

                    category.setText("Outgoing Transfer");

                } else if (accountContextKey.equals(
                        transaction.destinationAccountKey)) {

                    category.setText("Incoming Transfer");

                } else {

                    category.setText("Transfer");
                }

                // Retrieve destination account display name
                String destinationName =
                        transaction.destinationAccountKey;

                if (destinationName == null) {

                    destinationName = "Unknown account";

                } else if (destinationName.startsWith("BANK_")) {

                    destinationName = destinationName.substring(
                            "BANK_".length());

                } else if (destinationName.startsWith("EWALLET_")) {

                    destinationName = destinationName.substring(
                            "EWALLET_".length());

                } else if (destinationName.equals("CASH")) {

                    destinationName = "Cash";
                }

                // Determine transfer direction for the current account
                boolean isOutgoingTransfer =
                        accountContextKey != null
                                && accountContextKey.equals(
                                transaction.accountKey);

                boolean isIncomingTransfer =
                        accountContextKey != null
                                && accountContextKey.equals(
                                transaction.destinationAccountKey);

                // Display context-specific transfer description
                String transferDescription;

                if (isOutgoingTransfer) {

                    transferDescription = "To " + destinationName;

                } else if (isIncomingTransfer) {

                    transferDescription = "From " + accountName;

                } else {

                    transferDescription =
                            accountName + " → " + destinationName;
                }

                // Display transfer fee only for global history
                // or the account responsible for the deduction
                if (transaction.transferFeeSen > 0
                        && !isIncomingTransfer) {

                    transferDescription +=
                            (isOutgoingTransfer
                                    ? "\nIncludes transfer fee: "
                                    : "\nTransfer fee: ")
                                    + (isBalanceVisible
                                    ? formatAmount(transaction.transferFeeSen)
                                    : "RM ••••••");
                }

                // Allow multiple lines for transfer information
                account.setSingleLine(false);
                account.setMaxLines(5);
                account.setText(transferDescription);

                // Configure transfer icon
                icon.setImageResource(
                        R.drawable.ic_finance_transfer);

                icon.setBackgroundTintList(
                        android.content.res.ColorStateList.valueOf(
                                android.graphics.Color.parseColor(
                                        "#E8F1FC")));

                // Apply semantic colour according to transfer direction
                if (isOutgoingTransfer) {

                    amount.setTextColor(
                            getColor(R.color.finance_expense));

                } else if (isIncomingTransfer) {

                    amount.setTextColor(
                            getColor(R.color.finance_income));

                } else {

                    amount.setTextColor(
                            getColor(R.color.finance_transfer));
                }

                // Display transfer amount according to account context
                if (!isBalanceVisible) {

                    amount.setText("RM ••••••");

                } else if (accountContextKey == null) {

                    // Display neutral amount in global transaction history
                    amount.setText(
                            formatAmount(transaction.amountSen));

                } else if (accountContextKey.equals(
                        transaction.accountKey)) {

                    // Include transfer fee in the source account deduction
                    long totalDeductionSen = MoneyUtils.add(
                            transaction.amountSen,
                            transaction.transferFeeSen);

                    amount.setText(
                            "−" + formatAmount(totalDeductionSen));

                } else if (accountContextKey.equals(
                        transaction.destinationAccountKey)) {

                    // Display the amount received by the destination account
                    amount.setText(
                            "+" + formatAmount(transaction.amountSen));

                } else {

                    // Preserve neutral display for an unrelated context
                    amount.setText(
                            formatAmount(transaction.amountSen));
                }

            } else {

                // Display income or expense category

                category.setText(transaction.category);

                // Display account name
                account.setText(accountName);

                // Configure transaction icon and color
                if (isExpense) {

                    icon.setImageResource(
                            R.drawable.ic_finance_expense);

                    icon.setBackgroundTintList(
                            getColorStateList(
                                    R.color.finance_expense_light));

                    amount.setTextColor(
                            getColor(R.color.finance_expense_save_tint));

                } else {

                    icon.setImageResource(
                            R.drawable.ic_finance_income);

                    icon.setBackgroundTintList(
                            getColorStateList(
                                    R.color.finance_income_light));

                    amount.setTextColor(
                            android.graphics.Color.parseColor("#127651"));
                }

                // Respect financial amount visibility
                if (isBalanceVisible) {

                    String prefix = isExpense ? "- " : "+ ";

                    amount.setText(
                            prefix + formatAmount(transaction.amountSen));

                } else {

                    amount.setText("RM ••••••");
                }
            }

            // Retrieve transaction date and time
            java.util.Date transactionDate =
                    new java.util.Date(transaction.timestampMillis);

            // Format transaction date and time

            // Display only the time because the date is grouped above
            dateTime.setText(timeFormat.format(transactionDate));

            // Enable transaction row interaction
            row.setClickable(true);
            row.setFocusable(true);

            // Open selected transaction details
            row.setOnClickListener(v ->
                    showFinanceTransactionDetails(transaction));

            // Add transaction row to the container
            container.addView(row);
        }
    }

    // Refresh recent transactions on the dashboard
    // Format the transaction date group header
    private String formatFinanceTransactionDateHeader(
            java.time.LocalDate transactionDate) {

        java.time.LocalDate today =
                java.time.LocalDate.now();

        java.time.format.DateTimeFormatter formatter =
                java.time.format.DateTimeFormatter.ofPattern(
                        "d MMMM yyyy",
                        java.util.Locale.ENGLISH);

        String formattedDate =
                transactionDate.format(formatter);

        // Identify today's transactions
        if (transactionDate.equals(today)) {
            return "Today, " + formattedDate;
        }

        // Identify yesterday's transactions
        if (transactionDate.equals(today.minusDays(1))) {
            return "Yesterday, " + formattedDate;
        }

        // Display the complete date for other transactions
        return formattedDate;
    }

    // Convert account identifiers into readable account names
    private static String getFinanceAccountDisplayName(String key) {

        // Handle missing account information
        if (key == null || key.trim().isEmpty()) {
            return "Unknown account";
        }

        // Retrieve bank account name
        if (key.startsWith("BANK_")) {
            return key.substring("BANK_".length());
        }

        // Retrieve e-wallet account name
        if (key.startsWith("EWALLET_")) {
            return key.substring("EWALLET_".length());
        }

        // Display cash account name
        if (key.equals("CASH")) {
            return "Cash";
        }

        // Return original account name
        return key;
    }

    // Shared financial authentication request
    private Runnable requestFinanceAuthentication;

    // Safely adjust a temporary account balance
    private void adjustFinanceAccountBalance(
            java.util.Map<String, Long> balances,
            String accountKey,
            long adjustmentSen) {

        // Retrieve existing account balance
        Long currentBalance = balances.get(accountKey);

        // Reject missing accounts
        if (currentBalance == null) {

            throw new IllegalArgumentException(
                    "Account not found");
        }

        // Calculate updated balance safely
        long updatedBalance = Math.addExact(
                currentBalance,
                adjustmentSen);

        // Update temporary account balance
        balances.put(accountKey, updatedBalance);
    }

    // Apply or reverse a transaction's account balance impact
    private void applyFinanceTransactionImpact(
            java.util.Map<String, Long> balances,
            FinanceTransaction transaction,
            boolean reverse) {

        // Determine adjustment direction
        long amount = reverse
                ? Math.negateExact(transaction.amountSen)
                : transaction.amountSen;

        switch (transaction.type) {

            case INCOME:

                adjustFinanceAccountBalance(
                        balances,
                        transaction.accountKey,
                        amount);

                break;

            case EXPENSE:

                adjustFinanceAccountBalance(
                        balances,
                        transaction.accountKey,
                        Math.negateExact(amount));

                break;

            case TRANSFER:

                // Determine transfer fee adjustment
                long fee = reverse
                        ? Math.negateExact(transaction.transferFeeSen)
                        : transaction.transferFeeSen;

                // Calculate total source account deduction
                long total = Math.addExact(amount, fee);

                // Adjust source account
                adjustFinanceAccountBalance(
                        balances,
                        transaction.accountKey,
                        Math.negateExact(total));

                // Adjust destination account
                adjustFinanceAccountBalance(
                        balances,
                        transaction.destinationAccountKey,
                        amount);

                break;
        }
    }

    // Apply or reverse a transaction's financial totals
    private void applyFinanceTotalsImpact(
            long[] totals,
            FinanceTransaction transaction,
            boolean reverse) {

        // Determine adjustment direction
        long amount = reverse
                ? Math.negateExact(transaction.amountSen)
                : transaction.amountSen;

        switch (transaction.type) {

            case INCOME:

                // Adjust total assets
                totals[0] = Math.addExact(
                        totals[0], amount);

                // Adjust total income
                totals[1] = Math.addExact(
                        totals[1], amount);

                break;

            case EXPENSE:

                // Adjust total assets
                totals[0] = Math.subtractExact(
                        totals[0], amount);

                // Adjust total expenses
                totals[2] = Math.addExact(
                        totals[2], amount);

                break;

            case TRANSFER:

                // Determine transfer fee adjustment
                long fee = reverse
                        ? Math.negateExact(transaction.transferFeeSen)
                        : transaction.transferFeeSen;

                // Adjust total assets using transfer fee only
                totals[0] = Math.subtractExact(
                        totals[0], fee);

                // Record transfer fee as an expense
                totals[2] = Math.addExact(
                        totals[2], fee);

                break;
        }
    }


    // Delete a transaction and reverse its financial impact
    private boolean deleteFinanceTransaction(FinanceTransaction transaction) {

        if (transaction == null) {
            return false;
        }

        int transactionIndex = transactionHistory.indexOf(transaction);

        if (transactionIndex < 0) {
            return false;
        }

        // Create temporary account balances for safe validation
        java.util.Map<String, Long> temporaryBalances =
                new java.util.LinkedHashMap<>(existingAccounts);

        // Create temporary financial totals
        long[] temporaryTotals = {
                totalBalanceSen,
                incomeSen,
                expensesSen
        };

        // Reverse the original financial impact safely
        try {

            applyFinanceTransactionImpact(
                    temporaryBalances, transaction, true);

            applyFinanceTotalsImpact(
                    temporaryTotals, transaction, true);

            // Prevent negative account balances
            for (long balance : temporaryBalances.values()) {
                if (balance < 0L) {
                    return false;
                }
            }

            // Prevent negative financial totals
            for (long total : temporaryTotals) {
                if (total < 0L) {
                    return false;
                }
            }

        } catch (ArithmeticException | IllegalArgumentException e) {
            return false;
        }

        // Commit validated account balances
        existingAccounts.clear();
        existingAccounts.putAll(temporaryBalances);

        // Commit validated financial totals
        totalBalanceSen = temporaryTotals[0];
        incomeSen = temporaryTotals[1];
        expensesSen = temporaryTotals[2];

        // Remove the original transaction record
        transactionHistory.remove(transactionIndex);

        // Preserve updated financial totals
        saveFinanceSession();

        return true;
    }


    // Safely replace an existing financial transaction
    private boolean replaceFinanceTransaction(
            FinanceTransaction original,
            FinanceTransaction updated) {

        // Validate transaction references and types
        if (original == null
                || updated == null
                || original.type != updated.type
                || updated.amountSen <= 0
                || updated.transferFeeSen < 0) {

            return false;
        }

        // Prevent transfers between the same account
        if (updated.type == TransactionType.TRANSFER
                && (updated.destinationAccountKey == null
                || updated.destinationAccountKey.equals(
                updated.accountKey))) {

            return false;
        }

        // Locate original transaction
        int transactionIndex =
                transactionHistory.indexOf(original);

        // Reject missing transaction records
        if (transactionIndex < 0) {

            return false;
        }

        // Create temporary account balances
        java.util.Map<String, Long> temporaryBalances =
                new java.util.LinkedHashMap<>(existingAccounts);

        // Create temporary financial totals
        long[] temporaryTotals = {
                totalBalanceSen,
                incomeSen,
                expensesSen
        };

        try {

            // Reverse original transaction
            applyFinanceTransactionImpact(
                    temporaryBalances, original, true);

            applyFinanceTotalsImpact(
                    temporaryTotals, original, true);

            // Apply updated transaction
            applyFinanceTransactionImpact(
                    temporaryBalances, updated, false);

            applyFinanceTotalsImpact(
                    temporaryTotals, updated, false);

            // Validate all resulting account balances
            for (long balance : temporaryBalances.values()) {

                if (balance < 0) {

                    return false;
                }
            }

            // Validate all resulting financial totals
            for (long total : temporaryTotals) {

                if (total < 0) {

                    return false;
                }
            }

        } catch (ArithmeticException |
                 IllegalArgumentException e) {

            // Reject invalid financial calculations
            return false;
        }

        // Commit validated account balances
        existingAccounts.clear();
        existingAccounts.putAll(temporaryBalances);

        // Commit validated financial totals
        totalBalanceSen = temporaryTotals[0];
        incomeSen = temporaryTotals[1];
        expensesSen = temporaryTotals[2];

        // Replace original transaction without duplication
        transactionHistory.set(transactionIndex, updated);

        // Preserve updated financial totals
        saveFinanceSession();

        return true;
    }

    // Open the appropriate transaction editing form
    private void openEditTransaction(FinanceTransaction transaction) {

        // Prevent invalid transaction references
        if (transaction == null) {
            return;
        }

        // Open the editing form based on the original transaction type
        switch (transaction.type) {

            case INCOME:
            case EXPENSE:
                showTransactionBottomSheet(
                        transaction.type,
                        transaction);
                break;

            case TRANSFER:
                showTransferBottomSheet(transaction);
                break;
        }
    }

    // Display transaction deletion confirmation dialog
    private void showFinanceDeleteConfirmation(
            FinanceTransaction transaction,
            BottomSheetDialog detailsDialog) {

        // Prevent invalid transaction deletion
        if (transaction == null) {
            return;
        }

        // Create custom deletion confirmation dialog
        android.app.Dialog deleteDialog =
                new android.app.Dialog(this);

        // Load custom confirmation layout
        deleteDialog.setContentView(
                R.layout.dialog_finance_delete_transaction);

        // Configure transparent window background
        if (deleteDialog.getWindow() != null) {

            deleteDialog.getWindow().setBackgroundDrawable(
                    new android.graphics.drawable.ColorDrawable(
                            android.graphics.Color.TRANSPARENT));

            // Configure responsive dialog dimensions
            deleteDialog.getWindow().setLayout(
                    (int) (getResources().getDisplayMetrics().widthPixels * 0.90),
                    android.view.ViewGroup.LayoutParams.WRAP_CONTENT);
        }

        // Connect Cancel button
        View cancelDeleteButton = deleteDialog.findViewById(
                R.id.btnFinanceCancelDelete);

        // Cancel deletion without modifying financial data
        cancelDeleteButton.setOnClickListener(v -> {
            deleteDialog.dismiss();
        });


// Connect Confirm Delete button
        View confirmDeleteButton = deleteDialog.findViewById(
                R.id.btnFinanceConfirmDelete);

// Handle confirmed transaction deletion
        confirmDeleteButton.setOnClickListener(v -> {

            // Prevent repeated deletion attempts
            confirmDeleteButton.setEnabled(false);

            // Validate and delete the selected transaction
            if (deleteFinanceTransaction(transaction)) {

                // Refresh financial information
                updateBalanceVisibility();

                // Close confirmation and transaction details
                deleteDialog.dismiss();
                detailsDialog.dismiss();

                // Notify successful deletion
                android.widget.Toast.makeText(
                        this,
                        "Transaction deleted successfully",
                        android.widget.Toast.LENGTH_SHORT
                ).show();

            } else {

                // Allow another attempt after failed deletion
                confirmDeleteButton.setEnabled(true);

                // Notify unsuccessful deletion
                android.widget.Toast.makeText(
                        this,
                        "Unable to delete transaction. Financial data remains unchanged.",
                        android.widget.Toast.LENGTH_LONG
                ).show();
            }
        });


        // Protect deletion confirmation when leaving Finance
        androidx.lifecycle.LifecycleEventObserver deleteObserver =
                (owner, event) -> {

                    // Close confirmation when activity is paused
                    if (event == androidx.lifecycle.Lifecycle.Event.ON_PAUSE
                            && deleteDialog.isShowing()) {

                        deleteDialog.dismiss();
                    }
                };

        // Remove observer when confirmation is dismissed
        deleteDialog.setOnDismissListener(ignored ->
                getLifecycle().removeObserver(deleteObserver));

        // Monitor activity lifecycle changes
        getLifecycle().addObserver(deleteObserver);

        // Allow cancellation using Back or outside touch
        deleteDialog.setCancelable(true);
        deleteDialog.setCanceledOnTouchOutside(true);

        // Display deletion confirmation dialog
        deleteDialog.show();


    }

    // Display selected transaction details
    private void showFinanceTransactionDetails(FinanceTransaction transaction) {

        // Prevent invalid transaction details
        if (transaction == null) {
            return;
        }

        // Request authentication when not yet verified
        if (!financeVisit.verified) {

            if (requestFinanceAuthentication == null) {
                return;
            }

            // Remember the selected transaction
            financeVisit.pendingDetailsTransaction = transaction;

            // Prevent opening the history page simultaneously
            financeVisit.openHistoryAfterUnlock = false;

            // Request financial authentication
            requestFinanceAuthentication.run();

            return;
        }

        // Reveal financial amounts if previously hidden
        if (!isBalanceVisible) {

            isBalanceVisible = true;
            updateBalanceVisibility();
        }

        // Create transaction details bottom sheet
        BottomSheetDialog dialog = new BottomSheetDialog(this);

        // Load transaction details layout
        dialog.setContentView(
                R.layout.bottom_sheet_finance_transaction_details);

        // Protect transaction details when leaving Finance
        androidx.lifecycle.LifecycleEventObserver detailsObserver =
                (owner, event) -> {

                    // Close transaction details when activity is paused
                    if (event == androidx.lifecycle.Lifecycle.Event.ON_PAUSE
                            && dialog.isShowing()) {

                        dialog.dismiss();
                    }
                };

        // Remove observer when transaction details are dismissed
        dialog.setOnDismissListener(ignored ->
                getLifecycle().removeObserver(detailsObserver));

        // Monitor activity lifecycle changes
        getLifecycle().addObserver(detailsObserver);

        // Connect Edit Transaction button
        View editTransactionButton = dialog.findViewById(
                R.id.btnFinanceEditTransaction);

        // Enable transaction editing
        editTransactionButton.setEnabled(true);

        // Handle Edit Transaction button
        editTransactionButton.setOnClickListener(v -> {

            // Close transaction details
            dialog.dismiss();

            // Open the appropriate editing form
            openEditTransaction(transaction);
        });

        // Connect Delete Transaction button
        View deleteTransactionButton = dialog.findViewById(
                R.id.btnFinanceDeleteTransaction);

        // Enable transaction deletion
        deleteTransactionButton.setEnabled(true);

        // Handle Delete Transaction button
        deleteTransactionButton.setOnClickListener(v -> {

            // Display deletion confirmation
            showFinanceDeleteConfirmation(transaction, dialog);
        });

        // Connect transaction summary components
        TextView detailsType = dialog.findViewById(
                R.id.tvFinanceDetailsType);

        TextView detailsAmount = dialog.findViewById(
                R.id.tvFinanceDetailsAmount);

        // Connect transaction information containers
        View standardLayout = dialog.findViewById(
                R.id.layoutFinanceDetailsStandard);

        View transferLayout = dialog.findViewById(
                R.id.layoutFinanceDetailsTransfer);

        // Identify transaction type
        boolean isExpense =
                transaction.type == TransactionType.EXPENSE;

        boolean isTransfer =
                transaction.type == TransactionType.TRANSFER;

        // Configure transaction title and amount prefix
        String amountPrefix;

        if (isTransfer) {

            detailsType.setText("Transfer");
            amountPrefix = "";

        } else if (isExpense) {

            detailsType.setText("Expense");
            amountPrefix = "- ";

        } else {

            detailsType.setText("Income");
            amountPrefix = "+ ";
        }

        // Display transaction amount
        detailsAmount.setText(
                isBalanceVisible
                        ? amountPrefix + formatAmount(transaction.amountSen)
                        : "RM ••••••");

        // Display appropriate transaction information
        standardLayout.setVisibility(
                isTransfer ? View.GONE : View.VISIBLE);

        transferLayout.setVisibility(
                isTransfer ? View.VISIBLE : View.GONE);

        // Display selected transaction information

        // Display income and expense information
        if (!isTransfer) {

            // Connect transaction category
            TextView detailsCategory = dialog.findViewById(
                    R.id.tvFinanceDetailsCategory);

            // Connect transaction account
            TextView detailsAccount = dialog.findViewById(
                    R.id.tvFinanceDetailsAccount);

            // Display selected transaction category
            detailsCategory.setText(transaction.category);

            // Display readable account name
            detailsAccount.setText(
                    getFinanceAccountDisplayName(
                            transaction.accountKey));
        }

        // Display transfer information

        // Display transfer transaction details
        if (isTransfer) {

            // Connect source and destination accounts
            TextView detailsFrom = dialog.findViewById(
                    R.id.tvFinanceDetailsFrom);

            TextView detailsTo = dialog.findViewById(
                    R.id.tvFinanceDetailsTo);

            // Connect transfer fee components
            View detailsFeeLayout = dialog.findViewById(
                    R.id.layoutFinanceDetailsFee);

            TextView detailsFee = dialog.findViewById(
                    R.id.tvFinanceDetailsFee);

            // Connect total deduction
            TextView detailsTotal = dialog.findViewById(
                    R.id.tvFinanceDetailsTotal);

            // Display source account name
            detailsFrom.setText(
                    getFinanceAccountDisplayName(
                            transaction.accountKey));

            // Display destination account name
            detailsTo.setText(
                    getFinanceAccountDisplayName(
                            transaction.destinationAccountKey));

            // Display transfer fee only when applicable
            detailsFeeLayout.setVisibility(
                    transaction.transferFeeSen > 0
                            ? View.VISIBLE
                            : View.GONE);

            // Calculate total deduction including transfer fee
            long totalDeductionSen = Math.addExact(
                    transaction.amountSen,
                    transaction.transferFeeSen);

            // Respect financial amount visibility
            if (isBalanceVisible) {

                detailsFee.setText(
                        formatAmount(transaction.transferFeeSen));

                detailsTotal.setText(
                        formatAmount(totalDeductionSen));

            } else {

                // Hide sensitive financial amounts
                detailsFee.setText("RM ••••••");
                detailsTotal.setText("RM ••••••");
            }
        }

        // Display transaction date and time

        // Connect transaction date and time
        TextView detailsDate = dialog.findViewById(
                R.id.tvFinanceDetailsDate);

        TextView detailsTime = dialog.findViewById(
                R.id.tvFinanceDetailsTime);

// Retrieve original transaction timestamp
        java.util.Date transactionDate =
                new java.util.Date(transaction.timestampMillis);

// Configure transaction date format
        java.text.SimpleDateFormat dateFormat =
                new java.text.SimpleDateFormat(
                        "dd MMM yyyy",
                        java.util.Locale.ENGLISH
                );

// Follow user's device time format
        java.text.DateFormat timeFormat =
                android.text.format.DateFormat.getTimeFormat(this);

// Display original transaction date
        detailsDate.setText(
                dateFormat.format(transactionDate));

// Display original transaction time
        detailsTime.setText(
                timeFormat.format(transactionDate));

// Connect transaction notes
        TextView detailsNotes = dialog.findViewById(
                R.id.tvFinanceDetailsNotes);

// Retrieve saved transaction notes
        String notes = transaction.notes == null
                ? "" : transaction.notes.trim();

// Handle empty transaction notes
        if (notes.isEmpty()) {

            detailsNotes.setText(
                    R.string.finance_details_no_notes);

            detailsNotes.setTextColor(
                    android.graphics.Color.parseColor("#64748B"));

        } else {

            // Display original transaction notes
            detailsNotes.setText(notes);

            detailsNotes.setTextColor(
                    android.graphics.Color.parseColor("#172B45"));
        }

        // Expand bottom sheet
        dialog.getBehavior().setState(
                com.google.android.material.bottomsheet
                        .BottomSheetBehavior.STATE_EXPANDED);

        // Display bottom sheet
        dialog.show();
    }

    // Retrieve transactions associated with the selected account
    private java.util.List<FinanceTransaction> getFinanceAccountTransactions(
            String accountKey) {

        java.util.List<FinanceTransaction> accountTransactions =
                new java.util.ArrayList<>();

        // Validate the requested account
        if (accountKey == null
                || !existingAccounts.containsKey(accountKey)) {
            return accountTransactions;
        }

        // Filter transactions associated with the account
        for (FinanceTransaction transaction : transactionHistory) {

            boolean isSourceAccount =
                    accountKey.equals(transaction.accountKey);

            boolean isDestinationAccount =
                    transaction.type == TransactionType.TRANSFER
                            && accountKey.equals(
                            transaction.destinationAccountKey);

            if (isSourceAccount || isDestinationAccount) {
                accountTransactions.add(transaction);
            }
        }

        // Sort transactions from newest to oldest
        accountTransactions.sort(
                (first, second) -> Long.compare(
                        second.timestampMillis,
                        first.timestampMillis));

        return accountTransactions;
    }

    private void updateRecentTransactions() {

        // Connect the Recent Transactions card
        View recentTransactionsCard =
                findViewById(R.id.financeRecentTransactionsCard);

        // Display the card only when financial accounts exist
        recentTransactionsCard.setVisibility(
                existingAccounts.isEmpty()
                        ? View.GONE
                        : View.VISIBLE);

        // Retrieve transaction history page
        View historyPage =
                findViewById(R.id.financeTransactionHistoryPage);

        // Connect complete transaction list
        android.widget.LinearLayout allTransactionsList =
                findViewById(R.id.financeAllTransactionsList);

        // Connect transaction count
        TextView historyCount =
                findViewById(R.id.tvFinanceHistoryCount);

        // Protect complete transaction history when not authenticated
        if (financeVisit == null || !financeVisit.verified) {

            allTransactionsList.removeAllViews();
            historyCount.setText("");

            // Return to Overview if the protected page is visible
            if (historyPage.getVisibility() == View.VISIBLE) {

                findViewById(R.id.btnFinanceHistoryBack)
                        .performClick();
            }

        } else if (historyPage.getVisibility() == View.VISIBLE) {

            // Retrieve total number of transactions
            int totalTransactions = transactionHistory.size();

            // Display transaction count
            historyCount.setText(
                    totalTransactions
                            + (totalTransactions == 1
                            ? " transaction"
                            : " transactions"));

            // Display all transactions without a record limit
            displayFinanceTransactions(
                    allTransactionsList,
                    totalTransactions);
        }

        android.widget.LinearLayout transactionList =
                findViewById(R.id.financeRecentTransactionsList);

        TextView emptyMessage =
                findViewById(R.id.tvFinanceEmptyTransactions);

        // Determine whether to display the transaction empty state
        boolean showTransactionEmptyState =
                !existingAccounts.isEmpty()
                        && transactionHistory.isEmpty();

        // Synchronize the empty state message
        emptyMessage.setVisibility(
                showTransactionEmptyState
                        ? View.VISIBLE
                        : View.GONE);

        // Synchronize the first transaction action
        View addFirstTransactionButton =
                findViewById(R.id.btnFinanceAddFirstTransaction);

        addFirstTransactionButton.setVisibility(
                showTransactionEmptyState
                        ? View.VISIBLE
                        : View.GONE);


        // Limit recent transactions to five records
        final int recentLimit = 5;

        // Display the latest five transactions
        displayFinanceTransactions(
                transactionList, recentLimit);

        // Connect View All button
        View viewAllButton =
                findViewById(R.id.btnFinanceViewAll);

        // Show View All when additional transactions exist
        viewAllButton.setVisibility(
                transactionHistory.size() > recentLimit
                        ? View.VISIBLE
                        : View.GONE
        );
    }

    // Display the transfer bottom sheet
    private void showTransferBottomSheet() {
        showTransferBottomSheet(null);
    }

    // Support adding and editing transfer transactions
    private void showTransferBottomSheet(
            FinanceTransaction editingTransaction) {

        // Determine whether the form is in edit mode
        final boolean isEditMode = editingTransaction != null;

        BottomSheetDialog dialog = new BottomSheetDialog(this);

        // Load transfer layout
        dialog.setContentView(
                R.layout.bottom_sheet_finance_transfer);

        // Configure transfer title when editing
        TextView transferTitle = dialog.findViewById(
                R.id.tvFinanceTransferTitle);

        if (isEditMode) {

            transferTitle.setText(
                    R.string.finance_edit_transfer);
        }

        // Connect transfer amount input
        EditText transferAmount = dialog.findViewById(
                R.id.etFinanceTransferAmount);

        // Connect optional transfer fee input
        EditText transferFee = dialog.findViewById(
                R.id.etFinanceTransferFee);

        // Apply automatic financial amount formatting
        setupFinanceAmountInput(transferAmount);
        setupFinanceAmountInput(transferFee);

        // Populate original transfer amounts when editing
        if (isEditMode) {

            // Restore original transfer amount
            transferAmount.setText(
                    String.valueOf(editingTransaction.amountSen));

            // Restore original transfer fee
            transferFee.setText(
                    String.valueOf(editingTransaction.transferFeeSen));
        }

        // Connect total deduction display
        TextView transferTotal = dialog.findViewById(
                R.id.tvFinanceTransferTotal);

        // Calculate total deduction automatically
        Runnable updateTransferTotal = () -> {

            try {
                // Extract transfer amount in sen
                String amountDigits = transferAmount.getText()
                        .toString()
                        .replaceAll("[^0-9]", "");

                // Extract transfer fee in sen
                String feeDigits = transferFee.getText()
                        .toString()
                        .replaceAll("[^0-9]", "");

                // Convert sen digits, treating empty inputs as zero
                long amountSen = MoneyUtils.parseSenDigits(amountDigits);

                long feeSen = MoneyUtils.parseSenDigits(feeDigits);

                // Calculate total deduction safely
                long totalSen = Math.addExact(amountSen, feeSen);

                // Display formatted total deduction
                transferTotal.setText(formatAmount(totalSen));

            } catch (IllegalArgumentException | ArithmeticException e) {

                // Handle amounts exceeding supported limits
                transferTotal.setText("Invalid amount");
            }
        };

        // Monitor transfer amount and fee changes
        TextWatcher transferWatcher = new TextWatcher() {

            @Override
            public void beforeTextChanged(
                    CharSequence s,
                    int start,
                    int count,
                    int after) {
            }

            @Override
            public void onTextChanged(
                    CharSequence s,
                    int start,
                    int before,
                    int count) {
            }

            @Override
            public void afterTextChanged(Editable s) {

                updateTransferTotal.run();
            }
        };

        // Apply listener to both amount fields
        transferAmount.addTextChangedListener(transferWatcher);
        transferFee.addTextChangedListener(transferWatcher);

        // Display initial total deduction
        updateTransferTotal.run();

        // Connect transfer account selection buttons
        View transferFromButton = dialog.findViewById(
                R.id.btnFinanceTransferFrom);

        View transferToButton = dialog.findViewById(
                R.id.btnFinanceTransferTo);

        // Connect selected account names
        TextView transferFromName = dialog.findViewById(
                R.id.tvFinanceTransferFrom);

        TextView transferToName = dialog.findViewById(
                R.id.tvFinanceTransferTo);

        // Restore original transfer accounts when editing
        if (isEditMode) {

            // Restore source account
            transferFromName.setTag(
                    editingTransaction.accountKey);

            transferFromName.setText(
                    getFinanceAccountDisplayName(
                            editingTransaction.accountKey));

            transferFromName.setTextColor(
                    Color.parseColor("#172B43"));

            // Restore destination account
            transferToName.setTag(
                    editingTransaction.destinationAccountKey);

            transferToName.setText(
                    getFinanceAccountDisplayName(
                            editingTransaction.destinationAccountKey));

            transferToName.setTextColor(
                    Color.parseColor("#172B43"));
        }

        // Handle source and destination account selection
        View.OnClickListener transferAccountListener = v -> {

            // Require at least two accounts
            if (existingAccounts.size() < 2) {

                Toast.makeText(
                        this,
                        "Please add at least two accounts to transfer money.",
                        Toast.LENGTH_SHORT
                ).show();

                return;
            }

            // Identify which account button was pressed
            boolean selectingFrom = v == transferFromButton;

            TextView selectedAccount = selectingFrom
                    ? transferFromName : transferToName;

            TextView otherAccount = selectingFrom
                    ? transferToName : transferFromName;

            // Retrieve available account identifiers
            java.util.ArrayList<String> availableKeys =
                    new java.util.ArrayList<>(
                            existingAccounts.keySet());

            // Exclude the opposite account only when three or more accounts exist
            if (existingAccounts.size() >= 3) {
                availableKeys.remove(otherAccount.getTag());
            }

            // Prepare account display names
            String[] accountNames =
                    new String[availableKeys.size()];

            for (int i = 0; i < availableKeys.size(); i++) {

                String key = availableKeys.get(i);

                if (key.startsWith("BANK_")) {

                    accountNames[i] =
                            key.substring("BANK_".length());

                } else if (key.startsWith("EWALLET_")) {

                    accountNames[i] =
                            key.substring("EWALLET_".length());

                } else if (key.equals("CASH")) {

                    accountNames[i] = "Cash";

                } else {

                    accountNames[i] = key;
                }
            }

            // Retrieve previously selected account
            int selectedIndex = availableKeys.indexOf(
                    selectedAccount.getTag());

            // Display account selection dialog
            new AlertDialog.Builder(this)
                    .setTitle(selectingFrom
                            ? R.string.finance_transfer_from
                            : R.string.finance_transfer_to)
                    .setSingleChoiceItems(
                            accountNames,
                            selectedIndex,
                            (selectionDialog, which) -> {

                                // Automatically switch accounts when only two accounts exist
                                if (existingAccounts.size() == 2) {

                                    String selectedKey = availableKeys.get(which);

                                    for (String key : existingAccounts.keySet()) {

                                        if (!key.equals(selectedKey)) {

                                            // Update the opposite account identifier
                                            otherAccount.setTag(key);

                                            // Display the opposite account name
                                            otherAccount.setText(
                                                    getFinanceAccountDisplayName(key));

                                            // Apply selected account text color
                                            otherAccount.setTextColor(
                                                    android.graphics.Color.parseColor(
                                                            "#172B45"));

                                            break;
                                        }
                                    }
                                }

                                // Store selected account identifier
                                selectedAccount.setTag(
                                        availableKeys.get(which));

                                // Display selected account name
                                selectedAccount.setText(
                                        accountNames[which]);

                                // Update selected text color
                                selectedAccount.setTextColor(
                                        android.graphics.Color.parseColor(
                                                "#172B45"));

                                // Close selection dialog
                                selectionDialog.dismiss();
                            })
                    .setNegativeButton("Cancel", null)
                    .show();
        };

        // Apply account selection listeners
        transferFromButton.setOnClickListener(
                transferAccountListener);

        transferToButton.setOnClickListener(
                transferAccountListener);

        // Connect transfer date and time buttons
        TextView transferDateButton = dialog.findViewById(
                R.id.btnFinanceTransferDate);

        TextView transferTimeButton = dialog.findViewById(
                R.id.btnFinanceTransferTime);

        // Retrieve current date and time
        java.util.Calendar selectedDateTime =
                java.util.Calendar.getInstance();

        // Restore original transaction date and time when editing
        if (isEditMode) {
            selectedDateTime.setTimeInMillis(
                    editingTransaction.timestampMillis);
        }

        // Configure date format
        java.text.SimpleDateFormat dateFormat =
                new java.text.SimpleDateFormat(
                        "dd MMM yyyy",
                        java.util.Locale.ENGLISH
                );

        // Follow user's device time format
        java.text.DateFormat timeFormat =
                android.text.format.DateFormat.getTimeFormat(this);

        // Display current date
        transferDateButton.setText(
                dateFormat.format(selectedDateTime.getTime()));

        // Display current time
        transferTimeButton.setText(
                timeFormat.format(selectedDateTime.getTime()));

        // Handle transfer date selection
        transferDateButton.setOnClickListener(v -> {

            android.app.DatePickerDialog datePicker =
                    new android.app.DatePickerDialog(
                            this,
                            (view, year, month, dayOfMonth) -> {

                                // Update selected date
                                selectedDateTime.set(
                                        year,
                                        month,
                                        dayOfMonth
                                );

                                // Refresh displayed date
                                transferDateButton.setText(
                                        dateFormat.format(
                                                selectedDateTime.getTime()));
                            },
                            selectedDateTime.get(
                                    java.util.Calendar.YEAR),
                            selectedDateTime.get(
                                    java.util.Calendar.MONTH),
                            selectedDateTime.get(
                                    java.util.Calendar.DAY_OF_MONTH)
                    );

            datePicker.show();
        });

        // Handle transfer time selection
        transferTimeButton.setOnClickListener(v -> {

            android.app.TimePickerDialog timePicker =
                    new android.app.TimePickerDialog(
                            this,
                            (view, hourOfDay, minute) -> {

                                // Update selected time
                                selectedDateTime.set(
                                        java.util.Calendar.HOUR_OF_DAY,
                                        hourOfDay
                                );

                                selectedDateTime.set(
                                        java.util.Calendar.MINUTE,
                                        minute
                                );

                                // Refresh displayed time
                                transferTimeButton.setText(
                                        timeFormat.format(
                                                selectedDateTime.getTime()));
                            },
                            selectedDateTime.get(
                                    java.util.Calendar.HOUR_OF_DAY),
                            selectedDateTime.get(
                                    java.util.Calendar.MINUTE),
                            android.text.format.DateFormat
                                    .is24HourFormat(this)
                    );

            timePicker.show();
        });

        // Connect Confirm Transfer button
        com.google.android.material.button.MaterialButton
                confirmTransferButton = dialog.findViewById(
                R.id.btnFinanceConfirmTransfer);

        // Configure Save Changes button when editing
        if (isEditMode) {

            confirmTransferButton.setText(
                    R.string.finance_save_changes);
        }

        // Validate transfer information
        Runnable validateTransferForm = () -> {

            // Retrieve selected account identifiers
            String fromKey = (String) transferFromName.getTag();
            String toKey = (String) transferToName.getTag();

            // Validate selected accounts
            boolean accountsValid =
                    fromKey != null
                            && toKey != null
                            && !fromKey.equals(toKey)
                            && existingAccounts.containsKey(fromKey)
                            && existingAccounts.containsKey(toKey);

            boolean formValid = false;

            // Clear previous validation warnings
            transferAmount.setError(null);
            transferFee.setError(null);

            try {

                // Retrieve transfer amount in sen
                String amountDigits = transferAmount.getText()
                        .toString()
                        .replaceAll("[^0-9]", "");

                // Retrieve transfer fee in sen
                String feeDigits = transferFee.getText()
                        .toString()
                        .replaceAll("[^0-9]", "");

                long amountSen = MoneyUtils.parseSenDigits(amountDigits);

                long feeSen = MoneyUtils.parseSenDigits(feeDigits);

                // Calculate total deduction safely
                long totalDeductionSen =
                        Math.addExact(amountSen, feeSen);

                // Retrieve source account balance
                Long availableBalance = fromKey == null
                        ? null : existingAccounts.get(fromKey);

                // Check sufficient balance for new transfers
                boolean insufficientBalance =
                        !isEditMode
                                && availableBalance != null
                                && amountSen > 0
                                && totalDeductionSen > availableBalance;

                // Validate resulting balances when editing
                if (isEditMode
                        && accountsValid
                        && amountSen > 0
                        && feeSen >= 0) {

                    // Create temporary account balances
                    java.util.Map<String, Long> temporaryBalances =
                            new java.util.LinkedHashMap<>(existingAccounts);

                    try {

                        // Reverse the original transfer
                        applyFinanceTransactionImpact(
                                temporaryBalances,
                                editingTransaction,
                                true);

                        // Deduct updated amount and fee from source
                        adjustFinanceAccountBalance(
                                temporaryBalances,
                                fromKey,
                                Math.negateExact(totalDeductionSen));

                        // Add updated amount to destination
                        adjustFinanceAccountBalance(
                                temporaryBalances,
                                toKey,
                                amountSen);

                        // Reject any negative resulting account balance
                        for (long balance : temporaryBalances.values()) {

                            if (balance < 0) {

                                insufficientBalance = true;
                                break;
                            }
                        }

                    } catch (ArithmeticException |
                             IllegalArgumentException e) {

                        insufficientBalance = true;
                    }
                }

                // Display insufficient balance warning
                if (insufficientBalance) {

                    transferAmount.setError(
                            getString(R.string.finance_insufficient_funds));
                }

                // Check all transfer requirements
                formValid = accountsValid
                        && amountSen > 0
                        && feeSen >= 0
                        && availableBalance != null
                        && !insufficientBalance;

            } catch (IllegalArgumentException | ArithmeticException e) {

                transferAmount.setError("Invalid amount");
            }

            // Enable or disable Confirm Transfer button
            confirmTransferButton.setEnabled(formValid);

            // Update button appearance
            confirmTransferButton.setAlpha(
                    formValid ? 1.0f : 0.5f);
        };

        // Monitor transfer form changes
        TextWatcher transferValidationWatcher = new TextWatcher() {

            @Override
            public void beforeTextChanged(
                    CharSequence s,
                    int start,
                    int count,
                    int after) {
            }

            @Override
            public void onTextChanged(
                    CharSequence s,
                    int start,
                    int before,
                    int count) {
            }

            @Override
            public void afterTextChanged(Editable s) {

                validateTransferForm.run();
            }
        };

        // Monitor amount and fee changes
        transferAmount.addTextChangedListener(
                transferValidationWatcher);

        transferFee.addTextChangedListener(
                transferValidationWatcher);

        // Monitor account selection changes
        transferFromName.addTextChangedListener(
                transferValidationWatcher);

        transferToName.addTextChangedListener(
                transferValidationWatcher);

        // Apply initial validation
        validateTransferForm.run();

        // Connect optional transfer notes
        EditText transferNotes = dialog.findViewById(
                R.id.etFinanceTransferNotes);

        // Restore original transfer notes when editing
        if (isEditMode) {

            transferNotes.setText(editingTransaction.notes);
        }

        // Handle Confirm Transfer button
        confirmTransferButton.setOnClickListener(v -> {

            // Prevent repeated submissions
            if (!dialog.isShowing() || !v.isEnabled()) {
                return;
            }

            // Revalidate transfer information
            validateTransferForm.run();

            if (!v.isEnabled()) {
                return;
            }

            // Retrieve selected account identifiers
            String fromKey = (String) transferFromName.getTag();
            String toKey = (String) transferToName.getTag();

            // Prevent invalid account selections
            if (fromKey == null
                    || toKey == null
                    || fromKey.equals(toKey)) {
                return;
            }

            // Retrieve current account balances
            Long fromBalance = existingAccounts.get(fromKey);
            Long toBalance = existingAccounts.get(toKey);

            if (fromBalance == null || toBalance == null) {

                Toast.makeText(
                        this,
                        "Please select valid accounts.",
                        Toast.LENGTH_SHORT
                ).show();

                return;
            }

            // Handle editing separately from new transfers
            if (isEditMode) {

                try {

                    // Retrieve updated transfer amount
                    String amountDigits = transferAmount.getText()
                            .toString()
                            .replaceAll("[^0-9]", "");

                    // Retrieve updated transfer fee
                    String feeDigits = transferFee.getText()
                            .toString()
                            .replaceAll("[^0-9]", "");

                    // Convert input into sen
                    long amountSen = MoneyUtils.parseSenDigits(amountDigits);
                    long feeSen = MoneyUtils.parseSenDigits(feeDigits);

                    // Validate the edited transfer amount according to its activity type
                    FinancialValidator.validateActivityAmount(
                            TransactionType.TRANSFER.getActivityType(),
                            amountSen
                    );

                    // Validate the optional transfer fee
                    FinancialValidator.validateNonNegativeAmount(feeSen);

                    // Create updated transfer record
                    FinanceTransaction updatedTransaction =
                            new FinanceTransaction(
                                    TransactionType.TRANSFER,
                                    fromKey,
                                    feeSen > 0
                                            ? getString(R.string.finance_transfer_fee_category)
                                            : "Transfer",
                                    amountSen,
                                    selectedDateTime.getTimeInMillis(),
                                    transferNotes.getText()
                                            .toString().trim(),
                                    toKey,
                                    feeSen
                            );

                    // Safely replace original transfer
                    boolean updated = replaceFinanceTransaction(
                            editingTransaction,
                            updatedTransaction);

                    // Reject unsuccessful modifications
                    if (!updated) {

                        Toast.makeText(
                                this,
                                "Unable to update transfer. Please check the amount and account balances.",
                                Toast.LENGTH_LONG
                        ).show();

                        return;
                    }

                    // Prevent duplicate submission
                    v.setEnabled(false);

                    // Refresh dashboard and transaction history
                    updateBalanceVisibility();

                    // Close editing form
                    dialog.dismiss();

                    // Display successful update confirmation
                    Toast.makeText(
                            this,
                            "Transfer updated successfully.",
                            Toast.LENGTH_SHORT
                    ).show();

                } catch (IllegalArgumentException |
                         ArithmeticException e) {

                    transferAmount.setError(
                            "Please check the transfer amount and fee.");
                }

                // Prevent execution of new transfer logic
                return;
            }

            // Prepare updated financial balances
            final long newFromBalance;
            final long newToBalance;
            final long newTotalAssets;
            final long newExpenses;

            final FinanceTransaction transaction;

            try {

                // Retrieve transfer amount in sen
                String amountDigits = transferAmount.getText()
                        .toString()
                        .replaceAll("[^0-9]", "");

                // Retrieve optional transfer fee in sen
                String feeDigits = transferFee.getText()
                        .toString()
                        .replaceAll("[^0-9]", "");

                long amountSen = MoneyUtils.parseSenDigits(amountDigits);
                long feeSen = MoneyUtils.parseSenDigits(feeDigits);

                // Validate the transfer amount according to its activity type
                FinancialValidator.validateActivityAmount(
                        TransactionType.TRANSFER.getActivityType(),
                        amountSen
                );

                // Validate the optional transfer fee
                FinancialValidator.validateNonNegativeAmount(feeSen);

                // Calculate total deduction
                long totalDeductionSen =
                        Math.addExact(amountSen, feeSen);

                // Recheck sufficient balance
                if (totalDeductionSen > fromBalance) {

                    transferAmount.setError(
                            getString(R.string.finance_insufficient_funds));

                    return;
                }

                // Deduct transfer amount and fee from source account
                newFromBalance = Math.subtractExact(
                        fromBalance, totalDeductionSen);

                // Add transfer amount to destination account
                newToBalance = Math.addExact(
                        toBalance, amountSen);

                // Deduct only the transfer fee from total assets
                newTotalAssets = Math.subtractExact(
                        totalBalanceSen, feeSen);

                // Record transfer fee as an expense
                newExpenses = Math.addExact(
                        expensesSen, feeSen);

                // Create a single transfer transaction record
                transaction = new FinanceTransaction(
                        TransactionType.TRANSFER,
                        fromKey,
                        feeSen > 0
                                ? getString(R.string.finance_transfer_fee_category)
                                : "Transfer",
                        amountSen,
                        selectedDateTime.getTimeInMillis(),
                        transferNotes.getText().toString().trim(),
                        toKey,
                        feeSen
                );

            } catch (IllegalArgumentException |
                     ArithmeticException e) {

                transferAmount.setError(
                        "Please check the transfer amount and fee.");

                return;
            }

            // Prevent duplicate submission
            v.setEnabled(false);

            // Update both account balances
            existingAccounts.put(fromKey, newFromBalance);
            existingAccounts.put(toKey, newToBalance);

            // Update total assets and expenses
            totalBalanceSen = newTotalAssets;
            expensesSen = newExpenses;

            // Store one transfer record in transaction history
            transactionHistory.add(transaction);

            // Preserve updated financial totals
            saveFinanceSession();

            // Refresh dashboard, accounts and transaction history
            updateBalanceVisibility();

            // Close transfer bottom sheet
            dialog.dismiss();

            // Display successful transfer confirmation
            Toast.makeText(
                    this,
                    "Transfer recorded successfully.",
                    Toast.LENGTH_SHORT
            ).show();
        });

        // Expand bottom sheet
        dialog.getBehavior().setState(
                com.google.android.material.bottomsheet
                        .BottomSheetBehavior.STATE_EXPANDED);

        // Display bottom sheet
        dialog.show();
    }

    // Access the shared budget repository
    private final BudgetRepository budgetRepository =
            BudgetRepository.getInstance();

    // Represent the current budget usage status
    private enum BudgetUsageStatus {
        WITHIN_BUDGET,
        APPROACHING_LIMIT,
        CRITICAL_THRESHOLD_REACHED,
        LIMIT_REACHED,
        OVER_BUDGET
    }

    // Determine the budget usage status using actual spending
    private BudgetUsageStatus determineBudgetUsageStatus(
            long spentSen,
            long limitSen,
            int warningThreshold,
            int criticalThreshold
    ) {
        if (spentSen > limitSen) {
            return BudgetUsageStatus.OVER_BUDGET;
        }

        if (spentSen == limitSen) {
            return BudgetUsageStatus.LIMIT_REACHED;
        }

        java.math.BigDecimal actualUsage =
                java.math.BigDecimal.valueOf(spentSen)
                        .multiply(java.math.BigDecimal.valueOf(100));

        java.math.BigDecimal criticalBoundary =
                java.math.BigDecimal.valueOf(limitSen)
                        .multiply(java.math.BigDecimal.valueOf(criticalThreshold));

        java.math.BigDecimal warningBoundary =
                java.math.BigDecimal.valueOf(limitSen)
                        .multiply(java.math.BigDecimal.valueOf(warningThreshold));

        if (actualUsage.compareTo(criticalBoundary) >= 0) {
            return BudgetUsageStatus.CRITICAL_THRESHOLD_REACHED;
        }

        if (actualUsage.compareTo(warningBoundary) >= 0) {
            return BudgetUsageStatus.APPROACHING_LIMIT;
        }

        return BudgetUsageStatus.WITHIN_BUDGET;
    }

    // Resolve the display text for a budget usage status
    private String getBudgetUsageStatusText(
            BudgetUsageStatus status
    ) {

        switch (status) {

            case APPROACHING_LIMIT:
                return "Approaching Limit";

            case CRITICAL_THRESHOLD_REACHED:
                return "Critical Level";

            case LIMIT_REACHED:
                return "Budget Reached";

            case OVER_BUDGET:
                return "Over Budget";

            case WITHIN_BUDGET:
            default:
                return "Within Budget";
        }
    }

    // Resolve the colour resource for a budget usage status
    private int getBudgetUsageStatusColour(
            BudgetUsageStatus status
    ) {

        switch (status) {

            case APPROACHING_LIMIT:
                return R.color.finance_budget_warning;

            case CRITICAL_THRESHOLD_REACHED:
            case LIMIT_REACHED:
            case OVER_BUDGET:
                return R.color.finance_expense;

            case WITHIN_BUDGET:
            default:
                return R.color.finance_primary;
        }
    }

    // Apply a consistent visual state to budget usage information
    private void applyBudgetUsageStatus(
            BudgetUsageStatus status,
            TextView statusView,
            TextView percentageView,
            android.widget.ProgressBar progressBar
    ) {

        // Resolve the actual colour value from the resource ID
        int statusColour =
                androidx.core.content.ContextCompat.getColor(
                        this,
                        getBudgetUsageStatusColour(status));

        // Display the budget usage status
        statusView.setText(getBudgetUsageStatusText(status));
        statusView.setTextColor(statusColour);
        statusView.setVisibility(View.VISIBLE);

        // Synchronize the percentage text colour
        percentageView.setTextColor(statusColour);

        // Synchronize the progress bar colour
        progressBar.setProgressTintList(
                android.content.res.ColorStateList.valueOf(
                        statusColour));
    }

    // Reset budget status visuals when financial amounts are hidden
    private void resetBudgetUsageStatus(
            TextView statusView,
            TextView percentageView,
            android.widget.ProgressBar progressBar
    ) {

        // Clear and hide the budget usage status
        statusView.setText("");
        statusView.setVisibility(View.GONE);

        // Restore the default percentage text colour
        percentageView.setTextColor(
                androidx.core.content.ContextCompat.getColor(
                        this,
                        R.color.finance_text_primary));

        // Restore the default progress bar colour
        progressBar.setProgressTintList(
                android.content.res.ColorStateList.valueOf(
                        androidx.core.content.ContextCompat.getColor(
                                this,
                                R.color.finance_primary)));

        // Clear and hide the actual budget usage progress
        progressBar.setProgress(0);
        progressBar.setVisibility(View.GONE);
    }

    // Calculate total spending within the budget period
    private long calculateOverallBudgetSpentSen(
            BudgetPlan budgetPlan
    ) {

        return calculateBudgetSpentSen(budgetPlan, null);
    }

    // Calculate budget spending with an optional category filter
    private long calculateBudgetSpentSen(
            BudgetPlan budgetPlan,
            String categoryFilter
    ) {

        long totalSpentSen = 0L;

        java.time.ZoneId zoneId =
                java.time.ZoneId.systemDefault();

        // Review recorded financial transactions
        for (FinanceTransaction transaction : transactionHistory) {

            // Convert the transaction timestamp into a local date
            java.time.LocalDate transactionDate =
                    java.time.Instant
                            .ofEpochMilli(transaction.timestampMillis)
                            .atZone(zoneId)
                            .toLocalDate();

            // Exclude transactions outside the effective budget period
            if (!FinancialDateUtils.isDateWithinRange(
                    transactionDate,
                    budgetPlan.getStartDate(),
                    budgetPlan.getEffectiveEndDate()
            )) {
                continue;
            }

            // Exclude transactions from other categories
            if (categoryFilter != null
                    && !categoryFilter.equals(transaction.category)) {
                continue;
            }

            // Include actual expenses
            if (transaction.type == TransactionType.EXPENSE) {

                totalSpentSen = MoneyUtils.add(
                        totalSpentSen,
                        transaction.amountSen);

                // Include transfer fees only
            } else if (transaction.type == TransactionType.TRANSFER) {

                totalSpentSen = MoneyUtils.add(
                        totalSpentSen,
                        transaction.transferFeeSen);
            }
        }

        return totalSpentSen;
    }

    // Track the selected scheduled budget identity
    private String selectedScheduledBudgetId;

    // Open the scheduled budget details page
    private void openScheduledBudgetDetails(
            BudgetPlan scheduledBudget
    ) {

        BudgetPlan currentBudget = budgetRepository.getBudgetById(
                scheduledBudget.getBudgetId());

        if (currentBudget == null || !currentBudget.isScheduled()) {
            return;
        }

        selectedScheduledBudgetId = currentBudget.getBudgetId();

        findViewById(R.id.financeBudgetManagementPage)
                .setVisibility(View.GONE);

        findViewById(R.id.financeBottomNavigation)
                .setVisibility(View.GONE);

        findViewById(R.id.financeScheduledBudgetDetailsPage)
                .setVisibility(View.VISIBLE);

        refreshScheduledBudgetDetails();

        android.widget.ScrollView detailsScroll =
                findViewById(R.id.financeScheduledDetailsScrollView);

        detailsScroll.scrollTo(0, 0);
    }

    // Return to the Budget Management page
    private void closeScheduledBudgetDetails() {

        selectedScheduledBudgetId = null;

        findViewById(R.id.financeScheduledBudgetDetailsPage)
                .setVisibility(View.GONE);

        findViewById(R.id.financeBudgetManagementPage)
                .setVisibility(View.VISIBLE);

        findViewById(R.id.financeBottomNavigation)
                .setVisibility(View.VISIBLE);

        refreshBudgetManagementUI();
    }

    // Track the selected Budget History filters
    private java.time.YearMonth budgetHistoryMonthFilter = null;

    private BudgetPlan.BudgetPeriodType
            budgetHistoryTypeFilter = null;

    // Apply and synchronize Budget History filters
    private void applyBudgetHistoryFilters(
            java.time.YearMonth month,
            BudgetPlan.BudgetPeriodType type
    ) {

        budgetHistoryMonthFilter = month;
        budgetHistoryTypeFilter = type;

        TextView timeFilterButton = findViewById(
                R.id.btnFinanceBudgetHistoryTimeFilter);

        TextView typeFilterButton = findViewById(
                R.id.btnFinanceBudgetHistoryTypeFilter);

        // Synchronize the time filter label
        timeFilterButton.setText(
                month == null
                        ? "All time"
                        : month.format(
                        java.time.format.DateTimeFormatter
                                .ofPattern(
                                        "MMMM yyyy",
                                        java.util.Locale.ENGLISH)));

        // Synchronize the budget type filter label
        String typeLabel;

        if (type == null) {

            typeLabel = "All types";

        } else {

            switch (type) {

                case WEEKLY:
                    typeLabel = "Weekly";
                    break;

                case MONTHLY:
                    typeLabel = "Monthly";
                    break;

                default:
                    typeLabel = "Custom";
                    break;
            }
        }

        typeFilterButton.setText(typeLabel);

        // Refresh matching budgets
        refreshBudgetHistoryUI();

        // Return to the beginning of the filtered list
        android.widget.ScrollView historyScroll =
                findViewById(
                        R.id.financeBudgetHistoryScrollView);

        historyScroll.scrollTo(0, 0);
    }

    // Display the Budget History month and year filter
    private void showBudgetHistoryTimeFilter() {

        java.time.YearMonth currentMonth =
                java.time.YearMonth.now();

        java.time.YearMonth initialMonth =
                budgetHistoryMonthFilter == null
                        ? currentMonth
                        : budgetHistoryMonthFilter;

        // Determine the available year range
        int firstYear = Math.min(
                currentMonth.getYear(),
                initialMonth.getYear());

        int lastYear = Math.max(
                currentMonth.getYear(),
                initialMonth.getYear());

        for (BudgetPlan budget :
                budgetRepository.getArchivedBudgets()) {

            int archiveYear =
                    budget.getEffectiveEndDate().getYear();

            firstYear = Math.min(firstYear, archiveYear);
            lastYear = Math.max(lastYear, archiveYear);
        }

        final int minimumYear = firstYear;
        final int maximumYear = lastYear;

        int[] selectedYear = {
                initialMonth.getYear()
        };

        // Create the filter dialog content
        float density =
                getResources().getDisplayMetrics().density;

        int padding = Math.round(24 * density);
        int buttonSize = Math.round(48 * density);

        LinearLayout content = new LinearLayout(this);

        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(padding, padding, padding, padding);

        // Create the year navigation row
        LinearLayout yearRow = new LinearLayout(this);

        yearRow.setOrientation(LinearLayout.HORIZONTAL);
        yearRow.setGravity(android.view.Gravity.CENTER_VERTICAL);

        android.widget.Button previousYear =
                new android.widget.Button(this);

        previousYear.setText("‹");
        previousYear.setContentDescription("Previous year");

        TextView yearLabel = new TextView(this);

        yearLabel.setTextSize(20);
        yearLabel.setTextColor(
                ContextCompat.getColor(
                        this,
                        R.color.finance_text_primary));

        yearLabel.setGravity(android.view.Gravity.CENTER);

        android.widget.Button nextYear =
                new android.widget.Button(this);

        nextYear.setText("›");
        nextYear.setContentDescription("Next year");

        yearRow.addView(
                previousYear,
                new LinearLayout.LayoutParams(
                        buttonSize, buttonSize));

        yearRow.addView(
                yearLabel,
                new LinearLayout.LayoutParams(
                        0, buttonSize, 1f));

        yearRow.addView(
                nextYear,
                new LinearLayout.LayoutParams(
                        buttonSize, buttonSize));

        content.addView(yearRow);

        // Synchronize year navigation
        Runnable updateYearNavigation = () -> {

            yearLabel.setText(
                    String.valueOf(selectedYear[0]));

            previousYear.setEnabled(
                    selectedYear[0] > minimumYear);

            nextYear.setEnabled(
                    selectedYear[0] < maximumYear);
        };

        previousYear.setOnClickListener(v -> {

            if (selectedYear[0] > minimumYear) {
                selectedYear[0]--;
                updateYearNavigation.run();
            }
        });

        nextYear.setOnClickListener(v -> {

            if (selectedYear[0] < maximumYear) {
                selectedYear[0]++;
                updateYearNavigation.run();
            }
        });

        updateYearNavigation.run();

        // Create the month selection control
        String[] months = {
                "January", "February", "March",
                "April", "May", "June",
                "July", "August", "September",
                "October", "November", "December"
        };

        TextView monthLabel = new TextView(this);
        monthLabel.setText("Month");
        monthLabel.setTextSize(14);
        monthLabel.setPadding(
                0, Math.round(16 * density), 0, 0);

        android.widget.Spinner monthSpinner =
                new android.widget.Spinner(this);

        monthSpinner.setId(View.generateViewId());
        monthSpinner.setMinimumHeight(buttonSize);

        monthLabel.setLabelFor(monthSpinner.getId());

        ArrayAdapter<String> monthAdapter =
                new ArrayAdapter<>(
                        this,
                        android.R.layout.simple_spinner_item,
                        months);

        monthAdapter.setDropDownViewResource(
                android.R.layout.simple_spinner_dropdown_item);

        monthSpinner.setAdapter(monthAdapter);

        monthSpinner.setSelection(
                initialMonth.getMonthValue() - 1);

        content.addView(monthLabel);
        content.addView(monthSpinner);

        // Apply changes only after user confirmation
        new AlertDialog.Builder(this)
                .setTitle("Select month and year")
                .setView(content)
                .setNeutralButton("All time", (dialog, which) ->

                        applyBudgetHistoryFilters(
                                null,
                                budgetHistoryTypeFilter))

                .setNegativeButton("Cancel", null)

                .setPositiveButton("Apply", (dialog, which) -> {

                    java.time.YearMonth selectedMonth =
                            java.time.YearMonth.of(
                                    selectedYear[0],
                                    monthSpinner
                                            .getSelectedItemPosition() + 1);

                    applyBudgetHistoryFilters(
                            selectedMonth,
                            budgetHistoryTypeFilter);
                })
                .show();
    }

    // Display the Budget History type filter
    private void showBudgetHistoryTypeFilter() {

        String[] labels = {
                "All types",
                "Weekly",
                "Monthly",
                "Custom"
        };

        BudgetPlan.BudgetPeriodType[] types = {
                null,
                BudgetPlan.BudgetPeriodType.WEEKLY,
                BudgetPlan.BudgetPeriodType.MONTHLY,
                BudgetPlan.BudgetPeriodType.CUSTOM
        };

        // Preserve the currently applied selection
        int[] selectedIndex = {0};

        for (int i = 0; i < types.length; i++) {

            if (types[i] == budgetHistoryTypeFilter) {

                selectedIndex[0] = i;
                break;
            }
        }

        // Keep the selection temporary until Apply is pressed
        new AlertDialog.Builder(this)
                .setTitle("Select budget type")
                .setSingleChoiceItems(
                        labels,
                        selectedIndex[0],
                        (dialog, which) ->
                                selectedIndex[0] = which)
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Apply", (dialog, which) ->

                        applyBudgetHistoryFilters(
                                budgetHistoryMonthFilter,
                                types[selectedIndex[0]]))
                .show();
    }

    // Render archived budgets grouped by their actual end month
    private void refreshBudgetHistoryUI() {

        LinearLayout historyList =
                findViewById(R.id.financeBudgetHistoryList);

        TextView emptyState =
                findViewById(R.id.tvFinanceBudgetHistoryEmpty);

        TextView countView =
                findViewById(R.id.tvFinanceBudgetHistoryCount);

        View clearFiltersButton =
                findViewById(R.id.btnFinanceBudgetHistoryClearFilters);

        // Clear previously rendered history cards
        historyList.removeAllViews();

        // Retrieve archived budgets from the repository
        List<BudgetPlan> matchingBudgets =
                new java.util.ArrayList<>();

        for (BudgetPlan budget :
                budgetRepository.getArchivedBudgets()) {

            java.time.YearMonth actualEndMonth =
                    java.time.YearMonth.from(
                            budget.getEffectiveEndDate());

            // Apply the selected month and year
            if (budgetHistoryMonthFilter != null
                    && !budgetHistoryMonthFilter.equals(
                    actualEndMonth)) {

                continue;
            }

            // Apply the selected budget period type
            if (budgetHistoryTypeFilter != null
                    && budget.getPeriodType()
                    != budgetHistoryTypeFilter) {

                continue;
            }

            matchingBudgets.add(budget);
        }

        // Sort by actual end date, newest first
        matchingBudgets.sort((first, second) -> {

            int dateComparison =
                    second.getEffectiveEndDate().compareTo(
                            first.getEffectiveEndDate());

            if (dateComparison != 0) {
                return dateComparison;
            }

            return first.getBudgetId().compareTo(
                    second.getBudgetId());
        });

        // Determine whether any filter is active
        boolean hasActiveFilters =
                budgetHistoryMonthFilter != null
                        || budgetHistoryTypeFilter != null;

        clearFiltersButton.setVisibility(
                hasActiveFilters
                        ? View.VISIBLE
                        : View.GONE);

        // Update the number of matching budgets
        int budgetCount = matchingBudgets.size();

        countView.setText(
                budgetCount == 1
                        ? "1 budget"
                        : budgetCount + " budgets");

        // Display the appropriate empty state
        if (matchingBudgets.isEmpty()) {

            emptyState.setText(
                    hasActiveFilters
                            ? "No budgets match your filters"
                            : "No budget history yet");

            emptyState.setVisibility(View.VISIBLE);
            historyList.setVisibility(View.GONE);

            return;
        }

        emptyState.setVisibility(View.GONE);
        historyList.setVisibility(View.VISIBLE);

        java.time.YearMonth previousMonth = null;

        java.time.format.DateTimeFormatter monthFormatter =
                java.time.format.DateTimeFormatter.ofPattern(
                        "MMMM yyyy",
                        java.util.Locale.ENGLISH);

        // Render month headers and historical budget cards
        for (BudgetPlan budget : matchingBudgets) {

            java.time.YearMonth currentMonth =
                    java.time.YearMonth.from(
                            budget.getEffectiveEndDate());

            // Insert a header when a new month group begins
            if (!currentMonth.equals(previousMonth)) {

                TextView monthHeader =
                        (TextView) getLayoutInflater().inflate(
                                R.layout.item_finance_transaction_date_header,
                                historyList,
                                false);

                monthHeader.setId(View.NO_ID);

                monthHeader.setText(
                        currentMonth.format(monthFormatter));

                androidx.core.view.ViewCompat
                        .setAccessibilityHeading(
                                monthHeader, true);

                historyList.addView(monthHeader);

                previousMonth = currentMonth;
            }

            // Add the historical budget card
            View historyCard =
                    createBudgetHistoryCard(
                            budget,
                            historyList);

            historyList.addView(historyCard);
        }
    }

    // Create and bind a historical budget card
    private View createBudgetHistoryCard(
            BudgetPlan budget,
            LinearLayout parent
    ) {

        View item = getLayoutInflater().inflate(
                R.layout.item_finance_budget_history,
                parent,
                false);

        // Open the selected historical budget details
        item.setOnClickListener(v ->
                openBudgetHistoryDetails(
                        budget.getBudgetId()));

        // Support keyboard and accessibility navigation
        item.setFocusable(true);

        TextView periodView = item.findViewById(
                R.id.tvFinanceHistoryBudgetPeriod);

        TextView dateRangeView = item.findViewById(
                R.id.tvFinanceHistoryBudgetDateRange);

        TextView lifecycleView = item.findViewById(
                R.id.tvFinanceHistoryBudgetLifecycleStatus);

        TextView usedView = item.findViewById(
                R.id.tvFinanceHistoryBudgetUsed);

        TextView outcomeLabel = item.findViewById(
                R.id.tvFinanceHistoryBudgetOutcomeLabel);

        TextView outcomeView = item.findViewById(
                R.id.tvFinanceHistoryBudgetOutcome);

        TextView percentageView = item.findViewById(
                R.id.tvFinanceHistoryBudgetPercentage);

        View progressContainer = item.findViewById(
                R.id.financeHistoryBudgetProgressContainer);

        android.widget.ProgressBar progressBar =
                item.findViewById(
                        R.id.progressFinanceHistoryBudget);

        // Display the original budget period type
        String periodTitle;

        switch (budget.getPeriodType()) {

            case WEEKLY:
                periodTitle = "Weekly Budget";
                break;

            case MONTHLY:
                periodTitle = "Monthly Budget";
                break;

            default:
                periodTitle = "Custom Budget";
                break;
        }

        periodView.setText(
                budget.getOverallLimitSen() == null
                        ? periodTitle + " · Category only"
                        : periodTitle);

        // Display the actual effective budget period
        java.time.format.DateTimeFormatter formatter =
                java.time.format.DateTimeFormatter.ofPattern(
                        "d MMM yyyy",
                        java.util.Locale.ENGLISH);

        dateRangeView.setText(
                budget.getStartDate().format(formatter)
                        + " – "
                        + budget.getEffectiveEndDate()
                        .format(formatter));

        // Display lifecycle status independently of spending
        if (budget.getArchiveReason()
                == BudgetPlan.BudgetArchiveReason.EXPIRED) {

            lifecycleView.setText("Completed");

        } else if (budget.getArchiveReason()
                == BudgetPlan.BudgetArchiveReason.ENDED_MANUALLY) {

            lifecycleView.setText("Ended Early");

        } else if (budget.getArchiveReason()
                == BudgetPlan.BudgetArchiveReason.PERIOD_CHANGED) {

            lifecycleView.setText("Period Changed");

        } else {

            lifecycleView.setText("Archived");
        }

        // Preserve the shared financial privacy state
        boolean showAmounts =
                financeVisit != null
                        && financeVisit.verified
                        && isBalanceVisible;

        if (!showAmounts) {

            usedView.setText("RM ••••••");
            outcomeLabel.setText("Budget Result");
            outcomeView.setText("RM ••••••");

            percentageView.setText("");
            progressBar.setProgress(0);
            progressContainer.setVisibility(View.GONE);

            return item;
        }

        // Determine the correct budget calculation scope
        Long overallLimit = budget.getOverallLimitSen();

        long limitSen;
        long spentSen;

        if (overallLimit != null) {

            limitSen = overallLimit;
            spentSen = calculateOverallBudgetSpentSen(budget);

        } else {

            limitSen = budget.getTotalAllocatedSen();
            spentSen = 0L;

            for (String category :
                    budget.getCategoryLimitsSen().keySet()) {

                spentSen = MoneyUtils.add(
                        spentSen,
                        calculateBudgetSpentSen(budget, category));
            }
        }

        // Protect against an invalid calculation denominator
        if (limitSen <= 0L) {

            usedView.setText("Unavailable");
            outcomeLabel.setText("Budget Result");
            outcomeView.setText("Unavailable");

            progressContainer.setVisibility(View.GONE);

            return item;
        }

        // Calculate the final budget outcome
        long remainingSen = MoneyUtils.subtract(
                limitSen,
                spentSen);

        usedView.setText(
                formatAmount(spentSen)
                        + " / "
                        + formatAmount(limitSen));

        if (remainingSen < 0L) {

            outcomeLabel.setText("Over Budget");

            outcomeView.setText(formatAmount(
                    MoneyUtils.negate(remainingSen)));

        } else {

            outcomeLabel.setText("Unused Budget");

            outcomeView.setText(formatAmount(remainingSen));
        }

        // Calculate the actual budget usage percentage
        java.math.BigDecimal usagePercentage =
                java.math.BigDecimal.valueOf(spentSen)
                        .multiply(
                                java.math.BigDecimal.valueOf(100))
                        .divide(
                                java.math.BigDecimal.valueOf(limitSen),
                                1,
                                java.math.RoundingMode.DOWN);

        percentageView.setText(
                usagePercentage.toPlainString() + "%");

        // Cap the progress bar without capping the actual percentage
        progressBar.setProgress(
                usagePercentage
                        .min(java.math.BigDecimal.valueOf(100))
                        .intValue());

        // Reuse the existing budget status colour system
        BudgetUsageStatus usageStatus =
                determineBudgetUsageStatus(
                        spentSen,
                        limitSen,
                        budget.getWarningThreshold(),
                        budget.getCriticalThreshold());

        int usageColour =
                ContextCompat.getColor(
                        this,
                        getBudgetUsageStatusColour(usageStatus));

        percentageView.setTextColor(usageColour);

        progressBar.setProgressTintList(
                android.content.res.ColorStateList.valueOf(
                        usageColour));

        if (remainingSen < 0L) {
            outcomeView.setTextColor(usageColour);
        }

        progressContainer.setVisibility(View.VISIBLE);

        return item;
    }

    // Open the Budget History page
    private void openBudgetHistoryPage() {

        findViewById(R.id.financeBudgetManagementPage)
                .setVisibility(View.GONE);

        findViewById(R.id.financeBottomNavigation)
                .setVisibility(View.GONE);

        findViewById(R.id.financeBudgetHistoryPage)
                .setVisibility(View.VISIBLE);

        updateBalanceVisibility();

        android.widget.ScrollView historyScroll =
                findViewById(R.id.financeBudgetHistoryScrollView);

        historyScroll.scrollTo(0, 0);
    }

    // Return from Budget History to the Budget page
    private void closeBudgetHistoryPage() {

        findViewById(R.id.financeBudgetHistoryPage)
                .setVisibility(View.GONE);

        findViewById(R.id.financeBudgetManagementPage)
                .setVisibility(View.VISIBLE);

        findViewById(R.id.financeBottomNavigation)
                .setVisibility(View.VISIBLE);

        refreshBudgetManagementUI();
    }

    // Track the selected historical budget
    private String selectedHistoryBudgetId;

    // Preserve the Budget History scroll position
    private int budgetHistoryScrollPosition = 0;

    // Bind the basic information of an archived budget
    private void bindHistoricalBudgetBasicInformation(
            BudgetPlan budget
    ) {

        TextView periodView =
                findViewById(R.id.tvFinanceHistoryDetailsPeriod);

        TextView datesView =
                findViewById(R.id.tvFinanceHistoryDetailsDates);

        TextView statusView =
                findViewById(R.id.tvFinanceHistoryDetailsStatus);

        TextView durationView =
                findViewById(R.id.tvFinanceHistoryDetailsDuration);

        // Display the original budget period type
        String periodTitle;

        switch (budget.getPeriodType()) {

            case WEEKLY:
                periodTitle = "Weekly Budget";
                break;

            case MONTHLY:
                periodTitle = "Monthly Budget";
                break;

            default:
                periodTitle = "Custom Budget";
                break;
        }

        periodView.setText(periodTitle);

        // Display the actual effective budget period
        java.time.format.DateTimeFormatter formatter =
                java.time.format.DateTimeFormatter.ofPattern(
                        "d MMM yyyy",
                        java.util.Locale.ENGLISH);

        datesView.setText(
                budget.getStartDate().format(formatter)
                        + " – "
                        + budget.getEffectiveEndDate()
                        .format(formatter));

        // Display the budget lifecycle status
        switch (budget.getArchiveReason()) {

            case EXPIRED:
                statusView.setText("Completed");
                break;

            case ENDED_MANUALLY:
                statusView.setText("Ended Early");
                break;

            case PERIOD_CHANGED:
                statusView.setText("Period Changed");
                break;

            default:
                statusView.setText("Archived");
                break;
        }

        // Calculate the actual inclusive budget duration
        long actualDurationDays =
                java.time.temporal.ChronoUnit.DAYS.between(
                        budget.getStartDate(),
                        budget.getEffectiveEndDate()) + 1L;

        durationView.setText(
                actualDurationDays
                        + (actualDurationDays == 1L
                        ? " day" : " days"));
    }

    // Calculate the effective limit of a historical budget
    private long calculateHistoricalBudgetLimitSen(
            BudgetPlan budget
    ) {

        if (budget.hasOverallBudget()) {
            return budget.getOverallLimitSen();
        }

        return budget.getTotalAllocatedSen();
    }

    // Calculate spending within the historical budget scope
    private long calculateHistoricalBudgetSpentSen(
            BudgetPlan budget
    ) {

        // Overall budgets include all eligible spending
        if (budget.hasOverallBudget()) {
            return calculateOverallBudgetSpentSen(budget);
        }

        // Category-only budgets include configured categories
        long totalSpentSen = 0L;

        for (String category :
                budget.getCategoryLimitsSen().keySet()) {

            totalSpentSen = MoneyUtils.add(
                    totalSpentSen,
                    calculateBudgetSpentSen(
                            budget, category));
        }

        return totalSpentSen;
    }

    // Bind the historical budget summary amounts
    private void bindHistoricalBudgetSummary(
            BudgetPlan budget,
            boolean showBudgetAmounts
    ) {

        TextView limitView =
                findViewById(
                        R.id.tvFinanceHistoryDetailsLimit);

        TextView outcomeLabel =
                findViewById(
                        R.id.tvFinanceHistoryDetailsOutcomeLabel);

        TextView outcomeView =
                findViewById(
                        R.id.tvFinanceHistoryDetailsOutcome);

        TextView spentView =
                findViewById(
                        R.id.tvFinanceHistoryDetailsSpent);

        TextView percentageView =
                findViewById(
                        R.id.tvFinanceHistoryDetailsPercentage);

        android.widget.ProgressBar progressBar =
                findViewById(
                        R.id.progressFinanceHistoryDetails);

        View progressContainer =
                findViewById(
                        R.id.financeHistoryDetailsProgressContainer);

        // Protect historical financial information
        if (!showBudgetAmounts) {

            limitView.setText("RM ••••••");
            spentView.setText("RM ••••••");

            percentageView.setText("•••%");

            // Hide visual indicators of budget usage
            progressBar.setProgress(0);
            // Restore the neutral progress bar colour
            progressBar.setProgressTintList(
                    android.content.res.ColorStateList.valueOf(
                            ContextCompat.getColor(
                                    this,
                                    R.color.finance_primary)));
            progressContainer.setVisibility(View.GONE);

            percentageView.setTextColor(
                    ContextCompat.getColor(
                            this,
                            R.color.finance_text_primary));

            outcomeLabel.setText("Budget Result");
            outcomeView.setText("RM ••••••");

            outcomeView.setTextColor(
                    ContextCompat.getColor(
                            this,
                            R.color.finance_text_primary));

            return;
        }

        // Calculate the historical budget outcome
        long budgetLimitSen =
                calculateHistoricalBudgetLimitSen(budget);

        long budgetSpentSen =
                calculateHistoricalBudgetSpentSen(budget);

        long remainingSen =
                MoneyUtils.subtract(
                        budgetLimitSen,
                        budgetSpentSen);

        // Display the historical budget limit
        limitView.setText(formatAmount(budgetLimitSen));

        // Display spending within the historical budget scope
        spentView.setText(formatAmount(budgetSpentSen));

        // Calculate the actual historical budget usage percentage
        java.math.BigDecimal usagePercentage =
                java.math.BigDecimal.valueOf(budgetSpentSen)
                        .multiply(
                                java.math.BigDecimal.valueOf(100))
                        .divide(
                                java.math.BigDecimal.valueOf(
                                        budgetLimitSen),
                                1,
                                java.math.RoundingMode.DOWN);

        percentageView.setText(
                usagePercentage.toPlainString() + "%");

        // Determine the historical budget usage status
        BudgetUsageStatus usageStatus =
                determineBudgetUsageStatus(
                        budgetSpentSen,
                        budgetLimitSen,
                        budget.getWarningThreshold(),
                        budget.getCriticalThreshold());

        // Apply the existing budget usage colour system
        int usageColour =
                ContextCompat.getColor(
                        this,
                        getBudgetUsageStatusColour(usageStatus));

        percentageView.setTextColor(usageColour);

        // Limit the visual progress to the supported range
        int progressValue =
                usagePercentage
                        .max(java.math.BigDecimal.ZERO)
                        .min(java.math.BigDecimal.valueOf(100))
                        .intValue();

        // Display the historical budget usage progress
        progressBar.setProgress(progressValue);

        // Synchronize progress and percentage colours
        progressBar.setProgressTintList(
                android.content.res.ColorStateList.valueOf(
                        usageColour));

        // Restore the progress container when amounts are visible
        progressContainer.setVisibility(View.VISIBLE);

        // Display the final budget outcome
        boolean exceeded = remainingSen < 0L;

        outcomeLabel.setText(
                exceeded
                        ? "Over Budget"
                        : "Unused Budget");

        outcomeView.setText(
                formatAmount(
                        exceeded
                                ? MoneyUtils.negate(remainingSen)
                                : remainingSen));

        // Apply the appropriate outcome colour
        outcomeView.setTextColor(
                ContextCompat.getColor(
                        this,
                        exceeded
                                ? R.color.finance_expense
                                : R.color.finance_text_primary));
    }

    // Bind the category budgets of an archived budget
    private void bindHistoricalCategoryBudgets(
            BudgetPlan budget,
            boolean showBudgetAmounts
    ) {

        View categoryCard =
                findViewById(
                        R.id.financeHistoryDetailsCategoriesCard);

        android.widget.LinearLayout categoryList =
                findViewById(
                        R.id.financeHistoryDetailsCategoriesList);

        TextView categoryStatus =
                findViewById(
                        R.id.tvFinanceHistoryDetailsCategoryStatus);

        // Clear previously displayed category rows
        categoryList.removeAllViews();

        // Reset the previous category status
        categoryStatus.setText("");
        categoryStatus.setVisibility(View.GONE);

        // Hide the card when no category budgets are configured
        if (!budget.hasCategoryBudgets()) {

            categoryCard.setVisibility(View.GONE);
            return;
        }

        // Display the configured category budgets card
        categoryCard.setVisibility(View.VISIBLE);

        // Retrieve the archived category budget configuration
        java.util.Map<String, Long> categoryLimits =
                budget.getCategoryLimitsSen();

        // Track historical category usage outcomes
        int warningCategoryCount = 0;
        int criticalCategoryCount = 0;
        int limitReachedCategoryCount = 0;
        int exceededCategoryCount = 0;

        // Generate a read-only row for each historical category
        for (java.util.Map.Entry<String, Long> entry
                : categoryLimits.entrySet()) {

            String categoryName = entry.getKey();

            // Reuse the existing category budget summary layout
            View categoryRow = getLayoutInflater().inflate(
                    R.layout.item_finance_category_budget_summary,
                    categoryList,
                    false);

            // Associate the row with its historical category
            categoryRow.setTag(categoryName);

            // Display the historical category name
            TextView categoryNameView =
                    categoryRow.findViewById(
                            R.id.tvFinanceCategorySummaryName);

            categoryNameView.setText(categoryName);

            // Prevent editing of archived category budgets
            View categoryOptionsButton =
                    categoryRow.findViewById(
                            R.id.btnFinanceCategorySummaryOptions);

            categoryOptionsButton.setOnClickListener(null);
            categoryOptionsButton.setVisibility(View.GONE);

            // Locate the historical category summary views
            TextView categoryLimitView =
                    categoryRow.findViewById(
                            R.id.tvFinanceCategorySummaryLimit);

            TextView categoryRemainingView =
                    categoryRow.findViewById(
                            R.id.tvFinanceCategorySummaryRemaining);

            TextView categoryRemainingLabel =
                    categoryRow.findViewById(
                            R.id.tvFinanceCategorySummaryRemainingLabel);

            TextView categorySpentView =
                    categoryRow.findViewById(
                            R.id.tvFinanceCategorySummarySpent);

            TextView categoryStatusView =
                    categoryRow.findViewById(
                            R.id.tvFinanceCategorySummaryStatus);

            TextView categoryPercentageView =
                    categoryRow.findViewById(
                            R.id.tvFinanceCategorySummaryPercentage);

            android.widget.ProgressBar categoryProgress =
                    categoryRow.findViewById(
                            R.id.progressFinanceCategorySummary);

            // Control historical category usage visibility
            View categoryUsageContainer =
                    categoryRow.findViewById(
                            R.id.financeCategorySummaryUsageContainer);

            categoryUsageContainer.setVisibility(
                    showBudgetAmounts
                            ? View.VISIBLE
                            : View.GONE);

            // Retrieve the archived category budget limit
            long categoryLimitSen = entry.getValue();

            // Display category amounts with privacy protection
            if (showBudgetAmounts) {

                // Calculate spending within the effective budget period
                long categorySpentSen =
                        calculateBudgetSpentSen(
                                budget,
                                categoryName);

                // Calculate the final category budget outcome
                long categoryRemainingSen =
                        MoneyUtils.subtract(
                                categoryLimitSen,
                                categorySpentSen);

                boolean categoryExceeded =
                        categoryRemainingSen < 0L;

                // Display the configured limit and actual spending
                categoryLimitView.setText(
                        formatAmount(categoryLimitSen));

                categorySpentView.setText(
                        formatAmount(categorySpentSen));

                // Display the historical category outcome
                categoryRemainingLabel.setText(
                        categoryExceeded
                                ? "Over Budget"
                                : "Unused Budget");

                categoryRemainingView.setText(
                        formatAmount(
                                categoryExceeded
                                        ? MoneyUtils.negate(
                                        categoryRemainingSen)
                                        : categoryRemainingSen));

                // Calculate historical category usage percentage
                java.math.BigDecimal categoryUsagePercentage =
                        java.math.BigDecimal.valueOf(categorySpentSen)
                                .multiply(
                                        java.math.BigDecimal.valueOf(100))
                                .divide(
                                        java.math.BigDecimal.valueOf(
                                                categoryLimitSen),
                                        1,
                                        java.math.RoundingMode.DOWN);

                // Determine the historical category usage status
                BudgetUsageStatus categoryUsageStatus =
                        determineBudgetUsageStatus(
                                categorySpentSen,
                                categoryLimitSen,
                                budget.getWarningThreshold(),
                                budget.getCriticalThreshold());

                // Retrieve the corresponding usage colour
                int categoryUsageColour =
                        ContextCompat.getColor(
                                this,
                                getBudgetUsageStatusColour(
                                        categoryUsageStatus));

                // Limit the visual progress to 0–100
                int categoryProgressValue =
                        categoryUsagePercentage
                                .max(java.math.BigDecimal.ZERO)
                                .min(java.math.BigDecimal.valueOf(100))
                                .intValue();

                // Display the category budget progress
                categoryProgress.setProgress(
                        categoryProgressValue);

                categoryProgress.setProgressTintList(
                        android.content.res.ColorStateList.valueOf(
                                categoryUsageColour));

                categoryProgress.setVisibility(View.VISIBLE);

                // Display the actual historical category usage percentage
                categoryPercentageView.setText(
                        categoryUsagePercentage.toPlainString() + "%");

                categoryPercentageView.setVisibility(View.VISIBLE);

                // Synchronize the percentage colour
                categoryPercentageView.setTextColor(
                        categoryUsageColour);

                // Determine the final historical category status
                String categoryStatusText;

                // Calculate exact usage for threshold comparisons
                java.math.BigDecimal exactCategoryUsage =
                        java.math.BigDecimal.valueOf(categorySpentSen)
                                .multiply(
                                        java.math.BigDecimal.valueOf(100));

                java.math.BigDecimal criticalThresholdAmount =
                        java.math.BigDecimal.valueOf(categoryLimitSen)
                                .multiply(
                                        java.math.BigDecimal.valueOf(
                                                budget.getCriticalThreshold()));

                java.math.BigDecimal warningThresholdAmount =
                        java.math.BigDecimal.valueOf(categoryLimitSen)
                                .multiply(
                                        java.math.BigDecimal.valueOf(
                                                budget.getWarningThreshold()));

                if (categorySpentSen > categoryLimitSen) {

                    categoryStatusText = "Over Budget";
                    exceededCategoryCount++;

                } else if (categorySpentSen == categoryLimitSen) {

                    categoryStatusText = "Budget Reached";
                    limitReachedCategoryCount++;

                } else if (categorySpentSen == 0L) {

                    categoryStatusText = "No Spending";

                } else if (exactCategoryUsage.compareTo(
                        criticalThresholdAmount) >= 0) {

                    categoryStatusText = "Critical Level";
                    criticalCategoryCount++;

                } else if (exactCategoryUsage.compareTo(
                        warningThresholdAmount) >= 0) {

                    categoryStatusText = "Approaching Limit";
                    warningCategoryCount++;

                } else {

                    categoryStatusText = "Within Budget";
                }

                // Display the historical category status
                categoryStatusView.setText(categoryStatusText);

                categoryStatusView.setTextColor(
                        categoryUsageColour);

                categoryStatusView.setVisibility(View.VISIBLE);

                // Display overspending using the expense colour
                categoryRemainingView.setTextColor(
                        ContextCompat.getColor(
                                this,
                                categoryExceeded
                                        ? R.color.finance_expense
                                        : R.color.finance_text_primary));

            } else {

                // Protect historical category financial information
                categoryLimitView.setText("RM ••••••");
                categorySpentView.setText("RM ••••••");
                categoryRemainingView.setText("RM ••••••");

                categoryRemainingLabel.setText("Budget Result");

                // Hide sensitive category usage information
                categoryPercentageView.setText("•••%");

                resetBudgetUsageStatus(
                        categoryStatusView,
                        categoryPercentageView,
                        categoryProgress);
            }

            // Add the historical category row
            categoryList.addView(categoryRow);
        }

        // Display the aggregated historical category status
        if (showBudgetAmounts) {

            java.util.List<String> statusParts =
                    new java.util.ArrayList<>();

            if (warningCategoryCount > 0) {

                statusParts.add(
                        warningCategoryCount + " warning");
            }

            if (criticalCategoryCount > 0) {

                statusParts.add(
                        criticalCategoryCount + " critical");
            }

            if (limitReachedCategoryCount > 0) {

                statusParts.add(
                        limitReachedCategoryCount
                                + " limit reached");
            }

            if (exceededCategoryCount > 0) {

                statusParts.add(
                        exceededCategoryCount + " over budget");
            }

            if (!statusParts.isEmpty()) {

                categoryStatus.setText(
                        android.text.TextUtils.join(
                                " · ",
                                statusParts));

                categoryStatus.setVisibility(View.VISIBLE);
            }
        }
    }

    // Bind the spending summary of an archived budget
    private void bindHistoricalSpendingSummary(
            BudgetPlan budget,
            boolean showBudgetAmounts
    ) {

        TextView dailyAverageView =
                findViewById(
                        R.id.tvFinanceHistoryDetailsDailyAverage);

        TextView budgetedSpendingView =
                findViewById(
                        R.id.tvFinanceHistoryDetailsBudgetedSpending);

        TextView otherSpendingView =
                findViewById(
                        R.id.tvFinanceHistoryDetailsOtherSpending);

        // Locate the category spending breakdown container
        View spendingBreakdown =
                findViewById(
                        R.id.financeHistoryDetailsSpendingBreakdown);

        // Display the breakdown only when category budgets exist
        spendingBreakdown.setVisibility(
                budget.hasCategoryBudgets()
                        ? View.VISIBLE
                        : View.GONE);

        // Protect historical spending information
        if (!showBudgetAmounts) {

            dailyAverageView.setText("RM ••••••");
            budgetedSpendingView.setText("RM ••••••");
            otherSpendingView.setText("RM ••••••");

            return;
        }

        // Calculate the actual inclusive budget duration
        long actualDurationDays =
                java.time.temporal.ChronoUnit.DAYS.between(
                        budget.getStartDate(),
                        budget.getEffectiveEndDate()) + 1L;

        // Protect against an invalid duration
        if (actualDurationDays <= 0L) {

            dailyAverageView.setText("Unavailable");
            return;
        }

        // Calculate all eligible spending during the period
        long totalPeriodSpentSen =
                calculateOverallBudgetSpentSen(budget);

        // Calculate the average daily spending in sen
        long dailyAverageSen =
                java.math.BigDecimal.valueOf(totalPeriodSpentSen)
                        .divide(
                                java.math.BigDecimal.valueOf(
                                        actualDurationDays),
                                0,
                                java.math.RoundingMode.HALF_UP)
                        .longValueExact();

        // Display the average daily spending
        dailyAverageView.setText(
                formatAmount(dailyAverageSen));

        // Calculate spending across configured budget categories
        long budgetedCategorySpentSen = 0L;

        for (String categoryName :
                budget.getCategoryLimitsSen().keySet()) {

            budgetedCategorySpentSen = MoneyUtils.add(
                    budgetedCategorySpentSen,
                    calculateBudgetSpentSen(
                            budget,
                            categoryName));
        }

        // Display the total spending of budgeted categories
        budgetedSpendingView.setText(
                formatAmount(budgetedCategorySpentSen));

        // Calculate spending outside configured budget categories
        long otherCategorySpentSen =
                MoneyUtils.subtract(
                        totalPeriodSpentSen,
                        budgetedCategorySpentSen);

        // Display spending outside configured budget categories
        otherSpendingView.setText(
                formatAmount(otherCategorySpentSen));
    }

    // Open the selected historical budget details
    private void openBudgetHistoryDetails(String budgetId) {

        if (budgetId == null) {
            return;
        }

        BudgetPlan budget =
                budgetRepository.getBudgetById(budgetId);

        // Ensure the selected budget is still archived
        if (budget == null || !budget.isArchived()) {
            return;
        }

        selectedHistoryBudgetId = budgetId;

        // Bind the selected historical budget information
        bindHistoricalBudgetBasicInformation(budget);

        // Preserve the previous history list position
        android.widget.ScrollView historyScroll =
                findViewById(
                        R.id.financeBudgetHistoryScrollView);

        budgetHistoryScrollPosition =
                historyScroll.getScrollY();

        // Hide the Budget History list
        findViewById(R.id.financeBudgetHistoryPage)
                .setVisibility(View.GONE);

        // Keep bottom navigation hidden in historical details
        findViewById(R.id.financeBottomNavigation)
                .setVisibility(View.GONE);

        // Display the selected budget details
        findViewById(R.id.financeBudgetHistoryDetailsPage)
                .setVisibility(View.VISIBLE);

        // Maintain the shared privacy state
        updateBalanceVisibility();

        android.widget.ScrollView detailsScroll =
                findViewById(
                        R.id.financeHistoryDetailsScrollView);

        detailsScroll.scrollTo(0, 0);
    }

    // Return from historical budget details to Budget History
    private void closeBudgetHistoryDetails() {

        selectedHistoryBudgetId = null;

        findViewById(R.id.financeBudgetHistoryDetailsPage)
                .setVisibility(View.GONE);

        findViewById(R.id.financeBudgetHistoryPage)
                .setVisibility(View.VISIBLE);

        // Refresh history without resetting its filters
        updateBalanceVisibility();

        // Restore the previous scroll position
        android.widget.ScrollView historyScroll =
                findViewById(
                        R.id.financeBudgetHistoryScrollView);

        final int previousPosition =
                budgetHistoryScrollPosition;

        historyScroll.post(() ->
                historyScroll.scrollTo(0, previousPosition));
    }

    // Open the Recently Deleted page
    private void openRecentlyDeletedPage() {

        findViewById(R.id.financeMorePage)
                .setVisibility(View.GONE);

        findViewById(R.id.financeBottomNavigation)
                .setVisibility(View.GONE);

        findViewById(R.id.financeRecentlyDeletedPage)
                .setVisibility(View.VISIBLE);

        // Refresh deleted records and synchronize financial privacy
        updateBalanceVisibility();

        android.widget.ScrollView scrollView = findViewById(
                R.id.financeRecentlyDeletedScrollView);

        scrollView.scrollTo(0, 0);
    }

    // Return from Recently Deleted to the More page
    private void closeRecentlyDeletedPage() {

        findViewById(R.id.financeRecentlyDeletedPage)
                .setVisibility(View.GONE);

        findViewById(R.id.financeMorePage)
                .setVisibility(View.VISIBLE);

        findViewById(R.id.financeBottomNavigation)
                .setVisibility(View.VISIBLE);
    }

    // Render deleted budgets in the Recently Deleted page
    private void refreshRecentlyDeletedUI() {

        // Remove expired recovery records before rendering
        budgetRepository.purgeExpiredDeletedBudgets();

        LinearLayout deletedList =
                findViewById(R.id.financeRecentlyDeletedList);

        TextView emptyState =
                findViewById(R.id.tvFinanceRecentlyDeletedEmpty);

        // Clear previously rendered cards
        deletedList.removeAllViews();

        List<BudgetPlan> deletedBudgets =
                new java.util.ArrayList<>(
                        budgetRepository.getDeletedBudgets());

        // Display the most recently deleted budgets first
        deletedBudgets.sort((first, second) -> {

            Long firstTime = budgetRepository.getBudgetDeletionTimestamp(
                    first.getBudgetId());

            Long secondTime = budgetRepository.getBudgetDeletionTimestamp(
                    second.getBudgetId());

            return Long.compare(
                    secondTime == null ? 0L : secondTime,
                    firstTime == null ? 0L : firstTime);
        });

        // Update the empty state
        emptyState.setVisibility(
                deletedBudgets.isEmpty() ? View.VISIBLE : View.GONE);

        java.time.format.DateTimeFormatter formatter =
                java.time.format.DateTimeFormatter.ofPattern(
                        "d MMM yyyy", Locale.ENGLISH);

        boolean showAmounts = financeVisit != null
                && financeVisit.verified
                && isBalanceVisible;

        for (BudgetPlan budget : deletedBudgets) {

            View item = getLayoutInflater().inflate(
                    R.layout.item_finance_recently_deleted,
                    deletedList,
                    false);

            TextView title = item.findViewById(
                    R.id.tvFinanceDeletedItemTitle);

            TextView description = item.findViewById(
                    R.id.tvFinanceDeletedItemDescription);

            TextView amount = item.findViewById(
                    R.id.tvFinanceDeletedItemAmount);

            TextView retention = item.findViewById(
                    R.id.tvFinanceDeletedItemRetention);

            TextView status = item.findViewById(
                    R.id.tvFinanceDeletedItemStatus);

            View restoreButton = item.findViewById(
                    R.id.btnFinanceDeletedItemRestore);

            // Display the original budget type
            switch (budget.getPeriodType()) {

                case WEEKLY:
                    title.setText("Weekly Budget");
                    break;

                case MONTHLY:
                    title.setText("Monthly Budget");
                    break;

                default:
                    title.setText("Custom Budget");
                    break;
            }

            // Display the original budget period
            description.setText(
                    budget.getStartDate().format(formatter)
                            + " – "
                            + budget.getEndDate().format(formatter));

            // Display the budget limit or total category allocation
            Long overallLimit = budget.getOverallLimitSen();

            long displayAmount = overallLimit != null
                    ? overallLimit
                    : budget.getTotalAllocatedSen();

            amount.setText(
                    (showAmounts
                            ? formatAmount(displayAmount)
                            : "RM ••••••")
                            + (overallLimit == null ? " allocated" : ""));

            // Calculate the remaining recovery period
            Long deletedAt = budgetRepository.getBudgetDeletionTimestamp(
                    budget.getBudgetId());

            long currentTime = System.currentTimeMillis();
            long dayMillis = 24L * 60 * 60 * 1000;

            if (deletedAt == null
                    || deletedAt <= 0
                    || deletedAt > currentTime) {

                retention.setText("Recovery date unavailable");

            } else {

                long remainingMillis =
                        30L * dayMillis - (currentTime - deletedAt);

                if (remainingMillis <= 0) {

                    retention.setText("Recovery period expired");

                } else {

                    long remainingDays =
                            (remainingMillis - 1) / dayMillis + 1;

                    retention.setText(
                            remainingDays == 1
                                    ? "1 day remaining"
                                    : remainingDays + " days remaining");
                }
            }

            // Determine whether the deleted budget can be restored
            boolean validRecoveryPeriod = deletedAt != null
                    && deletedAt > 0
                    && deletedAt <= currentTime
                    && currentTime - deletedAt < 30L * dayMillis;

            boolean originalPeriodEnded =
                    budget.getEndDate().isBefore(LocalDate.now());

            if (originalPeriodEnded) {
                status.setText("The original budget period has ended.");
                status.setVisibility(View.VISIBLE);
            }

            // Only provide restoration for eligible budgets
            if (validRecoveryPeriod && !originalPeriodEnded) {

                restoreButton.setVisibility(View.VISIBLE);
                restoreButton.setEnabled(true);

                restoreButton.setOnClickListener(v ->
                        requestDeletedBudgetRestore(
                                budget.getBudgetId()));

                restoreButton.setContentDescription(
                        "Restore " + title.getText()
                                + ", " + description.getText());

            } else {

                restoreButton.setVisibility(View.GONE);
                restoreButton.setEnabled(false);
            }

            deletedList.addView(item);
        }
    }

    // Request restoration of a deleted budget
    private void requestDeletedBudgetRestore(String budgetId) {

        // Preserve the existing financial privacy requirements
        if (financeVisit == null
                || !financeVisit.verified
                || !isBalanceVisible) {

            Toast.makeText(
                    this,
                    "Unlock financial amounts before restoring.",
                    Toast.LENGTH_SHORT
            ).show();

            return;
        }

        BudgetPlan deletedBudget = null;

        // Retrieve the original deleted budget
        for (BudgetPlan budget : budgetRepository.getDeletedBudgets()) {

            if (budgetId.equals(budget.getBudgetId())) {
                deletedBudget = budget;
                break;
            }
        }

        if (deletedBudget == null) {

            Toast.makeText(
                    this,
                    "This deleted budget is no longer available.",
                    Toast.LENGTH_SHORT
            ).show();

            refreshRecentlyDeletedUI();
            return;
        }

        LocalDate today = LocalDate.now();

        // Prevent restoration after the original period has ended
        if (deletedBudget.getEndDate().isBefore(today)) {

            Toast.makeText(
                    this,
                    "The original budget period has ended.",
                    Toast.LENGTH_LONG
            ).show();

            refreshRecentlyDeletedUI();
            return;
        }

        // Restore a budget that has not started
        if (deletedBudget.getStartDate().isAfter(today)) {

            performDeletedBudgetRestore(budgetId, false);
            return;
        }

        // Confirm restoration into the current active budget period
        AlertDialog confirmationDialog =
                new AlertDialog.Builder(this)
                        .setTitle("Restore as Active Budget?")
                        .setMessage(
                                "The original budget period has already started."
                                        + "\n\nRestoring this budget will include spending"
                                        + " from its original start date."
                        )
                        .setNegativeButton("Cancel", null)
                        .setPositiveButton("Restore", (dialog, which) ->
                                performDeletedBudgetRestore(budgetId, true))
                        .create();

        showProtectedBudgetDialog(confirmationDialog);
    }

    // Perform validated budget restoration
    private void performDeletedBudgetRestore(
            String budgetId,
            boolean confirmedActiveRestore
    ) {

        // Revalidate the current financial access state
        if (financeVisit == null
                || !financeVisit.verified
                || !isBalanceVisible
                || findViewById(R.id.financeRecentlyDeletedPage)
                .getVisibility() != View.VISIBLE) {
            return;
        }

        try {

            BudgetPlan restoredBudget =
                    budgetRepository.restoreDeletedBudget(
                            budgetId,
                            confirmedActiveRestore);

            refreshRecentlyDeletedUI();

            Toast.makeText(
                    this,
                    restoredBudget.isActive()
                            ? "Budget restored as active."
                            : "Scheduled budget restored.",
                    Toast.LENGTH_SHORT
            ).show();

        } catch (IllegalArgumentException |
                 IllegalStateException |
                 ArithmeticException e) {

            AlertDialog errorDialog =
                    new AlertDialog.Builder(this)
                            .setTitle("Unable to Restore Budget")
                            .setMessage(
                                    e.getMessage() == null
                                            ? "Please review your budget and try again."
                                            : e.getMessage())
                            .setPositiveButton("OK", null)
                            .create();

            showProtectedBudgetDialog(errorDialog);
        }
    }

    // Confirm deletion of the selected scheduled budget
    private void showScheduledBudgetDeleteConfirmation() {

        // Preserve the existing financial privacy requirements
        if (financeVisit == null
                || !financeVisit.verified
                || !isBalanceVisible) {

            Toast.makeText(
                    this,
                    "Unlock financial amounts before deleting.",
                    Toast.LENGTH_SHORT
            ).show();

            return;
        }

        if (selectedScheduledBudgetId == null) {
            return;
        }

        String budgetId = selectedScheduledBudgetId;

        BudgetPlan budget = budgetRepository.getBudgetById(budgetId);

        // Revalidate the selected budget
        if (budget == null
                || !budget.isScheduled()
                || !budget.getStartDate().isAfter(LocalDate.now())) {

            Toast.makeText(
                    this,
                    "This budget is no longer scheduled.",
                    Toast.LENGTH_SHORT
            ).show();

            return;
        }

        java.time.format.DateTimeFormatter formatter =
                java.time.format.DateTimeFormatter.ofPattern(
                        "d MMM yyyy", Locale.ENGLISH);

        String dateRange =
                budget.getStartDate().format(formatter)
                        + " – "
                        + budget.getEndDate().format(formatter);

        AlertDialog confirmationDialog =
                new AlertDialog.Builder(this)
                        .setTitle("Delete Scheduled Budget?")
                        .setMessage(
                                dateRange
                                        + "\n\nThis budget will move to Recently Deleted."
                                        + " Your transactions and account balances will not change."
                                        + "\n\nOther budgets may resume automatic renewal if no conflicts remain."
                        )
                        .setNegativeButton("Cancel", null)
                        .setPositiveButton("Delete Budget", (dialog, which) -> {

                            // Revalidate authentication before deletion
                            if (financeVisit == null
                                    || !financeVisit.verified
                                    || !isBalanceVisible
                                    || !budgetId.equals(selectedScheduledBudgetId)) {
                                return;
                            }

                            try {

                                budgetRepository.deleteScheduledBudget(budgetId);

                            } catch (IllegalArgumentException |
                                     IllegalStateException e) {

                                Toast.makeText(
                                        this,
                                        e.getMessage() == null
                                                ? "Unable to delete budget."
                                                : e.getMessage(),
                                        Toast.LENGTH_LONG
                                ).show();

                                return;
                            }

                            closeScheduledBudgetDetails();

                            Toast.makeText(
                                    this,
                                    "Budget moved to Recently Deleted.",
                                    Toast.LENGTH_SHORT
                            ).show();
                        })
                        .create();

        showProtectedBudgetDialog(confirmationDialog);

        confirmationDialog.getButton(
                android.content.DialogInterface.BUTTON_POSITIVE
        ).setTextColor(
                ContextCompat.getColor(this, R.color.finance_expense));
    }

    // Refresh the selected scheduled budget details
    private void refreshScheduledBudgetDetails() {

        if (selectedScheduledBudgetId == null) {
            return;
        }

        BudgetPlan budget = budgetRepository.getBudgetById(
                selectedScheduledBudgetId);

        if (budget == null || !budget.isScheduled()) {
            closeScheduledBudgetDetails();
            return;
        }

        boolean showAmounts = financeVisit != null
                && financeVisit.verified
                && isBalanceVisible;

        ImageButton visibilityButton = findViewById(
                R.id.btnFinanceScheduledDetailsVisibility);

        visibilityButton.setImageResource(
                showAmounts
                        ? R.drawable.ic_finance_visibility
                        : R.drawable.ic_finance_visibility_off);

        visibilityButton.setContentDescription(
                showAmounts
                        ? "Hide financial amounts"
                        : "Show financial amounts");

        TextView periodView = findViewById(
                R.id.tvFinanceScheduledDetailsPeriod);

        TextView datesView = findViewById(
                R.id.tvFinanceScheduledDetailsDates);

        TextView statusView = findViewById(
                R.id.tvFinanceScheduledDetailsStatus);

        TextView limitView = findViewById(
                R.id.tvFinanceScheduledDetailsLimit);

        // Display the configured budget period
        switch (budget.getPeriodType()) {

            case WEEKLY:
                periodView.setText("Weekly Budget");
                break;

            case MONTHLY:
                periodView.setText("Monthly Budget");
                break;

            case CUSTOM:
            default:
                periodView.setText("Custom Budget");
                break;
        }

        // Display the budget date range
        java.time.format.DateTimeFormatter formatter =
                java.time.format.DateTimeFormatter.ofPattern(
                        "d MMM yyyy",
                        java.util.Locale.ENGLISH);

        datesView.setText(
                budget.getStartDate().format(formatter)
                        + " – "
                        + budget.getEndDate().format(formatter));

        // Determine when the scheduled budget begins
        long daysUntilStart =
                java.time.temporal.ChronoUnit.DAYS.between(
                        java.time.LocalDate.now(),
                        budget.getStartDate());

        if (daysUntilStart > 1) {

            statusView.setText(
                    "Starts in " + daysUntilStart + " days");

        } else if (daysUntilStart == 1) {

            statusView.setText("Starts tomorrow");

        } else if (daysUntilStart == 0) {

            statusView.setText("Starts today");

        } else {
            statusView.setText("Awaiting status update");
        }

        // Only allow deletion before the scheduled budget starts
        findViewById(R.id.btnFinanceScheduledDetailsDelete)
                .setVisibility(daysUntilStart > 0
                        ? View.VISIBLE
                        : View.GONE);

        // Display the overall budget with privacy protection
        Long overallLimit = budget.getOverallLimitSen();

        limitView.setText(overallLimit == null
                ? "Not set"
                : showAmounts
                ? formatAmount(overallLimit)
                : "RM ••••••");

        // Render configured category budgets
        android.widget.LinearLayout categoryList =
                findViewById(R.id.financeScheduledDetailsCategoriesList);

        View categoryCard = findViewById(
                R.id.financeScheduledDetailsCategoriesCard);

        categoryList.removeAllViews();

        categoryCard.setVisibility(
                budget.getCategoryLimitsSen().isEmpty()
                        ? View.GONE
                        : View.VISIBLE);

        int textColor = androidx.core.content.ContextCompat.getColor(
                this, R.color.finance_text_primary);

        int verticalPadding = Math.round(
                10 * getResources().getDisplayMetrics().density);

        for (java.util.Map.Entry<String, Long> entry :
                budget.getCategoryLimitsSen().entrySet()) {

            android.widget.LinearLayout row =
                    new android.widget.LinearLayout(this);

            row.setOrientation(
                    android.widget.LinearLayout.HORIZONTAL);

            row.setGravity(android.view.Gravity.CENTER_VERTICAL);

            row.setPadding(
                    0, verticalPadding, 0, verticalPadding);

            TextView nameView = new TextView(this);

            nameView.setLayoutParams(
                    new android.widget.LinearLayout.LayoutParams(
                            0,
                            android.view.ViewGroup.LayoutParams.WRAP_CONTENT,
                            1f));

            nameView.setText(entry.getKey());
            nameView.setTextSize(15);
            nameView.setTextColor(textColor);

            TextView amountView = new TextView(this);

            amountView.setLayoutParams(
                    new android.widget.LinearLayout.LayoutParams(
                            0,
                            android.view.ViewGroup.LayoutParams.WRAP_CONTENT,
                            1f));

            amountView.setGravity(android.view.Gravity.END);
            amountView.setTextSize(15);
            amountView.setTextColor(textColor);

            amountView.setText(showAmounts
                    ? formatAmount(entry.getValue())
                    : "RM ••••••");

            row.addView(nameView);
            row.addView(amountView);

            categoryList.addView(row);
        }
    }

    // Render scheduled budgets using repository data
    private void renderScheduledBudgets(
            java.util.List<BudgetPlan> scheduledBudgets,
            boolean showBudgetAmounts
    ) {

        // Retrieve the scheduled budget list container
        android.widget.LinearLayout scheduledBudgetList =
                findViewById(R.id.financeScheduledBudgetList);

        // Remove previously rendered items to prevent duplicates
        scheduledBudgetList.removeAllViews();

        // Stop rendering when no scheduled budgets exist
        if (scheduledBudgets.isEmpty()) {
            return;
        }

        // Create a separate list for chronological display
        java.util.List<BudgetPlan> sortedBudgets =
                new java.util.ArrayList<>(scheduledBudgets);

        sortedBudgets.sort(
                java.util.Comparator.comparing(BudgetPlan::getStartDate)
        );

        // Prepare the layout inflater
        android.view.LayoutInflater inflater =
                android.view.LayoutInflater.from(this);

        // Generate one item for each scheduled budget
        for (BudgetPlan scheduledBudget : sortedBudgets) {

            View budgetRow = inflater.inflate(
                    R.layout.item_finance_scheduled_budget,
                    scheduledBudgetList,
                    false
            );

            // Retrieve the scheduled budget item views
            TextView periodView = budgetRow.findViewById(
                    R.id.tvFinanceScheduledBudgetPeriod);

            TextView dateRangeView = budgetRow.findViewById(
                    R.id.tvFinanceScheduledBudgetDateRange);

            TextView statusView = budgetRow.findViewById(
                    R.id.tvFinanceScheduledBudgetStatus);

            TextView limitView = budgetRow.findViewById(
                    R.id.tvFinanceScheduledBudgetLimit);

            TextView categoryCountView = budgetRow.findViewById(
                    R.id.tvFinanceScheduledBudgetCategoryCount);

            // Display the configured budget period
            String periodLabel;

            switch (scheduledBudget.getPeriodType()) {
                case WEEKLY:
                    periodLabel = "Weekly Budget";
                    break;

                case MONTHLY:
                    periodLabel = "Monthly Budget";
                    break;

                case CUSTOM:
                default:
                    periodLabel = "Custom Budget";
                    break;
            }

            periodView.setText(periodLabel);

            // Format the scheduled budget date range
            java.time.format.DateTimeFormatter dateFormatter =
                    java.time.format.DateTimeFormatter.ofPattern(
                            "d MMM yyyy",
                            java.util.Locale.ENGLISH
                    );

            String formattedDateRange =
                    scheduledBudget.getStartDate().format(dateFormatter)
                            + " – "
                            + scheduledBudget.getEndDate().format(dateFormatter);

            dateRangeView.setText(formattedDateRange);

            // Calculate the remaining days before the budget starts
            long daysUntilStart =
                    java.time.temporal.ChronoUnit.DAYS.between(
                            java.time.LocalDate.now(),
                            scheduledBudget.getStartDate()
                    );

            // Display the scheduled budget start status
            if (daysUntilStart > 1) {

                statusView.setText(
                        "Starts in " + daysUntilStart + " days");

            } else if (daysUntilStart == 1) {

                statusView.setText("Starts tomorrow");

            } else if (daysUntilStart == 0) {

                statusView.setText("Starts today");

            } else {

                statusView.setText("Awaiting status update");
            }

            // Retrieve the configured overall budget limit
            Long scheduledOverallLimit =
                    scheduledBudget.getOverallLimitSen();

            // Display the overall limit with privacy protection
            if (scheduledOverallLimit == null) {

                limitView.setText("Not set");

            } else {

                limitView.setText(
                        showBudgetAmounts
                                ? formatAmount(scheduledOverallLimit)
                                : "RM ••••••"
                );
            }

            // Display the number of configured category budgets
            int categoryCount =
                    scheduledBudget.getCategoryLimitsSen().size();

            categoryCountView.setText(
                    String.valueOf(categoryCount)
            );

            // Open the dedicated scheduled budget details page
            budgetRow.setFocusable(true);

            budgetRow.setOnClickListener(v ->
                    openScheduledBudgetDetails(scheduledBudget));

            // Add the scheduled budget item to the list
            scheduledBudgetList.addView(budgetRow);
        }
    }

    // Display available actions for a scheduled budget
    private void showScheduledBudgetOptionsMenu(
            View anchor,
            BudgetPlan scheduledBudget
    ) {

        // Protect financial information
        if (financeVisit == null
                || !financeVisit.verified
                || !isBalanceVisible) {

            Toast.makeText(
                    this,
                    "Unlock financial amounts before editing.",
                    Toast.LENGTH_SHORT
            ).show();

            return;
        }

        // Retrieve the latest budget configuration
        BudgetPlan currentBudget = budgetRepository.getBudgetById(
                scheduledBudget.getBudgetId());

        if (currentBudget == null
                || !currentBudget.isScheduled()
                || !currentBudget.getStartDate()
                .isAfter(java.time.LocalDate.now())) {

            Toast.makeText(
                    this,
                    "This budget is no longer scheduled.",
                    Toast.LENGTH_SHORT
            ).show();

            return;
        }

        androidx.appcompat.widget.PopupMenu popupMenu =
                new androidx.appcompat.widget.PopupMenu(this, anchor);

        popupMenu.getMenu().add(
                0, 1, 0,
                currentBudget.getOverallLimitSen() == null
                        ? "Add Overall Budget"
                        : "Edit Overall Budget");

        popupMenu.getMenu().add(
                0, 2, 1, "Add Category Budget");

        if (!currentBudget.getCategoryLimitsSen().isEmpty()) {

            popupMenu.getMenu().add(
                    0, 3, 2, "Edit Category Budget");

            popupMenu.getMenu().add(
                    0, 4, 3, "Remove Category Budget");
        }

        popupMenu.setOnMenuItemClickListener(item -> {

            switch (item.getItemId()) {

                case 1:
                    showOverallBudgetEditDialog(currentBudget);
                    return true;

                case 2:
                    showCategoryBudgetEditor(currentBudget, null);
                    return true;

                case 3:
                case 4:

                    boolean removeMode = item.getItemId() == 4;

                    String[] categories = currentBudget
                            .getCategoryLimitsSen()
                            .keySet()
                            .toArray(new String[0]);

                    androidx.appcompat.app.AlertDialog selectionDialog =
                            new androidx.appcompat.app.AlertDialog.Builder(this)
                                    .setTitle(removeMode
                                            ? "Select Category to Remove"
                                            : "Select Category")
                                    .setItems(categories, (d, which) -> {

                                        if (removeMode) {

                                            confirmRemoveCategoryBudget(
                                                    currentBudget,
                                                    categories[which]);

                                        } else {

                                            showCategoryBudgetEditor(
                                                    currentBudget,
                                                    categories[which]);
                                        }
                                    })
                                    .setNegativeButton("Cancel", null)
                                    .create();

                    showProtectedBudgetDialog(selectionDialog);
                    return true;

                default:
                    return false;
            }
        });

        popupMenu.show();
    }

    // Confirm before manually ending an active budget
    private void confirmEndActiveBudget(BudgetPlan activeBudget) {

        // Protect budget management actions
        if (financeVisit == null
                || !financeVisit.verified
                || !isBalanceVisible) {

            Toast.makeText(
                    this,
                    "Unlock financial amounts before ending the budget.",
                    Toast.LENGTH_SHORT
            ).show();

            return;
        }

        androidx.appcompat.app.AlertDialog confirmationDialog =
                new androidx.appcompat.app.AlertDialog.Builder(this)
                        .setTitle("End Budget?")
                        .setMessage(
                                "This budget will end today and move to "
                                        + "Budget History. Automatic renewal will stop."
                                        + "\n\nYour existing transactions and account "
                                        + "balances will not be affected.")
                        .setNegativeButton("Cancel", null)
                        .setPositiveButton("End Budget", (d, which) -> {

                            // Recheck financial access before archiving
                            if (financeVisit == null
                                    || !financeVisit.verified
                                    || !isBalanceVisible) {
                                return;
                            }

                            try {

                                budgetRepository.endActiveBudget(
                                        activeBudget.getBudgetId());

                            } catch (IllegalArgumentException |
                                     IllegalStateException e) {

                                Toast.makeText(
                                        this,
                                        e.getMessage() == null
                                                ? "Unable to end budget."
                                                : e.getMessage(),
                                        Toast.LENGTH_LONG
                                ).show();

                                return;
                            }

                            refreshBudgetManagementUI();

                            Toast.makeText(
                                    this,
                                    "Budget ended and moved to history.",
                                    Toast.LENGTH_SHORT
                            ).show();
                        })
                        .create();

        showProtectedBudgetDialog(confirmationDialog);

        confirmationDialog.getButton(
                android.content.DialogInterface.BUTTON_POSITIVE
        ).setTextColor(
                ContextCompat.getColor(
                        this, R.color.finance_expense));
    }

    // Display the Budget Management options menu
    private void showBudgetOptionsMenu(View anchor) {

        // Create an anchored popup menu
        androidx.appcompat.widget.PopupMenu popupMenu =
                new androidx.appcompat.widget.PopupMenu(this, anchor);

        // Provide access to budget creation
        popupMenu.getMenu().add("Create Budget");

        // Provide access to archived budgets
        popupMenu.getMenu().add("Budget History");

        // Retrieve the current active budget
        java.util.List<BudgetPlan> activeBudgets =
                budgetRepository.getActiveBudgets();

        // Allow manual ending only when an active budget exists
        if (!activeBudgets.isEmpty()) {
            popupMenu.getMenu().add("End Budget");
        }

        // Handle the selected budget action
        popupMenu.setOnMenuItemClickListener(item -> {

            if ("Create Budget".contentEquals(item.getTitle())) {
                showCreateBudgetDialog();
                return true;
            }

            // Open the Budget History page
            if ("Budget History".contentEquals(item.getTitle())) {
                openBudgetHistoryPage();
                return true;
            }

            // Confirm before ending the current active budget
            if ("End Budget".contentEquals(item.getTitle())) {

                if (!activeBudgets.isEmpty()) {
                    confirmEndActiveBudget(activeBudgets.get(0));
                }

                return true;
            }

            return false;
        });

        // Display the available budget actions
        popupMenu.show();
    }

    // Track protected budget dialogs
    private final java.util.List<android.app.Dialog> protectedBudgetDialogs =
            new java.util.ArrayList<>();

    // Display a protected budget dialog
    private void showProtectedBudgetDialog(android.app.Dialog dialog) {

        android.view.Window window = dialog.getWindow();

        if (window != null) {
            window.addFlags(
                    android.view.WindowManager.LayoutParams.FLAG_SECURE);
        }

        protectedBudgetDialogs.add(dialog);

        dialog.setOnDismissListener(ignored ->
                protectedBudgetDialogs.remove(dialog));

        dialog.show();
    }

    // Dismiss protected dialogs when Finance loses focus
    private void dismissProtectedBudgetDialogs() {

        java.util.List<android.app.Dialog> dialogs =
                new java.util.ArrayList<>(protectedBudgetDialogs);

        protectedBudgetDialogs.clear();

        for (int i = dialogs.size() - 1; i >= 0; i--) {
            dialogs.get(i).dismiss();
        }
    }

    // Confirm and remove an existing category budget
    private void confirmRemoveCategoryBudget(
            BudgetPlan activeBudget,
            String categoryName
    ) {

        // Protect financial information
        if (financeVisit == null
                || !financeVisit.verified
                || !isBalanceVisible) {

            Toast.makeText(this,
                    "Unlock financial amounts before editing.",
                    Toast.LENGTH_SHORT).show();
            return;
        }

        java.util.Map<String, Long> originalLimits =
                new java.util.LinkedHashMap<>(
                        activeBudget.getCategoryLimitsSen());

        if (!originalLimits.containsKey(categoryName)) {
            return;
        }

        // Prevent removing the final budget limit
        if (originalLimits.size() == 1
                && activeBudget.getOverallLimitSen() == null) {

            new androidx.appcompat.app.AlertDialog.Builder(this)
                    .setTitle("Cannot Remove Budget")
                    .setMessage(
                            "At least one budget limit is required. "
                                    + "Add another category or an overall budget first.")
                    .setPositiveButton("OK", null)
                    .show();

            return;
        }

        // Confirm removal before changing budget data
        androidx.appcompat.app.AlertDialog confirmationDialog =
                new androidx.appcompat.app.AlertDialog.Builder(this)
                        .setTitle("Remove Category Budget?")
                        .setMessage(
                                "Remove the budget limit for "
                                        + categoryName
                                        + "? Your existing transactions "
                                        + "will not be deleted.")
                        .setNegativeButton("Cancel", null)
                        .setPositiveButton("Remove", (d, which) -> {

                            if (financeVisit == null
                                    || !financeVisit.verified
                                    || !isBalanceVisible) {
                                return;
                            }

                            java.util.Map<String, Long> updatedLimits =
                                    new java.util.LinkedHashMap<>(
                                            originalLimits);

                            updatedLimits.remove(categoryName);

                            try {

                                if (activeBudget.isScheduled()) {

                                    budgetRepository.updateScheduledBudgetLimits(
                                            activeBudget.getBudgetId(),
                                            activeBudget.getOverallLimitSen(),
                                            originalLimits,
                                            activeBudget.getOverallLimitSen(),
                                            updatedLimits
                                    );

                                } else {

                                    budgetRepository
                                            .updateActiveBudgetCategoryLimits(
                                                    activeBudget.getBudgetId(),
                                                    originalLimits,
                                                    updatedLimits);
                                }

                            } catch (IllegalArgumentException |
                                     IllegalStateException |
                                     ArithmeticException e) {

                                Toast.makeText(
                                        this,
                                        e.getMessage() == null
                                                ? "Unable to remove category budget."
                                                : e.getMessage(),
                                        Toast.LENGTH_LONG
                                ).show();

                                return;
                            }

                            refreshBudgetManagementUI();

                            Toast.makeText(
                                    this,
                                    "Category budget removed.",
                                    Toast.LENGTH_SHORT
                            ).show();
                        })
                        .create();

        showProtectedBudgetDialog(confirmationDialog);

        confirmationDialog.getButton(
                android.content.DialogInterface.BUTTON_POSITIVE
        ).setTextColor(
                androidx.core.content.ContextCompat.getColor(
                        this, R.color.finance_expense));
    }

    // Display available actions for a category budget
    private void showCategoryBudgetOptionsMenu(
            View anchor,
            BudgetPlan activeBudget,
            String categoryName
    ) {

        androidx.appcompat.widget.PopupMenu popupMenu =
                new androidx.appcompat.widget.PopupMenu(this, anchor);

        popupMenu.getMenu().add("Edit Budget");
        popupMenu.getMenu().add("Remove Budget");

        popupMenu.setOnMenuItemClickListener(item -> {

            if ("Edit Budget".contentEquals(item.getTitle())) {

                showCategoryBudgetEditor(
                        activeBudget, categoryName);

                return true;
            }

            if ("Remove Budget".contentEquals(item.getTitle())) {

                confirmRemoveCategoryBudget(
                        activeBudget, categoryName);

                return true;
            }

            return false;
        });

        popupMenu.show();
    }

    // Display the shared category budget editor
    private void showCategoryBudgetEditor(
            BudgetPlan activeBudget,
            String existingCategory
    ) {

        // Protect financial information
        if (financeVisit == null
                || !financeVisit.verified
                || !isBalanceVisible) {

            Toast.makeText(this,
                    "Unlock financial amounts before editing.",
                    Toast.LENGTH_SHORT).show();
            return;
        }

        final boolean editMode = existingCategory != null;

        java.util.Map<String, Long> originalLimits =
                new java.util.LinkedHashMap<>(
                        activeBudget.getCategoryLimitsSen());

        final String[] selectedCategory = {existingCategory};

        android.app.Dialog dialog = new android.app.Dialog(this);

        dialog.setContentView(
                R.layout.dialog_finance_edit_category_budget);

        dialog.setCanceledOnTouchOutside(false);

        TextView title = dialog.findViewById(
                R.id.tvFinanceCategoryEditorTitle);

        TextView categoryName = dialog.findViewById(
                R.id.tvFinanceCategoryEditorName);

        android.widget.Button selectCategoryButton =
                dialog.findViewById(
                        R.id.btnFinanceCategoryEditorSelect);

        android.widget.EditText amountInput =
                dialog.findViewById(
                        R.id.etFinanceCategoryEditorAmount);

        TextView spentView = dialog.findViewById(
                R.id.tvFinanceCategoryEditorSpent);

        TextView remainingLabel = dialog.findViewById(
                R.id.tvFinanceCategoryEditorRemainingLabel);

        TextView remainingView = dialog.findViewById(
                R.id.tvFinanceCategoryEditorRemaining);

        TextView errorView = dialog.findViewById(
                R.id.tvFinanceCategoryEditorError);

        View summary = dialog.findViewById(
                R.id.financeCategoryEditorSummary);

        android.widget.Button saveButton =
                dialog.findViewById(
                        R.id.btnFinanceCategoryEditorSave);

        View cancelButton = dialog.findViewById(
                R.id.btnFinanceCategoryEditorCancel);

        // Configure Add and Edit modes
        title.setText(editMode
                ? "Edit Category Budget"
                : "Add Category Budget");

        saveButton.setText(editMode
                ? "Save Changes"
                : "Add Budget");

        categoryName.setVisibility(
                editMode ? View.VISIBLE : View.GONE);

        selectCategoryButton.setVisibility(
                editMode ? View.GONE : View.VISIBLE);

        if (editMode) {

            Long existingLimit =
                    originalLimits.get(existingCategory);

            if (existingLimit == null) {
                return;
            }

            categoryName.setText(existingCategory);

            amountInput.setText(
                    java.math.BigDecimal
                            .valueOf(existingLimit, 2)
                            .toPlainString());
        }

        // Refresh the spending preview
        Runnable updatePreview = () -> {

            String category = selectedCategory[0];

            if (category == null) {
                summary.setVisibility(View.GONE);
                saveButton.setEnabled(false);
                return;
            }

            // Hide spending information before the budget starts
            if (activeBudget.isScheduled()) {

                summary.setVisibility(View.GONE);

                Long scheduledLimitSen = parseBudgetAmountToSen(
                        amountInput.getText().toString());

                saveButton.setEnabled(
                        scheduledLimitSen != null
                                && scheduledLimitSen > 0);

                return;
            }

            summary.setVisibility(View.VISIBLE);

            long spentSen =
                    calculateBudgetSpentSen(
                            activeBudget, category);

            spentView.setText(formatAmount(spentSen));

            Long limitSen = parseBudgetAmountToSen(
                    amountInput.getText().toString());

            if (limitSen == null || limitSen <= 0) {

                remainingLabel.setText("Remaining Budget");
                remainingView.setText("—");
                remainingView.setTextColor(
                        androidx.core.content.ContextCompat.getColor(
                                this, R.color.finance_text_primary));

                saveButton.setEnabled(false);
                return;
            }

            long remainingSen =
                    MoneyUtils.subtract(limitSen, spentSen);

            boolean exceeded = remainingSen < 0;

            remainingLabel.setText(exceeded
                    ? "Exceeded By"
                    : "Remaining Budget");

            remainingView.setText(formatAmount(
                    exceeded
                            ? MoneyUtils.negate(remainingSen)
                            : remainingSen));

            remainingView.setTextColor(
                    androidx.core.content.ContextCompat.getColor(
                            this,
                            exceeded
                                    ? R.color.finance_expense
                                    : R.color.finance_primary));

            saveButton.setEnabled(true);
        };

        // Select an unused expense category
        selectCategoryButton.setOnClickListener(v -> {

            java.util.List<String> availableCategories =
                    new java.util.ArrayList<>();

            for (String category : getResources().getStringArray(
                    R.array.finance_expense_categories)) {

                if (!originalLimits.containsKey(category)
                        && !availableCategories.contains(category)) {

                    availableCategories.add(category);
                }
            }

            if (availableCategories.isEmpty()) {

                errorView.setText(
                        "All available categories already have budgets.");

                errorView.setVisibility(View.VISIBLE);
                return;
            }

            String[] options =
                    availableCategories.toArray(new String[0]);

            androidx.appcompat.app.AlertDialog categorySelectionDialog =
                    new androidx.appcompat.app.AlertDialog.Builder(this)
                            .setTitle("Select Category")
                            .setItems(options, (d, which) -> {

                                selectedCategory[0] = options[which];

                                selectCategoryButton.setText(
                                        selectedCategory[0]);

                                errorView.setVisibility(View.GONE);

                                updatePreview.run();
                            })
                            .setNegativeButton("Cancel", null)
                            .create();

            showProtectedBudgetDialog(categorySelectionDialog);
        });

        // Update the preview whenever the amount changes
        amountInput.addTextChangedListener(
                new android.text.TextWatcher() {

                    @Override
                    public void beforeTextChanged(
                            CharSequence s,
                            int start,
                            int count,
                            int after) {
                    }

                    @Override
                    public void onTextChanged(
                            CharSequence s,
                            int start,
                            int before,
                            int count) {

                        errorView.setVisibility(View.GONE);

                        updatePreview.run();
                    }

                    @Override
                    public void afterTextChanged(
                            android.text.Editable s) {
                    }
                });

        cancelButton.setOnClickListener(v -> dialog.dismiss());

        // Save the new or updated category budget
        saveButton.setOnClickListener(v -> {

            // Recheck financial privacy before saving
            if (financeVisit == null
                    || !financeVisit.verified
                    || !isBalanceVisible) {

                dialog.dismiss();
                return;
            }

            errorView.setVisibility(View.GONE);

            String category = selectedCategory[0];

            Long newLimitSen = parseBudgetAmountToSen(
                    amountInput.getText().toString());

            // Validate the selected category
            if (category == null) {

                errorView.setText("Select a category.");
                errorView.setVisibility(View.VISIBLE);
                return;
            }

            // Validate the budget amount
            if (newLimitSen == null || newLimitSen <= 0) {

                amountInput.setError(
                        "Enter a valid amount greater than zero.");
                return;
            }

            // Prevent duplicate category budgets
            if (!editMode && originalLimits.containsKey(category)) {

                errorView.setText(
                        "This category already has a budget.");

                errorView.setVisibility(View.VISIBLE);
                return;
            }

            // Prepare updated category limits
            java.util.Map<String, Long> updatedLimits =
                    new java.util.LinkedHashMap<>(originalLimits);

            updatedLimits.put(category, newLimitSen);

            try {

                // Validate and save according to budget status
                if (activeBudget.isScheduled()) {

                    budgetRepository.updateScheduledBudgetLimits(
                            activeBudget.getBudgetId(),
                            activeBudget.getOverallLimitSen(),
                            originalLimits,
                            activeBudget.getOverallLimitSen(),
                            updatedLimits
                    );

                } else {

                    budgetRepository.updateActiveBudgetCategoryLimits(
                            activeBudget.getBudgetId(),
                            originalLimits,
                            updatedLimits
                    );
                }

            } catch (IllegalArgumentException |
                     IllegalStateException |
                     ArithmeticException e) {

                errorView.setText(
                        e.getMessage() == null
                                ? "Unable to save category budget."
                                : e.getMessage());

                errorView.setVisibility(View.VISIBLE);
                return;
            }

            dialog.dismiss();

            refreshBudgetManagementUI();

            Toast.makeText(
                    this,
                    editMode
                            ? "Category budget updated."
                            : "Category budget added.",
                    Toast.LENGTH_SHORT
            ).show();
        });

        updatePreview.run();

        showProtectedBudgetDialog(dialog);

        if (dialog.getWindow() != null) {

            dialog.getWindow().setBackgroundDrawableResource(
                    android.R.color.transparent);

            dialog.getWindow().setLayout(
                    (int) (getResources()
                            .getDisplayMetrics().widthPixels * 0.92f),
                    android.view.ViewGroup.LayoutParams.WRAP_CONTENT);

            dialog.getWindow().setSoftInputMode(
                    android.view.WindowManager.LayoutParams
                            .SOFT_INPUT_ADJUST_RESIZE);
        }
    }

    // Open the overall budget editor for the active budget
    private void showOverallBudgetEditDialog() {

        java.util.List<BudgetPlan> activeBudgets =
                budgetRepository.getActiveBudgets();

        if (activeBudgets.isEmpty()) {
            return;
        }

        showOverallBudgetEditDialog(activeBudgets.get(0));
    }

    // Add or edit the overall limit of the selected budget
    private void showOverallBudgetEditDialog(
            BudgetPlan selectedBudget
    ) {

        // Protect existing financial amounts
        if (financeVisit == null
                || !financeVisit.verified
                || !isBalanceVisible) {

            Toast.makeText(
                    this,
                    "Unlock financial amounts before editing.",
                    Toast.LENGTH_SHORT
            ).show();

            return;
        }

        Long currentLimit = selectedBudget.getOverallLimitSen();

        View dialogView = getLayoutInflater().inflate(
                R.layout.dialog_finance_edit_overall_budget,
                null
        );

        android.widget.EditText amountInput =
                dialogView.findViewById(
                        R.id.etFinanceEditOverallBudgetAmount);

        // Display the existing limit without grouping separators
        if (currentLimit != null) {
            amountInput.setText(
                    java.math.BigDecimal.valueOf(currentLimit, 2)
                            .toPlainString()
            );
        }

        androidx.appcompat.app.AlertDialog dialog =
                new androidx.appcompat.app.AlertDialog.Builder(this)
                        .setTitle(currentLimit == null
                                ? "Add Overall Budget"
                                : "Edit Overall Budget")
                        .setView(dialogView)
                        .setNegativeButton("Cancel", null)
                        .setPositiveButton(
                                currentLimit == null
                                        ? "Add Budget"
                                        : "Save Changes",
                                null)
                        .create();

        dialog.setOnShowListener(d ->
                dialog.getButton(
                        android.content.DialogInterface.BUTTON_POSITIVE
                ).setOnClickListener(v -> {

                    if (financeVisit == null
                            || !financeVisit.verified
                            || !isBalanceVisible) {
                        dialog.dismiss();
                        return;
                    }

                    try {

                        long newLimitSen =
                                MoneyUtils.parseRinggitToSen(
                                        amountInput.getText().toString());

                        if (newLimitSen <= 0) {
                            amountInput.setError(
                                    "Enter an amount greater than zero.");
                            return;
                        }

                        // Save changes according to the budget status
                        if (selectedBudget.isScheduled()) {

                            budgetRepository.updateScheduledBudgetLimits(
                                    selectedBudget.getBudgetId(),
                                    currentLimit,
                                    selectedBudget.getCategoryLimitsSen(),
                                    newLimitSen,
                                    selectedBudget.getCategoryLimitsSen()
                            );

                        } else {

                            budgetRepository.updateActiveBudgetOverallLimit(
                                    selectedBudget.getBudgetId(),
                                    newLimitSen
                            );
                        }

                    } catch (IllegalArgumentException |
                             IllegalStateException |
                             ArithmeticException e) {

                        amountInput.setError(
                                e.getMessage() == null
                                        ? "Unable to update budget."
                                        : e.getMessage());

                        return;
                    }

                    dialog.dismiss();

                    refreshBudgetManagementUI();

                    Toast.makeText(
                            this,
                            "Overall budget updated.",
                            Toast.LENGTH_SHORT
                    ).show();
                }));

        showProtectedBudgetDialog(dialog);
    }

    // Refresh budget management UI using repository data
    private void refreshBudgetManagementUI() {

        // Refresh the selected scheduled budget when visible
        if (findViewById(R.id.financeScheduledBudgetDetailsPage)
                .getVisibility() == View.VISIBLE) {

            refreshScheduledBudgetDetails();
        }

        // Apply the shared financial authentication and privacy state
        final boolean showBudgetAmounts =
                financeVisit != null
                        && financeVisit.verified
                        && isBalanceVisible;

        // Retrieve the budget repository
        BudgetRepository repository =
                BudgetRepository.getInstance();

        // Retrieve active and scheduled budgets
        java.util.List<BudgetPlan> activeBudgets =
                repository.getActiveBudgets();

        java.util.List<BudgetPlan> scheduledBudgets =
                repository.getScheduledBudgets();

        // Determine the current budget state
        boolean hasActiveBudget = !activeBudgets.isEmpty();
        boolean hasScheduledBudgets = !scheduledBudgets.isEmpty();

        // Retrieve the current active budget
        BudgetPlan activeBudget = hasActiveBudget
                ? activeBudgets.get(0)
                : null;

        // Determine the configured budget components
        boolean hasOverallBudget = hasActiveBudget
                && activeBudget.getOverallLimitSen() != null;

        boolean hasCategoryBudgets = hasActiveBudget
                && !activeBudget.getCategoryLimitsSen().isEmpty();

        // Display the privacy control when financial budget data exists
        findViewById(R.id.btnFinanceBudgetVisibility)
                .setVisibility(hasActiveBudget || hasScheduledBudgets
                        ? View.VISIBLE : View.GONE);

        // Keep budget options available for history access
        findViewById(R.id.btnFinanceBudgetOptions)
                .setVisibility(View.VISIBLE);

        // Display the overall budget edit action
        findViewById(R.id.btnFinanceEditOverallBudget)
                .setVisibility(hasOverallBudget
                        ? View.VISIBLE : View.GONE);

        // Display the add category budget action
        findViewById(R.id.btnFinanceAddCategoryBudget)
                .setVisibility(hasActiveBudget
                        ? View.VISIBLE : View.GONE);

        // Display scheduled budgets only when available
        findViewById(R.id.financeScheduledBudgetsCard)
                .setVisibility(hasScheduledBudgets
                        ? View.VISIBLE : View.GONE);

        // Render scheduled budgets with the shared privacy state
        renderScheduledBudgets(
                scheduledBudgets,
                showBudgetAmounts
        );

        // Retrieve the empty state text views
        TextView budgetEmptyTitle =
                findViewById(R.id.tvFinanceBudgetEmptyTitle);

        TextView budgetEmptyDescription =
                findViewById(R.id.tvFinanceBudgetEmptyDescription);

        // Adapt the empty state to the current budget configuration
        if (hasScheduledBudgets) {

            budgetEmptyTitle.setText("Upcoming budgets");

            budgetEmptyDescription.setText(
                    "Your scheduled budgets have not started yet.");

        } else {

            budgetEmptyTitle.setText("No active budget");

            budgetEmptyDescription.setText(
                    "Set spending limits and track your expenses.");
        }

        // Control the no-active-budget state
        findViewById(R.id.financeBudgetManagementEmptyState)
                .setVisibility(hasActiveBudget
                        ? View.GONE : View.VISIBLE);

        // Control the active budget period card
        findViewById(R.id.financeBudgetPeriodCard)
                .setVisibility(hasActiveBudget
                        ? View.VISIBLE : View.GONE);

        // Control the overall budget summary card
        findViewById(R.id.financeOverallBudgetCard)
                .setVisibility(hasOverallBudget
                        ? View.VISIBLE : View.GONE);

        // Display the overall budget empty state when applicable
        findViewById(R.id.financeOverallBudgetEmptyState)
                .setVisibility(hasActiveBudget && !hasOverallBudget
                        ? View.VISIBLE : View.GONE);

        // Control the category budgets section
        findViewById(R.id.financeCategoryBudgetsCard)
                .setVisibility(hasActiveBudget
                        ? View.VISIBLE : View.GONE);

        // Control the category budget empty state
        findViewById(R.id.financeCategoryBudgetsEmptyState)
                .setVisibility(hasActiveBudget && !hasCategoryBudgets
                        ? View.VISIBLE : View.GONE);

        // Control the dynamic category budget list
        findViewById(R.id.financeCategoryBudgetList)
                .setVisibility(hasCategoryBudgets
                        ? View.VISIBLE : View.GONE);

        // Display allocation only for combined budgets
        findViewById(R.id.financeBudgetAllocationCard)
                .setVisibility(hasOverallBudget && hasCategoryBudgets
                        ? View.VISIBLE : View.GONE);

        // Render the current active budget period
        if (hasActiveBudget) {

            // Locate the budget period views
            TextView budgetPeriodType =
                    findViewById(R.id.tvFinanceBudgetPeriodType);

            TextView budgetDateRange =
                    findViewById(R.id.tvFinanceBudgetDateRange);

            TextView budgetRenewal =
                    findViewById(R.id.tvFinanceBudgetRenewal);

            // Resolve the budget period display name
            String periodType;

            switch (activeBudget.getPeriodType()) {

                case WEEKLY:
                    periodType = "Weekly";
                    break;

                case MONTHLY:
                    periodType = "Monthly";
                    break;

                case CUSTOM:
                    periodType = "Custom";
                    break;

                default:
                    throw new IllegalStateException(
                            "Unsupported budget period type");
            }

            // Format the active budget date range
            java.time.format.DateTimeFormatter dateFormatter =
                    java.time.format.DateTimeFormatter.ofPattern(
                            "dd MMM yyyy",
                            java.util.Locale.ENGLISH);

            String dateRange =
                    activeBudget.getStartDate().format(dateFormatter)
                            + " – "
                            + activeBudget.getEndDate().format(dateFormatter);

            // Display the budget period information
            budgetPeriodType.setText(periodType);
            budgetDateRange.setText(dateRange);

            // Display the configured automatic renewal setting
            budgetRenewal.setText(
                    activeBudget.isRecurring()
                            ? "Automatic renewal enabled"
                            : "Automatic renewal disabled");
        }

        // Render the configured overall budget
        if (hasOverallBudget) {

            // Retrieve the overall budget limit in sen
            long overallLimitSen =
                    activeBudget.getOverallLimitSen();

            // Locate the overall budget summary views
            TextView overallBudgetLimit =
                    findViewById(R.id.tvFinanceOverallBudgetLimit);

            TextView overallBudgetRemaining =
                    findViewById(R.id.tvFinanceOverallBudgetRemaining);

            TextView overallBudgetSpent =
                    findViewById(R.id.tvFinanceOverallBudgetSpent);

            TextView overallBudgetPercentage =
                    findViewById(R.id.tvFinanceOverallBudgetPercentage);

            android.widget.ProgressBar overallBudgetProgress =
                    findViewById(R.id.progressFinanceOverallBudget);

            // Convert the budget limit from sen to RM
            String formattedOverallLimit = formatAmount(overallLimitSen);

            // Display the overall budget limit with privacy protection
            overallBudgetLimit.setText(
                    showBudgetAmounts
                            ? formattedOverallLimit
                            : "RM ••••••");

            // Retrieve the remaining budget label
            TextView remainingBudgetLabel =
                    findViewById(R.id.tvFinanceOverallRemainingLabel);

            // Retrieve the overall budget status view
            TextView overallBudgetStatusView =
                    findViewById(R.id.tvFinanceOverallBudgetStatus);

            // Display actual spending only when amounts are visible
            if (showBudgetAmounts) {

                // Calculate actual spending within the budget period
                long overallSpentSen =
                        calculateOverallBudgetSpentSen(activeBudget);

                // Calculate the remaining budget
                long overallRemainingSen =
                        MoneyUtils.subtract(
                                overallLimitSen,
                                overallSpentSen);

                // Calculate the actual budget usage percentage
                java.math.BigDecimal usagePercentage =
                        java.math.BigDecimal.valueOf(overallSpentSen)
                                .multiply(java.math.BigDecimal.valueOf(100))
                                .divide(
                                        java.math.BigDecimal.valueOf(
                                                overallLimitSen),
                                        0,
                                        java.math.RoundingMode.DOWN);

                // Display remaining or exceeded budget amount
                if (overallRemainingSen < 0) {

                    remainingBudgetLabel.setText("Exceeded By");

                    overallBudgetRemaining.setText(
                            formatAmount(
                                    MoneyUtils.negate(overallRemainingSen)));

                } else {

                    remainingBudgetLabel.setText("Remaining Budget");

                    overallBudgetRemaining.setText(
                            formatAmount(overallRemainingSen));
                }

                // Display actual spending and usage
                overallBudgetSpent.setText(
                        formatAmount(overallSpentSen));

                overallBudgetPercentage.setText(
                        usagePercentage.toPlainString() + "%");

                // Cap the visual progress at 100 percent
                overallBudgetProgress.setProgress(
                        usagePercentage
                                .min(java.math.BigDecimal.valueOf(100))
                                .intValue());

                overallBudgetProgress.setVisibility(View.VISIBLE);

                // Determine the current overall budget usage status
                BudgetUsageStatus overallUsageStatus =
                        determineBudgetUsageStatus(
                                overallSpentSen,
                                overallLimitSen,
                                activeBudget.getWarningThreshold(),
                                activeBudget.getCriticalThreshold());

                // Apply the overall budget status visuals
                applyBudgetUsageStatus(
                        overallUsageStatus,
                        overallBudgetStatusView,
                        overallBudgetPercentage,
                        overallBudgetProgress);

            } else {

                // Protect amounts and budget usage information
                remainingBudgetLabel.setText("Remaining Budget");

                overallBudgetRemaining.setText("RM ••••••");
                overallBudgetSpent.setText("RM ••••••");
                overallBudgetPercentage.setText("•••%");

                // Reset budget status visuals for financial privacy
                resetBudgetUsageStatus(
                        overallBudgetStatusView,
                        overallBudgetPercentage,
                        overallBudgetProgress);
            }
        }

        // Locate the dynamic category budget container
        LinearLayout categoryBudgetContainer =
                findViewById(R.id.financeCategoryBudgetList);

        // Clear previously rendered category budget rows
        categoryBudgetContainer.removeAllViews();

        // Render all configured category budgets
        if (hasCategoryBudgets) {

            // Retrieve the configured category budget limits
            java.util.Map<String, Long> categoryLimits =
                    activeBudget.getCategoryLimitsSen();

            // Retrieve the layout inflater
            android.view.LayoutInflater inflater =
                    getLayoutInflater();

            // Generate one summary row for each category
            for (java.util.Map.Entry<String, Long> entry
                    : categoryLimits.entrySet()) {

                // Retrieve category information
                String categoryName = entry.getKey();
                long categoryLimitSen = entry.getValue();

                // Inflate the category budget summary layout
                View categorySummaryRow = inflater.inflate(
                        R.layout.item_finance_category_budget_summary,
                        categoryBudgetContainer,
                        false);

                // Associate the row with its budget category
                categorySummaryRow.setTag(categoryName);

                // Locate category summary views
                TextView categoryNameView =
                        categorySummaryRow.findViewById(
                                R.id.tvFinanceCategorySummaryName);

                TextView categoryLimitView =
                        categorySummaryRow.findViewById(
                                R.id.tvFinanceCategorySummaryLimit);

                TextView categoryRemainingView =
                        categorySummaryRow.findViewById(
                                R.id.tvFinanceCategorySummaryRemaining);

                TextView categoryRemainingLabel =
                        categorySummaryRow.findViewById(
                                R.id.tvFinanceCategorySummaryRemainingLabel);

                TextView categoryStatusView =
                        categorySummaryRow.findViewById(
                                R.id.tvFinanceCategorySummaryStatus);

                TextView categorySpentView =
                        categorySummaryRow.findViewById(
                                R.id.tvFinanceCategorySummarySpent);

                TextView categoryPercentageView =
                        categorySummaryRow.findViewById(
                                R.id.tvFinanceCategorySummaryPercentage);

                android.widget.ProgressBar categoryProgress =
                        categorySummaryRow.findViewById(
                                R.id.progressFinanceCategorySummary);

                // Format the configured category budget limit
                String formattedCategoryLimit = formatAmount(categoryLimitSen);

                // Display the category information with privacy protection
                categoryNameView.setText(categoryName);

                categoryLimitView.setText(
                        showBudgetAmounts
                                ? formattedCategoryLimit
                                : "RM ••••••");

                // Display actual category spending when amounts are visible
                if (showBudgetAmounts) {

                    // Calculate spending for this category
                    long categorySpentSen =
                            calculateBudgetSpentSen(
                                    activeBudget,
                                    categoryName);

                    // Calculate the remaining category budget
                    long categoryRemainingSen =
                            MoneyUtils.subtract(
                                    categoryLimitSen,
                                    categorySpentSen);

                    // Calculate the category budget usage percentage
                    java.math.BigDecimal categoryUsagePercentage =
                            java.math.BigDecimal.valueOf(categorySpentSen)
                                    .multiply(java.math.BigDecimal.valueOf(100))
                                    .divide(
                                            java.math.BigDecimal.valueOf(
                                                    categoryLimitSen),
                                            0,
                                            java.math.RoundingMode.DOWN);

                    // Display remaining or exceeded budget amount
                    if (categoryRemainingSen < 0) {

                        categoryRemainingLabel.setText("Exceeded By");

                        categoryRemainingView.setText(
                                formatAmount(
                                        MoneyUtils.negate(
                                                categoryRemainingSen)));

                    } else {

                        categoryRemainingLabel.setText("Remaining Budget");

                        categoryRemainingView.setText(
                                formatAmount(categoryRemainingSen));
                    }

                    // Display actual category spending
                    categorySpentView.setText(
                            formatAmount(categorySpentSen));

                    // Display actual budget usage percentage
                    categoryPercentageView.setText(
                            categoryUsagePercentage.toPlainString() + "%");

                    // Cap visual progress at 100 percent
                    categoryProgress.setProgress(
                            categoryUsagePercentage
                                    .min(java.math.BigDecimal.valueOf(100))
                                    .intValue());

                    categoryProgress.setVisibility(View.VISIBLE);

                    // Determine the current category budget usage status
                    BudgetUsageStatus categoryUsageStatus =
                            determineBudgetUsageStatus(
                                    categorySpentSen,
                                    categoryLimitSen,
                                    activeBudget.getWarningThreshold(),
                                    activeBudget.getCriticalThreshold());

                    // Apply the category budget status visuals
                    applyBudgetUsageStatus(
                            categoryUsageStatus,
                            categoryStatusView,
                            categoryPercentageView,
                            categoryProgress);

                } else {

                    // Protect category budget financial information
                    categoryRemainingLabel.setText("Remaining Budget");

                    categoryRemainingView.setText("RM ••••••");
                    categorySpentView.setText("RM ••••••");
                    categoryPercentageView.setText("•••%");

                    // Reset category status visuals for financial privacy
                    resetBudgetUsageStatus(
                            categoryStatusView,
                            categoryPercentageView,
                            categoryProgress);
                }

                // Connect category budget management actions
                View categoryOptionsButton =
                        categorySummaryRow.findViewById(
                                R.id.btnFinanceCategorySummaryOptions);

                categoryOptionsButton.setVisibility(View.VISIBLE);

                categoryOptionsButton.setContentDescription(
                        "Manage " + categoryName + " budget");

                categoryOptionsButton.setOnClickListener(v ->
                        showCategoryBudgetOptionsMenu(
                                v, activeBudget, categoryName));

                // Add the completed summary row to the container
                categoryBudgetContainer.addView(categorySummaryRow);
            }
        }

        // Render the budget allocation summary for combined budgets
        if (hasOverallBudget && hasCategoryBudgets) {

            // Retrieve the configured overall budget limit
            long overallLimitSen =
                    activeBudget.getOverallLimitSen();

            // Calculate the total allocated category budget
            long allocatedBudgetSen = 0L;

            for (long categoryLimitSen
                    : activeBudget.getCategoryLimitsSen().values()) {

                allocatedBudgetSen = Math.addExact(
                        allocatedBudgetSen,
                        categoryLimitSen);
            }

            // Calculate the remaining unallocated budget
            long unallocatedBudgetSen =
                    overallLimitSen - allocatedBudgetSen;

            // Calculate the allocation percentage
            int allocationPercentage =
                    java.math.BigDecimal.valueOf(allocatedBudgetSen)
                            .multiply(java.math.BigDecimal.valueOf(100))
                            .divide(
                                    java.math.BigDecimal.valueOf(
                                            overallLimitSen),
                                    0,
                                    java.math.RoundingMode.DOWN)
                            .intValueExact();

            // Locate the budget allocation views
            TextView allocatedBudgetView =
                    findViewById(R.id.tvFinanceBudgetAllocated);

            TextView unallocatedBudgetView =
                    findViewById(R.id.tvFinanceBudgetUnallocated);

            TextView allocationPercentageView =
                    findViewById(
                            R.id.tvFinanceBudgetAllocationPercentage);

            android.widget.ProgressBar allocationProgress =
                    findViewById(R.id.progressFinanceBudgetAllocation);

            // Format the allocated budget amount
            String formattedAllocatedBudget = formatAmount(allocatedBudgetSen);

            // Format the unallocated budget amount
            String formattedUnallocatedBudget = formatAmount(unallocatedBudgetSen);

            // Display the calculated allocation amounts with privacy protection
            allocatedBudgetView.setText(
                    showBudgetAmounts
                            ? formattedAllocatedBudget
                            : "RM ••••••");

            unallocatedBudgetView.setText(
                    showBudgetAmounts
                            ? formattedUnallocatedBudget
                            : "RM ••••••");

            // Protect the allocation percentage
            allocationPercentageView.setText(
                    showBudgetAmounts
                            ? allocationPercentage + "%"
                            : "•••%");

            // Apply privacy protection to the allocation progress indicator
            allocationProgress.setMax(100);

            allocationProgress.setProgress(
                    showBudgetAmounts ? allocationPercentage : 0);

            allocationProgress.setVisibility(
                    showBudgetAmounts ? View.VISIBLE : View.GONE);
        }
    }

    // Display the Create Budget dialog
    private void showCreateBudgetDialog() {

        android.app.Dialog dialog =
                new android.app.Dialog(this);

        dialog.setContentView(
                R.layout.dialog_finance_create_budget
        );

        dialog.setCancelable(true);
        dialog.setCanceledOnTouchOutside(false);

        // Initialize budget period card references
        View weeklyCard = dialog.findViewById(R.id.cardFinanceBudgetWeekly);
        View monthlyCard = dialog.findViewById(R.id.cardFinanceBudgetMonthly);
        View customCard = dialog.findViewById(R.id.cardFinanceBudgetCustom);

        // Manage mutually exclusive budget period selection
        View[] budgetPeriodCards = {
                weeklyCard,
                monthlyCard,
                customCard
        };

        // Initialize budget date controls
        androidx.appcompat.widget.AppCompatButton budgetStartDateButton =
                dialog.findViewById(
                        R.id.btnFinanceBudgetStartDate);

        androidx.appcompat.widget.AppCompatButton budgetEndDateButton =
                dialog.findViewById(
                        R.id.btnFinanceBudgetEndDate);

        TextView budgetDateSummary =
                dialog.findViewById(
                        R.id.tvFinanceBudgetDateSummary);

        // Retrieve today's date
        final java.util.Calendar budgetToday =
                normalizeBudgetDate(
                        java.util.Calendar.getInstance());

        // Store selected budget start date
        final java.util.Calendar selectedBudgetStartDate =
                (java.util.Calendar) budgetToday.clone();

        // Store selected budget end date
        final java.util.Calendar selectedBudgetEndDate =
                calculateBudgetEndDate(
                        selectedBudgetStartDate,
                        30);

        // Store custom budget end date separately
        final java.util.Calendar[] customBudgetEndDate = {null};

        // Display initial start date
        budgetStartDateButton.setText(
                formatBudgetDate(selectedBudgetStartDate));

        // Display initial end date selection prompt
        budgetEndDateButton.setText("Select end date");

        // Display initial monthly budget date summary
        budgetDateSummary.setText(
                formatBudgetDateRange(
                        selectedBudgetStartDate,
                        selectedBudgetEndDate));

        budgetDateSummary.setVisibility(View.VISIBLE);

        // Locate scheduled budget indicator controls
        View scheduledBudgetIndicator =
                dialog.findViewById(R.id.financeScheduledBudgetIndicator);

        android.widget.TextView scheduledBudgetDescription =
                dialog.findViewById(R.id.tvFinanceScheduledBudgetDescription);

        // Locate budget renewal controls
        View budgetDialogRoot = weeklyCard.getRootView();

        androidx.appcompat.widget.SwitchCompat recurringBudgetSwitch =
                budgetDialogRoot.findViewById(
                        R.id.switchFinanceBudgetRecurring);

        TextView recurringBudgetDescription =
                budgetDialogRoot.findViewById(
                        R.id.tvFinanceBudgetRenewalDescription);

        // Update the renewal description
        java.util.function.Consumer<Boolean> updateRenewalDescription =
                isRecurring -> {

                    // Hide unnecessary text when renewal is disabled
                    if (!isRecurring) {

                        recurringBudgetDescription.setText("");
                        recurringBudgetDescription.setVisibility(View.GONE);

                        return;
                    }

                    long durationDays = 0;

                    if (weeklyCard.isSelected()) {

                        durationDays = 7;

                    } else if (monthlyCard.isSelected()) {

                        durationDays = 30;

                    } else if (customCard.isSelected()
                            && customBudgetEndDate[0] != null) {

                        java.time.LocalDate startDate =
                                java.time.LocalDate.of(
                                        selectedBudgetStartDate.get(
                                                java.util.Calendar.YEAR),
                                        selectedBudgetStartDate.get(
                                                java.util.Calendar.MONTH) + 1,
                                        selectedBudgetStartDate.get(
                                                java.util.Calendar.DAY_OF_MONTH));

                        java.time.LocalDate endDate =
                                java.time.LocalDate.of(
                                        customBudgetEndDate[0].get(
                                                java.util.Calendar.YEAR),
                                        customBudgetEndDate[0].get(
                                                java.util.Calendar.MONTH) + 1,
                                        customBudgetEndDate[0].get(
                                                java.util.Calendar.DAY_OF_MONTH));

                        if (!endDate.isBefore(startDate)) {

                            durationDays =
                                    FinancialDateUtils.calculateInclusiveDays(
                                            startDate,
                                            endDate);
                        }
                    }

                    // Display renewal information
                    if (durationDays >= 2) {

                        recurringBudgetDescription.setText(
                                "Renews every " + durationDays + " days.");

                    } else {

                        recurringBudgetDescription.setText(
                                "Renews automatically at the end of the selected period.");
                    }

                    recurringBudgetDescription.setVisibility(View.VISIBLE);
                };

        // Display the initial renewal description
        updateRenewalDescription.accept(
                recurringBudgetSwitch.isChecked());

        // Update the description when the switch changes
        recurringBudgetSwitch.setOnCheckedChangeListener(
                (buttonView, isChecked) ->
                        updateRenewalDescription.accept(isChecked));

        // Preserve the user's selected start date
        final java.util.Calendar preferredBudgetStartDate =
                (java.util.Calendar) selectedBudgetStartDate.clone();

        // Initialize budget date validation error
        TextView budgetDateError = dialog.findViewById(
                R.id.tvFinanceBudgetDateError);

        // Validate the currently selected budget dates
        java.util.function.BooleanSupplier validateBudgetDates = () -> {

            // Custom budgets require a manually selected end date
            java.util.Calendar endDateToValidate =
                    customCard.isSelected()
                            ? customBudgetEndDate[0]
                            : selectedBudgetEndDate;

            // Retrieve validation result
            String errorMessage = getBudgetDateError(
                    selectedBudgetStartDate,
                    endDateToValidate);

            // Display validation error
            if (errorMessage != null) {

                budgetDateError.setText(errorMessage);
                budgetDateError.setVisibility(View.VISIBLE);

                return false;
            }

            // Clear previous validation error
            budgetDateError.setText("");
            budgetDateError.setVisibility(View.GONE);

            return true;
        };

        // Detect and display scheduled budget status
        Runnable updateScheduledBudgetIndicator = () -> {

            // Retrieve the current date
            java.util.Calendar today =
                    normalizeBudgetDate(
                            java.util.Calendar.getInstance());

            // Determine whether the budget starts in the future
            boolean isScheduled =
                    selectedBudgetStartDate.after(today);

            // Hide the indicator for incomplete custom budgets
            if (customCard.isSelected()
                    && customBudgetEndDate[0] == null) {

                isScheduled = false;
            }

            // Hide the indicator for invalid budget dates
            if (isScheduled && getBudgetDateError(
                    selectedBudgetStartDate,
                    selectedBudgetEndDate) != null) {

                isScheduled = false;
            }

            // Update scheduled budget indicator
            if (isScheduled) {

                scheduledBudgetDescription.setText(
                        "This budget will become active on "
                                + formatBudgetDate(selectedBudgetStartDate)
                                + ".");

                scheduledBudgetIndicator.setVisibility(View.VISIBLE);

            } else {

                scheduledBudgetDescription.setText("");
                scheduledBudgetIndicator.setVisibility(View.GONE);
            }
        };

        // Refresh budget dates according to the selected period
        Runnable refreshBudgetDates = () -> {

            // Reset scheduled budget indicator before recalculation
            scheduledBudgetIndicator.setVisibility(View.GONE);
            scheduledBudgetDescription.setText("");

            // Clear previous date validation errors
            budgetDateError.setText("");
            budgetDateError.setVisibility(View.GONE);

            boolean isWeekly = weeklyCard.isSelected();
            boolean isMonthly = monthlyCard.isSelected();
            boolean isCustom = customCard.isSelected();

            // Restore the user's preferred start date
            selectedBudgetStartDate.setTimeInMillis(
                    preferredBudgetStartDate.getTimeInMillis());

            // Display selected start date
            budgetStartDateButton.setText(
                    formatBudgetDate(selectedBudgetStartDate));

            // Weekly budget: 7 days
            if (isWeekly) {

                selectedBudgetEndDate.setTimeInMillis(
                        calculateBudgetEndDate(
                                selectedBudgetStartDate,
                                7
                        ).getTimeInMillis());
            }

            // Monthly budget: 30 days
            if (isMonthly) {

                selectedBudgetEndDate.setTimeInMillis(
                        calculateBudgetEndDate(
                                selectedBudgetStartDate,
                                30
                        ).getTimeInMillis());
            }

            // Custom budget: user-defined end date
            if (isCustom) {

                // Remove an invalid custom end date
                if (customBudgetEndDate[0] != null
                        && !customBudgetEndDate[0].after(
                        selectedBudgetStartDate)) {

                    customBudgetEndDate[0] = null;
                }

                // Wait for the user to select an end date
                if (customBudgetEndDate[0] == null) {

                    budgetEndDateButton.setText("Select end date");

                    budgetDateSummary.setText("");
                    budgetDateSummary.setVisibility(View.GONE);

                    updateRenewalDescription.accept(
                            recurringBudgetSwitch.isChecked());

                    return;
                }

                // Restore the selected custom end date
                selectedBudgetEndDate.setTimeInMillis(
                        customBudgetEndDate[0].getTimeInMillis());

                budgetEndDateButton.setText(
                        formatBudgetDate(selectedBudgetEndDate));
            }

            // Display smart date range summary
            budgetDateSummary.setText(
                    formatBudgetDateRange(
                            selectedBudgetStartDate,
                            selectedBudgetEndDate));

            budgetDateSummary.setVisibility(View.VISIBLE);

            // Validate the completed budget date range
            validateBudgetDates.getAsBoolean();

            // Refresh scheduled budget status
            updateScheduledBudgetIndicator.run();

            // Refresh renewal information
            updateRenewalDescription.accept(
                    recurringBudgetSwitch.isChecked());
        };

        // Handle budget period selection
        java.util.function.Consumer<View> selectBudgetPeriod =
                selectedCard -> {

                    // Update selected card and checkmark
                    for (View card : budgetPeriodCards) {

                        card.setSelected(card == selectedCard);
                    }

                    boolean isCustom = selectedCard == customCard;

                    // Locate budget date and renewal sections
                    View dateSelection = dialog.findViewById(
                            R.id.financeBudgetDateSelection);

                    View renewalSettings = dialog.findViewById(
                            R.id.financeBudgetRenewalSettings);

                    View endDateLabel = dialog.findViewById(
                            R.id.tvFinanceBudgetEndDateLabel);

                    // All supported periods allow start date selection
                    dateSelection.setVisibility(View.VISIBLE);

                    // Only Custom allows manual end date selection
                    endDateLabel.setVisibility(
                            isCustom ? View.VISIBLE : View.GONE);

                    budgetEndDateButton.setVisibility(
                            isCustom ? View.VISIBLE : View.GONE);

                    // All supported periods allow optional renewal
                    renewalSettings.setVisibility(View.VISIBLE);

                    // Recalculate dates and refresh summary
                    refreshBudgetDates.run();
                };

        // Handle budget period card selection
        for (View card : budgetPeriodCards) {
            card.setOnClickListener(v -> selectBudgetPeriod.accept(v));
        }

        // Initialize Monthly as the default budget period
        selectBudgetPeriod.accept(monthlyCard);

        // Initialize Create Budget wizard controls
        View createBudgetStepOne = dialog.findViewById(
                R.id.financeCreateBudgetStepOne);

        View createBudgetStepTwo = dialog.findViewById(
                R.id.financeCreateBudgetStepTwo);

        TextView createBudgetStepOneIndicator = dialog.findViewById(
                R.id.tvFinanceCreateBudgetStepOne);

        TextView createBudgetStepTwoIndicator = dialog.findViewById(
                R.id.tvFinanceCreateBudgetStepTwo);

        TextView createBudgetPeriodSummaryTitle = dialog.findViewById(
                R.id.tvFinanceCreateBudgetPeriodSummaryTitle);

        TextView createBudgetPeriodSummaryDates = dialog.findViewById(
                R.id.tvFinanceCreateBudgetPeriodSummaryDates);

        androidx.appcompat.widget.AppCompatButton wizardPrimaryButton =
                dialog.findViewById(R.id.btnFinanceSaveBudget);

        androidx.appcompat.widget.AppCompatButton wizardSecondaryButton =
                dialog.findViewById(R.id.btnFinanceCancelCreateBudget);

        android.widget.ScrollView wizardScrollView =
                dialog.findViewById(R.id.financeCreateBudgetScrollView);

        // Track the current wizard step
        final int[] currentCreateBudgetStep = {1};

        // Synchronize wizard state and presentation
        java.util.function.Consumer<Integer> showCreateBudgetStep =
                step -> {

                    boolean isFirstStep = step == 1;

                    currentCreateBudgetStep[0] = step;

                    createBudgetStepOne.setVisibility(
                            isFirstStep ? View.VISIBLE : View.GONE);

                    createBudgetStepTwo.setVisibility(
                            isFirstStep ? View.GONE : View.VISIBLE);

                    // Synchronize navigation button labels
                    wizardSecondaryButton.setText(
                            isFirstStep ? "Cancel" : "Back");

                    wizardPrimaryButton.setText(
                            isFirstStep ? "Next" : "Save Budget");

                    // Highlight the current step
                    createBudgetStepOneIndicator.setTextColor(
                            android.graphics.Color.parseColor(
                                    isFirstStep ? "#164E91" : "#64748B"));

                    createBudgetStepTwoIndicator.setTextColor(
                            android.graphics.Color.parseColor(
                                    isFirstStep ? "#64748B" : "#164E91"));

                    createBudgetStepOneIndicator.setTypeface(
                            createBudgetStepOneIndicator.getTypeface(),
                            isFirstStep
                                    ? android.graphics.Typeface.BOLD
                                    : android.graphics.Typeface.NORMAL);

                    createBudgetStepTwoIndicator.setTypeface(
                            createBudgetStepTwoIndicator.getTypeface(),
                            isFirstStep
                                    ? android.graphics.Typeface.NORMAL
                                    : android.graphics.Typeface.BOLD);

                    // Update accessibility information
                    createBudgetStepOneIndicator.setContentDescription(
                            isFirstStep
                                    ? "Step 1 of 2, Budget Period, current step"
                                    : "Step 1 of 2, Budget Period, completed");

                    createBudgetStepTwoIndicator.setContentDescription(
                            isFirstStep
                                    ? "Step 2 of 2, Budget Details"
                                    : "Step 2 of 2, Budget Details, current step");

                    // Display the selected period in Step 2
                    if (!isFirstStep) {

                        String periodTitle;

                        if (weeklyCard.isSelected()) {

                            periodTitle = "Weekly Budget · 7 days";

                        } else if (monthlyCard.isSelected()) {

                            periodTitle = "Monthly Budget · 30 days";

                        } else {

                            periodTitle = "Custom Budget";
                        }

                        createBudgetPeriodSummaryTitle.setText(periodTitle);

                        createBudgetPeriodSummaryDates.setText(
                                formatBudgetDateRange(
                                        selectedBudgetStartDate,
                                        selectedBudgetEndDate));
                    }

                    // Return to the top of the active step
                    wizardScrollView.scrollTo(0, 0);
                };

        // Open Create Budget at Step 1
        showCreateBudgetStep.accept(1);

        // Validate budget dates before saving
        java.util.function.BooleanSupplier validateBudgetDatesBeforeSave = () -> {

            // Recalculate dates using the latest system date
            refreshBudgetDates.run();

            // Validate the selected date range
            boolean isValid = validateBudgetDates.getAsBoolean();

            // Scroll to the date error when validation fails
            if (!isValid) {

                // Return to the period step to display the error
                showCreateBudgetStep.accept(1);

                android.widget.ScrollView budgetFormScrollView =
                        dialog.findViewById(
                                R.id.financeCreateBudgetScrollView);

                budgetFormScrollView.post(() -> {

                    android.graphics.Rect errorRect =
                            new android.graphics.Rect();

                    budgetDateError.getDrawingRect(errorRect);

                    budgetFormScrollView.offsetDescendantRectToMyCoords(
                            budgetDateError,
                            errorRect);

                    budgetFormScrollView.smoothScrollBy(
                            0,
                            errorRect.top
                                    - budgetFormScrollView.getScrollY());
                });
            }

            return isValid;
        };

        // Open budget start date picker
        budgetStartDateButton.setOnClickListener(v -> {

            // Retrieve the currently selected start date
            int selectedYear = preferredBudgetStartDate.get(
                    java.util.Calendar.YEAR);

            int selectedMonth = preferredBudgetStartDate.get(
                    java.util.Calendar.MONTH);

            int selectedDay = preferredBudgetStartDate.get(
                    java.util.Calendar.DAY_OF_MONTH);

            // Create start date picker
            android.app.DatePickerDialog startDatePicker =
                    new android.app.DatePickerDialog(
                            FinancialManagementActivity.this,
                            (datePicker, year, month, dayOfMonth) -> {

                                // Create selected date
                                java.util.Calendar newStartDate =
                                        java.util.Calendar.getInstance();

                                newStartDate.clear();

                                newStartDate.set(
                                        year,
                                        month,
                                        dayOfMonth);

                                // Store normalized start date
                                preferredBudgetStartDate.setTimeInMillis(
                                        normalizeBudgetDate(newStartDate)
                                                .getTimeInMillis());

                                // Recalculate budget dates
                                refreshBudgetDates.run();

                            },
                            selectedYear,
                            selectedMonth,
                            selectedDay
                    );

            // Prevent accidental outside-touch cancellation
            startDatePicker.setCanceledOnTouchOutside(false);

            // Display date picker
            startDatePicker.show();
        });

        // Open custom budget end date picker
        budgetEndDateButton.setOnClickListener(v -> {

            // Only Custom budgets allow manual end date selection
            if (!customCard.isSelected()) {
                return;
            }

            // Determine the earliest valid custom end date
            final java.util.Calendar earliestCustomEndDate =
                    calculateBudgetEndDate(
                            selectedBudgetStartDate,
                            2);

            // Determine the initial date displayed in the picker
            java.util.Calendar initialEndDate;

            if (customBudgetEndDate[0] != null
                    && !customBudgetEndDate[0].before(
                    earliestCustomEndDate)) {

                // Restore previously selected valid end date
                initialEndDate =
                        (java.util.Calendar) customBudgetEndDate[0].clone();

            } else {

                // Default to the earliest valid end date
                initialEndDate =
                        (java.util.Calendar) earliestCustomEndDate.clone();
            }

            // Retrieve initial end date information
            int selectedYear = initialEndDate.get(
                    java.util.Calendar.YEAR);

            int selectedMonth = initialEndDate.get(
                    java.util.Calendar.MONTH);

            int selectedDay = initialEndDate.get(
                    java.util.Calendar.DAY_OF_MONTH);

            // Create custom end date picker
            android.app.DatePickerDialog endDatePicker =
                    new android.app.DatePickerDialog(
                            FinancialManagementActivity.this,
                            (datePicker, year, month, dayOfMonth) -> {

                                // Create selected end date
                                java.util.Calendar newEndDate =
                                        java.util.Calendar.getInstance();

                                newEndDate.clear();

                                newEndDate.set(
                                        year,
                                        month,
                                        dayOfMonth);

                                // Normalize selected end date
                                newEndDate = normalizeBudgetDate(
                                        newEndDate);

                                // Prevent custom periods shorter than two days
                                if (newEndDate.before(earliestCustomEndDate)) {

                                    android.widget.Toast.makeText(
                                            FinancialManagementActivity.this,
                                            "Custom budget must be at least 2 days.",
                                            android.widget.Toast.LENGTH_SHORT
                                    ).show();

                                    return;
                                }

                                // Store custom end date
                                customBudgetEndDate[0] = newEndDate;

                                // Refresh date buttons and summary
                                refreshBudgetDates.run();

                            },
                            selectedYear,
                            selectedMonth,
                            selectedDay
                    );

            // Prevent selection of periods shorter than two days
            endDatePicker.getDatePicker().setMinDate(
                    earliestCustomEndDate.getTimeInMillis());

            // Prevent accidental outside-touch cancellation
            endDatePicker.setCanceledOnTouchOutside(false);

            // Display end date picker
            endDatePicker.show();
        });

        // Initialize overall budget controls
        androidx.appcompat.widget.SwitchCompat overallBudgetSwitch =
                dialog.findViewById(
                        R.id.switchFinanceEnableOverallBudget);

        View overallBudgetInputContainer =
                dialog.findViewById(
                        R.id.financeOverallBudgetInputContainer);

        android.widget.EditText overallBudgetAmountInput =
                dialog.findViewById(
                        R.id.etFinanceOverallBudgetAmount);

        TextView overallBudgetError =
                dialog.findViewById(
                        R.id.tvFinanceOverallBudgetError);

        // Apply initial overall budget visibility
        overallBudgetInputContainer.setVisibility(
                overallBudgetSwitch.isChecked()
                        ? View.VISIBLE
                        : View.GONE
        );

        // Initialize category budget controls
        View addCategoryBudgetButton = dialog.findViewById(
                R.id.btnFinanceCreateAddCategoryBudget);

        View categoryBudgetEmptyState = dialog.findViewById(
                R.id.financeCreateCategoryBudgetEmptyState);

        android.widget.LinearLayout categoryBudgetList =
                dialog.findViewById(
                        R.id.financeCreateCategoryBudgetList);

        TextView categoryBudgetError = dialog.findViewById(
                R.id.tvFinanceCreateCategoryBudgetError);

        // Retrieve existing expense categories
        String[] budgetExpenseCategories =
                getResources().getStringArray(
                        R.array.finance_expense_categories);

        // Track categories added to this budget
        java.util.Set<String> selectedBudgetCategories =
                new java.util.LinkedHashSet<>();

        // Update category list visibility
        Runnable updateCategoryBudgetVisibility = () -> {

            boolean hasCategories =
                    categoryBudgetList.getChildCount() > 0;

            categoryBudgetEmptyState.setVisibility(
                    hasCategories ? View.GONE : View.VISIBLE);

            categoryBudgetList.setVisibility(
                    hasCategories ? View.VISIBLE : View.GONE);
        };

        // Apply initial visibility
        updateCategoryBudgetVisibility.run();

        // Initialize allocation summary controls
        View allocationSummary = dialog.findViewById(
                R.id.financeCreateBudgetAllocationSummary);

        TextView allocatedAmountText = dialog.findViewById(
                R.id.tvFinanceCreateBudgetAllocated);

        TextView unallocatedAmountText = dialog.findViewById(
                R.id.tvFinanceCreateBudgetUnallocated);

        TextView unallocatedLabel = dialog.findViewById(
                R.id.tvFinanceCreateBudgetUnallocatedLabel);

        TextView allocationPercentageText = dialog.findViewById(
                R.id.tvFinanceCreateBudgetAllocationPercentage);

        android.widget.ProgressBar allocationProgress =
                dialog.findViewById(
                        R.id.progressFinanceCreateBudgetAllocation);

        TextView allocationError = dialog.findViewById(
                R.id.tvFinanceCreateBudgetAllocationError);

        // Calculate and refresh budget allocation
        Runnable updateBudgetAllocation = () -> {

            // Show allocation summary only for combined budgets
            if (!overallBudgetSwitch.isChecked()
                    || categoryBudgetList.getChildCount() == 0) {

                allocationSummary.setVisibility(View.GONE);
                return;
            }

            // Retrieve overall budget amount
            Long overallBudgetSen = parseBudgetAmountToSen(
                    overallBudgetAmountInput.getText().toString());

            // Hide summary until a valid overall amount is entered
            if (overallBudgetSen == null) {

                allocationSummary.setVisibility(View.GONE);
                return;
            }

            // Retrieve all category budget amounts
            long totalAllocatedSen = 0L;

            for (int i = 0; i < categoryBudgetList.getChildCount(); i++) {

                View categoryRow = categoryBudgetList.getChildAt(i);

                android.widget.EditText categoryAmountInput =
                        categoryRow.findViewById(
                                R.id.etFinanceCategoryBudgetAmount);

                String categoryAmountText =
                        categoryAmountInput.getText().toString().trim();

                // Ignore empty category amounts during editing
                if (categoryAmountText.isEmpty()) {
                    continue;
                }

                Long categoryAmountSen =
                        parseBudgetAmountToSen(categoryAmountText);

                // Avoid displaying an inaccurate allocation
                if (categoryAmountSen == null) {

                    allocationSummary.setVisibility(View.GONE);
                    return;
                }

                // Prevent numeric overflow
                if (categoryAmountSen > Long.MAX_VALUE - totalAllocatedSen) {

                    allocationSummary.setVisibility(View.GONE);
                    return;
                }

                totalAllocatedSen += categoryAmountSen;
            }

            // Calculate remaining allocation
            long unallocatedSen =
                    overallBudgetSen - totalAllocatedSen;

            // Calculate allocation percentage
            java.math.BigDecimal allocationPercentage =
                    java.math.BigDecimal.valueOf(totalAllocatedSen)
                            .multiply(java.math.BigDecimal.valueOf(100))
                            .divide(
                                    java.math.BigDecimal.valueOf(overallBudgetSen),
                                    1,
                                    java.math.RoundingMode.HALF_UP
                            );

            // Display allocation summary
            allocationSummary.setVisibility(View.VISIBLE);

            // Display total allocated amount
            allocatedAmountText.setText(
                    formatAmount(totalAllocatedSen));

            // Display percentage
            allocationPercentageText.setText(
                    allocationPercentage.toPlainString()
                            + "% allocated");

            // Update progress bar, capped at 100%
            int progressValue = allocationPercentage
                    .min(java.math.BigDecimal.valueOf(100))
                    .setScale(0, java.math.RoundingMode.HALF_UP)
                    .intValue();

            allocationProgress.setProgress(progressValue);

            // Handle over-allocation
            if (unallocatedSen < 0) {

                unallocatedLabel.setText("Overallocated");

                unallocatedAmountText.setText(
                        formatAmount(-unallocatedSen));

                unallocatedAmountText.setTextColor(
                        android.graphics.Color.parseColor("#B91C1C"));

                allocationPercentageText.setTextColor(
                        android.graphics.Color.parseColor("#B91C1C"));

                allocationProgress.setProgressTintList(
                        android.content.res.ColorStateList.valueOf(
                                android.graphics.Color.parseColor("#B91C1C")));

                allocationError.setText(
                        "Total category limits exceed the overall budget.");

                allocationError.setVisibility(View.VISIBLE);

            } else {

                // Restore normal allocation appearance
                unallocatedLabel.setText("Unallocated");

                unallocatedAmountText.setText(
                        formatAmount(unallocatedSen));

                unallocatedAmountText.setTextColor(
                        android.graphics.Color.parseColor("#166534"));

                allocationPercentageText.setTextColor(
                        android.graphics.Color.parseColor("#164E91"));

                allocationProgress.setProgressTintList(
                        android.content.res.ColorStateList.valueOf(
                                android.graphics.Color.parseColor("#164E91")));

                allocationError.setVisibility(View.GONE);
            }
        };

        // Initialize budget alert thresholds
        final int[] budgetThresholds = {
                BudgetPlan.DEFAULT_WARNING_THRESHOLD,
                BudgetPlan.DEFAULT_CRITICAL_THRESHOLD
        };

        // Threshold percentage displays
        TextView warningThresholdValue = dialog.findViewById(
                R.id.tvFinanceWarningThresholdValue);

        TextView criticalThresholdValue = dialog.findViewById(
                R.id.tvFinanceCriticalThresholdValue);

        // Warning reminder adjustment buttons
        View warningThresholdMinus = dialog.findViewById(
                R.id.btnFinanceWarningThresholdMinus);

        View warningThresholdPlus = dialog.findViewById(
                R.id.btnFinanceWarningThresholdPlus);

        // Critical reminder adjustment buttons
        View criticalThresholdMinus = dialog.findViewById(
                R.id.btnFinanceCriticalThresholdMinus);

        View criticalThresholdPlus = dialog.findViewById(
                R.id.btnFinanceCriticalThresholdPlus);

        // Reset threshold button
        View resetThresholdButton = dialog.findViewById(
                R.id.btnFinanceBudgetResetThresholds);

        // Threshold validation error
        TextView thresholdError = dialog.findViewById(
                R.id.tvFinanceBudgetThresholdError);

        // Initialize threshold trigger amount displays
        TextView warningTriggerAmount = dialog.findViewById(
                R.id.tvFinanceWarningTriggerAmount);

        TextView criticalTriggerAmount = dialog.findViewById(
                R.id.tvFinanceCriticalTriggerAmount);

        // Calculate and refresh threshold trigger amounts
        Runnable updateTriggerAmounts = () -> {

            // Retrieve overall budget amount
            Long overallBudgetSen = parseBudgetAmountToSen(
                    overallBudgetAmountInput.getText().toString());

            // Hide trigger amounts when no valid overall budget exists
            if (!overallBudgetSwitch.isChecked()
                    || overallBudgetSen == null) {

                warningTriggerAmount.setVisibility(View.GONE);
                criticalTriggerAmount.setVisibility(View.GONE);

                return;
            }

            // Convert budget amount for precise calculation
            java.math.BigDecimal budgetAmount =
                    java.math.BigDecimal.valueOf(overallBudgetSen);

            // Calculate warning reminder amount
            long warningTriggerSen = budgetAmount
                    .multiply(java.math.BigDecimal.valueOf(
                            budgetThresholds[0]))
                    .divide(
                            java.math.BigDecimal.valueOf(100),
                            0,
                            java.math.RoundingMode.CEILING
                    )
                    .longValueExact();

            // Calculate critical reminder amount
            long criticalTriggerSen = budgetAmount
                    .multiply(java.math.BigDecimal.valueOf(
                            budgetThresholds[1]))
                    .divide(
                            java.math.BigDecimal.valueOf(100),
                            0,
                            java.math.RoundingMode.CEILING
                    )
                    .longValueExact();

            // Display formatted trigger amounts
            warningTriggerAmount.setText(
                    "Trigger at " + formatAmount(warningTriggerSen));

            criticalTriggerAmount.setText(
                    "Trigger at " + formatAmount(criticalTriggerSen));

            // Show trigger amounts
            warningTriggerAmount.setVisibility(View.VISIBLE);
            criticalTriggerAmount.setVisibility(View.VISIBLE);
        };

        // Refresh threshold values and button states
        Runnable updateBudgetThresholds = () -> {

            // Display current percentages
            warningThresholdValue.setText(
                    budgetThresholds[0] + "%");

            criticalThresholdValue.setText(
                    budgetThresholds[1] + "%");

            // Warning reminder boundaries
            warningThresholdMinus.setEnabled(
                    budgetThresholds[0] > 1);

            warningThresholdPlus.setEnabled(
                    budgetThresholds[0] < budgetThresholds[1] - 1);

            // Critical reminder boundaries
            criticalThresholdMinus.setEnabled(
                    budgetThresholds[1] > budgetThresholds[0] + 1);

            criticalThresholdPlus.setEnabled(
                    budgetThresholds[1] < 100);

            // Clear previous threshold errors
            thresholdError.setVisibility(View.GONE);

            // Refresh corresponding RM trigger amounts
            updateTriggerAmounts.run();
        };

        // Decrease warning reminder
        warningThresholdMinus.setOnClickListener(v -> {

            if (budgetThresholds[0] > 1) {

                budgetThresholds[0]--;
                updateBudgetThresholds.run();
            }
        });

// Increase warning reminder
        warningThresholdPlus.setOnClickListener(v -> {

            if (budgetThresholds[0] < budgetThresholds[1] - 1) {

                budgetThresholds[0]++;
                updateBudgetThresholds.run();
            }
        });

// Decrease critical reminder
        criticalThresholdMinus.setOnClickListener(v -> {

            if (budgetThresholds[1] > budgetThresholds[0] + 1) {

                budgetThresholds[1]--;
                updateBudgetThresholds.run();
            }
        });

// Increase critical reminder
        criticalThresholdPlus.setOnClickListener(v -> {

            if (budgetThresholds[1] < 100) {

                budgetThresholds[1]++;
                updateBudgetThresholds.run();
            }
        });

        // Restore default alert thresholds
        resetThresholdButton.setOnClickListener(v -> {

            budgetThresholds[0] = BudgetPlan.DEFAULT_WARNING_THRESHOLD;
            budgetThresholds[1] = BudgetPlan.DEFAULT_CRITICAL_THRESHOLD;

            updateBudgetThresholds.run();
        });

        // Apply initial threshold values
        updateBudgetThresholds.run();

        // Validate budget alert thresholds before saving
        java.util.function.BooleanSupplier validateBudgetThresholds = () -> {

            // Retrieve selected threshold values
            int warning = budgetThresholds[0];
            int critical = budgetThresholds[1];

            // Clear previous validation error
            thresholdError.setText("");
            thresholdError.setVisibility(View.GONE);

            // Validate percentage boundaries
            if (warning < 1 || warning > 100
                    || critical < 1 || critical > 100) {

                thresholdError.setText(
                        "Alert thresholds must be between 1% and 100%.");

                thresholdError.setVisibility(View.VISIBLE);

                return false;
            }

            // Validate ascending threshold sequence
            if (warning >= critical) {

                thresholdError.setText(
                        "Warning threshold must be lower than critical threshold.");

                thresholdError.setVisibility(View.VISIBLE);

                return false;
            }

            // All threshold values are valid
            return true;
        };

        // Observe budget amount changes in real time
        android.text.TextWatcher budgetAllocationWatcher =
                new android.text.TextWatcher() {

                    @Override
                    public void beforeTextChanged(
                            CharSequence s,
                            int start,
                            int count,
                            int after) {
                        // No action required
                    }

                    @Override
                    public void onTextChanged(
                            CharSequence s,
                            int start,
                            int before,
                            int count) {
                        // No action required
                    }

                    @Override
                    public void afterTextChanged(
                            android.text.Editable s) {

                        // Refresh allocation summary
                        updateBudgetAllocation.run();

                        // Refresh spending alert trigger amounts
                        updateTriggerAmounts.run();
                    }
                };

        // Validate overall budget when focus changes
        overallBudgetAmountInput.setOnFocusChangeListener(
                (view, hasFocus) -> {

                    if (hasFocus || !overallBudgetSwitch.isChecked()) {

                        // Hide errors while editing
                        overallBudgetError.setText("");
                        overallBudgetError.setVisibility(View.GONE);

                        return;
                    }

                    String errorMessage = getBudgetAmountError(
                            overallBudgetAmountInput.getText().toString());

                    if (errorMessage != null) {

                        overallBudgetError.setText(errorMessage);
                        overallBudgetError.setVisibility(View.VISIBLE);

                    } else {

                        overallBudgetError.setText("");
                        overallBudgetError.setVisibility(View.GONE);
                    }
                }
        );

        // Observe overall budget amount changes
        overallBudgetAmountInput.addTextChangedListener(
                budgetAllocationWatcher);

        // Apply initial allocation state
        updateBudgetAllocation.run();

        // Synchronize overall budget visibility and allocation
        overallBudgetSwitch.setOnCheckedChangeListener(
                (buttonView, isChecked) -> {

                    if (isChecked) {

                        // Show the overall budget input
                        overallBudgetInputContainer.setVisibility(
                                View.VISIBLE);

                    } else {

                        // Preserve the entered amount
                        overallBudgetAmountInput.clearFocus();

                        // Clear previous validation errors
                        overallBudgetError.setText("");
                        overallBudgetError.setVisibility(View.GONE);

                        // Dismiss the numeric keyboard
                        android.view.inputmethod.InputMethodManager inputManager =
                                (android.view.inputmethod.InputMethodManager)
                                        getSystemService(INPUT_METHOD_SERVICE);

                        if (inputManager != null) {

                            inputManager.hideSoftInputFromWindow(
                                    overallBudgetAmountInput.getWindowToken(),
                                    0);
                        }

                        // Hide the overall budget input
                        overallBudgetInputContainer.setVisibility(
                                View.GONE);
                    }

                    // Refresh the allocation summary
                    updateBudgetAllocation.run();

                    // Synchronize spending alert trigger amounts
                    updateTriggerAmounts.run();
                }
        );

        // Handle Add Category Budget
        addCategoryBudgetButton.setOnClickListener(v -> {

            // Retrieve categories that have not been added
            java.util.List<String> availableBudgetCategories =
                    new java.util.ArrayList<>();

            for (String category : budgetExpenseCategories) {

                if (!selectedBudgetCategories.contains(category)
                        && !availableBudgetCategories.contains(category)) {

                    availableBudgetCategories.add(category);
                }
            }

            // Prevent duplicate category budgets
            if (availableBudgetCategories.isEmpty()) {

                android.widget.Toast.makeText(
                        this,
                        "All available categories have been added.",
                        android.widget.Toast.LENGTH_SHORT
                ).show();

                return;
            }

            String[] categoryOptions =
                    availableBudgetCategories.toArray(new String[0]);

            // Add one selected category budget row
            java.util.function.Consumer<String> addSelectedCategory =
                    selectedCategory -> {

                        // Prevent duplicate insertion
                        if (!selectedBudgetCategories.add(selectedCategory)) {
                            return;
                        }

                        // Create category budget row
                        View categoryRow = getLayoutInflater().inflate(
                                R.layout.item_finance_category_budget,
                                categoryBudgetList,
                                false
                        );

                        // Store the category name
                        categoryRow.setTag(selectedCategory);

                        // Locate category row controls
                        TextView categoryName = categoryRow.findViewById(
                                R.id.tvFinanceCategoryBudgetName);

                        View removeCategoryButton = categoryRow.findViewById(
                                R.id.btnFinanceRemoveCategoryBudget);

                        // Display selected category
                        categoryName.setText(selectedCategory);

                        // Locate category budget amount input
                        android.widget.EditText categoryBudgetAmountInput =
                                categoryRow.findViewById(
                                        R.id.etFinanceCategoryBudgetAmount);

                        // Observe category amount changes
                        categoryBudgetAmountInput.addTextChangedListener(
                                budgetAllocationWatcher);

                        // Locate individual category amount error
                        TextView categoryAmountError = categoryRow.findViewById(
                                R.id.tvFinanceCategoryBudgetAmountError);

                        // Validate category amount when focus changes
                        categoryBudgetAmountInput.setOnFocusChangeListener(
                                (view, hasFocus) -> {

                                    if (hasFocus) {

                                        // Hide errors while editing
                                        categoryAmountError.setText("");
                                        categoryAmountError.setVisibility(View.GONE);

                                        return;
                                    }

                                    String errorMessage = getBudgetAmountError(
                                            categoryBudgetAmountInput.getText().toString());

                                    if (errorMessage != null) {

                                        categoryAmountError.setText(errorMessage);
                                        categoryAmountError.setVisibility(View.VISIBLE);

                                    } else {

                                        categoryAmountError.setText("");
                                        categoryAmountError.setVisibility(View.GONE);
                                    }
                                }
                        );

                        // Improve accessibility
                        removeCategoryButton.setContentDescription(
                                "Remove " + selectedCategory + " budget");

                        // Handle category removal
                        removeCategoryButton.setOnClickListener(removeView -> {

                            selectedBudgetCategories.remove(selectedCategory);

                            categoryBudgetList.removeView(categoryRow);

                            categoryBudgetError.setVisibility(View.GONE);

                            updateCategoryBudgetVisibility.run();

                            // Recalculate allocation after category removal
                            updateBudgetAllocation.run();
                        });

                        // Add the category row
                        categoryBudgetList.addView(categoryRow);

                        // Recalculate allocation after category addition
                        updateBudgetAllocation.run();

                        // Clear previous category errors
                        categoryBudgetError.setVisibility(View.GONE);

                        // Refresh category list visibility
                        updateCategoryBudgetVisibility.run();

                    };

            // Track temporary category selections
            boolean[] checkedCategories =
                    new boolean[categoryOptions.length];

            // Create multiple category selection dialog
            AlertDialog categorySelectionDialog =
                    new AlertDialog.Builder(this)
                            .setTitle("Select Categories")
                            .setMultiChoiceItems(
                                    categoryOptions,
                                    checkedCategories,
                                    (selectionDialog, which, isChecked) -> {

                                        checkedCategories[which] = isChecked;

                                        boolean hasSelection = false;

                                        for (boolean checked : checkedCategories) {

                                            if (checked) {

                                                hasSelection = true;
                                                break;
                                            }
                                        }

                                        ((AlertDialog) selectionDialog)
                                                .getButton(
                                                        android.content.DialogInterface
                                                                .BUTTON_POSITIVE)
                                                .setEnabled(hasSelection);
                                    })
                            .setNegativeButton("Cancel", null)
                            .setPositiveButton("Add", (selectionDialog, which) -> {

                                // Add all selected categories
                                for (int i = 0; i < categoryOptions.length; i++) {

                                    if (checkedCategories[i]) {

                                        addSelectedCategory.accept(
                                                categoryOptions[i]);
                                    }
                                }
                            })
                            .create();

            // Disable Add until at least one category is selected
            categorySelectionDialog.setOnShowListener(dialogInterface ->

                    categorySelectionDialog.getButton(
                                    android.content.DialogInterface.BUTTON_POSITIVE)
                            .setEnabled(false));

            // Display the selection dialog
            categorySelectionDialog.show();
        });

        // Validate all budget amounts before saving
        java.util.function.BooleanSupplier validateBudgetAmounts = () -> {

            boolean isValid = true;
            boolean overallEnabled = overallBudgetSwitch.isChecked();

            Long overallBudgetSen = null;
            long totalCategorySen = 0L;

            // Clear previous validation errors
            overallBudgetError.setText("");
            overallBudgetError.setVisibility(View.GONE);

            categoryBudgetError.setText("");
            categoryBudgetError.setVisibility(View.GONE);

            // Require at least one budget
            if (!overallEnabled && categoryBudgetList.getChildCount() == 0) {

                categoryBudgetError.setText(
                        "Enable Overall Budget or add a category budget.");

                categoryBudgetError.setVisibility(View.VISIBLE);

                return false;
            }

            // Validate overall budget amount
            if (overallEnabled) {

                String overallInput =
                        overallBudgetAmountInput.getText().toString();

                String errorMessage =
                        getBudgetAmountError(overallInput);

                if (errorMessage != null) {

                    overallBudgetError.setText(errorMessage);
                    overallBudgetError.setVisibility(View.VISIBLE);

                    isValid = false;

                } else {

                    overallBudgetSen =
                            parseBudgetAmountToSen(overallInput);
                }
            }

            // Validate all category budget amounts
            for (int i = 0; i < categoryBudgetList.getChildCount(); i++) {

                View categoryRow = categoryBudgetList.getChildAt(i);

                android.widget.EditText amountInput =
                        categoryRow.findViewById(
                                R.id.etFinanceCategoryBudgetAmount);

                TextView amountError =
                        categoryRow.findViewById(
                                R.id.tvFinanceCategoryBudgetAmountError);

                String input = amountInput.getText().toString();

                String errorMessage = getBudgetAmountError(input);

                // Clear previous category error
                amountError.setText("");
                amountError.setVisibility(View.GONE);

                if (errorMessage != null) {

                    amountError.setText(errorMessage);
                    amountError.setVisibility(View.VISIBLE);

                    isValid = false;
                    continue;
                }

                Long amountSen = parseBudgetAmountToSen(input);

                // Prevent numeric overflow
                if (amountSen == null
                        || amountSen > Long.MAX_VALUE - totalCategorySen) {

                    categoryBudgetError.setText(
                            "The total category budget is too large.");

                    categoryBudgetError.setVisibility(View.VISIBLE);

                    isValid = false;
                    continue;
                }

                totalCategorySen += amountSen;
            }

            // Refresh allocation summary
            updateBudgetAllocation.run();

            // Reject invalid input
            if (!isValid) {
                return false;
            }

            // Prevent category allocation exceeding overall budget
            if (overallEnabled
                    && overallBudgetSen != null
                    && totalCategorySen > overallBudgetSen) {

                allocationError.setText(
                        "Total category limits exceed the overall budget.");

                allocationError.setVisibility(View.VISIBLE);

                return false;
            }

            // All budget amounts are valid
            return true;
        };

        // Validate the complete Create Budget form
        java.util.function.BooleanSupplier validateCreateBudgetForm = () -> {

            // Step 1: Validate budget dates
            if (!validateBudgetDatesBeforeSave.getAsBoolean()) {

                return false;
            }

            // Step 2: Validate overall budget,
            // category budgets and budget allocation
            if (!validateBudgetAmounts.getAsBoolean()) {

                return false;
            }

            // Step 3: Validate budget alert thresholds
            if (!validateBudgetThresholds.getAsBoolean()) {

                return false;
            }

            // All form validation checks have passed
            return true;
        };

        // Resolve the selected budget period type
        java.util.function.Supplier<BudgetPlan.BudgetPeriodType>
                resolveBudgetPeriodType = () -> {

            if (weeklyCard.isSelected()) {
                return BudgetPlan.BudgetPeriodType.WEEKLY;
            }

            if (monthlyCard.isSelected()) {
                return BudgetPlan.BudgetPeriodType.MONTHLY;
            }

            if (customCard.isSelected()) {
                return BudgetPlan.BudgetPeriodType.CUSTOM;
            }

            throw new IllegalStateException(
                    "No budget period has been selected");
        };

        // Resolve renewal settings from the user's selection
        java.util.function.BooleanSupplier resolveBudgetRecurring =
                () -> recurringBudgetSwitch.isChecked();

        // Resolve the overall budget limit in sen
        java.util.function.Supplier<Long> resolveOverallBudgetLimit = () -> {

            if (!overallBudgetSwitch.isChecked()) {
                return null;
            }

            return parseBudgetAmountToSen(
                    overallBudgetAmountInput.getText().toString());
        };

        // Resolve the selected budget start date
        java.util.function.Supplier<LocalDate> resolveBudgetStartDate =
                () -> convertBudgetCalendarToLocalDate(
                        selectedBudgetStartDate);

        // Resolve the selected budget end date
        java.util.function.Supplier<LocalDate> resolveBudgetEndDate =
                () -> convertBudgetCalendarToLocalDate(
                        selectedBudgetEndDate);

        // Resolve budget notification settings
        java.util.function.BooleanSupplier resolveBudgetNotifications =
                () -> ((androidx.appcompat.widget.SwitchCompat)
                        dialog.findViewById(
                                R.id.switchFinanceBudgetNotifications))
                        .isChecked();

        // Resolve all configured category budget limits in sen
        java.util.function.Supplier<java.util.Map<String, Long>>
                resolveCategoryBudgetLimits = () -> {

            java.util.Map<String, Long> categoryLimits =
                    new java.util.LinkedHashMap<>();

            for (int i = 0; i < categoryBudgetList.getChildCount(); i++) {

                // Retrieve the category budget row
                View categoryRow = categoryBudgetList.getChildAt(i);

                // Retrieve the stored category name
                String category = (String) categoryRow.getTag();

                // Retrieve the category amount input
                android.widget.EditText categoryAmountInput =
                        categoryRow.findViewById(
                                R.id.etFinanceCategoryBudgetAmount);

                // Convert the entered amount into sen
                Long amountSen = parseBudgetAmountToSen(
                        categoryAmountInput.getText().toString());

                // Prevent invalid category budget data
                if (category == null || category.trim().isEmpty()
                        || amountSen == null || amountSen <= 0) {

                    throw new IllegalStateException(
                            "Invalid category budget data.");
                }

                // Prevent duplicate category budget entries
                if (categoryLimits.containsKey(category)) {

                    throw new IllegalStateException(
                            "Duplicate category budget.");
                }

                // Store the category and its budget limit
                categoryLimits.put(category, amountSen);
            }

            return categoryLimits;
        };

        // Resolve the selected warning threshold
        java.util.function.IntSupplier resolveWarningThreshold =
                () -> budgetThresholds[0];

        // Resolve the selected critical threshold
        java.util.function.IntSupplier resolveCriticalThreshold =
                () -> budgetThresholds[1];

        // Construct a budget plan from the validated form data
        java.util.function.Supplier<BudgetPlan> createBudgetPlan = () ->
                BudgetPlan.create(
                        resolveOverallBudgetLimit.get(),
                        resolveCategoryBudgetLimits.get(),
                        resolveBudgetPeriodType.get(),
                        resolveBudgetStartDate.get(),
                        resolveBudgetEndDate.get(),
                        resolveBudgetRecurring.getAsBoolean(),
                        resolveBudgetNotifications.getAsBoolean(),
                        resolveWarningThreshold.getAsInt(),
                        resolveCriticalThreshold.getAsInt()
                );

        // Initialize advanced settings controls
        androidx.appcompat.widget.AppCompatButton advancedSettingsButton =
                dialog.findViewById(
                        R.id.btnFinanceBudgetAdvancedSettings);

        View advancedSettingsContent =
                dialog.findViewById(
                        R.id.financeCreateBudgetAdvancedContent);

        // Control advanced settings expansion
        java.util.function.Consumer<Boolean> setAdvancedSettingsExpanded =
                isExpanded -> {

                    advancedSettingsContent.setVisibility(
                            isExpanded ? View.VISIBLE : View.GONE);

                    advancedSettingsButton
                            .setCompoundDrawablesRelativeWithIntrinsicBounds(
                                    0,
                                    0,
                                    isExpanded
                                            ? android.R.drawable.arrow_up_float
                                            : android.R.drawable.arrow_down_float,
                                    0);

                    advancedSettingsButton.setContentDescription(
                            isExpanded
                                    ? "Advanced Settings, expanded"
                                    : "Advanced Settings, collapsed");
                };

        // Collapse advanced settings by default
        setAdvancedSettingsExpanded.accept(false);

        // Handle advanced settings toggle
        advancedSettingsButton.setOnClickListener(v ->
                setAdvancedSettingsExpanded.accept(
                        advancedSettingsContent.getVisibility()
                                != View.VISIBLE));

        // Return to the budget period step
        Runnable returnToBudgetPeriod = () -> {

            View focusedView = dialog.getCurrentFocus();

            if (focusedView != null) {

                android.view.inputmethod.InputMethodManager inputManager =
                        (android.view.inputmethod.InputMethodManager)
                                getSystemService(INPUT_METHOD_SERVICE);

                if (inputManager != null) {

                    inputManager.hideSoftInputFromWindow(
                            focusedView.getWindowToken(),
                            0);
                }

                focusedView.clearFocus();
            }

            showCreateBudgetStep.accept(1);
        };

        // Handle Next and Save Budget actions
        wizardPrimaryButton.setOnClickListener(v -> {

            // Step 1: Validate dates before proceeding
            if (currentCreateBudgetStep[0] == 1) {

                if (validateBudgetDatesBeforeSave.getAsBoolean()) {

                    showCreateBudgetStep.accept(2);
                }

                return;
            }

            // Step 2: Validate the complete budget form
            if (!validateCreateBudgetForm.getAsBoolean()) {

                // Reveal threshold errors if advanced settings are collapsed
                if (currentCreateBudgetStep[0] == 2
                        && thresholdError.getVisibility() == View.VISIBLE) {

                    setAdvancedSettingsExpanded.accept(true);
                }

                return;
            }

            // Construct the proposed budget plan
            final BudgetPlan proposedBudget;

            try {

                proposedBudget = createBudgetPlan.get();

            } catch (IllegalArgumentException |
                     IllegalStateException |
                     ArithmeticException e) {

                // Display the budget construction error
                new AlertDialog.Builder(
                        FinancialManagementActivity.this)
                        .setTitle("Unable to Create Budget")
                        .setMessage(
                                e.getMessage() != null
                                        ? e.getMessage()
                                        : "Please review your budget details.")
                        .setPositiveButton("OK", null)
                        .show();

                return;
            }

            // Retrieve the budget repository
            BudgetRepository repository =
                    BudgetRepository.getInstance();

            // Check for budget creation and renewal conflicts
            final java.util.List<BudgetRenewalConflict> renewalConflicts;

            try {

                renewalConflicts =
                        repository.checkBudgetCreation(proposedBudget);

            } catch (IllegalArgumentException |
                     IllegalStateException e) {

                // Reject invalid or overlapping budget periods
                new AlertDialog.Builder(
                        FinancialManagementActivity.this)
                        .setTitle("Unable to Create Budget")
                        .setMessage(
                                e.getMessage() != null
                                        ? e.getMessage()
                                        : "Please review your budget period.")
                        .setPositiveButton("OK", null)
                        .show();

                return;
            }

            // Complete the budget creation after successful storage
            Runnable completeBudgetCreation = () -> {

                // Prevent repeated submissions
                wizardPrimaryButton.setEnabled(false);

                // Close the Create Budget dialog
                dialog.dismiss();

                // Refresh the budget page after successful creation
                refreshBudgetManagementUI();

                // Notify successful budget creation
                Toast.makeText(
                        FinancialManagementActivity.this,
                        "Budget created successfully.",
                        Toast.LENGTH_SHORT
                ).show();
            };

            // Handle budgets without renewal conflicts
            if (renewalConflicts.isEmpty()) {

                if (saveCreatedBudget(
                        proposedBudget,
                        renewalConflicts)) {

                    completeBudgetCreation.run();
                }

                return;
            }

            // Request confirmation before modifying automatic renewals
            showBudgetRenewalConflictConfirmation(
                    renewalConflicts,
                    () -> {

                        // Prevent saving after the creation dialog closes
                        if (!dialog.isShowing()) {
                            return;
                        }

                        // Save the budget and confirmed renewal stop rules
                        if (saveCreatedBudget(
                                proposedBudget,
                                renewalConflicts)) {

                            completeBudgetCreation.run();
                        }
                    });
        });

        // Handle Cancel and Back actions
        wizardSecondaryButton.setOnClickListener(v -> {

            if (currentCreateBudgetStep[0] == 1) {

                dialog.dismiss();

            } else {

                returnToBudgetPeriod.run();
            }
        });

        // Handle edit budget period action
        View editBudgetPeriodButton = dialog.findViewById(
                R.id.btnFinanceEditCreateBudgetPeriod);

        editBudgetPeriodButton.setOnClickListener(v ->
                returnToBudgetPeriod.run());

        // Handle close dialog action
        View closeButton = dialog.findViewById(
                R.id.btnFinanceCloseCreateBudget);

        closeButton.setOnClickListener(v -> dialog.dismiss());

        dialog.show();

        android.view.Window window = dialog.getWindow();

        if (window != null) {

            window.setBackgroundDrawable(
                    new android.graphics.drawable.ColorDrawable(
                            android.graphics.Color.TRANSPARENT
                    )
            );

            android.graphics.Rect visibleFrame =
                    new android.graphics.Rect();

            getWindow().getDecorView()
                    .getWindowVisibleDisplayFrame(visibleFrame);

            int dialogWidth =
                    (int) (visibleFrame.width() * 0.94f);

            int dialogHeight =
                    (int) (visibleFrame.height() * 0.90f);

            window.setLayout(dialogWidth, dialogHeight);

            window.setSoftInputMode(
                    android.view.WindowManager.LayoutParams
                            .SOFT_INPUT_ADJUST_RESIZE
            );
        }
    }

    // Update financial amount visibility
    private void updateBalanceVisibility() {

        // Synchronize individual account balances
        updateFinanceAccountList();

        // Synchronize account header and empty state
        updateFinanceAccountHeader();

        // Synchronize the selected account details summary
        updateFinanceAccountDetailsSummary();

        // Synchronize the selected account transaction history
        updateFinanceAccountDetailsTransactions();

        // Synchronize recent transaction history
        updateRecentTransactions();

        // Determine the current calendar month
        java.time.ZoneId zoneId =
                java.time.ZoneId.systemDefault();

        java.time.YearMonth currentMonth =
                java.time.YearMonth.now(zoneId);

        // Update the financial summary period label
        TextView summaryPeriod =
                findViewById(R.id.tvFinanceSummaryPeriod);

        summaryPeriod.setText(
                currentMonth.format(
                        java.time.format.DateTimeFormatter.ofPattern(
                                "MMMM yyyy",
                                java.util.Locale.ENGLISH)));

        summaryPeriod.setVisibility(View.VISIBLE);

        if (isBalanceVisible) {

            // Calculate the current month's financial totals
            long monthlyIncomeSen = 0L;
            long monthlyExpensesSen = 0L;

            for (FinanceTransaction transaction : transactionHistory) {

                // Convert transaction timestamp into a calendar month
                java.time.YearMonth transactionMonth =
                        java.time.YearMonth.from(
                                java.time.Instant.ofEpochMilli(
                                                transaction.timestampMillis)
                                        .atZone(zoneId));

                // Exclude transactions outside the current month
                if (!currentMonth.equals(transactionMonth)) {
                    continue;
                }

                // Calculate monthly income
                if (transaction.type == TransactionType.INCOME) {

                    monthlyIncomeSen = MoneyUtils.add(
                            monthlyIncomeSen,
                            transaction.amountSen);

                    // Calculate monthly expenses
                } else if (transaction.type == TransactionType.EXPENSE) {

                    monthlyExpensesSen = MoneyUtils.add(
                            monthlyExpensesSen,
                            transaction.amountSen);

                    // Include only transfer fees in expenses
                } else if (transaction.type == TransactionType.TRANSFER) {

                    monthlyExpensesSen = MoneyUtils.add(
                            monthlyExpensesSen,
                            transaction.transferFeeSen);
                }
            }

            // Display actual financial amounts
            tvFinanceTotalBalance.setText(formatAmount(totalBalanceSen));
            tvFinanceIncome.setText(formatAmount(monthlyIncomeSen));
            tvFinanceExpenses.setText(formatAmount(monthlyExpensesSen));

            // Display open eye icon
            btnFinanceVisibility.setImageResource(
                    R.drawable.ic_finance_visibility);

            btnFinanceVisibility.setContentDescription(
                    "Hide financial amounts");

        } else {

            // Hide financial amounts
            tvFinanceTotalBalance.setText("RM ••••••");
            tvFinanceIncome.setText("RM ••••••");
            tvFinanceExpenses.setText("RM ••••••");

            // Display crossed-out eye icon
            btnFinanceVisibility.setImageResource(
                    R.drawable.ic_finance_visibility_off);

            btnFinanceVisibility.setContentDescription(
                    "Show financial amounts");
        }

        // Synchronize the budget visibility button
        ImageButton budgetVisibilityButton =
                findViewById(R.id.btnFinanceBudgetVisibility);

        final boolean showBudgetAmounts =
                financeVisit != null
                        && financeVisit.verified
                        && isBalanceVisible;

        budgetVisibilityButton.setImageResource(
                showBudgetAmounts
                        ? R.drawable.ic_finance_visibility
                        : R.drawable.ic_finance_visibility_off);

        budgetVisibilityButton.setContentDescription(
                showBudgetAmounts
                        ? "Hide financial amounts"
                        : "Show financial amounts");

        // Refresh budget information when the Budget page is visible
        View budgetManagementPage =
                findViewById(R.id.financeBudgetManagementPage);

        if (budgetManagementPage.getVisibility() == View.VISIBLE) {

            refreshBudgetManagementUI();

        } else if (findViewById(
                R.id.financeScheduledBudgetDetailsPage)
                .getVisibility() == View.VISIBLE) {

            refreshScheduledBudgetDetails();

        } else if (findViewById(
                R.id.financeRecentlyDeletedPage)
                .getVisibility() == View.VISIBLE) {

            // Synchronize the Recently Deleted visibility control
            ImageButton deletedVisibilityButton =
                    findViewById(
                            R.id.btnFinanceRecentlyDeletedVisibility);

            deletedVisibilityButton.setImageResource(
                    showBudgetAmounts
                            ? R.drawable.ic_finance_visibility
                            : R.drawable.ic_finance_visibility_off);

            deletedVisibilityButton.setContentDescription(
                    showBudgetAmounts
                            ? "Hide financial amounts"
                            : "Show financial amounts");

            refreshRecentlyDeletedUI();

        } else if (findViewById(
                R.id.financeBudgetHistoryPage)
                .getVisibility() == View.VISIBLE) {

            // Synchronize the Budget History visibility control
            ImageButton historyVisibilityButton =
                    findViewById(
                            R.id.btnFinanceBudgetHistoryVisibility);

            historyVisibilityButton.setImageResource(
                    showBudgetAmounts
                            ? R.drawable.ic_finance_visibility
                            : R.drawable.ic_finance_visibility_off);

            historyVisibilityButton.setContentDescription(
                    showBudgetAmounts
                            ? "Hide financial amounts"
                            : "Show financial amounts");

            refreshBudgetHistoryUI();
        }

        else if (findViewById(
                R.id.financeBudgetHistoryDetailsPage)
                .getVisibility() == View.VISIBLE) {

            // Synchronize the historical details visibility control
            ImageButton historyDetailsVisibilityButton =
                    findViewById(
                            R.id.btnFinanceHistoryDetailsVisibility);

            historyDetailsVisibilityButton.setImageResource(
                    showBudgetAmounts
                            ? R.drawable.ic_finance_visibility
                            : R.drawable.ic_finance_visibility_off);

            historyDetailsVisibilityButton.setContentDescription(
                    showBudgetAmounts
                            ? "Hide financial amounts"
                            : "Show financial amounts");

            // Retrieve the currently selected historical budget
            if (selectedHistoryBudgetId != null) {

                BudgetPlan historicalBudget =
                        budgetRepository.getBudgetById(
                                selectedHistoryBudgetId);

                // Refresh only valid archived budgets
                if (historicalBudget != null
                        && historicalBudget.isArchived()) {

                    bindHistoricalBudgetSummary(
                            historicalBudget,
                            showBudgetAmounts);

                    bindHistoricalCategoryBudgets(
                            historicalBudget,
                            showBudgetAmounts);

                    bindHistoricalSpendingSummary(
                            historicalBudget,
                            showBudgetAmounts);
                }
            }
        }
    }

    // Normalize budget dates to the beginning of the day
    private java.util.Calendar normalizeBudgetDate(
            java.util.Calendar date) {

        java.util.Calendar normalizedDate =
                (java.util.Calendar) date.clone();

        normalizedDate.set(java.util.Calendar.HOUR_OF_DAY, 0);
        normalizedDate.set(java.util.Calendar.MINUTE, 0);
        normalizedDate.set(java.util.Calendar.SECOND, 0);
        normalizedDate.set(java.util.Calendar.MILLISECOND, 0);

        return normalizedDate;
    }

    // Calculate the inclusive end date of a fixed budget period
    private java.util.Calendar calculateBudgetEndDate(
            java.util.Calendar startDate,
            int durationDays) {

        if (durationDays <= 0) {

            throw new IllegalArgumentException(
                    "Budget duration must be greater than zero.");
        }

        java.util.Calendar endDate =
                normalizeBudgetDate(startDate);

        // Include the starting date as day one
        endDate.add(
                java.util.Calendar.DAY_OF_MONTH,
                durationDays - 1);

        return endDate;
    }

    // Format a single budget date
    private String formatBudgetDate(
            java.util.Calendar date) {

        java.text.SimpleDateFormat dateFormat =
                new java.text.SimpleDateFormat(
                        "d MMM yyyy",
                        java.util.Locale.ENGLISH);

        dateFormat.setTimeZone(date.getTimeZone());

        return dateFormat.format(date.getTime());
    }

    // Automatically simplify a budget date range
    private String formatBudgetDateRange(
            java.util.Calendar startDate,
            java.util.Calendar endDate) {

        // Retrieve starting date information
        int startDay = startDate.get(
                java.util.Calendar.DAY_OF_MONTH);

        int startMonth = startDate.get(
                java.util.Calendar.MONTH);

        int startYear = startDate.get(
                java.util.Calendar.YEAR);

        // Retrieve ending date information
        int endDay = endDate.get(
                java.util.Calendar.DAY_OF_MONTH);

        int endMonth = endDate.get(
                java.util.Calendar.MONTH);

        int endYear = endDate.get(
                java.util.Calendar.YEAR);

        // Same day
        // Example: 26 Dec 2026
        if (startYear == endYear
                && startMonth == endMonth
                && startDay == endDay) {

            return formatBudgetDate(startDate);
        }

        // Same month and same year
        // Example: 1 – 30 Jan 2027
        if (startYear == endYear
                && startMonth == endMonth) {

            return startDay + " – "
                    + formatBudgetDate(endDate);
        }

        // Different months within the same year
        // Example: 15 Jan – 13 Feb 2027
        if (startYear == endYear) {

            java.text.SimpleDateFormat shortDateFormat =
                    new java.text.SimpleDateFormat(
                            "d MMM",
                            java.util.Locale.ENGLISH);

            shortDateFormat.setTimeZone(
                    startDate.getTimeZone());

            return shortDateFormat.format(startDate.getTime())
                    + " – "
                    + formatBudgetDate(endDate);
        }

        // Different years
        // Example: 26 Dec 2026 – 24 Jan 2027
        return formatBudgetDate(startDate)
                + " – "
                + formatBudgetDate(endDate);
    }

    // Build a message describing all budget renewal conflicts
    private String buildBudgetRenewalConflictMessage(
            java.util.List<BudgetRenewalConflict> conflicts) {

        StringBuilder message = new StringBuilder();

        message.append(
                "Your new budget conflicts with the following "
                        + "automatic renewal periods:\n\n");

        java.time.format.DateTimeFormatter dateFormatter =
                java.time.format.DateTimeFormatter.ofPattern(
                        "dd MMM yyyy",
                        java.util.Locale.ENGLISH);

        for (int i = 0; i < conflicts.size(); i++) {

            BudgetRenewalConflict conflict = conflicts.get(i);

            message.append("Conflict ")
                    .append(i + 1)
                    .append("\n");

            // Display the original recurring budget period
            message.append("Recurring budget: ")
                    .append(conflict.getRecurringBudget()
                            .getStartDate().format(dateFormatter))
                    .append(" - ")
                    .append(conflict.getRecurringBudget()
                            .getEndDate().format(dateFormatter))
                    .append("\n");

            // Display the conflicting automatic renewal period
            message.append("Conflicting renewal: ")
                    .append(conflict.getConflictingCycleStartDate()
                            .format(dateFormatter))
                    .append(" - ")
                    .append(conflict.getConflictingCycleEndDate()
                            .format(dateFormatter))
                    .append("\n");

            // Display the overlapping budget period
            message.append("Blocking budget: ")
                    .append(conflict.getProposedStartDate()
                            .format(dateFormatter))
                    .append(" - ")
                    .append(conflict.getProposedEndDate()
                            .format(dateFormatter))
                    .append("\n\n");
        }

        message.append(
                "Continuing will stop the conflicting automatic "
                        + "renewals. Existing budget periods "
                        + "will remain unchanged.\n\n"
                        + "Do you want to continue?");

        return message.toString();
    }

    // Display confirmation for budget renewal conflicts
    private void showBudgetRenewalConflictConfirmation(
            java.util.List<BudgetRenewalConflict> conflicts,
            Runnable onConfirmed) {

        // Prevent displaying an unnecessary confirmation
        if (conflicts.isEmpty()) {
            return;
        }

        // Generate the complete conflict description
        String conflictMessage =
                buildBudgetRenewalConflictMessage(conflicts);

        // Create the renewal conflict confirmation dialog
        AlertDialog confirmationDialog =
                new AlertDialog.Builder(this)
                        .setTitle("Budget Renewal Conflict")
                        .setMessage(conflictMessage)
                        .setNegativeButton("Cancel", null)
                        .setPositiveButton(
                                "Confirm & Save",
                                (dialogInterface, which) ->
                                        onConfirmed.run())
                        .create();

        // Prevent accidental outside-touch dismissal
        confirmationDialog.setCanceledOnTouchOutside(false);

        // Display the confirmation dialog
        confirmationDialog.show();
    }

    // Save a budget with or without confirmed renewal conflicts
    private boolean saveCreatedBudget(
            BudgetPlan proposedBudget,
            java.util.List<BudgetRenewalConflict> confirmedConflicts) {

        BudgetRepository repository =
                BudgetRepository.getInstance();

        try {

            if (confirmedConflicts.isEmpty()) {

                // Save a budget without renewal conflicts
                repository.saveBudget(proposedBudget);

            } else {

                // Save the budget and confirmed renewal stop rules
                repository.saveBudgetWithConfirmedRenewalConflicts(
                        proposedBudget,
                        confirmedConflicts);
            }

            // Budget registration completed successfully
            return true;

        } catch (IllegalArgumentException |
                 IllegalStateException |
                 ArithmeticException e) {

            // Display the storage error
            new AlertDialog.Builder(this)
                    .setTitle("Unable to Save Budget")
                    .setMessage(
                            e.getMessage() != null
                                    ? e.getMessage()
                                    : "Please review your budget and try again.")
                    .setPositiveButton("OK", null)
                    .show();

            return false;
        }
    }

    // Convert a Calendar date into a LocalDate
    private LocalDate convertBudgetCalendarToLocalDate(
            java.util.Calendar calendar
    ) {

        java.util.Objects.requireNonNull(
                calendar,
                "Budget date is required");

        return LocalDate.of(
                calendar.get(java.util.Calendar.YEAR),
                calendar.get(java.util.Calendar.MONTH) + 1,
                calendar.get(java.util.Calendar.DAY_OF_MONTH)
        );
    }

    // Validate budget start and end dates
    private String getBudgetDateError(
            java.util.Calendar startDate,
            java.util.Calendar endDate) {

        // Validate start date
        if (startDate == null) {

            return "Please select a start date.";
        }

        // Validate end date
        if (endDate == null) {

            return "Please select an end date.";
        }

        // Retrieve the current date
        java.util.Calendar today =
                normalizeBudgetDate(
                        java.util.Calendar.getInstance());

        // Normalize selected dates
        java.util.Calendar normalizedStartDate =
                normalizeBudgetDate(startDate);

        java.util.Calendar normalizedEndDate =
                normalizeBudgetDate(endDate);

        // Prevent invalid date ranges
        if (normalizedEndDate.before(normalizedStartDate)) {

            return "End date cannot be earlier than start date.";
        }

        // Require at least two inclusive budget days
        if (normalizedEndDate.getTimeInMillis()
                == normalizedStartDate.getTimeInMillis()) {

            return "Budget period must be at least 2 days.";
        }

        // Prevent creation of expired budgets
        if (normalizedEndDate.before(today)) {

            return "This budget period has already ended. "
                    + "Please select a valid budget period.";
        }

        // Budget dates are valid
        return null;
    }

    // Validate budget amount and return an error message
    private String getBudgetAmountError(String input) {

        // Check for empty input
        if (input == null || input.trim().isEmpty()) {
            return "Please enter a budget amount.";
        }

        String amountText = input.trim();

        // Validate numeric format
        if (!amountText.matches("[0-9]+(?:\\.[0-9]+)?")) {
            return "Please enter a valid amount.";
        }

        // Check decimal precision
        int decimalPosition = amountText.indexOf('.');

        if (decimalPosition >= 0
                && amountText.length() - decimalPosition - 1 > 2) {

            return "Enter no more than 2 decimal places.";
        }

        try {

            java.math.BigDecimal amount =
                    new java.math.BigDecimal(amountText);

            // Reject zero or negative amounts
            if (amount.compareTo(java.math.BigDecimal.ZERO) <= 0) {

                return "Budget amount must be greater than RM 0.";
            }

            // Verify the amount can be stored in sen
            if (parseBudgetAmountToSen(amountText) == null) {

                return "This amount is too large.";
            }

        } catch (NumberFormatException e) {

            return "Please enter a valid amount.";
        }

        // No validation errors
        return null;
    }

    // Convert budget amount input into sen
    private Long parseBudgetAmountToSen(String input) {

        if (input == null) {
            return null;
        }

        String amountText = input.trim();

        // Reject empty input
        if (amountText.isEmpty()) {
            return null;
        }

        // Allow positive numbers with up to two decimal places
        if (!amountText.matches("[0-9]+(?:\\.[0-9]{1,2})?")) {
            return null;
        }

        try {

            // Convert Malaysian Ringgit into sen
            long amountSen = MoneyUtils.parseRinggitToSen(amountText);

            // Budget amount must be greater than zero
            return amountSen > 0 ? amountSen : null;

        } catch (IllegalArgumentException | ArithmeticException e) {

            return null;
        }
    }

    // Convert sen into formatted Malaysian Ringgit
    private String formatAmount(long amountSen) {

        return MoneyUtils.formatCurrency(amountSen);
    }
}