const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_uid_001";
const BOB_UID = "bob_uid_002";

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function validAccountPayload(uid, now) {
  return {
    userId: uid,
    name: "HDFC Savings",
    accountType: "BANK",
    bankName: "HDFC Bank",
    balance: 250000.0,
    createdAt: now,
    updatedAt: now,
  };
}

function validInvestmentPayload(uid, now) {
  return {
    userId: uid,
    name: "Parag Parikh Flexi Cap Direct",
    category: "MUTUAL_FUND",
    subType: "Flexi Cap SIP",
    customCategory: "",
    symbol: "",
    exchange: "",
    institution: "PPFAS Mutual Fund",
    accountRef: "FOLIO-123456",
    status: "ACTIVE",
    priceSource: "MANUAL",
    priceUpdatedDate: "2026-11-27",
    investedPrincipal: 120000.0,
    currentValue: 138500.0,
    realizedProfit: 0.0,
    incomeReceived: 0.0,
    feesAndTaxes: 0.0,
    unitsOrQuantity: 1846.6667,
    avgBuyPrice: 64.98,
    currentUnitPrice: 75.0,
    monthlySipAmount: 10000.0,
    expectedReturnRate: 12.0,
    employerContribution: 0.0,
    monthlyRentalIncome: 0.0,
    additionalExpenses: 0.0,
    compounding: "YEARLY",
    startDate: "2025-11-27",
    maturityDate: "",
    linkedAccountId: "acc_1",
    sipDayOfMonth: 5,
    notes: "Long term wealth SIP",
    createdAt: now,
    updatedAt: now,
  };
}

function validAttendancePayload(uid, dateStr, now, gpsVerified = true) {
  return {
    userId: uid,
    date: dateStr,
    status: "PRESENT",
    checkInTime: "09:05",
    checkOutTime: "",
    workingHours: 0.0,
    overtimeHours: 0.0,
    jobName: "Main Office",
    notes: "GPS check-in verified",
    locationLabel: "Main Office",
    workplaceId: "wp_1",
    gpsVerified,
    gpsLat: gpsVerified ? 23.0225 : 0.0,
    gpsLng: gpsVerified ? 72.5714 : 0.0,
    gpsAccuracyMeters: gpsVerified ? 14.5 : 0.0,
    lateArrival: false,
    earlyDeparture: false,
    autoMarked: gpsVerified,
    manualCorrectionNote: "",
    createdAt: now,
    updatedAt: now,
  };
}

function validWorkplacePayload(uid, now) {
  return {
    userId: uid,
    name: "Ahmedabad Tech Park",
    address: "SG Highway, Ahmedabad",
    latitude: 23.0225,
    longitude: 72.5714,
    radiusMeters: 100.0,
    checkInStartTime: "09:00",
    checkOutEndTime: "18:00",
    graceMinutes: 15,
    absentCutoffTime: "11:30",
    geofenceEnabled: true,
    createdAt: now,
    updatedAt: now,
  };
}

function validSalaryConfigPayload(uid, now) {
  return {
    userId: uid,
    jobCompanyName: "Tech Solutions Pvt Ltd",
    salaryMode: "MONTHLY",
    monthlyBasicSalary: 60000.0,
    dailySalaryRate: 2307.69,
    workingDaysPerMonth: 26,
    dailyCalcMethod: "FIXED_WORKING_DAYS",
    halfDayWeight: 0.5,
    paidLeavePaid: true,
    weeklyOffPaid: true,
    publicHolidayPaid: true,
    standardDailyHours: 8.0,
    overtimeHourlyRate: 350.0,
    manualOtherDeductions: 200.0,
    manualDeductionsIncludeAttendance: false,
    weeklyOffDay: 7,
    autoAbsentEnabled: true,
    checkInReminderTime: "09:00",
    checkOutReminderTime: "18:00",
    createdAt: now,
    updatedAt: now,
  };
}

before(async () => {
  const rules = fs.readFileSync("./firestore.rules", "utf8");
  testEnv = await initializeTestEnvironment({
    projectId: PROJECT_ID,
    firestore: {
      rules,
      host: emulatorHost,
      port: emulatorPort,
    },
  });
});

after(async () => {
  if (testEnv) await testEnv.cleanup();
});

beforeEach(async () => {
  if (testEnv) await testEnv.clearFirestore();
});

test("Unauthenticated user denied on both Portfolio and Attendance collections", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const now = new Date(Date.now() - 2000);

  await assertFails(unauthDb.collection(`users/${ALICE_UID}/investments`).get());
  await assertFails(unauthDb.collection(`users/${ALICE_UID}/attendance`).get());
  await assertFails(unauthDb.collection(`users/${ALICE_UID}/workplaces`).get());
  await assertFails(
    unauthDb.doc(`users/${ALICE_UID}/attendance/2026-11-27`).set(validAttendancePayload(ALICE_UID, "2026-11-27", now))
  );
});

