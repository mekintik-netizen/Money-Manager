package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class AttendanceStatus(val displayName: String, val shortCode: String) {
    PRESENT("Present", "P"),
    ABSENT("Absent", "A"),
    HALF_DAY("Half Day", "HD"),
    PAID_LEAVE("Paid Leave", "PL"),
    UNPAID_LEAVE("Unpaid Leave", "UL"),
    WEEKLY_OFF("Weekly Off", "WO"),
    PUBLIC_HOLIDAY("Public Holiday", "PH");

    companion object {
        fun fromName(raw: String): AttendanceStatus =
            entries.firstOrNull { it.name == raw } ?: PRESENT
    }
}

enum class SalaryMode(val displayName: String) {
    MONTHLY("Monthly Salary"),
    DAILY("Daily Wage / Rate");

    companion object {
        fun fromName(raw: String): SalaryMode =
            entries.firstOrNull { it.name == raw } ?: MONTHLY
    }
}

enum class DailyCalcMethod(val displayName: String, val description: String) {
    FIXED_WORKING_DAYS("Fixed Working Days", "Basic Salary ÷ Configured Working Days (e.g. 26)"),
    CALENDAR_DAYS("Calendar Days", "Basic Salary ÷ Total Days in Month (28/30/31)"),
    ACTUAL_WORKING_DAYS("Actual Working Days", "Basic Salary ÷ (Month Days - Weekly Offs - Holidays)");

    companion object {
        fun fromName(raw: String): DailyCalcMethod =
            entries.firstOrNull { it.name == raw } ?: FIXED_WORKING_DAYS
    }
}

enum class AttendanceAuditAction(val displayName: String) {
    GPS_CHECK_IN("GPS Check-In"),
    GPS_CHECK_OUT("GPS Check-Out"),
    AUTO_ABSENT("Auto Absent"),
    MANUAL_MARK("Manual Mark"),
    MANUAL_CORRECTION("Manual Correction");

    companion object {
        fun fromName(raw: String): AttendanceAuditAction =
            entries.firstOrNull { it.name == raw } ?: MANUAL_MARK
    }
}

enum class AttendanceReportType(val title: String, val subtitle: String) {
    DAILY("Daily Attendance Report", "Day-by-day check-in/out, hours, GPS verification & notes"),
    MONTHLY("Monthly Attendance Report", "Complete monthly register, late/early log & attendance %"),
    YEARLY("Yearly Attendance Report", "Month-by-month annual attendance & working hours summary"),
    PRESENT_ABSENT("Present / Absent Summary", "Present, Absent, Half Day, Paid/Unpaid Leave & Off totals"),
    SALARY_DEDUCTION("Salary Deduction Report", "Basic salary, paid/unpaid days, deductions, overtime & final payable")
}

enum class AdvancePaymentMode(val displayName: String, val gujaratiLabel: String) {
    CASH("Cash", "રોકડ"),
    UPI("UPI", "યુપીઆઈ"),
    BANK_TRANSFER("Bank Transfer", "બેંક ટ્રાન્સફર"),
    OTHER("Other", "અન્ય");

    companion object {
        fun fromName(raw: String): AdvancePaymentMode =
            entries.firstOrNull { it.name == raw } ?: CASH
    }
}

@Keep
@IgnoreExtraProperties
data class SalaryAdvance(
    @DocumentId val id: String = "",
    val userId: String = "",
    val salaryYearMonth: String = "", // YYYY-MM (month whose salary this advance deducts from)
    val advanceDate: String = "",     // YYYY-MM-DD
    val amount: Double = 0.0,
    val paymentMode: String = AdvancePaymentMode.CASH.name,
    val notes: String = "",
    val settledInSalaryDocId: String = "", // "" until salary_YYYY-MM is approved
    val emiEnabled: Boolean = false,
    val emiGroupId: String = "",
    val emiIndex: Long = 1L,
    val emiTotalCount: Long = 1L,
    val emiTotalAmount: Double = 0.0,
    val emiStartMonth: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val paymentModeEnum: AdvancePaymentMode get() = AdvancePaymentMode.fromName(paymentMode)
    val isSettled: Boolean get() = settledInSalaryDocId.isNotBlank()
    val isEmiInstallment: Boolean get() = emiEnabled && emiGroupId.isNotBlank() && emiTotalCount > 1L
    val emiProgressLabel: String
        get() = if (isEmiInstallment) "EMI $emiIndex/$emiTotalCount" else "One-Time"
}

@Keep
@IgnoreExtraProperties
data class AttendanceRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val date: String = "", // YYYY-MM-DD (identical to Document ID)
    val status: String = AttendanceStatus.PRESENT.name,
    val checkInTime: String = "", // HH:mm
    val checkOutTime: String = "", // HH:mm
    val workingHours: Double = 0.0,
    val overtimeHours: Double = 0.0,
    val jobName: String = "",
    val notes: String = "",
    val locationLabel: String = "",
    val workplaceId: String = "",
    val gpsVerified: Boolean = false,
    val gpsLat: Double = 0.0,
    val gpsLng: Double = 0.0,
    val gpsAccuracyMeters: Double = 0.0,
    val lateArrival: Boolean = false,
    val earlyDeparture: Boolean = false,
    val autoMarked: Boolean = false,
    val manualCorrectionNote: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val statusEnum: AttendanceStatus get() = AttendanceStatus.fromName(status)
}

