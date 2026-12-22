package com.example.s_helper.finance;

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

    }

    private FinanceVisit financeVisit;

    // Financial amounts stored in sen
    private long totalBalanceSen = 0L;
    private long incomeSen = 0L;
    private long expensesSen = 0L;

    // Track accounts to prevent duplicate entries
    // Store account identifiers and balances in sen
    private final java.util.Map<String, Long> existingAccounts =
            new java.util.LinkedHashMap<>();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        WindowCompat.enableEdgeToEdge(getWindow());
        setContentView(R.layout.activity_financial_management);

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

        // Open Add Expense bottom sheet
        // Open Add Income bottom sheet
        findViewById(R.id.btnFinanceIncome)
                .setOnClickListener(v -> showIncomeBottomSheet());

        findViewById(R.id.btnFinanceExpense)
                .setOnClickListener(v ->
                        showTransactionBottomSheet(
                                TransactionType.EXPENSE));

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

                        // Ignore authentication results after Finance has stopped
                        if (!getLifecycle().getCurrentState().isAtLeast(
                                androidx.lifecycle.Lifecycle.State.STARTED)) {
                            return;
                        }

                        // Remember successful authentication for this visit
                        financeVisit.verified = true;

                        // Reveal financial amounts
                        isBalanceVisible = true;
                        updateBalanceVisibility();
                    }

                    @Override
                    public void onAuthenticationError(
                            int errorCode, CharSequence errString) {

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
        btnFinanceVisibility.setOnClickListener(v -> {

            // Toggle visibility if already authenticated
            if (financeVisit.verified) {

                isBalanceVisible = !isBalanceVisible;

                updateBalanceVisibility();

                return;
            }

            // Check available authentication methods
            BiometricManager biometricManager =
                    BiometricManager.from(this);

            int status = biometricManager.canAuthenticate(allowedMethods);

            if (status == BiometricManager.BIOMETRIC_SUCCESS) {

                // Request authentication before revealing amounts
                financePrompt.authenticate(financePromptInfo);

            } else {

                android.widget.Toast.makeText(
                        this,
                        "Authentication unavailable. Please check your screen lock settings.",
                        android.widget.Toast.LENGTH_LONG
                ).show();
            }
        });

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

    // Display Add Income bottom sheet
    // Define supported transaction types
    private enum TransactionType {
        INCOME,
        EXPENSE
    }

    // Display Add Income bottom sheet
    private void showIncomeBottomSheet() {
        showTransactionBottomSheet(TransactionType.INCOME);
    }

    // Shared transaction bottom sheet
    private void showTransactionBottomSheet(TransactionType type) {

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

        // Configure expense form appearance
        if (isExpense) {

            TextView title = dialog.findViewById(
                    R.id.tvFinanceTransactionTitle);

            title.setText(R.string.finance_add_expense);

            accountLabel.setText(R.string.finance_pay_from);

            categoryLabel.setText(R.string.finance_expense_category);
        }

        // Connect transaction amount input
        EditText transactionAmount = dialog.findViewById(
                R.id.etFinanceTransactionAmount);

        // Apply automatic currency formatting
        setupFinanceAmountInput(transactionAmount);

        // Connect transaction account selection
        View transactionAccountButton =
                dialog.findViewById(R.id.btnFinanceTransactionAccount);

        TextView transactionAccountName =
                dialog.findViewById(R.id.tvFinanceTransactionAccount);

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

        // Connect Save Transaction button
        com.google.android.material.button.MaterialButton saveTransactionButton =
                dialog.findViewById(R.id.btnFinanceSaveTransaction);

        // Configure Save button based on transaction type
        if (isExpense) {

            // Display expense button text
            saveTransactionButton.setText(
                    R.string.finance_save_expense);

            // Apply expense button colour
            saveTransactionButton.setBackgroundTintList(
                    ContextCompat.getColorStateList(
                            this,
                            R.color.finance_expense_save_tint
                    )
            );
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

            // Check sufficient balance for expenses only
            boolean insufficientBalance =
                    isExpense
                            && accountValid
                            && amountValid
                            && amountSen > accountBalanceSen;

            // Display insufficient balance warning
            if (insufficientBalance) {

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
                            && !insufficientBalance;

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

    // Update financial amount visibility
    private void updateBalanceVisibility() {

        // Synchronize individual account balances
        updateFinanceAccountList();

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

    // Convert sen into formatted Malaysian Ringgit
    private String formatAmount(long amountSen) {

        return String.format(
                java.util.Locale.US,
                "RM %,.2f",
                java.math.BigDecimal.valueOf(amountSen, 2)
        );
    }
}