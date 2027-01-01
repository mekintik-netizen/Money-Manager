package com.example.domain

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.os.Bundle
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import com.example.R
import com.example.data.model.BusinessProfile
import com.example.data.model.SoundBillType
import com.example.data.model.SoundOrder
import com.example.data.model.SoundOrderStatus
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import kotlin.math.abs
import kotlin.math.roundToLong

data class SoundOrderBillData(
    val businessName: String,
    val ownerName: String,
    val businessPhone: String,
    val businessAddress: String,
    val businessUpiId: String,
    val billTerms: String,
    val invoiceNumber: String,
    val issueDate: String,
    val billType: SoundBillType,
    val statusStamp: String,
    val statusColorHex: String,
    val paymentStatusGujarati: String,
    val receiptTitleEnglish: String,
    val receiptTitleGujarati: String,
    val isPaymentPending: Boolean,
    val isPaymentDone: Boolean,
    val orderTitle: String,
    val serviceDetails: String,
    val eventDate: String,
    val venue: String,
    val clientName: String,
    val clientPhone: String,
    val paymentMethod: String,
    val totalAmount: Double,
    val receivedAmount: Double,
    val balanceDue: Double,
    val amountInWords: String,
    val amountInGujaratiWords: String,
    val customerNotes: String
)

object SoundOrderBillPdfGenerator {

    fun buildBillData(
        business: BusinessProfile?,
        order: SoundOrder,
        billType: SoundBillType
    ): SoundOrderBillData {
        val balanceDue = (order.totalAmount - order.receivedAmount).coerceAtLeast(0.0)
        val isCancelled = order.statusEnum == SoundOrderStatus.CANCELLED
        val isPaymentDone = !isCancelled && balanceDue <= 0.01 && order.totalAmount > 0.0
        val isPaymentPending = !isCancelled && !isPaymentDone
        val (stamp, stampColor) = resolveStatusStamp(order, billType, balanceDue)
        val statusGujarati = when {
            isCancelled -> "રદ કરેલ"
            isPaymentDone -> "પેમેન્ટ પૂર્ણ"
            else -> "પેમેન્ટ બાકી"
        }
        val (titleEn, titleGu) = when {
            isCancelled -> "CANCELLED ORDER RECEIPT" to "રદ કરેલ રસીદ"
            isPaymentPending && billType == SoundBillType.BOOKING_CONFIRMATION ->
                "BOOKING RECEIPT (PENDING)" to "બુકિંગ રસીદ • પેમેન્ટ બાકી"
            isPaymentPending ->
                "BILL RECEIPT (PENDING)" to "રસીદ / BILL RECEIPT"
            billType == SoundBillType.BOOKING_CONFIRMATION ->
                "BOOKING RECEIPT" to "બુકિંગ રસીદ / BOOKING RECEIPT"
            else ->
                "BILL RECEIPT" to "રસીદ / BILL RECEIPT"
        }
        val resolvedBizName = business?.name?.trim()?.ifBlank { order.businessName }
            ?: order.businessName.ifBlank { "Sound Business" }
        val resolvedTerms = business?.billTerms?.trim()
            ?.ifBlank { BusinessProfile.DEFAULT_BILL_TERMS }
            ?: BusinessProfile.DEFAULT_BILL_TERMS

        // Strictly customer-facing data only; internal business expenses & profit are NEVER included.
        return SoundOrderBillData(
            businessName = resolvedBizName,
            ownerName = business?.ownerName?.trim().orEmpty(),
            businessPhone = business?.phoneNumber?.trim().orEmpty(),
            businessAddress = business?.address?.trim().orEmpty(),
            businessUpiId = business?.upiId?.trim().orEmpty(),
            billTerms = resolvedTerms,
            invoiceNumber = order.resolvedInvoiceNumber(),
            issueDate = InrFormatter.todayIso(),
            billType = billType,
            statusStamp = stamp,
            statusColorHex = stampColor,
            paymentStatusGujarati = statusGujarati,
            receiptTitleEnglish = titleEn,
            receiptTitleGujarati = titleGu,
            isPaymentPending = isPaymentPending,
            isPaymentDone = isPaymentDone,
            orderTitle = order.orderTitle.trim(),
            serviceDetails = order.serviceDetails.trim(),
            eventDate = order.eventDate.trim(),
            venue = order.venue.trim(),
            clientName = order.clientName.trim().ifBlank { "Valued Customer" },
            clientPhone = order.clientPhone.trim(),
            paymentMethod = order.paymentMethodEnum.displayName,
            totalAmount = order.totalAmount,
            receivedAmount = order.receivedAmount,
            balanceDue = balanceDue,
            amountInWords = amountToIndianWords(order.totalAmount),
            amountInGujaratiWords = amountToGujaratiWords(order.totalAmount),
            customerNotes = order.notes.trim()
        )
    }

    fun resolveStatusStamp(
        order: SoundOrder,
        billType: SoundBillType,
        balanceDue: Double = order.pendingAmount
    ): Pair<String, String> = when {
        order.statusEnum == SoundOrderStatus.CANCELLED -> "CANCELLED" to "#64748B"
        balanceDue <= 0.01 && order.totalAmount > 0.0 -> "PAYMENT DONE" to "#15803D"
        else -> "PAYMENT PENDING" to "#D91E18"
    }

    fun formatDisplayDate(isoDate: String): String {
        val parts = isoDate.trim().split("-")
        return if (parts.size == 3 && parts[0].length == 4) {
            "${parts[2]}/${parts[1]}/${parts[0]}"
        } else {
            isoDate.ifBlank { InrFormatter.todayIso() }
        }
    }