test("Owner CRUD succeeds on Investments, Accounts, Attendance, Workplaces, Salary Config, and Audit Log", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 10000);
  const updated = new Date(Date.now() - 1000);

  await assertSucceeds(aliceDb.doc(`users/${ALICE_UID}/accounts/acc_1`).set(validAccountPayload(ALICE_UID, created)));
  await assertSucceeds(aliceDb.doc(`users/${ALICE_UID}/investments/inv_1`).set(validInvestmentPayload(ALICE_UID, created)));
  await assertSucceeds(aliceDb.doc(`users/${ALICE_UID}/workplaces/wp_1`).set(validWorkplacePayload(ALICE_UID, created)));
  await assertSucceeds(aliceDb.doc(`users/${ALICE_UID}/settings/attendance_salary`).set(validSalaryConfigPayload(ALICE_UID, created)));

  // Date-keyed attendance create + GPS checkout update
  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/attendance/2026-11-27`).set(validAttendancePayload(ALICE_UID, "2026-11-27", created, true))
  );
  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/attendance/2026-11-27`).update({
      checkOutTime: "18:15",
      workingHours: 9.17,
      overtimeHours: 1.17,
      earlyDeparture: false,
      updatedAt: updated,
    })
  );

  // Immutable attendance audit log
  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/attendance_audit/aud_1`).set({
      userId: ALICE_UID,
      date: "2026-11-27",
      action: "GPS_CHECK_IN",
      previousStatus: "",
      newStatus: "PRESENT",
      details: "Within 100m of Ahmedabad Tech Park",
      createdAt: created,
    })
  );
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/attendance_audit/aud_1`).update({ details: "Tampered" })
  );
});

test("Attendance security invariants: reject fake GPS verification without coords, mismatched date docId, and cross-user access", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = new Date(Date.now() - 5000);

  // Reject gpsVerified=true without real GPS coordinates/accuracy
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/attendance/2026-11-27`).set({
      ...validAttendancePayload(ALICE_UID, "2026-11-27", now, false),
      gpsVerified: true,
    })
  );

  // Reject mismatched document ID vs date field (enforces 1 doc per date)
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/attendance/2026-11-27`).set(validAttendancePayload(ALICE_UID, "2026-11-26", now, false))
  );

  // Reject non-date doc ID
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/attendance/random_id`).set(validAttendancePayload(ALICE_UID, "random_id", now, false))
  );

  // Valid create by Alice, then verify Bob cannot read/modify
  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/attendance/2026-11-27`).set(validAttendancePayload(ALICE_UID, "2026-11-27", now, false))
  );
  await assertFails(bobDb.doc(`users/${ALICE_UID}/attendance/2026-11-27`).get());
  await assertFails(bobDb.collection(`users/${ALICE_UID}/attendance`).get());
  await assertFails(bobDb.doc(`users/${ALICE_UID}/attendance/2026-11-27`).delete());
});

test("Daily Expenses & Budgets: owner CRUD succeeds, invalid amounts rejected, unauth & cross-user denied", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 8000);
  const updated = new Date(Date.now() - 1000);

  const validExpense = {
    userId: ALICE_UID,
    title: "D-Mart Monthly Groceries",
    amount: 2450.5,
    category: "GROCERIES",
    customCategory: "",
    paymentMethod: "UPI",
    expenseDate: "2026-11-27",
    linkedAccountId: "acc_1",
    deductedFromAccount: true,
    notes: "Vegetables & staples",
    createdAt: created,
    updatedAt: created,
  };

  const validBudget = {
    userId: ALICE_UID,
    yearMonth: "2026-11",
    category: "GROCERIES",
    limitAmount: 10000.0,
    createdAt: created,
    updatedAt: created,
  };

  // Unauthenticated denied
  await assertFails(unauthDb.collection(`users/${ALICE_UID}/expenses`).get());
  await assertFails(unauthDb.doc(`users/${ALICE_UID}/expenses/exp_1`).set(validExpense));
  await assertFails(unauthDb.doc(`users/${ALICE_UID}/expense_budgets/2026-11_GROCERIES`).set(validBudget));

  // Invalid expense amount (<= 0) rejected
  await assertFails(aliceDb.doc(`users/${ALICE_UID}/expenses/exp_bad`).set({ ...validExpense, amount: 0 }));
  await assertFails(aliceDb.doc(`users/${ALICE_UID}/expenses/exp_bad2`).set({ ...validExpense, amount: -50 }));

  // Owner CRUD succeeds
  await assertSucceeds(aliceDb.doc(`users/${ALICE_UID}/expenses/exp_1`).set(validExpense));
  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/expenses/exp_1`).update({
      amount: 2600.0,
      notes: "Added milk & fruits",
      updatedAt: updated,
    })
  );
  await assertSucceeds(aliceDb.doc(`users/${ALICE_UID}/expense_budgets/2026-11_GROCERIES`).set(validBudget));
  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/expense_budgets/2026-11_GROCERIES`).update({
      limitAmount: 12000.0,
      updatedAt: updated,
    })
  );

  // Cross-user Bob denied
  await assertFails(bobDb.doc(`users/${ALICE_UID}/expenses/exp_1`).get());
  await assertFails(bobDb.collection(`users/${ALICE_UID}/expenses`).get());
  await assertFails(bobDb.doc(`users/${ALICE_UID}/expenses/exp_1`).delete());
  await assertFails(bobDb.doc(`users/${ALICE_UID}/expense_budgets/2026-11_GROCERIES`).get());

  // Owner delete succeeds
  await assertSucceeds(aliceDb.doc(`users/${ALICE_UID}/expenses/exp_1`).delete());
});

