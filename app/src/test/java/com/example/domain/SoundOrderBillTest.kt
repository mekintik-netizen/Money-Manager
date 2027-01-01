package com.example.domain

import com.example.data.model.BusinessProfile
import com.example.data.model.PaymentMethod
import com.example.data.model.SoundBillType
import com.example.data.model.SoundOrder
import com.example.data.model.SoundOrderStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SoundOrderBillTest {

    @Test
    fun amountToIndianWords_formatsZeroThousandsLakhsAndCrores() {
        assertEquals(
            "Rupees Zero Only",
            SoundOrderBillPdfGenerator.amountToIndianWords(0.0)
        )
        assertEquals(
            "Rupees One Thousand Only",
            SoundOrderBillPdfGenerator.amountToIndianWords(1000.0)
        )
        assertEquals(
            "Rupees One Thousand Five Hundred Only",
            SoundOrderBillPdfGenerator.amountToIndianWords(1500.0)
        )
        assertEquals(
            "Rupees One Lakh Twenty Five Thousand Only",
            SoundOrderBillPdfGenerator.amountToIndianWords(125000.0)
        )
        assertEquals(
            "Rupees One Crore Five Lakh Only",
            SoundOrderBillPdfGenerator.amountToIndianWords(10500000.0)
        )
    }

    @Test
    fun amountToGujaratiWords_andFormatters_matchIndianBillBookStyle() {
        assertEquals(
            "એક હજાર રૂપિયા માત્ર ।",
            SoundOrderBillPdfGenerator.amountToGujaratiWords(1000.0)
        )
        assertEquals(
            "એક હજાર પાંચસો રૂપિયા માત્ર ।",
            SoundOrderBillPdfGenerator.amountToGujaratiWords(1500.0)
        )
        assertEquals(
            "એક લાખ પચીસ હજાર રૂપિયા માત્ર ।",
            SoundOrderBillPdfGenerator.amountToGujaratiWords(125000.0)
        )
        assertEquals("1,000/-", SoundOrderBillPdfGenerator.formatBillRupees(1000.0))
        assertEquals("1,25,000/-", SoundOrderBillPdfGenerator.formatBillRupees(125000.0))
        assertEquals("05/12/2026", SoundOrderBillPdfGenerator.formatDisplayDate("2026-12-05"))
    }

    @Test
    fun buildBillData_forPendingOrder_setsPaymentPendingAndGujaratiWords() {
        val business = BusinessProfile(
            id = "biz_meldi",
            name = "Meldi Saund",
            ownerName = "Padhiyar Kishanbhai",
            phoneNumber = "7359823464",
            address = "Piplavalu Faliyu Nani Bhagod, At - Ralaj",
            upiId = "meldisaund@upi"
        )
        val order = SoundOrder(
            id = "ord_001",
            businessId = "biz_meldi",
            businessName = "Meldi Saund",
            orderTitle = "ખાત મુહૂર્ત પ્રસંગ માટે સાઉન્ડ સિસ્ટમ ભાડે",
            eventDate = "2026-12-05",
            clientName = "ગ્રામ પંચાયત, રાલજ",
            clientPhone = "9898011223",
            venue = "રાલજ",
            serviceDetails = "4 Top Speakers, 2 Bass & Mixer",
            invoiceNumber = "2026-128",
            totalAmount = 1000.0,
            receivedAmount = 0.0,
            totalExpense = 300.0, // internal expense must never leak into customer bill
            status = SoundOrderStatus.BOOKED.name,
            paymentMethod = PaymentMethod.CASH.name
        )

        val pendingBill = SoundOrderBillPdfGenerator.buildBillData(
            business = business,
            order = order,
            billType = SoundBillType.PAYMENT_BILL
        )
        assertEquals("Meldi Saund", pendingBill.businessName)
        assertEquals("Padhiyar Kishanbhai", pendingBill.ownerName)
        assertEquals("7359823464", pendingBill.businessPhone)
        assertEquals("2026-128", pendingBill.invoiceNumber)
        assertEquals(1000.0, pendingBill.balanceDue, 0.001)
        assertEquals("PAYMENT PENDING", pendingBill.statusStamp)
        assertEquals("પેમેન્ટ બાકી", pendingBill.paymentStatusGujarati)
        assertEquals("એક હજાર રૂપિયા માત્ર ।", pendingBill.amountInGujaratiWords)
        assertEquals("Rupees One Thousand Only", pendingBill.amountInWords)
        assertTrue(pendingBill.isPaymentPending)
        assertFalse(pendingBill.isPaymentDone)
    }

    @Test
    fun buildBillData_forCompletedPaidOrder_setsPaymentDoneAndUsesDefaultsWhenBlank() {
        val incompleteBusiness = BusinessProfile(
            id = "biz_2",
            name = "Meldi Saund"
        )
        assertFalse(incompleteBusiness.hasOfficialContactInfo)

        val order = SoundOrder(
            id = "abcdef123456",
            businessId = "biz_2",
            businessName = "Meldi Saund",
            orderTitle = "નવચંડી ઓર્ડર",
            eventDate = "2026-10-23",
            totalAmount = 1500.0,
            receivedAmount = 1500.0,
            totalExpense = 300.0,
            status = SoundOrderStatus.COMPLETED.name,
            paymentMethod = PaymentMethod.CASH.name
        )

        val bill = SoundOrderBillPdfGenerator.buildBillData(
            business = incompleteBusiness,
            order = order,
            billType = SoundBillType.PAYMENT_BILL
        )
        assertEquals("PAYMENT DONE", bill.statusStamp)
        assertEquals("પેમેન્ટ પૂર્ણ", bill.paymentStatusGujarati)
        assertEquals("એક હજાર પાંચસો રૂપિયા માત્ર ।", bill.amountInGujaratiWords)
        assertTrue(bill.isPaymentDone)
        assertFalse(bill.isPaymentPending)
        assertEquals(0.0, bill.balanceDue, 0.001)
        assertEquals("Valued Customer", bill.clientName)
        assertEquals("Rupees One Thousand Five Hundred Only", bill.amountInWords)
        assertEquals(BusinessProfile.DEFAULT_BILL_TERMS, bill.billTerms)
        assertTrue(bill.invoiceNumber.startsWith("SB-261023-"))
    }
}