    fun formatBillRupees(amount: Double): String {
        val safe = amount.coerceAtLeast(0.0)
        val whole = safe.toLong()
        val hasFraction = abs(safe - whole.toDouble()) >= 0.01
        val intPart = formatIndianDigits(whole)
        return if (hasFraction) {
            val decimals = String.format("%.2f", safe).substringAfter(".")
            "$intPart.$decimals/-"
        } else {
            "$intPart/-"
        }
    }

    private fun formatIndianDigits(value: Long): String {
        val digits = value.toString()
        if (digits.length <= 3) return digits
        val lastThree = digits.takeLast(3)
        val remaining = digits.dropLast(3)
        val grouped = remaining.reversed().chunked(2).joinToString(",").reversed()
        return "$grouped,$lastThree"
    }

    fun amountToIndianWords(amount: Double): String {
        val rupees = amount.coerceAtLeast(0.0).roundToLong()
        if (rupees == 0L) return "Rupees Zero Only"
        return "Rupees ${convertIndianNumber(rupees).trim()} Only"
    }

    fun amountToGujaratiWords(amount: Double): String {
        val rupees = amount.coerceAtLeast(0.0).roundToLong()
        if (rupees == 0L) return "શૂન્ય રૂપિયા માત્ર ।"
        return "${convertGujaratiNumber(rupees).trim()} રૂપિયા માત્ર ।"
    }

    private val ones = arrayOf(
        "", "One", "Two", "Three", "Four", "Five", "Six", "Seven", "Eight", "Nine",
        "Ten", "Eleven", "Twelve", "Thirteen", "Fourteen", "Fifteen", "Sixteen",
        "Seventeen", "Eighteen", "Nineteen"
    )
    private val tens = arrayOf(
        "", "", "Twenty", "Thirty", "Forty", "Fifty", "Sixty", "Seventy", "Eighty", "Ninety"
    )

    private fun twoDigitWords(n: Int): String {
        if (n == 0) return ""
        if (n < 20) return ones[n]
        val t = n / 10
        val u = n % 10
        return if (u == 0) tens[t] else "${tens[t]} ${ones[u]}"
    }

    private fun threeDigitWords(n: Int): String {
        val h = n / 100
        val rem = n % 100
        val parts = mutableListOf<String>()
        if (h > 0) parts.add("${ones[h]} Hundred")
        if (rem > 0) parts.add(twoDigitWords(rem))
        return parts.joinToString(" ")
    }

    private fun convertIndianNumber(n: Long): String {
        if (n == 0L) return "Zero"
        val parts = mutableListOf<String>()
        val crores = (n / 10_000_000L)
        val lakhs = ((n % 10_000_000L) / 100_000L).toInt()
        val thousands = ((n % 100_000L) / 1_000L).toInt()
        val remainder = (n % 1_000L).toInt()

        if (crores > 0) {
            parts.add("${if (crores >= 100) convertIndianNumber(crores) else twoDigitWords(crores.toInt())} Crore")
        }
        if (lakhs > 0) parts.add("${twoDigitWords(lakhs)} Lakh")
        if (thousands > 0) parts.add("${twoDigitWords(thousands)} Thousand")
        if (remainder > 0) parts.add(threeDigitWords(remainder))
        return parts.joinToString(" ")
    }

    private val gujarati0To99 = arrayOf(
        "", "એક", "બે", "ત્રણ", "ચાર", "પાંચ", "છ", "સાત", "આઠ", "નવ",
        "દસ", "અગિયાર", "બાર", "તેર", "ચૌદ", "પંદર", "સોળ", "સત્તર", "અઢાર", "ઓગણીસ",
        "વીસ", "એકવીસ", "બાવીસ", "તેવીસ", "ચોવીસ", "પચીસ", "છવ્વીસ", "સત્તાવીસ", "અઠ્ઠાવીસ", "ઓગણત્રીસ",
        "ત્રીસ", "એકત્રીસ", "બત્રીસ", "તેત્રીસ", "ચોત્રીસ", "પાંત્રીસ", "છત્રીસ", "સાડત્રીસ", "આડત્રીસ", "ઓગણચાલીસ",
        "ચાલીસ", "એકતાલીસ", "બેતાલીસ", "તેતાલીસ", "ચુંમાલીસ", "પિસ્તાલીસ", "છેતાલીસ", "સુડતાલીસ", "અડતાલીસ", "ઓગણપચાસ",
        "પચાસ", "એકાવન", "બાવન", "ત્રેપન", "ચોપન", "પંચાવન", "છપ્પન", "સત્તાવન", "અઠ્ઠાવન", "ઓગણસાઠ",
        "સાઠ", "એકસઠ", "બાસઠ", "ત્રેસઠ", "ચોસઠ", "પાંસઠ", "છાસઠ", "સડસઠ", "અડસઠ", "અગણોસિત્તેર",
        "સિત્તેર", "એકોતેર", "બોતેર", "તોતેર", "ચુમોતેર", "પંચોતેર", "છોતેર", "સિત્યોતેર", "ઇઠ્યોતેર", "ઓગણાએંસી",
        "એંસી", "એક્યાસી", "બ્યાસી", "ત્યાસી", "ચોર્યાસી", "પંચાસી", "છ્યાસી", "સત્યાસી", "અઠ્યાસી", "નેવ્યાસી",
        "નેવું", "એકાણું", "બાણું", "ત્રાણું", "ચોરાણું", "પંચાણું", "છન્નું", "સત્તાણું", "અઠ્ઠાણું", "નવ્વાણું"
    )

    private val gujaratiHundreds = arrayOf(
        "", "એકસો", "બસો", "ત્રણસો", "ચારસો", "પાંચસો", "છસો", "સાતસો", "આઠસો", "નવસો"
    )