test("Monthly Incomes: owner CRUD succeeds, invalid amounts & sources rejected, unauth & cross-user denied", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 8000);
  const updated = new Date(Date.now() - 1000);

  const validIncome = {
    userId: ALICE_UID,
    title: "Diwali Performance Bonus",
    amount: 15000.0,
    source: "BONUS_INCENTIVE",
    customSource: "",
    incomeDate: "2026-11-27",
    linkedAccountId: "acc_1",
    creditedToAccount: true,
    notes: "Annual bonus credited to HDFC",
    createdAt: created,
    updatedAt: created,
  };

  // Unauthenticated denied
  await assertFails(unauthDb.collection(`users/${ALICE_UID}/incomes`).get());
  await assertFails(unauthDb.doc(`users/${ALICE_UID}/incomes/inc_1`).set(validIncome));

  // Invalid amount or source rejected
  await assertFails(aliceDb.doc(`users/${ALICE_UID}/incomes/inc_bad1`).set({ ...validIncome, amount: 0 }));
  await assertFails(aliceDb.doc(`users/${ALICE_UID}/incomes/inc_bad2`).set({ ...validIncome, amount: -500 }));
  await assertFails(aliceDb.doc(`users/${ALICE_UID}/incomes/inc_bad3`).set({ ...validIncome, source: "INVALID_SRC" }));

  // Owner CRUD succeeds
  await assertSucceeds(aliceDb.doc(`users/${ALICE_UID}/incomes/inc_1`).set(validIncome));
  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/incomes/inc_1`).update({
      amount: 18500.0,
      notes: "Revised bonus",
      updatedAt: updated,
    })
  );

  // Cross-user Bob denied
  await assertFails(bobDb.doc(`users/${ALICE_UID}/incomes/inc_1`).get());
  await assertFails(bobDb.collection(`users/${ALICE_UID}/incomes`).get());
  await assertFails(bobDb.doc(`users/${ALICE_UID}/incomes/inc_1`).delete());

  // Owner delete succeeds
  await assertSucceeds(aliceDb.doc(`users/${ALICE_UID}/incomes/inc_1`).delete());
});

test("Bank Balance State & Strict Expense/SIP Deduction Rules: enforces Bank linkage and isolates Gross Salary", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 8000);
  const updated = new Date(Date.now() - 1000);

  const validBankState = {
    userId: ALICE_UID,
    totalBankBalance: 250000.0,
    totalExpenseDebits: 0.0,
    totalSipDebits: 0.0,
    totalApprovedSalaryCredits: 60000.0,
    totalOtherBankDeposits: 15000.0,
    lastActionType: "INITIAL_SYNC",
    lastActionNote: "Initial sync from Bank Accounts",
    createdAt: created,
    updatedAt: created,
  };

  // Unauthenticated & non-singleton doc ID denied
  await assertFails(unauthDb.doc(`users/${ALICE_UID}/bank_balance_state/current`).get());
  await assertFails(unauthDb.doc(`users/${ALICE_UID}/bank_balance_state/current`).set(validBankState));
  await assertFails(aliceDb.doc(`users/${ALICE_UID}/bank_balance_state/other_doc`).set(validBankState));

  // Owner create & update succeeds on singleton 'current'
  await assertSucceeds(aliceDb.doc(`users/${ALICE_UID}/bank_balance_state/current`).set(validBankState));
  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/bank_balance_state/current`).update({
      totalBankBalance: 237500.0,
      totalExpenseDebits: 2500.0,
      totalSipDebits: 10000.0,
      totalApprovedSalaryCredits: 60000.0,
      totalOtherBankDeposits: 15000.0,
      lastActionType: "SIP_DEBIT",
      lastActionNote: "Parag Parikh SIP ₹10,000 deducted from Bank Balance",
      updatedAt: updated,
    })
  );

  // Cross-user Bob denied & delete denied
  await assertFails(bobDb.doc(`users/${ALICE_UID}/bank_balance_state/current`).get());
  await assertFails(aliceDb.doc(`users/${ALICE_UID}/bank_balance_state/current`).delete());

  // Expenses MUST deduct from Bank/Cash account (reject unlinked or deductedFromAccount=false)
  const unlinkedExpense = {
    userId: ALICE_UID,
    title: "Coffee",
    amount: 150.0,
    category: "FOOD_DINING",
    customCategory: "",
    paymentMethod: "UPI",
    expenseDate: "2026-11-28",
    linkedAccountId: "",
    deductedFromAccount: false,
    notes: "",
    createdAt: created,
    updatedAt: created,
  };
  await assertFails(aliceDb.doc(`users/${ALICE_UID}/expenses/exp_unlinked`).set(unlinkedExpense));
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/expenses/exp_no_acct`).set({
      ...unlinkedExpense,
      deductedFromAccount: true,
      linkedAccountId: "",
    })
  );

  // SIP_INSTALLMENT & BUY with amount > 0 MUST specify accountId (reject empty accountId)
  const sipTxBase = {
    userId: ALICE_UID,
    investmentId: "inv_1",
    investmentName: "Parag Parikh Flexi Cap",
    category: "MUTUAL_FUND",
    txType: "SIP_INSTALLMENT",
    amount: 10000.0,
    units: 133.33,
    unitPrice: 75.0,
    fees: 0.0,
    realizedGain: 0.0,
    txDate: "2026-11-28",
    accountId: "",
    notes: "Monthly SIP",
    createdAt: created,
  };
  await assertFails(aliceDb.doc(`users/${ALICE_UID}/transactions/tx_sip_no_bank`).set(sipTxBase));
  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/transactions/tx_sip_bank`).set({
      ...sipTxBase,
      accountId: "acc_1",
    })
  );
});

