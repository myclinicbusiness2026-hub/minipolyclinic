package com.example.model

import java.util.UUID

/**
 * Single measurable parameter in a lab test (e.g., Hemoglobin, Fasting Blood Sugar, Urea)
 */
data class LabTestParameter(
  val name: String,
  val result: String = "",
  val unit: String = "",
  val referenceRange: String = "",
  val flag: String = "", // "Normal", "Low", "High", "Critical", or custom text
  val section: String = "" // e.g. "Routine Examination (Physical & Chemical)" or "Microscopic Examination (/HPF)"
) {
  val normalRange: String get() = referenceRange

  fun isCbcMainHeadline(): Boolean {
    val p = name.trim().lowercase()
    if (p.isBlank()) return false
    val isWbc = !p.contains("%") && !p.contains("#") && !p.contains("diff") && (
      p == "wbc" || p.startsWith("wbc ") || p.startsWith("wbc(") ||
        p.contains("total wbc") || p.contains("total white") ||
        p.contains("white blood cell") || p.contains("leukocyte")
      )
    val isHb = !p.contains("a1c") && !p.contains("mch") && (
      p == "hb" || p == "hgb" || p.startsWith("hb ") || p.startsWith("hb(") ||
        p.startsWith("hgb ") || p.startsWith("hgb(") ||
        p.contains("hemoglobin") || p.contains("haemoglobin")
      )
    val isPlt = !p.contains("mpv") && !p.contains("pdw") && !p.contains("pct") &&
      !p.contains("crit") && !p.contains("volume") && !p.contains("width") && !p.contains("ratio") && (
      p == "plt" || p.startsWith("plt ") || p.startsWith("plt(") ||
        p.contains("platelet count") || p == "platelets" || p.startsWith("platelets")
      )
    return isWbc || isHb || isPlt
  }
}

/**
 * Pre-configured or user-defined dynamic test template
 */
data class LabTestTemplate(
  val id: String = UUID.randomUUID().toString(),
  val name: String,
  val category: String = "Hematology", // Hematology, Biochemistry, Urine/Stool, Serology, Microbiology, Others
  val defaultPrice: Double = 0.0,
  val specimenType: String = "Blood", // Blood, Urine, Stool, Swab, Sputum, etc.
  val parameters: List<LabTestParameter> = emptyList(),
  val isAnalyzerSlipOnly: Boolean = false, // If true, analyzer prints direct slip or needs image attachment
  val updatedAt: Long = System.currentTimeMillis()
)

/**
 * An individual test item inside a patient's lab order
 */
data class LabOrderItem(
  val testId: String = UUID.randomUUID().toString(),
  val testName: String,
  val category: String = "General",
  val price: Double = 0.0,
  val specimenType: String = "Blood",
  val parameters: List<LabTestParameter> = emptyList(),
  val remarks: String = "",
  val attachedImageUri: String? = null,
  val isCompleted: Boolean = false,
  val preferSlipPrint: Boolean = false
) {
  val templateName: String get() = testName
  val slipImageUri: String get() = attachedImageUri ?: ""
  val isAnalyzerSlipOnly: Boolean get() = parameters.isEmpty() || (preferSlipPrint && !attachedImageUri.isNullOrBlank())

  fun isHematologyCbcPanel(): Boolean {
    val t = testName.lowercase()
    val c = category.lowercase()
    val s = specimenType.lowercase()
    if (t.contains("urine") || t.contains("stool")) return false
    return c.contains("hematology") || c.contains("haematology") ||
      t.contains("cbc") || t.contains("complete blood") ||
      t.contains("haemogram") || t.contains("hemogram") ||
      t.contains("cp") || t.contains("complete picture") ||
      s.contains("edta")
  }
}

enum class LabOrderStatus {
  ORDERED,           // Doctor ordered or cashier booked
  SAMPLE_COLLECTED,  // Specimen taken from patient
  COMPLETED,         // Results entered and verified
  CANCELLED          // Order cancelled
}

/**
 * Complete patient lab requisition and result record
 */
