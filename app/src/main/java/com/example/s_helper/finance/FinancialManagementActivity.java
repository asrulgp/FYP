package com.example.s_helper.finance;

import android.graphics.Color;
import android.os.Bundle;
import android.widget.ImageButton;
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

        android.widget.ScrollView historyScroll =
                findViewById(R.id.financeHistoryScrollView);

        // Connect Budget Management page components
        View budgetPage =
                findViewById(R.id.financeBudgetManagementPage);

        android.widget.ScrollView budgetScroll =
                findViewById(R.id.financeBudgetManagementScrollView);

        // Initialize Budget Management empty state
        findViewById(R.id.financeBudgetManagementEmptyState)
                .setVisibility(View.VISIBLE);

        // Hide budget options when no active budget exists
        findViewById(R.id.btnFinanceBudgetOptions)
                .setVisibility(View.GONE);

        // Preserve original navigation visibility
        int originalNavigationVisibility =
                bottomNavigation.getVisibility();

        // Handle system back button and back gestures
        androidx.activity.OnBackPressedCallback historyBackCallback =
                new androidx.activity.OnBackPressedCallback(false) {

                    @Override
                    public void handleOnBackPressed() {

                        // Disable history back handling
                        setEnabled(false);

                        // Hide transaction history
                        historyPage.setVisibility(View.GONE);

                        // Restore Finance dashboard
                        dashboard.setVisibility(View.VISIBLE);

                        // Restore bottom navigation
                        bottomNavigation.setVisibility(
                                originalNavigationVisibility);
                    }
                };

        // Register system back callback
        getOnBackPressedDispatcher().addCallback(
                this, historyBackCallback);

        // Handle system back navigation from Budget Management
        androidx.activity.OnBackPressedCallback budgetBackCallback =
                new androidx.activity.OnBackPressedCallback(false) {

                    @Override
                    public void handleOnBackPressed() {

                        // Disable budget back handling
                        setEnabled(false);

                        // Hide Budget Management page
                        budgetPage.setVisibility(View.GONE);

                        // Restore Finance dashboard
                        dashboard.setVisibility(View.VISIBLE);

                        // Restore bottom navigation
                        bottomNavigation.setVisibility(
                                originalNavigationVisibility);
                    }
                };

        // Register Budget Management back callback
        getOnBackPressedDispatcher().addCallback(
                this, budgetBackCallback);

        // Open transaction history after financial authentication
        Runnable openTransactionHistory = () -> {

            // Hide dashboard components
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

        // Open Budget Management page
        Runnable openBudgetManagement = () -> {

            // Disable transaction history navigation
            historyBackCallback.setEnabled(false);

            // Hide transaction history page
            historyPage.setVisibility(View.GONE);

            // Hide dashboard components
            dashboard.setVisibility(View.GONE);
            bottomNavigation.setVisibility(View.GONE);

            // Display Budget Management page
            budgetPage.setVisibility(View.VISIBLE);

            // Enable budget back handling
            budgetBackCallback.setEnabled(true);

            // Return to the top of Budget Management
            budgetScroll.scrollTo(0, 0);
        };

        // Handle transaction history back arrow
        findViewById(R.id.btnFinanceHistoryBack)
                .setOnClickListener(v ->
                        historyBackCallback.handleOnBackPressed());

        // Handle Budget Management back arrow
        findViewById(R.id.btnFinanceBudgetBack)
                .setOnClickListener(v ->
                        budgetBackCallback.handleOnBackPressed());

        // Open Budget Management from dashboard
        findViewById(R.id.btnFinanceViewBudget)
                .setOnClickListener(v ->
                        openBudgetManagement.run());

        // Open Create Budget dialog from the Finance Dashboard
        findViewById(R.id.btnFinanceCreateBudget)
                .setOnClickListener(v -> showCreateBudgetDialog());

        // Open Create Budget dialog from the Budget Management page
        findViewById(R.id.btnFinanceCreateBudgetFromPage)
                .setOnClickListener(v -> showCreateBudgetDialog());

        // Handle My Accounts expansion and collapse
        findViewById(R.id.btnFinanceAccountBar)
                .setOnClickListener(header -> {

                    View accountList =
                            findViewById(R.id.financeAccountList);

                    View arrow =
                            header.findViewById(R.id.ivFinanceExpand);

                    boolean expand =
                            accountList.getVisibility() != View.VISIBLE;

                    // Show or hide account list
                    accountList.setVisibility(
                            expand ? View.VISIBLE : View.GONE);

                    // Animate dropdown arrow
                    arrow.animate()
                            .rotation(expand ? 180f : 0f)
                            .setDuration(200)
                            .start();
                });

        // Initialize Finance authentication session
        financeVisit = new androidx.lifecycle.ViewModelProvider(this)
                .get(FinanceVisit.class);

        // Open Add Income bottom sheet
        findViewById(R.id.btnFinanceIncome)
                .setOnClickListener(v -> showIncomeBottomSheet());

        // Open Add Expense bottom sheet
        findViewById(R.id.btnFinanceExpense)
                .setOnClickListener(v ->
                        showTransactionBottomSheet(
                                TransactionType.EXPENSE));

        // Open Transfer bottom sheet
        findViewById(R.id.btnFinanceTransfer)
                .setOnClickListener(v ->
                        showTransferBottomSheet());

        // Open Add Account bottom sheet
        findViewById(R.id.btnFinanceAddFirstAccount).setOnClickListener(v -> {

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
                        long sen = Long.parseLong(
                                value.replace(",", "")
                                        .replace(".", ""));

                        amountReady = sen >= 0;

                    } catch (NumberFormatException tooLarge) {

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
                    openingSen = new BigDecimal(input)
                            .movePointRight(2)
                            .longValueExact();

                    // Calculate total assets with overflow protection
                    newTotalSen = Math.addExact(totalBalanceSen, openingSen);

                } catch (NumberFormatException | ArithmeticException e) {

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

                // Refresh My Accounts bar
                updateFinanceAccountBar();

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
        });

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

        // Restore existing account bar
        updateFinanceAccountBar();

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

    // Automatically hide financial amounts when paused
    @Override
    protected void onPause() {

        super.onPause();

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

    // Dynamically update My Accounts bar
    private void updateFinanceAccountBar() {

        View bar = findViewById(R.id.financeAccountBar);

        // Hide bar when no accounts exist
        if (existingAccounts.isEmpty()) {
            bar.setVisibility(View.GONE);
            return;
        }

        // Identify existing account types
        boolean hasBank = false;
        boolean hasWallet = false;
        boolean hasCash = existingAccounts.containsKey("CASH");

        for (String key : existingAccounts.keySet()) {

            if (key.startsWith("BANK_")) {
                hasBank = true;
            }

            if (key.startsWith("EWALLET_")) {
                hasWallet = true;
            }
        }

        // Connect account icons
        View[] icons = {
                bar.findViewById(R.id.ivFinanceBank),
                bar.findViewById(R.id.ivFinanceWallet),
                bar.findViewById(R.id.ivFinanceCash)
        };

        boolean[] show = {hasBank, hasWallet, hasCash};

        // Maintain 8dp overlap between icons
        int step = Math.round(
                24 * getResources().getDisplayMetrics().density);

        int start = 0;

        // Dynamically display and reposition icons
        for (int i = 0; i < icons.length; i++) {

            View icon = icons[i];

            icon.setVisibility(
                    show[i] ? View.VISIBLE : View.GONE);

            if (!show[i]) {
                continue;
            }

            android.view.ViewGroup.MarginLayoutParams params =
                    (android.view.ViewGroup.MarginLayoutParams)
                            icon.getLayoutParams();

            params.setMarginStart(start);
            icon.setLayoutParams(params);

            start += step;
        }

        // Remove unused space from hidden icons
        View row = (View) icons[0].getParent();

        android.view.ViewGroup.LayoutParams layout =
                row.getLayoutParams();

        layout.width =
                android.view.ViewGroup.LayoutParams.WRAP_CONTENT;

        row.setLayoutParams(layout);

        // Update the total number of accounts
        TextView title = bar.findViewById(R.id.tvFinanceAccountTitle);

        title.setText("My accounts (" + existingAccounts.size() + ")");

        // Display My Accounts bar
        bar.setVisibility(View.VISIBLE);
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
        INCOME,
        EXPENSE,
        TRANSFER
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

                    amountSen = new BigDecimal(amountText)
                            .movePointRight(2)
                            .longValueExact();

                } catch (NumberFormatException |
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
                    long amountSen = new BigDecimal(input)
                            .movePointRight(2)
                            .longValueExact();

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

                } catch (NumberFormatException |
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
                long amountSen = new BigDecimal(input)
                        .movePointRight(2)
                        .longValueExact();

                // Reject invalid transaction amounts
                if (amountSen <= 0) {
                    return;
                }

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

            } catch (NumberFormatException |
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

    // Dynamically generate account list
    private void updateFinanceAccountList() {

        android.widget.LinearLayout accountList =
                findViewById(R.id.financeAccountList);

        // Clear previous rows to prevent duplication
        accountList.removeAllViews();

        // Generate a row for each existing account
        for (java.util.Map.Entry<String, Long> entry
                : existingAccounts.entrySet()) {

            String key = entry.getKey();
            long balanceSen = entry.getValue();

            // Inflate account row layout
            View row = getLayoutInflater().inflate(
                    R.layout.item_finance_account,
                    accountList,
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

                icon.setImageResource(R.drawable.ic_finance_bank);

                icon.setBackgroundTintList(
                        getColorStateList(R.color.finance_bank_light));

                // Configure e-wallet account
            } else if (key.startsWith("EWALLET_")) {

                name.setText(key.substring("EWALLET_".length()));

                icon.setImageResource(R.drawable.ic_finance_wallet);

                icon.setBackgroundTintList(
                        getColorStateList(R.color.finance_wallet_light));

                // Configure cash account
            } else if (key.equals("CASH")) {

                name.setText("Cash");

                icon.setImageResource(R.drawable.ic_finance_cash);

                icon.setBackgroundTintList(
                        getColorStateList(R.color.finance_cash_light));

            } else {
                continue;
            }

            // Respect financial amount visibility
            if (isBalanceVisible) {

                balance.setText(formatAmount(balanceSen));

            } else {

                balance.setText("RM ••••••");
            }

            // Add account row to the list
            accountList.addView(row);
        }
    }

    // Display financial transaction records
    private void displayFinanceTransactions(
            android.widget.LinearLayout container,
            int limit) {

        // Clear previous rows to prevent duplication
        container.removeAllViews();

        // Create a copy of transaction history
        List<FinanceTransaction> sortedTransactions =
                new java.util.ArrayList<>(transactionHistory);

        // Prioritize recently recorded transactions
        java.util.Collections.reverse(sortedTransactions);

        // Sort transactions by date and time, newest first
        java.util.Collections.sort(
                sortedTransactions,
                (a, b) -> Long.compare(
                        b.timestampMillis,
                        a.timestampMillis)
        );

        // Configure transaction date format
        java.text.SimpleDateFormat dateFormat =
                new java.text.SimpleDateFormat(
                        "dd MMM",
                        Locale.ENGLISH
                );

        // Follow user's device time format
        java.text.DateFormat timeFormat =
                android.text.format.DateFormat.getTimeFormat(this);

        // Determine number of transactions to display
        int count = Math.min(limit, sortedTransactions.size());

        // Generate transaction rows
        for (int i = 0; i < count; i++) {

            FinanceTransaction transaction =
                    sortedTransactions.get(i);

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

                category.setText("Transfer");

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

                // Display transfer direction
                String transferDescription =
                        accountName + " → " + destinationName;

                // Display transfer fee only when applicable
                if (transaction.transferFeeSen > 0) {

                    transferDescription += "\nTransfer fee: "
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

                // Configure transfer amount color
                amount.setTextColor(
                        android.graphics.Color.parseColor(
                                "#164E91"));

                // Display transfer amount without positive or negative sign
                amount.setText(
                        isBalanceVisible
                                ? formatAmount(transaction.amountSen)
                                : "RM ••••••");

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
            String formattedDateTime =
                    dateFormat.format(transactionDate)
                            + ", "
                            + timeFormat.format(transactionDate);

            dateTime.setText(formattedDateTime);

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

    private void updateRecentTransactions() {

        // Retrieve transaction history page
        View historyPage =
                findViewById(R.id.financeTransactionHistoryPage);

        // Refresh full history when the page is visible
        if (historyPage.getVisibility() == View.VISIBLE) {

            // Connect complete transaction list
            android.widget.LinearLayout allTransactionsList =
                    findViewById(R.id.financeAllTransactionsList);

            // Connect transaction count
            TextView historyCount =
                    findViewById(R.id.tvFinanceHistoryCount);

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

        // Display empty state when no transactions exist
        emptyMessage.setVisibility(
                transactionHistory.isEmpty()
                        ? View.VISIBLE
                        : View.GONE);

        // Limit recent transactions to three records
        final int recentLimit = 3;

        // Display the latest three transactions
        displayFinanceTransactions(
                transactionList, recentLimit);

        // Connect View All button
        View viewAllButton =
                findViewById(R.id.btnFinanceViewAll);

        // Show View All only when more than three records exist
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

                // Treat empty inputs as zero
                long amountSen = amountDigits.isEmpty()
                        ? 0L : Long.parseLong(amountDigits);

                long feeSen = feeDigits.isEmpty()
                        ? 0L : Long.parseLong(feeDigits);

                // Calculate total deduction safely
                long totalSen = Math.addExact(amountSen, feeSen);

                // Display formatted total deduction
                transferTotal.setText(formatAmount(totalSen));

            } catch (NumberFormatException | ArithmeticException e) {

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

                long amountSen = amountDigits.isEmpty()
                        ? 0L : Long.parseLong(amountDigits);

                long feeSen = feeDigits.isEmpty()
                        ? 0L : Long.parseLong(feeDigits);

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

            } catch (NumberFormatException | ArithmeticException e) {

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
                    long amountSen = amountDigits.isEmpty()
                            ? 0L : Long.parseLong(amountDigits);

                    long feeSen = feeDigits.isEmpty()
                            ? 0L : Long.parseLong(feeDigits);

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

                } catch (NumberFormatException |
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

                long amountSen = amountDigits.isEmpty()
                        ? 0L : Long.parseLong(amountDigits);

                long feeSen = feeDigits.isEmpty()
                        ? 0L : Long.parseLong(feeDigits);

                // Reject invalid amounts
                if (amountSen <= 0 || feeSen < 0) {
                    return;
                }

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

            } catch (NumberFormatException |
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
        View dailyCard = dialog.findViewById(R.id.cardFinanceBudgetDaily);
        View weeklyCard = dialog.findViewById(R.id.cardFinanceBudgetWeekly);
        View monthlyCard = dialog.findViewById(R.id.cardFinanceBudgetMonthly);
        View customCard = dialog.findViewById(R.id.cardFinanceBudgetCustom);

        // Manage mutually exclusive budget period selection
        View[] budgetPeriodCards = {
                dailyCard,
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
        View budgetDialogRoot = dailyCard.getRootView();

        androidx.appcompat.widget.SwitchCompat recurringBudgetSwitch =
                budgetDialogRoot.findViewById(
                        R.id.switchFinanceBudgetRecurring);

        TextView recurringBudgetDescription =
                budgetDialogRoot.findViewById(
                        R.id.tvFinanceBudgetRenewalDescription);

        // Update the renewal description
        java.util.function.Consumer<Boolean> updateRenewalDescription =
                isRecurring -> {

                    if (isRecurring) {

                        recurringBudgetDescription.setText(
                                "This budget will automatically renew at the end of each period.");

                    } else {

                        recurringBudgetDescription.setText(
                                "This budget ends after the selected period.");
                    }
                };

        // Display the initial renewal description
        updateRenewalDescription.accept(
                recurringBudgetSwitch.isChecked());

        // Update the description when the switch changes
        recurringBudgetSwitch.setOnCheckedChangeListener(
                (buttonView, isChecked) ->
                        updateRenewalDescription.accept(isChecked));

        // Preserve the selected non-daily start date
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

            // Daily budgets cannot be scheduled
            boolean isScheduled =
                    !dailyCard.isSelected()
                            && selectedBudgetStartDate.after(today);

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

            boolean isDaily = dailyCard.isSelected();
            boolean isWeekly = weeklyCard.isSelected();
            boolean isMonthly = monthlyCard.isSelected();
            boolean isCustom = customCard.isSelected();

            // Daily budget always starts today
            if (isDaily) {

                selectedBudgetStartDate.setTimeInMillis(
                        normalizeBudgetDate(
                                java.util.Calendar.getInstance())
                                .getTimeInMillis());

                selectedBudgetEndDate.setTimeInMillis(
                        selectedBudgetStartDate.getTimeInMillis());

                budgetDateSummary.setVisibility(View.GONE);

                return;
            }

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
                        && customBudgetEndDate[0].before(
                        selectedBudgetStartDate)) {

                    customBudgetEndDate[0] = null;
                }

                // Wait for the user to select an end date
                if (customBudgetEndDate[0] == null) {

                    budgetEndDateButton.setText("Select end date");

                    budgetDateSummary.setText("");
                    budgetDateSummary.setVisibility(View.GONE);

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
        };

        // Handle budget period selection
        java.util.function.Consumer<View> selectBudgetPeriod =
                selectedCard -> {

                    // Update selected card and checkmark
                    for (View card : budgetPeriodCards) {

                        card.setSelected(card == selectedCard);
                    }

                    boolean isDaily = selectedCard == dailyCard;
                    boolean isCustom = selectedCard == customCard;

                    // Locate budget date and renewal sections
                    View dateSelection = dialog.findViewById(
                            R.id.financeBudgetDateSelection);

                    View renewalSettings = dialog.findViewById(
                            R.id.financeBudgetRenewalSettings);

                    View endDateLabel = dialog.findViewById(
                            R.id.tvFinanceBudgetEndDateLabel);

                    // Hide date selection for Daily
                    dateSelection.setVisibility(
                            isDaily ? View.GONE : View.VISIBLE);

                    // Only Custom allows manual end date selection
                    endDateLabel.setVisibility(
                            isCustom ? View.VISIBLE : View.GONE);

                    budgetEndDateButton.setVisibility(
                            isCustom ? View.VISIBLE : View.GONE);

                    // Only Weekly and Monthly allow optional renewal
                    renewalSettings.setVisibility(
                            isDaily || isCustom ? View.GONE : View.VISIBLE);

                    // Recalculate dates and refresh summary
                    refreshBudgetDates.run();
                };

        // Handle budget period card selection
        for (View card : budgetPeriodCards) {
            card.setOnClickListener(v -> selectBudgetPeriod.accept(v));
        }

        // Initialize Monthly as the default budget period
        selectBudgetPeriod.accept(monthlyCard);

        // Validate budget dates before saving
        java.util.function.BooleanSupplier validateBudgetDatesBeforeSave = () -> {

            // Recalculate dates using the latest system date
            refreshBudgetDates.run();

            // Validate the selected date range
            boolean isValid = validateBudgetDates.getAsBoolean();

            // Scroll to the date error when validation fails
            if (!isValid) {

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

            // Daily budgets always start today
            if (dailyCard.isSelected()) {
                return;
            }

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

            // Determine the initial date displayed in the picker
            java.util.Calendar initialEndDate;

            if (customBudgetEndDate[0] != null
                    && !customBudgetEndDate[0].before(
                    selectedBudgetStartDate)) {

                // Restore previously selected end date
                initialEndDate =
                        (java.util.Calendar) customBudgetEndDate[0].clone();

            } else {

                // Default to the selected start date
                initialEndDate =
                        (java.util.Calendar) selectedBudgetStartDate.clone();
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

                                // Prevent invalid date ranges
                                if (newEndDate.before(
                                        selectedBudgetStartDate)) {

                                    android.widget.Toast.makeText(
                                            FinancialManagementActivity.this,
                                            "End date cannot be earlier than start date.",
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

            // Prevent selection before the start date
            endDatePicker.getDatePicker().setMinDate(
                    selectedBudgetStartDate.getTimeInMillis());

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

            // Hide summary when overall budget is disabled
            if (!overallBudgetSwitch.isChecked()) {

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
                BudgetPlan.DEFAULT_FIRST_THRESHOLD,
                BudgetPlan.DEFAULT_WARNING_THRESHOLD,
                BudgetPlan.DEFAULT_CRITICAL_THRESHOLD
        };

        // Threshold percentage displays
        TextView firstThresholdValue = dialog.findViewById(
                R.id.tvFinanceFirstThresholdValue);

        TextView warningThresholdValue = dialog.findViewById(
                R.id.tvFinanceWarningThresholdValue);

        TextView criticalThresholdValue = dialog.findViewById(
                R.id.tvFinanceCriticalThresholdValue);

        // First reminder adjustment buttons
        View firstThresholdMinus = dialog.findViewById(
                R.id.btnFinanceFirstThresholdMinus);

        View firstThresholdPlus = dialog.findViewById(
                R.id.btnFinanceFirstThresholdPlus);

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
        TextView firstTriggerAmount = dialog.findViewById(
                R.id.tvFinanceFirstTriggerAmount);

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

                firstTriggerAmount.setVisibility(View.GONE);
                warningTriggerAmount.setVisibility(View.GONE);
                criticalTriggerAmount.setVisibility(View.GONE);

                return;
            }

            // Convert budget amount for precise calculation
            java.math.BigDecimal budgetAmount =
                    java.math.BigDecimal.valueOf(overallBudgetSen);

            // Calculate first reminder amount
            long firstTriggerSen = budgetAmount
                    .multiply(java.math.BigDecimal.valueOf(
                            budgetThresholds[0]))
                    .divide(
                            java.math.BigDecimal.valueOf(100),
                            0,
                            java.math.RoundingMode.CEILING
                    )
                    .longValueExact();

            // Calculate warning reminder amount
            long warningTriggerSen = budgetAmount
                    .multiply(java.math.BigDecimal.valueOf(
                            budgetThresholds[1]))
                    .divide(
                            java.math.BigDecimal.valueOf(100),
                            0,
                            java.math.RoundingMode.CEILING
                    )
                    .longValueExact();

            // Calculate critical reminder amount
            long criticalTriggerSen = budgetAmount
                    .multiply(java.math.BigDecimal.valueOf(
                            budgetThresholds[2]))
                    .divide(
                            java.math.BigDecimal.valueOf(100),
                            0,
                            java.math.RoundingMode.CEILING
                    )
                    .longValueExact();

            // Display formatted trigger amounts
            firstTriggerAmount.setText(
                    "Trigger at " + formatAmount(firstTriggerSen));

            warningTriggerAmount.setText(
                    "Trigger at " + formatAmount(warningTriggerSen));

            criticalTriggerAmount.setText(
                    "Trigger at " + formatAmount(criticalTriggerSen));

            // Show trigger amounts
            firstTriggerAmount.setVisibility(View.VISIBLE);
            warningTriggerAmount.setVisibility(View.VISIBLE);
            criticalTriggerAmount.setVisibility(View.VISIBLE);
        };

        // Refresh threshold values and button states
        Runnable updateBudgetThresholds = () -> {

            // Display current percentages
            firstThresholdValue.setText(
                    budgetThresholds[0] + "%");

            warningThresholdValue.setText(
                    budgetThresholds[1] + "%");

            criticalThresholdValue.setText(
                    budgetThresholds[2] + "%");

            // First reminder boundaries
            firstThresholdMinus.setEnabled(
                    budgetThresholds[0] > 1);

            firstThresholdPlus.setEnabled(
                    budgetThresholds[0] < budgetThresholds[1] - 1);

            // Warning reminder boundaries
            warningThresholdMinus.setEnabled(
                    budgetThresholds[1] > budgetThresholds[0] + 1);

            warningThresholdPlus.setEnabled(
                    budgetThresholds[1] < budgetThresholds[2] - 1);

            // Critical reminder boundaries
            criticalThresholdMinus.setEnabled(
                    budgetThresholds[2] > budgetThresholds[1] + 1);

            criticalThresholdPlus.setEnabled(
                    budgetThresholds[2] < 100);

            // Clear previous threshold errors
            thresholdError.setVisibility(View.GONE);

            // Refresh corresponding RM trigger amounts
            updateTriggerAmounts.run();
        };

        // Decrease first reminder
        firstThresholdMinus.setOnClickListener(v -> {

            if (budgetThresholds[0] > 1) {

                budgetThresholds[0]--;
                updateBudgetThresholds.run();
            }
        });

        // Increase first reminder
        firstThresholdPlus.setOnClickListener(v -> {

            if (budgetThresholds[0] < budgetThresholds[1] - 1) {

                budgetThresholds[0]++;
                updateBudgetThresholds.run();
            }
        });

        // Decrease warning reminder
        warningThresholdMinus.setOnClickListener(v -> {

            if (budgetThresholds[1] > budgetThresholds[0] + 1) {

                budgetThresholds[1]--;
                updateBudgetThresholds.run();
            }
        });

        // Increase warning reminder
        warningThresholdPlus.setOnClickListener(v -> {

            if (budgetThresholds[1] < budgetThresholds[2] - 1) {

                budgetThresholds[1]++;
                updateBudgetThresholds.run();
            }
        });

        // Decrease critical reminder
        criticalThresholdMinus.setOnClickListener(v -> {

            if (budgetThresholds[2] > budgetThresholds[1] + 1) {

                budgetThresholds[2]--;
                updateBudgetThresholds.run();
            }
        });

        // Increase critical reminder
        criticalThresholdPlus.setOnClickListener(v -> {

            if (budgetThresholds[2] < 100) {

                budgetThresholds[2]++;
                updateBudgetThresholds.run();
            }
        });

        // Restore default alert thresholds
        resetThresholdButton.setOnClickListener(v -> {

            budgetThresholds[0] = BudgetPlan.DEFAULT_FIRST_THRESHOLD;
            budgetThresholds[1] = BudgetPlan.DEFAULT_WARNING_THRESHOLD;
            budgetThresholds[2] = BudgetPlan.DEFAULT_CRITICAL_THRESHOLD;

            updateBudgetThresholds.run();
        });

        // Apply initial threshold values
        updateBudgetThresholds.run();

        // Validate budget alert thresholds before saving
        java.util.function.BooleanSupplier validateBudgetThresholds = () -> {

            // Retrieve selected threshold values
            int first = budgetThresholds[0];
            int warning = budgetThresholds[1];
            int critical = budgetThresholds[2];

            // Clear previous validation error
            thresholdError.setText("");
            thresholdError.setVisibility(View.GONE);

            // Validate percentage boundaries
            if (first < 1 || first > 100
                    || warning < 1 || warning > 100
                    || critical < 1 || critical > 100) {

                thresholdError.setText(
                        "Alert thresholds must be between 1% and 100%.");

                thresholdError.setVisibility(View.VISIBLE);

                return false;
            }

            // Validate ascending threshold sequence
            if (first >= warning || warning >= critical) {

                thresholdError.setText(
                        "Each alert threshold must be higher than the previous one.");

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

            // Display category selection dialog
            new AlertDialog.Builder(this)
                    .setTitle("Select Category")
                    .setItems(categoryOptions, (categoryDialog, which) -> {

                        String selectedCategory = categoryOptions[which];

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

                    })
                    .setNegativeButton("Cancel", null)
                    .show();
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

            if (dailyCard.isSelected()) {
                return BudgetPlan.BudgetPeriodType.DAILY;
            }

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


        // Resolve renewal settings according to the selected period
        java.util.function.BooleanSupplier resolveBudgetRecurring = () -> {

            BudgetPlan.BudgetPeriodType periodType =
                    resolveBudgetPeriodType.get();

            switch (periodType) {

                case DAILY:
                    return true;

                case WEEKLY:
                case MONTHLY:
                    return recurringBudgetSwitch.isChecked();

                case CUSTOM:
                    return false;

                default:
                    throw new IllegalStateException(
                            "Unsupported budget period type");
            }
        };

        // Locate the Save Budget button
        View saveBudgetButton = dialog.findViewById(
                R.id.btnFinanceSaveBudget);

        // Handle Save Budget button click
        saveBudgetButton.setOnClickListener(v -> {

            // Validate the complete budget form
            if (!validateCreateBudgetForm.getAsBoolean()) {

                return;
            }

            // Temporary confirmation for form validation
            android.widget.Toast.makeText(
                    FinancialManagementActivity.this,
                    "Budget details validated successfully.",
                    android.widget.Toast.LENGTH_SHORT
            ).show();

            // Budget conflict detection will be added here

            // Budget creation and storage will be added here

        });

        View closeButton = dialog.findViewById(
                R.id.btnFinanceCloseCreateBudget
        );

        View cancelButton = dialog.findViewById(
                R.id.btnFinanceCancelCreateBudget
        );

        closeButton.setOnClickListener(v -> dialog.dismiss());

        cancelButton.setOnClickListener(v -> dialog.dismiss());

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

        // Synchronize recent transaction history
        updateRecentTransactions();

        if (isBalanceVisible) {

            // Display actual financial amounts
            tvFinanceTotalBalance.setText(formatAmount(totalBalanceSen));
            tvFinanceIncome.setText(formatAmount(incomeSen));
            tvFinanceExpenses.setText(formatAmount(expensesSen));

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

            java.math.BigDecimal amount =
                    new java.math.BigDecimal(amountText);

            // Budget amount must be greater than zero
            if (amount.compareTo(java.math.BigDecimal.ZERO) <= 0) {
                return null;
            }

            // Convert Malaysian Ringgit into sen
            return amount.movePointRight(2).longValueExact();

        } catch (ArithmeticException | NumberFormatException e) {

            return null;
        }
    }

    // Convert sen into formatted Malaysian Ringgit
    private String formatAmount(long amountSen) {

        return String.format(
                java.util.Locale.US,
                "RM %,.2f",
                java.math.BigDecimal.valueOf(amountSen, 2)
        );
    }
}