test("Recurring Reminders: EMI_DUE and FD_INTEREST_PAYOUT CRUD succeeds and invalid types rejected", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 5000);
  const updated = new Date(Date.now() - 1000);

  const emiReminder = {
    userId: ALICE_UID,
    investmentId: "",
    title: "Home Loan EMI - SBI",
    reminderType: "EMI_DUE",
    dueDate: "2026-12-05",
    amount: 24500.0,
    recurringMonthly: true,
    completed: false,
    notes: "Auto-debit from SBI Bank",
    createdAt: created,
    updatedAt: created,
  };

  const fdPayoutReminder = {
    userId: ALICE_UID,
    investmentId: "inv_fd_1",
    title: "HDFC FD Quarterly Interest Payout",
    reminderType: "FD_INTEREST_PAYOUT",
    dueDate: "2026-12-10",
    amount: 3750.0,
    recurringMonthly: false,
    completed: false,
    notes: "Quarterly payout to HDFC Savings",
    createdAt: created,
    updatedAt: created,
  };

  await assertSucceeds(aliceDb.doc(`users/${ALICE_UID}/reminders/rem_emi_1`).set(emiReminder));
  await assertSucceeds(aliceDb.doc(`users/${ALICE_UID}/reminders/rem_fd_1`).set(fdPayoutReminder));
  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/reminders/rem_emi_1`).update({
      dueDate: "2027-01-05",
      completed: false,
      updatedAt: updated,
    })
  );

  // Invalid reminderType rejected and cross-user denied
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/reminders/rem_bad`).set({
      ...emiReminder,
      reminderType: "UNKNOWN_TYPE",
    })
  );
  await assertFails(bobDb.doc(`users/${ALICE_UID}/reminders/rem_emi_1`).get());
});

test("Salary Advances (Upad): owner CRUD & settlement succeed, invalid payloads & cross-user denied", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 8000);
  const updated = new Date(Date.now() - 1000);

  const validAdvance = {
    userId: ALICE_UID,
    salaryYearMonth: "2026-12",
    advanceDate: "2026-12-10",
    amount: 5000.0,
    paymentMode: "CASH",
    notes: "Mid-month salary advance",
    settledInSalaryDocId: "",
    createdAt: created,
    updatedAt: created,
  };

  await assertFails(unauthDb.doc(`users/${ALICE_UID}/salary_advances/adv_1`).set(validAdvance));
  await assertSucceeds(aliceDb.doc(`users/${ALICE_UID}/salary_advances/adv_1`).set(validAdvance));
  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/salary_advances/adv_1`).update({
      amount: 6500.0,
      notes: "Updated advance amount",
      updatedAt: updated,
    })
  );
  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/salary_advances/adv_1`).update({
      settledInSalaryDocId: "salary_2026-12",
      updatedAt: updated,
    })
  );

  // Reject zero/negative amount & bad month format
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/salary_advances/adv_zero`).set({ ...validAdvance, amount: 0 })
  );
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/salary_advances/adv_bad_ym`).set({ ...validAdvance, salaryYearMonth: "2026-12-01" })
  );
  // Cross-user denied
  await assertFails(bobDb.doc(`users/${ALICE_UID}/salary_advances/adv_1`).get());
  await assertFails(bobDb.doc(`users/${ALICE_UID}/salary_advances/adv_1`).delete());
  await assertSucceeds(aliceDb.doc(`users/${ALICE_UID}/salary_advances/adv_1`).delete());
});