data class LabOrder(
  val id: String = UUID.randomUUID().toString(),
  val orderNumber: String, // e.g. "LAB-20261110-001"
  val patientId: String,
  val patientName: String,
  val patientHn: String = "",
  val patientPhone: String = "",
  val patientAddress: String = "",
  val patientAge: Int = 0,
  val patientGender: Gender = Gender.MALE,
  val doctorName: String = "",
  val orderDate: String, // YYYY-MM-DD
  val orderTime: String = "",
  val items: List<LabOrderItem> = emptyList(),
  val status: LabOrderStatus = LabOrderStatus.ORDERED,
  val totalAmount: Double = 0.0,
  val paidAmount: Double = 0.0,
  val paymentStatus: String = "Unpaid", // "Paid", "Partial", "Unpaid"
  val invoiceNumber: String = "",
  val technicianName: String = "",
  val completedAt: String = "",
  val notes: String = "",
  val pathologistName: String = "",
  val pathologistDegree: String = "",
  val pathologistSama: String = "",
  val pathologistTitle: String = "",
  val showDoctorSeal: Boolean = true,
  val showTechnicianSign: Boolean = false,
  val updatedAt: Long = System.currentTimeMillis()
) {
  val isPaid: Boolean get() = paidAmount >= totalAmount && totalAmount > 0.0 || paymentStatus.equals("Paid", ignoreCase = true)
  val isFullyPaid: Boolean get() = isPaid
  val balanceDue: Double get() = (totalAmount - paidAmount).coerceAtLeast(0.0)
  val formattedItemNames: String get() = items.joinToString(", ") { it.testName }
  val referringDoctorName: String get() = doctorName
  val performedBy: String get() = technicianName
}

/**
 * Dedicated Lab Cashier Voucher / Receipt (Completely separate from Clinic OPD invoices)
 */
data class LabInvoice(
  val id: String = UUID.randomUUID().toString(),
  val invoiceNumber: String, // e.g. "L-INV-1001"
  val orderId: String,
  val patientId: String,
  val patientName: String,
  val patientHn: String = "",
  val patientPhone: String = "",
  val patientAddress: String = "",
  val referringDoctorName: String = "",
  val items: List<LabOrderItem> = emptyList(),
  val totalAmount: Double = 0.0,
  val discount: Double = 0.0,
  val netTotal: Double = 0.0,
  val paidAmount: Double = 0.0,
  val changeAmount: Double = 0.0,
  val paymentMethod: PaymentMethod = PaymentMethod.CASH,
  val cashierName: String = "Cashier",
  val timestamp: String = ""
) {
  val subtotal: Double get() = totalAmount
  val date: String get() = timestamp
  val effectiveNetTotal: Double get() = if (netTotal > 0.0) netTotal else if (totalAmount > 0.0) (totalAmount - discount).coerceAtLeast(0.0) else paidAmount
}

fun LabInvoice.toClinicInvoice(): Invoice {
  val finalNet = if (this.netTotal > 0.0) this.netTotal else if (this.totalAmount > 0.0) (this.totalAmount - this.discount).coerceAtLeast(0.0) else this.paidAmount
  val finalPaid = if (this.paidAmount > 0.0) this.paidAmount else finalNet
  val finalChange = if (this.changeAmount > 0.0) this.changeAmount else (finalPaid - finalNet).coerceAtLeast(0.0)
  return Invoice(
    id = this.id,
    invoiceNumber = this.invoiceNumber,
    patientId = this.patientId,
    patientName = this.patientName,
    items = this.items.map {
      InvoiceItem(
        name = it.testName,
        quantity = 1,
        unitPrice = it.price,
        totalPrice = it.price,
        isProcedure = true,
        category = "Lab Investigation",
        servicePortion = it.price,
        pharmacyPortion = 0.0
      )
    },
    consultationFee = 0.0,
    serviceFee = 0.0,
    discount = this.discount,
    totalAmount = finalNet,
    paidAmount = finalPaid,
    changeAmount = finalChange,
    paymentMethod = this.paymentMethod,
    paymentStatus = if (finalPaid >= finalNet && finalNet > 0.0) "Paid" else if (finalPaid > 0.0) "Paid" else "Unpaid",
    timestamp = this.timestamp,
    cashierName = this.cashierName
  )
}