    private fun gujaratiThreeDigits(n: Int): String {
        val h = n / 100
        val rem = n % 100
        val parts = mutableListOf<String>()
        if (h > 0) parts.add(gujaratiHundreds[h])
        if (rem > 0) parts.add(gujarati0To99[rem])
        return parts.joinToString(" ")
    }

    private fun convertGujaratiNumber(n: Long): String {
        if (n == 0L) return "શૂન્ય"
        val parts = mutableListOf<String>()
        val crores = n / 10_000_000L
        val lakhs = ((n % 10_000_000L) / 100_000L).toInt()
        val thousands = ((n % 100_000L) / 1_000L).toInt()
        val remainder = (n % 1_000L).toInt()

        if (crores > 0) {
            val croreWord = if (crores >= 100) convertGujaratiNumber(crores) else gujarati0To99[crores.toInt()]
            parts.add("$croreWord કરોડ")
        }
        if (lakhs > 0) parts.add("${gujarati0To99[lakhs]} લાખ")
        if (thousands > 0) parts.add("${gujarati0To99[thousands]} હજાર")
        if (remainder > 0) parts.add(gujaratiThreeDigits(remainder))
        return parts.joinToString(" ")
    }

    fun generateOfficialBillPdf(context: Context, bill: SoundOrderBillData): File {
        val billsDir = File(context.cacheDir, "reports").apply { mkdirs() }
        val safeInv = bill.invoiceNumber.lowercase().replace(Regex("[^a-z0-9]+"), "_")
        val prefix = when {
            bill.statusStamp == "CANCELLED" -> "cancelled_receipt"
            bill.isPaymentPending && bill.billType == SoundBillType.BOOKING_CONFIRMATION -> "booking_payment_pending"
            bill.isPaymentPending -> "payment_pending_receipt"
            bill.billType == SoundBillType.BOOKING_CONFIRMATION -> "booking_payment_done"
            else -> "payment_done_receipt"
        }
        val outFile = File(billsDir, "${prefix}_${safeInv}.pdf")

        // Landscape Indian Bill-Book Slip (A4 Landscape proportion: 842 x 560 pt)
        val pageWidth = 842
        val pageHeight = 560
        val pdf = PdfDocument()
        val page = pdf.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, 1).create())
        val canvas: Canvas = page.canvas

        // Core Colors matching authentic Gujarati Sound Bill Receipt style
        val navyDeep = Color.parseColor("#00132A")
        val navyMid = Color.parseColor("#0A2458")
        val navyFrame = Color.parseColor("#0D2A5C")
        val goldBright = Color.parseColor("#F7C928")
        val goldRich = Color.parseColor("#E6A817")
        val crimsonRed = Color.parseColor("#D91E18")
        val iceBlue = Color.parseColor("#DCEBFA")
        val textDark = Color.parseColor("#081938")
        val sigBlue = Color.parseColor("#0B3799")

        // White page background
        canvas.drawColor(Color.WHITE)

        val outerLeft = 10f
        val outerTop = 10f
        val outerRight = pageWidth - 10f
        val outerBottom = pageHeight - 10f
        val innerPad = 18f
        val contentLeft = outerLeft + innerPad
        val contentRight = outerRight - innerPad
        val contentWidth = contentRight - contentLeft

        // Clip entire card to rounded outer rectangle
        val outerRect = RectF(outerLeft, outerTop, outerRight, outerBottom)
        val clipPath = Path().apply { addRoundRect(outerRect, 12f, 12f, Path.Direction.CW) }
        canvas.save()
        canvas.clipPath(clipPath)

        // =====================================================================
        // 1. TOP ROYAL NAVY HEADER BANNER + SOUND EMBLEM + CRIMSON TITLE + GOLD CONTACT
        // =====================================================================
        val headerHeight = 132f
        val headerBottom = outerTop + headerHeight
        val headerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                outerLeft, outerTop, outerRight, headerBottom,
                intArrayOf(navyDeep, Color.parseColor("#041A3D"), navyDeep),
                floatArrayOf(0f, 0.55f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(outerLeft, outerTop, outerRight, headerBottom, headerPaint)

        // Left Artwork: Devotional + DJ Speakers + Mixer emblem (seamlessly blended with #00132A)
        val emblemRight = outerLeft + 236f
        val emblemBitmap: Bitmap? = runCatching {
            BitmapFactory.decodeResource(context.resources, R.drawable.bg_receipt_sound_emblem)
        }.getOrNull()
        if (emblemBitmap != null) {
            val src = Rect(0, 0, emblemBitmap.width, emblemBitmap.height)
            val dst = RectF(outerLeft + 4f, outerTop + 2f, emblemRight, headerBottom)
            canvas.drawBitmap(emblemBitmap, src, dst, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
            emblemBitmap.recycle()
        }

        // Right Contact Zone separator line
        val dividerX = outerRight - 252f
        canvas.drawLine(
            dividerX, outerTop + 14f, dividerX, headerBottom - 14f,
            Paint(Paint.ANTI_ALIAS_FLAG).apply { color = goldRich; strokeWidth = 1.6f }
        )

        // Center Title Zone: Big BOLD CRIMSON Title with crisp WHITE outline
        val centerLeft = emblemRight + 6f
        val centerRight = dividerX - 10f
        val centerMidX = (centerLeft + centerRight) / 2f
        val maxTitleWidth = centerRight - centerLeft - 8f
        val displayBizTitle = bill.businessName.uppercase()

        var titleSize = 44f
        val titleMeasurePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textSize = titleSize
        }
        while (titleSize > 22f && titleMeasurePaint.measureText(displayBizTitle) > maxTitleWidth) {
            titleSize -= 2f
            titleMeasurePaint.textSize = titleSize
        }

        val titleY = outerTop + 68f
        val titleStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            style = Paint.Style.STROKE
            strokeWidth = 6.5f
            strokeJoin = Paint.Join.ROUND
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textSize = titleSize
            textAlign = Paint.Align.CENTER
        }
        val titleFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = crimsonRed
            style = Paint.Style.FILL
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textSize = titleSize
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText(displayBizTitle, centerMidX, titleY, titleStrokePaint)
        canvas.drawText(displayBizTitle, centerMidX, titleY, titleFillPaint)

        // Tagline beneath Business Name
        val taglinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 15.5f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD_ITALIC)
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText("Sound System • Live Program • Stage Sound", centerMidX, titleY + 26f, taglinePaint)

        // Golden decorative curved swoosh beneath tagline
        val swooshPath = Path().apply {
            moveTo(centerMidX - 110f, headerBottom - 11f)
            quadTo(centerMidX, headerBottom - 26f, centerMidX + 110f, headerBottom - 11f)
            quadTo(centerMidX, headerBottom - 20f, centerMidX - 110f, headerBottom - 11f)
            close()
        }
        canvas.drawPath(
            swooshPath,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(
                    centerMidX - 110f, 0f, centerMidX + 110f, 0f,
                    intArrayOf(Color.TRANSPARENT, goldBright, Color.TRANSPARENT),
                    floatArrayOf(0f, 0.5f, 1f),
                    Shader.TileMode.CLAMP
                )
            }
        )

        // Right Contact Details in bright GOLD with crisp vector icons
        val contactIconX = dividerX + 20f
        val contactTextX = dividerX + 38f
        val contactMaxW = outerRight - contactTextX - 10f
        val goldTextBold = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = goldBright
            textSize = 12.5f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val goldPhoneBold = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = goldBright
            textSize = 16f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val goldIconPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = goldBright
            style = Paint.Style.FILL
        }

        // Address row
        val addrText = "Address : ${bill.businessAddress.ifBlank { "—" }}"
        val addrLines = wrapText(addrText, goldTextBold, contactMaxW, 2)
        drawLocationPinIcon(canvas, contactIconX, outerTop + 28f, goldIconPaint, navyDeep)
        var cRightY = outerTop + 29f
        addrLines.forEach { line ->
            canvas.drawText(line, contactTextX, cRightY, goldTextBold)
            cRightY += 16f
        }

        // Owner row
        val ownerY = maxOf(cRightY + 14f, outerTop + 74f)
        drawPersonIcon(canvas, contactIconX, ownerY - 5f, goldIconPaint)
        val ownerDisplay = bill.ownerName.ifBlank { bill.businessName }
        canvas.drawText(
            truncateText("Owner : $ownerDisplay", 30),
            contactTextX,
            ownerY,
            goldTextBold
        )

        // Phone row
        val phoneY = headerBottom - 20f
        drawPhoneIcon(canvas, contactIconX, phoneY - 6f, goldIconPaint)
        val phoneDisplay = "Mo. ${bill.businessPhone.ifBlank { "—" }}"
        canvas.drawText(truncateText(phoneDisplay, 22), contactTextX, phoneY, goldPhoneBold)

        // Full-width Gold Accent Ribbon directly under Navy Header
        val ribbonBottom = headerBottom + 6.5f
        canvas.drawRect(
            outerLeft, headerBottom, outerRight, ribbonBottom,
            Paint().apply {
                shader = LinearGradient(
                    outerLeft, headerBottom, outerRight, headerBottom,
                    intArrayOf(goldRich, goldBright, Color.parseColor("#FFE47A"), goldBright, goldRich),
                    null,
                    Shader.TileMode.CLAMP
                )
            }
        )

        // =====================================================================
        // 2. CENTERED PILL TITLE ("રસીદ / BILL RECEIPT") + RECEIPT NO & DATE
        // =====================================================================
        val pillCenterY = ribbonBottom + 24f
        val pillWidth = 310f
        val pillHeight = 36f
        val pillRect = RectF(
            pageWidth / 2f - pillWidth / 2f,
            pillCenterY - pillHeight / 2f,
            pageWidth / 2f + pillWidth / 2f,
            pillCenterY + pillHeight / 2f
        )

        // Flanking horizontal navy lines
        val rulePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = navyMid
            strokeWidth = 2f
        }
        canvas.drawLine(contentLeft + 6f, pillCenterY - 4f, pillRect.left - 10f, pillCenterY - 4f, rulePaint)
        canvas.drawLine(pillRect.right + 10f, pillCenterY - 4f, contentRight - 6f, pillCenterY - 4f, rulePaint)

        // Centered Dark Navy Pill
        canvas.drawRoundRect(
            pillRect, 14f, 14f,
            Paint(Paint.ANTI_ALIAS_FLAG).apply { color = navyMid }
        )
        val pillLabel = if (bill.billType == SoundBillType.BOOKING_CONFIRMATION) {
            "બુકિંગ રસીદ / BOOKING RECEIPT"
        } else {
            "રસીદ / BILL RECEIPT"
        }
        canvas.drawText(
            pillLabel,
            pillRect.centerX(),
            pillRect.centerY() + 7.5f,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                textSize = if (bill.billType == SoundBillType.BOOKING_CONFIRMATION) 17.5f else 21f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                textAlign = Paint.Align.CENTER
            }
        )

        // Receipt No (Left) & Date (Right)
        val metaRowY = pillRect.bottom + 8f
        val metaLabelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = textDark
            textSize = 15.5f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        canvas.drawText("રસીદ નં. :  ${bill.invoiceNumber}", contentLeft + 2f, metaRowY, metaLabelPaint)
        canvas.drawText(
            "તારીખ :  ${formatDisplayDate(bill.issueDate)}",
            contentRight - 2f,
            metaRowY,
            Paint(metaLabelPaint).apply { textAlign = Paint.Align.RIGHT }
        )

        // =====================================================================
        // 3. ICE-BLUE CUSTOMER BOX ("પ્રતિ, શ્રીમાન, ...")
        // =====================================================================
        val custTop = metaRowY + 12f
        val custHeight = 76f
        val custRect = RectF(contentLeft, custTop, contentRight, custTop + custHeight)
        val borderNavyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = navyMid
            style = Paint.Style.STROKE
            strokeWidth = 1.6f
        }
        canvas.drawRoundRect(custRect, 10f, 10f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = iceBlue })
        canvas.drawRoundRect(custRect, 10f, 10f, borderNavyPaint)

        val custTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = textDark
            textSize = 15f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        canvas.drawText("પ્રતિ,", contentLeft + 16f, custTop + 23f, custTextPaint)
        canvas.drawText("શ્રીમાન,", contentLeft + 16f, custTop + 44f, custTextPaint)

        val clientSummary = buildString {
            append(bill.clientName)
            if (bill.venue.isNotBlank()) append(", ${bill.venue}")
            if (bill.clientPhone.isNotBlank()) append("  (Mo. ${bill.clientPhone})")
        }
        canvas.drawText(
            truncateText(clientSummary, 76),
            contentLeft + 16f,
            custTop + 66f,
            custTextPaint
        )

        // =====================================================================
        // 4. 5-COLUMN INDIAN BILL TABLE + CONNECTED TOTAL ROW
        // =====================================================================
        val tableTop = custRect.bottom + 8f
        val tableHeaderH = 30f
        val tableBodyH = 68f
        val totalBarH = 44f

        val col1W = contentWidth * 0.08f // ક્રમ
        val col2W = contentWidth * 0.45f // વિગત
        val col3W = contentWidth * 0.17f // માત્રા / સમય
        val col4W = contentWidth * 0.15f // દર (₹)
        val col5W = contentWidth - col1W - col2W - col3W - col4W // રકમ (₹)

        val x1 = contentLeft
        val x2 = x1 + col1W
        val x3 = x2 + col2W
        val x4 = x3 + col3W
        val x5 = x4 + col4W
        val xEnd = contentRight

        // Rounded Navy Table Header
        val tableHeaderPath = Path().apply {
            addRoundRect(
                RectF(x1, tableTop, xEnd, tableTop + tableHeaderH),
                floatArrayOf(10f, 10f, 10f, 10f, 0f, 0f, 0f, 0f),
                Path.Direction.CW
            )
        }
        canvas.drawPath(tableHeaderPath, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = navyMid })

        val whiteDivider = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            strokeWidth = 1.2f
        }
        listOf(x2, x3, x4, x5).forEach { vx ->
            canvas.drawLine(vx, tableTop + 2f, vx, tableTop + tableHeaderH - 2f, whiteDivider)
        }

        val thPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 14.5f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        val thY = tableTop + 21f
        canvas.drawText("ક્રમ", x1 + col1W / 2f, thY, thPaint)
        canvas.drawText("વિગત", x2 + col2W / 2f, thY, thPaint)
        canvas.drawText("માત્રા / સમય", x3 + col3W / 2f, thY, thPaint)
        canvas.drawText("દર (₹)", x4 + col4W / 2f, thY, thPaint)
        canvas.drawText("રકમ (₹)", x5 + col5W / 2f, thY, thPaint)

        // White Body Row
        val bodyTop = tableTop + tableHeaderH
        val bodyBottom = bodyTop + tableBodyH
        canvas.drawRect(x1, bodyTop, xEnd, bodyBottom, Paint().apply { color = Color.WHITE })
        canvas.drawRect(x1, bodyTop, xEnd, bodyBottom, borderNavyPaint)
        listOf(x2, x3, x4, x5).forEach { vx ->
            canvas.drawLine(vx, bodyTop, vx, bodyBottom, borderNavyPaint)
        }

        val cellBoldCenter = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = textDark
            textSize = 15.5f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        val cellBoldLeft = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = textDark
            textSize = 14.5f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val cellSubLeft = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#33486B")
            textSize = 11.5f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
        }

        // Col 1: Sr No
        canvas.drawText("1", x1 + col1W / 2f, bodyTop + tableBodyH / 2f + 5f, cellBoldCenter)

        // Col 2: Particulars (Order Title + Setup Details + Business Name)
        val primaryDesc = "${bill.orderTitle} (${bill.businessName})"
        val descLines = wrapText(primaryDesc, cellBoldLeft, col2W - 18f, 2)
        var descY = bodyTop + 23f
        descLines.forEach { line ->
            canvas.drawText(line, x2 + 10f, descY, cellBoldLeft)
            descY += 18f
        }
        val subDetail = buildList {
            if (bill.serviceDetails.isNotBlank()) add(bill.serviceDetails)
            if (bill.customerNotes.isNotBlank()) add(bill.customerNotes)
        }.joinToString(" • ")
        if (subDetail.isNotBlank()) {
            canvas.drawText(
                truncateText(subDetail, 56),
                x2 + 10f,
                minOf(descY + 2f, bodyBottom - 8f),
                cellSubLeft
            )
        }

        // Col 3: Qty / Event Date
        canvas.drawText("1 કાર્યક્રમ", x3 + col3W / 2f, bodyTop + 31f, cellBoldCenter)
        canvas.drawText(
            formatDisplayDate(bill.eventDate),
            x3 + col3W / 2f,
            bodyTop + 50f,
            Paint(cellSubLeft).apply { textAlign = Paint.Align.CENTER }
        )

        // Col 4 & 5: Rate & Amount formatted like "1,000/-"
        val rupeeStr = formatBillRupees(bill.totalAmount)
        canvas.drawText(rupeeStr, x4 + col4W / 2f, bodyTop + tableBodyH / 2f + 5f, cellBoldCenter)
        canvas.drawText(rupeeStr, x5 + col5W / 2f, bodyTop + tableBodyH / 2f + 5f, cellBoldCenter)

        // Connected Rounded Bottom Total Row
        val totalTop = bodyBottom
        val totalBottom = totalTop + totalBarH
        val totalLabelX = x4 - 24f // gives generous width to "કુલ રકમ (₹)" and gold amount

        val wordsPath = Path().apply {
            addRoundRect(
                RectF(x1, totalTop, totalLabelX, totalBottom),
                floatArrayOf(0f, 0f, 0f, 0f, 0f, 0f, 10f, 10f),
                Path.Direction.CW
            )
        }
        canvas.drawPath(wordsPath, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = iceBlue })

        val totalRightPath = Path().apply {
            addRoundRect(
                RectF(totalLabelX, totalTop, xEnd, totalBottom),
                floatArrayOf(0f, 0f, 0f, 0f, 10f, 10f, 0f, 0f),
                Path.Direction.CW
            )
        }
        canvas.drawPath(totalRightPath, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = navyMid })

        // Outline for total row
        val fullTotalPath = Path().apply {
            addRoundRect(
                RectF(x1, totalTop, xEnd, totalBottom),
                floatArrayOf(0f, 0f, 0f, 0f, 10f, 10f, 10f, 10f),
                Path.Direction.CW
            )
        }
        canvas.drawPath(fullTotalPath, borderNavyPaint)
        canvas.drawLine(x5, totalTop + 3f, x5, totalBottom - 3f, whiteDivider)

        // Gujarati + English Amount in Words inside Ice Blue box
        val gujWordsPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = textDark
            textSize = 15.5f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val engWordsPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = textDark
            textSize = 12f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val wordsAvailW = totalLabelX - x1 - 24f
        val gujText = bill.amountInGujaratiWords
        val engText = "(${bill.amountInWords})"
        val combinedW = gujWordsPaint.measureText("$gujText  ") + engWordsPaint.measureText(engText)
        if (combinedW <= wordsAvailW) {
            val baseY = totalTop + 28f
            canvas.drawText(gujText, x1 + 14f, baseY, gujWordsPaint)
            val engStartX = x1 + 14f + gujWordsPaint.measureText("$gujText  ")
            canvas.drawText(engText, engStartX, baseY - 1f, engWordsPaint)
        } else {
            canvas.drawText(truncateText(gujText, 54), x1 + 14f, totalTop + 19f, gujWordsPaint.apply { textSize = 13.5f })
            canvas.drawText(truncateText(engText, 64), x1 + 14f, totalTop + 36f, engWordsPaint.apply { textSize = 11f })
        }

        // "કુલ રકમ (₹)" + Gold Total Amount
        canvas.drawText(
            "કુલ રકમ (₹)",
            (totalLabelX + x5) / 2f,
            totalTop + 28f,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                textSize = 16f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                textAlign = Paint.Align.CENTER
            }
        )
        canvas.drawText(
            rupeeStr,
            (x5 + xEnd) / 2f,
            totalTop + 29f,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = goldBright
                textSize = 20f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                textAlign = Paint.Align.CENTER
            }
        )

        // Optional compact Advance / Pending Breakdown Strip when partial advance was received
        var afterTableY = totalBottom + 8f
        val hasPartialAdvance = bill.receivedAmount > 0.01 && bill.balanceDue > 0.01
        if (hasPartialAdvance) {
            val stripH = 22f
            val stripRect = RectF(x1, afterTableY, xEnd, afterTableY + stripH)
            canvas.drawRoundRect(stripRect, 6f, 6f, Paint().apply { color = Color.parseColor("#FEF2F2") })
            canvas.drawRoundRect(
                stripRect, 6f, 6f,
                Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.parseColor("#FCA5A5")
                    style = Paint.Style.STROKE
                    strokeWidth = 1f
                }
            )
            canvas.drawText(
                "એડવાન્સ / મળેલ (Paid): ₹${formatBillRupees(bill.receivedAmount)}    •    બાકી રકમ (Pending Balance): ₹${formatBillRupees(bill.balanceDue)}    •    Mode: ${bill.paymentMethod}",
                stripRect.centerX(),
                stripRect.centerY() + 4.5f,
                Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = crimsonRed
                    textSize = 11.5f
                    typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                    textAlign = Paint.Align.CENTER
                }
            )
            afterTableY += stripH + 6f
        }

        // =====================================================================
        // 5. BOTTOM FOOTER: COURTESY CHECKLIST + TILTED STAMP + PROPRIETOR SIGNATURE
        // =====================================================================
        val footerTop = maxOf(afterTableY + 8f, outerBottom - 108f)

        // Left: 3 Checkmark Courtesy / Terms Lines
        val termLines = bill.billTerms
            .split("\n")
            .map { it.trim().removePrefix("✓").trim() }
            .filter { it.isNotBlank() }
            .take(3)
            .ifEmpty {
                listOf(
                    "આપની સેવા માટે આભાર...",
                    "આગામી કાર્યક્રમ માટે ફરી મળવાની આશા રાખીએ છીએ.",
                    "સાઉન્ડ બાબતે કોઈ પ્રશ્ન હોય તો સંપર્ક કરશો."
                )
            }
        val termTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = textDark
            textSize = 13f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val checkPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = navyMid
            style = Paint.Style.STROKE
            strokeWidth = 2.4f
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        var termY = footerTop + 18f
        termLines.forEach { line ->
            drawCheckmarkIcon(canvas, contentLeft + 6f, termY - 5f, checkPaint)
            canvas.drawText(truncateText(line, 44), contentLeft + 24f, termY, termTextPaint)
            termY += 24f
        }
        if (bill.businessUpiId.isNotBlank()) {
            canvas.drawText(
                "UPI ID : ${bill.businessUpiId}",
                contentLeft + 24f,
                minOf(termY, outerBottom - 10f),
                Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = navyMid
                    textSize = 11f
                    typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                }
            )
        }

        // Center: Authentic Tilted Rubber Stamp ("Payment Pending" with Clock OR "Payment Done" with Check)
        val stampColorInt = Color.parseColor(bill.statusColorHex)
        val stampCenterX = contentLeft + contentWidth * 0.61f
        val stampCenterY = footerTop + 42f
        val stampW = 228f
        val stampH = 56f
        val stampRect = RectF(
            stampCenterX - stampW / 2f,
            stampCenterY - stampH / 2f,
            stampCenterX + stampW / 2f,
            stampCenterY + stampH / 2f
        )

        canvas.save()
        canvas.rotate(-2.8f, stampCenterX, stampCenterY)
        canvas.drawRoundRect(
            stampRect, 12f, 12f,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(14, Color.red(stampColorInt), Color.green(stampColorInt), Color.blue(stampColorInt))
            }
        )
        canvas.drawRoundRect(
            stampRect, 12f, 12f,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = stampColorInt
                style = Paint.Style.STROKE
                strokeWidth = 2.4f
            }
        )

        // Stamp Icon on Left (Clock for Pending, Check-Circle for Done)
        val iconCx = stampRect.left + 28f
        val iconCy = stampRect.centerY()
        val stampIconStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = stampColorInt
            style = Paint.Style.STROKE
            strokeWidth = 2.6f
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        canvas.drawCircle(iconCx, iconCy, 15f, stampIconStroke)
        if (bill.isPaymentDone) {
            val okPath = Path().apply {
                moveTo(iconCx - 6.5f, iconCy + 0.5f)
                lineTo(iconCx - 1.5f, iconCy + 5.5f)
                lineTo(iconCx + 7.5f, iconCy - 5.5f)
            }
            canvas.drawPath(okPath, stampIconStroke)
        } else {
            // Clock hands
            canvas.drawLine(iconCx, iconCy, iconCx, iconCy - 8.5f, stampIconStroke)
            canvas.drawLine(iconCx, iconCy, iconCx + 6.5f, iconCy + 3.5f, stampIconStroke)
        }

        // Stamp Text ("Payment Pending" or "Payment Done") + Double Underline
        val stampTitleText = when {
            bill.statusStamp == "CANCELLED" -> "Cancelled"
            bill.isPaymentDone -> "Payment Done"
            else -> "Payment Pending"
        }
        val stampTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = stampColorInt
            textSize = 21.5f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.LEFT
        }
        val textStartX = stampRect.left + 52f
        val textBaselineY = stampRect.centerY() + 4f
        canvas.drawText(stampTitleText, textStartX, textBaselineY, stampTextPaint)

        // Authentic Double Underline beneath stamp text
        val underlinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = stampColorInt
            strokeWidth = 1.6f
        }
        val uEndX = stampRect.right - 14f
        canvas.drawLine(textStartX, textBaselineY + 8f, uEndX, textBaselineY + 8f, underlinePaint)
        canvas.drawLine(textStartX + 18f, textBaselineY + 13f, uEndX - 18f, textBaselineY + 13f, underlinePaint)
        canvas.restore()

        // Right: Stylized Signature + Proprietor Name
        val sigCenterX = contentRight - 82f
        val sigLineY = footerTop + 56f
        val sigLineHalfW = 72f

        // Crisp subtle handwritten signature stroke flourish above line
        val sigPath = Path().apply {
            moveTo(sigCenterX - 38f, sigLineY - 8f)
            cubicTo(sigCenterX - 24f, sigLineY - 42f, sigCenterX - 4f, sigLineY - 38f, sigCenterX - 14f, sigLineY - 14f)
            cubicTo(sigCenterX - 4f, sigLineY - 26f, sigCenterX + 12f, sigLineY - 28f, sigCenterX + 16f, sigLineY - 16f)
            cubicTo(sigCenterX + 24f, sigLineY - 24f, sigCenterX + 36f, sigLineY - 22f, sigCenterX + 44f, sigLineY - 16f)
            moveTo(sigCenterX - 42f, sigLineY - 4f)
            quadTo(sigCenterX + 2f, sigLineY - 15f, sigCenterX + 48f, sigLineY - 11f)
        }
        canvas.drawPath(
            sigPath,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = sigBlue
                style = Paint.Style.STROKE
                strokeWidth = 2.2f
                strokeCap = Paint.Cap.ROUND
                strokeJoin = Paint.Join.ROUND
            }
        )

        canvas.drawLine(
            sigCenterX - sigLineHalfW, sigLineY,
            sigCenterX + sigLineHalfW, sigLineY,
            Paint(Paint.ANTI_ALIAS_FLAG).apply { color = textDark; strokeWidth = 1.6f }
        )

        val propName = bill.ownerName.ifBlank { bill.businessName }
        val propPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = textDark
            textSize = 13.5f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText(truncateText(propName, 24), sigCenterX, sigLineY + 17f, propPaint)
        canvas.drawText("(Proprietor)", sigCenterX, sigLineY + 34f, propPaint)

        canvas.restore()

        // Outer Rounded Royal Navy Border Frame on top
        canvas.drawRoundRect(
            outerRect, 12f, 12f,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = navyFrame
                style = Paint.Style.STROKE
                strokeWidth = 3f
            }
        )

        pdf.finishPage(page)
        FileOutputStream(outFile).use { fos -> pdf.writeTo(fos) }
        pdf.close()
        return outFile
    }

    private fun drawLocationPinIcon(canvas: Canvas, cx: Float, cy: Float, fillPaint: Paint, holeColor: Int) {
        val pinPath = Path().apply {
            moveTo(cx, cy + 10f)
            cubicTo(cx - 8f, cy + 2f, cx - 8f, cy - 8f, cx, cy - 8f)
            cubicTo(cx + 8f, cy - 8f, cx + 8f, cy + 2f, cx, cy + 10f)
            close()
        }
        canvas.drawPath(pinPath, fillPaint)
        canvas.drawCircle(cx, cy - 2f, 2.8f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = holeColor })
    }

    private fun drawPersonIcon(canvas: Canvas, cx: Float, cy: Float, fillPaint: Paint) {
        canvas.drawCircle(cx, cy - 4.5f, 4f, fillPaint)
        val bodyRect = RectF(cx - 7.5f, cy + 0.5f, cx + 7.5f, cy + 11.5f)
        canvas.drawArc(bodyRect, 180f, 180f, true, fillPaint)
    }

    private fun drawPhoneIcon(canvas: Canvas, cx: Float, cy: Float, fillPaint: Paint) {
        val phonePath = Path().apply {
            moveTo(cx - 5f, cy - 7f)
            lineTo(cx - 1.5f, cy - 7f)
            lineTo(cx - 0.5f, cy - 3f)
            lineTo(cx - 3f, cy - 1.5f)
            quadTo(cx - 1f, cy + 2.5f, cx + 2.5f, cy + 4f)
            lineTo(cx + 4.5f, cy + 1.5f)
            lineTo(cx + 8f, cy + 3f)
            lineTo(cx + 7.5f, cy + 7.5f)
            quadTo(cx - 6f, cy + 7f, cx - 5f, cy - 7f)
            close()
        }
        canvas.drawPath(phonePath, fillPaint)
    }

    private fun drawCheckmarkIcon(canvas: Canvas, x: Float, y: Float, paint: Paint) {
        val p = Path().apply {
            moveTo(x, y)
            lineTo(x + 4f, y + 4.5f)
            lineTo(x + 11f, y - 4.5f)
        }
        canvas.drawPath(p, paint)
    }

    fun printOfficialBillPdf(context: Context, pdfFile: File, jobName: String) {
        val printManager = context.getSystemService(Context.PRINT_SERVICE) as? PrintManager
            ?: throw IllegalStateException("Android Print Service is unavailable on this device.")
        val adapter = PdfFilePrintAdapter(pdfFile = pdfFile, documentName = pdfFile.name)
        val attributes = PrintAttributes.Builder()
            .setMediaSize(PrintAttributes.MediaSize.ISO_A4.asLandscape())
            .setColorMode(PrintAttributes.COLOR_MODE_COLOR)
            .build()
        printManager.print(jobName, adapter, attributes)
    }

    fun shareOfficialBillPdf(context: Context, pdfFile: File, chooserTitle: String) {
        ReportExporter.shareFile(context, pdfFile, "application/pdf", chooserTitle)
    }

    private fun wrapText(text: String, paint: Paint, maxWidth: Float, maxLines: Int): List<String> {
        val words = text.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
        if (words.isEmpty()) return emptyList()
        val lines = mutableListOf<String>()
        var current = StringBuilder()
        for (word in words) {
            val candidate = if (current.isEmpty()) word else "$current $word"
            if (paint.measureText(candidate) <= maxWidth) {
                current = StringBuilder(candidate)
            } else {
                if (current.isNotEmpty()) {
                    lines.add(current.toString())
                    if (lines.size >= maxLines) break
                }
                current = StringBuilder(word)
            }
        }
        if (current.isNotEmpty() && lines.size < maxLines) {
            lines.add(current.toString())
        }
        return lines
    }

    private fun truncateText(text: String, maxChars: Int): String =
        if (text.length <= maxChars) text else text.take(maxChars - 1) + "…"
}

private class PdfFilePrintAdapter(
    private val pdfFile: File,
    private val documentName: String
) : PrintDocumentAdapter() {

    override fun onLayout(
        oldAttributes: PrintAttributes?,
        newAttributes: PrintAttributes,
        cancellationSignal: CancellationSignal?,
        callback: LayoutResultCallback,
        extras: Bundle?
    ) {
        if (cancellationSignal?.isCanceled == true) {
            callback.onLayoutCancelled()
            return
        }
        val info = PrintDocumentInfo.Builder(documentName)
            .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
            .setPageCount(1)
            .build()
        callback.onLayoutFinished(info, true)
    }

    override fun onWrite(
        pages: Array<out PageRange>,
        destination: ParcelFileDescriptor,
        cancellationSignal: CancellationSignal?,
        callback: WriteResultCallback
    ) {
        if (cancellationSignal?.isCanceled == true) {
            callback.onWriteCancelled()
            return
        }
        try {
            FileInputStream(pdfFile).use { input ->
                FileOutputStream(destination.fileDescriptor).use { output ->
                    input.copyTo(output)
                }
            }
            callback.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
        } catch (e: Exception) {
            callback.onWriteFailed(e.localizedMessage ?: "Unable to write PDF to printer.")
        }
    }
}