test("Business / Side-Job Profiles & Ledger Entries: owner CRUD, bank-sync invariants & P&L actions succeed", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 8000);
  const updated = new Date(Date.now() - 1000);

  const validBiz = {
    userId: ALICE_UID,
    name: "Sound Business",
    profileType: "BUSINESS",
    category: "Sound & Events",
    defaultAccountId: "acc_1",
    active: true,
    notes: "DJ & Sound system rental",
    createdAt: created,
    updatedAt: created,
  };

  await assertFails(unauthDb.doc(`users/${ALICE_UID}/businesses/biz_sound`).set(validBiz));
  await assertSucceeds(aliceDb.doc(`users/${ALICE_UID}/businesses/biz_sound`).set(validBiz));
  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/businesses/biz_sound`).update({
      name: "Patel Sound & DJ",
      updatedAt: updated,
    })
  );

  const validIncomeEntry = {
    userId: ALICE_UID,
    businessId: "biz_sound",
    businessName: "Patel Sound & DJ",
    entryType: "INCOME",
    title: "Wedding Sound Booking",
    category: "Event Booking",
    amount: 25000.0,
    entryDate: "2026-12-01",
    paymentMethod: "UPI",
    linkedAccountId: "acc_1",
    syncedToBank: true,
    notes: "Full payment received",
    createdAt: created,
    updatedAt: created,
  };

  const validExpenseEntry = {
    ...validIncomeEntry,
    entryType: "EXPENSE",
    title: "Generator Rent & Diesel",
    category: "Generator / Rent",
    amount: 4500.0,
    paymentMethod: "CASH",
    linkedAccountId: "acc_cash",
    syncedToBank: true,
  };

  await assertSucceeds(aliceDb.doc(`users/${ALICE_UID}/business_entries/ent_1`).set(validIncomeEntry));
  await assertSucceeds(aliceDb.doc(`users/${ALICE_UID}/business_entries/ent_2`).set(validExpenseEntry));

  // Reject syncedToBank: true with empty linkedAccountId
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/business_entries/ent_bad_sync`).set({
      ...validIncomeEntry,
      linkedAccountId: "",
      syncedToBank: true,
    })
  );

  // Allow record-only entry when syncedToBank: false and linkedAccountId: ""
  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/business_entries/ent_record_only`).set({
      ...validIncomeEntry,
      linkedAccountId: "",
      syncedToBank: false,
    })
  );

  // Verify bank_balance_state accepts BUSINESS_INCOME_CREDIT & BUSINESS_EXPENSE_DEBIT
  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/bank_balance_state/current`).set({
      userId: ALICE_UID,
      totalBankBalance: 275000.0,
      totalExpenseDebits: 4500.0,
      totalSipDebits: 0.0,
      totalApprovedSalaryCredits: 0.0,
      totalOtherBankDeposits: 25000.0,
      lastActionType: "BUSINESS_INCOME_CREDIT",
      lastActionNote: "Sound Business: Wedding Sound Booking",
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/bank_balance_state/current`).update({
      totalBankBalance: 270500.0,
      totalExpenseDebits: 9000.0,
      lastActionType: "BUSINESS_EXPENSE_DEBIT",
      lastActionNote: "Sound Business expense: Generator",
      updatedAt: updated,
    })
  );

  // Cross-user denied
  await assertFails(bobDb.doc(`users/${ALICE_UID}/businesses/biz_sound`).get());
  await assertFails(bobDb.doc(`users/${ALICE_UID}/business_entries/ent_1`).get());
  await assertSucceeds(aliceDb.doc(`users/${ALICE_UID}/business_entries/ent_1`).delete());
});

test("Pre-Plan Fixed Expenses & Monthly Payments: owner CRUD succeeds, invalid payloads & cross-user denied", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 8000);
  const updated = new Date(Date.now() - 1000);

  const validPrePlan = {
    userId: ALICE_UID,
    title: "Home Loan EMI - SBI",
    category: "EMI_LOAN",
    plannedAmount: 18500.0,
    dueDayOfMonth: 5,
    recurringMonthly: true,
    startYearMonth: "2026-12",
    targetYearMonth: "",
    defaultAccountId: "acc_1",
    active: true,
    notes: "Auto-debit every 5th",
    createdAt: created,
    updatedAt: created,
  };

  const validPayment = {
    userId: ALICE_UID,
    prePlanItemId: "pp_emi_1",
    yearMonth: "2026-12",
    paid: true,
    actualAmount: 18500.0,
    paidDate: "2026-12-05",
    linkedExpenseId: "exp_emi_dec",
    linkedAccountId: "acc_1",
    notes: "Paid via HDFC Bank",
    createdAt: created,
    updatedAt: created,
  };

  // Unauthenticated denied
  await assertFails(unauthDb.collection(`users/${ALICE_UID}/preplan_expenses`).get());
  await assertFails(unauthDb.doc(`users/${ALICE_UID}/preplan_expenses/pp_emi_1`).set(validPrePlan));
  await assertFails(unauthDb.doc(`users/${ALICE_UID}/preplan_payments/2026-12_pp_emi_1`).set(validPayment));

  // Invalid payloads rejected (non-positive amount, invalid dueDay, one-time missing targetYearMonth)
  await assertFails(aliceDb.doc(`users/${ALICE_UID}/preplan_expenses/pp_bad1`).set({ ...validPrePlan, plannedAmount: 0 }));
  await assertFails(aliceDb.doc(`users/${ALICE_UID}/preplan_expenses/pp_bad2`).set({ ...validPrePlan, dueDayOfMonth: 35 }));
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/preplan_expenses/pp_bad3`).set({
      ...validPrePlan,
      recurringMonthly: false,
      targetYearMonth: "",
    })
  );
  await assertFails(aliceDb.doc(`users/${ALICE_UID}/preplan_payments/2026-12_bad`).set({ ...validPayment, actualAmount: -100 }));

  // Owner CRUD succeeds
  await assertSucceeds(aliceDb.doc(`users/${ALICE_UID}/preplan_expenses/pp_emi_1`).set(validPrePlan));
  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/preplan_expenses/pp_emi_1`).update({
      plannedAmount: 19000.0,
      notes: "Revised EMI",
      updatedAt: updated,
    })
  );
  await assertSucceeds(aliceDb.doc(`users/${ALICE_UID}/preplan_payments/2026-12_pp_emi_1`).set(validPayment));
  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/preplan_payments/2026-12_pp_emi_1`).update({
      actualAmount: 19000.0,
      updatedAt: updated,
    })
  );

  // Cross-user Bob denied
  await assertFails(bobDb.doc(`users/${ALICE_UID}/preplan_expenses/pp_emi_1`).get());
  await assertFails(bobDb.collection(`users/${ALICE_UID}/preplan_expenses`).get());
  await assertFails(bobDb.doc(`users/${ALICE_UID}/preplan_payments/2026-12_pp_emi_1`).get());
  await assertFails(bobDb.doc(`users/${ALICE_UID}/preplan_payments/2026-12_pp_emi_1`).delete());

  // Owner delete succeeds
  await assertSucceeds(aliceDb.doc(`users/${ALICE_UID}/preplan_payments/2026-12_pp_emi_1`).delete());
  await assertSucceeds(aliceDb.doc(`users/${ALICE_UID}/preplan_expenses/pp_emi_1`).delete());
});