@Keep
@IgnoreExtraProperties
data class WorkplaceLocation(
    @DocumentId val id: String = "",
    val userId: String = "",
    val name: String = "",
    val address: String = "",
    val latitude: Double = 0.0,
    val longitude: Double = 0.0,
    val radiusMeters: Double = 100.0,
    val checkInStartTime: String = "09:00",
    val checkOutEndTime: String = "18:00",
    val graceMinutes: Long = 15L,
    val absentCutoffTime: String = "11:30",
    val geofenceEnabled: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class SalaryAttendanceConfig(
    @DocumentId val id: String = "attendance_salary",
    val userId: String = "",
    val jobCompanyName: String = "",
    val salaryMode: String = SalaryMode.MONTHLY.name,
    val monthlyBasicSalary: Double = 50000.0,
    val dailySalaryRate: Double = 2000.0,
    val workingDaysPerMonth: Long = 26L,
    val dailyCalcMethod: String = DailyCalcMethod.FIXED_WORKING_DAYS.name,
    val halfDayWeight: Double = 0.5,
    val paidLeavePaid: Boolean = true,
    val weeklyOffPaid: Boolean = true,
    val publicHolidayPaid: Boolean = true,
    val standardDailyHours: Double = 8.0,
    val overtimeHourlyRate: Double = 0.0,
    val manualOtherDeductions: Double = 0.0,
    val manualDeductionsIncludeAttendance: Boolean = false,
    val weeklyOffDay: Long = 7L, // 1=Mon..7=Sun
    val autoAbsentEnabled: Boolean = true,
    val checkInReminderTime: String = "09:00",
    val checkOutReminderTime: String = "18:00",
    val employeeName: String = "",
    val employeeId: String = "",
    val designation: String = "",
    val department: String = "",
    val companyAddress: String = "",
    val companyPhone: String = "",
    val bankAccountNo: String = "",
    val panNumber: String = "",
    val uanNumber: String = "",
    val paymentModeLabel: String = "Bank Transfer",
    val slipNotes: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val salaryModeEnum: SalaryMode get() = SalaryMode.fromName(salaryMode)
    val dailyCalcMethodEnum: DailyCalcMethod get() = DailyCalcMethod.fromName(dailyCalcMethod)
    val hasSlipProfileInfo: Boolean
        get() = jobCompanyName.isNotBlank() && employeeName.isNotBlank()
}

@Keep
@IgnoreExtraProperties
data class AttendanceAuditLog(
    @DocumentId val id: String = "",
    val userId: String = "",
    val date: String = "",
    val action: String = AttendanceAuditAction.MANUAL_MARK.name,
    val previousStatus: String = "",
    val newStatus: String = "",
    val details: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
) {
    val actionEnum: AttendanceAuditAction get() = AttendanceAuditAction.fromName(action)
}

data class AttendanceMonthlySummary(
    val yearMonth: String,
    val calendarDaysInMonth: Int,
    val totalWorkingDays: Int,
    val presentDays: Int,
    val absentDays: Int,
    val halfDays: Int,
    val paidLeaveDays: Int,
    val unpaidLeaveDays: Int,
    val weeklyOffDays: Int,
    val publicHolidayDays: Int,
    val lateArrivalCount: Int,
    val earlyDepartureCount: Int,
    val gpsVerifiedCount: Int,
    val totalWorkingHours: Double,
    val totalOvertimeHours: Double,
    val attendancePercent: Double
)

data class SalaryBreakdown(
    val yearMonth: String,
    val salaryMode: SalaryMode,
    val monthlyBasicSalary: Double,
    val effectiveDailyRate: Double,
    val totalPaidDays: Double,
    val totalUnpaidDays: Double,
    val absentDeduction: Double,
    val halfDayDeduction: Double,
    val unpaidLeaveDeduction: Double,
    val attendanceDeductionApplied: Double,
    val manualOtherDeductions: Double,
    val duplicateDeductionPrevented: Boolean,
    val overtimeHours: Double,
    val overtimeAmount: Double,
    val grossPayableBeforeAdvance: Double = 0.0,
    val totalSalaryAdvance: Double = 0.0,
    val advanceCount: Int = 0,
    val uncoveredAdvanceAmount: Double = 0.0,
    val remainingAdvanceBalanceAfterMonth: Double = 0.0,
    val hasEmiAdvanceInMonth: Boolean = false,
    val finalPayableSalary: Double
)

data class GpsTrackingStatus(
    val hasForegroundPermission: Boolean = false,
    val hasBackgroundPermission: Boolean = false,
    val gpsEnabled: Boolean = false,
    val activeGeofenceCount: Int = 0,
    val lastCheckTimeLabel: String = "Not checked yet",
    val lastKnownLat: Double? = null,
    val lastKnownLng: Double? = null,
    val lastKnownAccuracyMeters: Double? = null,
    val nearestWorkplaceName: String? = null,
    val nearestDistanceMeters: Double? = null,
    val withinWorkplaceRadius: Boolean = false,
    val statusDetail: String = "Grant location permission to verify workplace GPS"
)

data class AttendanceReminderAlert(
    val id: String,
    val title: String,
    val subtitle: String,
    val urgent: Boolean
)