test("Sound Business Orders & Order Expenses: owner CRUD succeeds, invalid payloads & cross-user denied", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 8000);
  const updated = new Date(Date.now() - 1000);

  const validOrder = {
    userId: ALICE_UID,
    businessId: "biz_sound",
    businessName: "Sound Business",
    orderTitle: "નવચંડી",
    clientName: "Rameshbhai",
    venue: "Village Temple",
    eventDate: "2026-10-23",
    status: "COMPLETED",
    totalAmount: 1500.0,
    receivedAmount: 1500.0,
    totalExpense: 300.0,
    paymentMethod: "CASH",
    syncedToBank: true,
    linkedAccountId: "acc_cash",
    syncedNetAmount: 1200.0,
    notes: "Full sound setup",
    createdAt: created,
    updatedAt: created,
  };

  const validOrderExpense = {
    userId: ALICE_UID,
    orderId: "ord_navchandi_1",
    businessId: "biz_sound",
    title: "ટેમ્પો ભાડું",
    category: "Transport / Tempo",
    amount: 300.0,
    expenseDate: "2026-10-23",
    notes: "Up & down tempo rent",
    createdAt: created,
    updatedAt: created,
  };

  // Unauthenticated denied
  await assertFails(unauthDb.collection(`users/${ALICE_UID}/sound_orders`).get());
  await assertFails(unauthDb.doc(`users/${ALICE_UID}/sound_orders/ord_navchandi_1`).set(validOrder));
  await assertFails(unauthDb.doc(`users/${ALICE_UID}/sound_order_expenses/oexp_1`).set(validOrderExpense));

  // Invalid payloads rejected
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/sound_orders/ord_bad_status`).set({ ...validOrder, status: "UNKNOWN" })
  );
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/sound_orders/ord_bad_sync`).set({ ...validOrder, syncedToBank: true, linkedAccountId: "" })
  );
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/sound_orders/ord_bad_date`).set({ ...validOrder, eventDate: "23-10-2026" })
  );
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/sound_order_expenses/oexp_zero`).set({ ...validOrderExpense, amount: 0 })
  );

  // Owner CRUD succeeds
  await assertSucceeds(aliceDb.doc(`users/${ALICE_UID}/sound_orders/ord_navchandi_1`).set(validOrder));
  await assertSucceeds(aliceDb.doc(`users/${ALICE_UID}/sound_order_expenses/oexp_1`).set(validOrderExpense));
  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/sound_orders/ord_navchandi_1`).update({
      totalExpense: 500.0,
      syncedNetAmount: 1000.0,
      updatedAt: updated,
    })
  );
  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/sound_order_expenses/oexp_1`).update({
      amount: 500.0,
      notes: "Updated tempo + toll",
      updatedAt: updated,
    })
  );

  // Cross-user Bob denied
  await assertFails(bobDb.doc(`users/${ALICE_UID}/sound_orders/ord_navchandi_1`).get());
  await assertFails(bobDb.collection(`users/${ALICE_UID}/sound_orders`).get());
  await assertFails(bobDb.doc(`users/${ALICE_UID}/sound_order_expenses/oexp_1`).get());
  await assertFails(bobDb.doc(`users/${ALICE_UID}/sound_order_expenses/oexp_1`).delete());

  // Owner delete succeeds
  await assertSucceeds(aliceDb.doc(`users/${ALICE_UID}/sound_order_expenses/oexp_1`).delete());
  await assertSucceeds(aliceDb.doc(`users/${ALICE_UID}/sound_orders/ord_navchandi_1`).delete());
});

test("Official Bill Profile & Order Invoice Fields: owner CRUD succeeds and oversized fields rejected", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 8000);
  const updated = new Date(Date.now() - 1000);

  const bizWithHeader = {
    userId: ALICE_UID,
    name: "Shree Patel Sound & DJ",
    profileType: "BUSINESS",
    category: "Sound & Events",
    defaultAccountId: "acc_1",
    active: true,
    notes: "All events sound service",
    ownerName: "Mekin Patel",
    phoneNumber: "+91 98765 43210",
    address: "Main Bazaar, Near Temple, Gujarat",
    upiId: "patelsound@upi",
    billTerms: "50% advance at booking. Remaining on event day.",
    createdAt: created,
    updatedAt: created,
  };

  await assertSucceeds(aliceDb.doc(`users/${ALICE_UID}/businesses/biz_bill_1`).set(bizWithHeader));
  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/businesses/biz_bill_1`).update({
      phoneNumber: "+91 99999 88888",
      address: "Station Road, Anand, Gujarat",
      updatedAt: updated,
    })
  );

  // Oversized phoneNumber (>30 chars) rejected
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/businesses/biz_bill_bad`).set({
      ...bizWithHeader,
      phoneNumber: "12345678901234567890123456789012345",
    })
  );

  const orderWithBill = {
    userId: ALICE_UID,
    businessId: "biz_bill_1",
    businessName: "Shree Patel Sound & DJ",
    orderTitle: "નવચંડી",
    clientName: "Rameshbhai Patel",
    clientPhone: "9876543210",
    serviceDetails: "2 Top + 2 Bass + 2 Wireless Mic + Mixer",
    invoiceNumber: "SB-261023-4821",
    venue: "Village Mandir Chowk",
    eventDate: "2026-10-23",
    status: "BOOKED",
    totalAmount: 1500.0,
    receivedAmount: 500.0,
    totalExpense: 0.0,
    paymentMethod: "UPI",
    syncedToBank: false,
    linkedAccountId: "",
    syncedNetAmount: 0.0,
    notes: "Morning 8 AM setup",
    createdAt: created,
    updatedAt: created,
  };

  await assertSucceeds(aliceDb.doc(`users/${ALICE_UID}/sound_orders/ord_bill_1`).set(orderWithBill));
  await assertFails(bobDb.doc(`users/${ALICE_UID}/sound_orders/ord_bill_1`).get());
  await assertSucceeds(aliceDb.doc(`users/${ALICE_UID}/sound_orders/ord_bill_1`).delete());
  await assertSucceeds(aliceDb.doc(`users/${ALICE_UID}/businesses/biz_bill_1`).delete());
});

test("Official Salary Slip Profile Fields on settings/attendance_salary: owner CRUD succeeds and oversized fields rejected", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 8000);
  const updated = new Date(Date.now() - 1000);

  const validSlipConfig = {
    userId: ALICE_UID,
    jobCompanyName: "Shree Patel Industries Pvt Ltd",
    salaryMode: "MONTHLY",
    monthlyBasicSalary: 32000.0,
    dailySalaryRate: 1230.0,
    workingDaysPerMonth: 26,
    dailyCalcMethod: "FIXED_WORKING_DAYS",
    halfDayWeight: 0.5,
    paidLeavePaid: true,
    weeklyOffPaid: true,
    publicHolidayPaid: true,
    standardDailyHours: 8.0,
    overtimeHourlyRate: 150.0,
    manualOtherDeductions: 200.0,
    manualDeductionsIncludeAttendance: false,
    weeklyOffDay: 7,
    autoAbsentEnabled: true,
    checkInReminderTime: "09:00",
    checkOutReminderTime: "18:00",
    employeeName: "Mekin Patel",
    employeeId: "EMP-104",
    designation: "Senior Technician",
    department: "Operations",
    companyAddress: "GIDC Phase 2, Anand, Gujarat",
    companyPhone: "+91 98765 00001",
    bankAccountNo: "XXXX-XXXX-4521",
    panNumber: "ABCDE1234F",
    uanNumber: "100123456789",
    paymentModeLabel: "Bank Transfer",
    slipNotes: "System-generated official salary slip.",
    createdAt: created,
    updatedAt: created,
  };

  await assertSucceeds(aliceDb.doc(`users/${ALICE_UID}/settings/attendance_salary`).set(validSlipConfig));
  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/settings/attendance_salary`).update({
      designation: "Lead Technician",
      companyPhone: "+91 99999 00002",
      updatedAt: updated,
    })
  );

  // Oversized companyPhone (>30 chars) rejected
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/settings/attendance_salary_bad`).set({
      ...validSlipConfig,
      companyPhone: "12345678901234567890123456789012345",
    })
  );

  // Cross-user Bob denied
  await assertFails(bobDb.doc(`users/${ALICE_UID}/settings/attendance_salary`).get());
  await assertSucceeds(aliceDb.doc(`users/${ALICE_UID}/settings/attendance_salary`).delete());
});

test("Salary Advance EMI Installments: owner CRUD, legacy compatibility, and invalid EMI rejection", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 8000);
  const updated = new Date(Date.now() - 1000);

  const validEmiDoc = {
    userId: ALICE_UID,
    salaryYearMonth: "2026-12",
    advanceDate: "2026-12-05",
    amount: 5000.0,
    paymentMode: "UPI",
    notes: "Advance EMI 1/3",
    settledInSalaryDocId: "",
    emiEnabled: true,
    emiGroupId: "grp_15k_demo",
    emiIndex: 1,
    emiTotalCount: 3,
    emiTotalAmount: 15000.0,
    emiStartMonth: "2026-12",
    createdAt: created,
    updatedAt: created,
  };

  // Valid EMI installment create
  await assertSucceeds(aliceDb.doc(`users/${ALICE_UID}/salary_advances/emi_1`).set(validEmiDoc));

  // Valid defer to next month (single-month shift)
  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/salary_advances/emi_1`).update({
      salaryYearMonth: "2027-01",
      notes: "Advance EMI 1/3 (Deferred)",
      updatedAt: updated,
    })
  );

  // Valid single-month settlement
  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/salary_advances/emi_1`).update({
      settledInSalaryDocId: "salary_2027-01",
      updatedAt: updated,
    })
  );

  // Reject emiIndex > emiTotalCount
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/salary_advances/emi_bad_idx`).set({
      ...validEmiDoc,
      emiIndex: 4,
      emiTotalCount: 3,
    })
  );

  // Reject emiTotalCount > 36
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/salary_advances/emi_bad_cnt`).set({
      ...validEmiDoc,
      emiTotalCount: 40,
    })
  );

  // Reject invalid emiStartMonth format
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/salary_advances/emi_bad_start`).set({
      ...validEmiDoc,
      emiStartMonth: "12-2026",
    })
  );

  // Cross-user Bob denied
  await assertFails(bobDb.doc(`users/${ALICE_UID}/salary_advances/emi_1`).get());
  await assertFails(bobDb.doc(`users/${ALICE_UID}/salary_advances/emi_1`).delete());

  // Clean up
  await assertSucceeds(aliceDb.doc(`users/${ALICE_UID}/salary_advances/emi_1`).delete());
});

test("Annual Budget Override Keys (YYYY-CY & YYYY-FY): owner CRUD succeeds and invalid keys rejected", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 6000);
  const updated = new Date(Date.now() - 1000);

  const cyBudget = {
    userId: ALICE_UID,
    yearMonth: "2026-CY",
    category: "OVERALL",
    limitAmount: 240000.0,
    createdAt: created,
    updatedAt: created,
  };
  const fyBudget = {
    userId: ALICE_UID,
    yearMonth: "2026-FY",
    category: "GROCERIES",
    limitAmount: 72000.0,
    createdAt: created,
    updatedAt: created,
  };

  await assertSucceeds(aliceDb.doc(`users/${ALICE_UID}/expense_budgets/2026-CY_OVERALL`).set(cyBudget));
  await assertSucceeds(aliceDb.doc(`users/${ALICE_UID}/expense_budgets/2026-FY_GROCERIES`).set(fyBudget));
  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/expense_budgets/2026-CY_OVERALL`).update({
      limitAmount: 260000.0,
      updatedAt: updated,
    })
  );

  // Invalid keys rejected
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/expense_budgets/2026-XX_OVERALL`).set({
      ...cyBudget,
      yearMonth: "2026-XX",
    })
  );
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/expense_budgets/2026-13_OVERALL`).set({
      ...cyBudget,
      yearMonth: "2026-13",
    })
  );

  // Cross-user Bob denied
  await assertFails(bobDb.doc(`users/${ALICE_UID}/expense_budgets/2026-CY_OVERALL`).get());
  await assertFails(bobDb.doc(`users/${ALICE_UID}/expense_budgets/2026-CY_OVERALL`).delete());

  // Clean up
  await assertSucceeds(aliceDb.doc(`users/${ALICE_UID}/expense_budgets/2026-CY_OVERALL`).delete());
  await assertSucceeds(aliceDb.doc(`users/${ALICE_UID}/expense_budgets/2026-FY_GROCERIES`).delete());
});






