package com.example.model

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import com.example.ui.screens.treatment.TreatmentCard
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

enum class QueueStatus(val displayName: String, val myanmarName: String = displayName) {
  WAITING("Waiting for Doctor", "စောင့်ဆိုင်းဆဲ"),
  IN_CONSULTATION("In Consultation", "ဆရာဝန်ပြသဆဲ"),
  AT_PHARMACY("Pharmacy Queue", "ဆေးထုတ်တန်းစီ"),
  AT_BILLING("Cashier Billing", "ငွေရှင်းကောင်တာ"),
  COMPLETED("Completed", "ပြီးစီး")
}

enum class Gender(val label: String) {
  MALE("ကျား (Male)"),
  FEMALE("မ (Female)"),
  OTHER("အခြား (Other)")
}

data class VitalSigns(
  val bloodPressure: String = "120/80 mmHg",
  val pulseRate: Int = 76,
  val temperatureCelsius: Double = 98.4,
  val oxygenSaturation: Int = 98,
  val weightKg: Double = 60.0,
  val rbs: Double? = null,
  val heightCm: Double = 165.0
) {
  val bmi: Double get() {
    val hM = heightCm / 100.0
    return if (hM > 0) Math.round((weightKg / (hM * hM)) * 10.0) / 10.0 else 0.0
  }
  val formattedTemperatureF: String get() {
    val f = if (temperatureCelsius > 50.0) temperatureCelsius else (temperatureCelsius * 9.0 / 5.0) + 32.0
    return String.format(Locale.getDefault(), "%.1f°F", f)
  }
  val temperatureFahrenheit: Double get() = if (temperatureCelsius > 50.0) temperatureCelsius else (temperatureCelsius * 9.0 / 5.0) + 32.0
}

/**
 * Shared clinical thresholds for highlighting abnormal vital signs in UI and A4 print/PDF.
 */
object VitalSignThresholds {
  fun parseBp(bpRaw: String): Pair<Int, Int>? {
    val m = Regex("""(\d{2,3})\s*/\s*(\d{2,3})""").find(bpRaw) ?: return null
    val sys = m.groupValues[1].toIntOrNull() ?: return null
    val dia = m.groupValues[2].toIntOrNull() ?: return null
    return sys to dia
  }

  fun isBpAbnormal(bpRaw: String): Boolean {
    val (sys, dia) = parseBp(bpRaw) ?: return false
    return sys >= 140 || sys < 90 || dia >= 90 || dia < 60
  }

  fun isPulseAbnormal(pulseRate: Int): Boolean = pulseRate > 0 && (pulseRate > 100 || pulseRate < 60)

  fun isTempAbnormal(tempFahrenheit: Double): Boolean = tempFahrenheit > 0.0 && (tempFahrenheit >= 99.5 || tempFahrenheit < 95.0)

  fun isSpo2Abnormal(spo2: Int): Boolean = spo2 in 1..94

  fun isRbsAbnormal(rbs: Double?): Boolean = rbs != null && rbs > 0.0 && (rbs >= 200.0 || rbs < 70.0)
}

data class Patient(
  val id: String = UUID.randomUUID().toString(),
  val tokenNumber: Int = 1,
  val hn: String = "HN-${SimpleDateFormat("yyyy", Locale.getDefault()).format(Date())}-${(1000..9999).random()}",
  val queueNumber: Int = tokenNumber,
  val name: String,
  val age: Int,
  val ageUnit: String = "Years",
  val gender: Gender = Gender.MALE,
  val phone: String = "",
  val address: String = "",
  val status: QueueStatus = QueueStatus.WAITING,
  val registrationTime: String = "",
  val vitals: VitalSigns = VitalSigns(),
  val knownAllergies: List<String> = emptyList(),
  val allergies: List<String> = knownAllergies,
  val chronicDiseases: List<String> = emptyList(),
  val notes: String = "",
  val followUpDueDate: String? = null,
  val isReminderSent: Boolean = false,
  val isFollowUp: Boolean = false,
  val followUpReason: String = "",
  val chiefComplaint: String = "",
  val bloodType: String = ""
) {
  val effectiveAllergies: List<String> get() = if (allergies.isNotEmpty()) allergies else knownAllergies
  val formattedAgeShort: String get() = when {
    ageUnit.equals("Months", ignoreCase = true) -> "${age}m"
    ageUnit.equals("Days", ignoreCase = true) -> "${age}d"
    else -> "${age}y"
  }
  val formattedAgeLong: String get() = when {
    ageUnit.equals("Months", ignoreCase = true) -> if (age == 1) "1 Month" else "$age Months"
    ageUnit.equals("Days", ignoreCase = true) -> if (age == 1) "1 Day" else "$age Days"
    else -> if (age == 1) "1 Year" else "$age Years"
  }
  val formattedAgeMyanmar: String get() = when {
    ageUnit.equals("Months", ignoreCase = true) -> "$age လ"
    ageUnit.equals("Days", ignoreCase = true) -> "$age ရက်"
    else -> "$age နှစ်"
  }
  val registrationDate: String get() {
    val trimmed = registrationTime.trim()
    if (trimmed.isEmpty()) return SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date())
    if (trimmed.length >= 10 && trimmed[4] == '-' && trimmed[7] == '-') {
      return trimmed.take(10)
    }
    if (trimmed.length >= 10 && trimmed[2] == '/' && trimmed[5] == '/') {
      val d = trimmed.substring(0, 2)
      val m = trimmed.substring(3, 5)
      val y = trimmed.substring(6, 10)
      return "$y-$m-$d"
    }
    return SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date())
  }
  val registeredAt: String get() = registrationTime
  val visitNumber: Int get() = tokenNumber
  val formattedRegistrationDisplay: String get() = if (registrationTime.length >= 16) registrationTime.take(16) else registrationTime
}

data class StockBatch(
  val batchNumber: String,
  val expiryDate: String, // YYYY-MM-DD
  val quantity: Double,
  val costPricePerUnit: Double,
  val supplierName: String? = null,
  val lastUpdated: Long = System.currentTimeMillis(),
  val sellingPricePerUnit: Double? = null
) {
  constructor(
    batchNumber: String,
    expiryDate: String,
    quantity: Int,
    costPricePerUnit: Double,
    supplierName: String? = null,
    lastUpdated: Long = System.currentTimeMillis(),
    sellingPricePerUnit: Double? = null
  ) : this(batchNumber, expiryDate, quantity.toDouble(), costPricePerUnit, supplierName, lastUpdated, sellingPricePerUnit)
}

data class Medicine(
  val id: String = UUID.randomUUID().toString(),
  val name: String,
  val genericName: String,
  val dosageForm: String, // Tablet, Capsule, Syrup, Injection, Cream, Inhaler, Consumable
  val category: String, // Antibiotics, Analgesic, Antacid, Cardiovascular, Antidiabetic, Respiratory, Consumable
  val unitType: String = "Strip",
  val batches: List<StockBatch> = emptyList(),
  val minStockThreshold: Int = 20,
  val profitMarginPercent: Double = 25.0,
  val isAllergyWarning: Boolean = false,
  val primarySupplier: String = "",
  val standardDosage: String = "",
  val medicineType: String = "", // "Oral", "Injection", "Topical", "Consumables"
  val customSellingPrice: Double? = null,
  val updatedAt: Long = System.currentTimeMillis()
) {
  val supplierName: String get() = primarySupplier
  val effectiveMedicineType: String get() {
    if (medicineType.isNotBlank()) return medicineType
    val n = name.lowercase()
    val df = dosageForm.lowercase()
    val u = unitType.lowercase()
    val c = category.lowercase()
    return when {
      n.contains("inj") || n.contains("iv") || n.contains("im") || n.contains("saline") || n.contains("dextrose") ||
      df.contains("inj") || df.contains("amp") || df.contains("vial") || df.contains("infusion") ||
      u.contains("amp") || u.contains("vial") || (u.contains("bottle") && (n.contains("drip") || n.contains("%") || n.contains("water") || n.contains("saline") || n.contains("dextrose"))) -> "Injection"

      n.contains("cannula") || n.contains("syringe") || n.contains("needle") || n.contains("set") || n.contains("gauze") ||
      n.contains("cotton") || n.contains("glove") || n.contains("suture") || n.contains("blade") || n.contains("micropore") ||
      df.contains("consumable") || c.contains("consumable") || u.contains("piece") || u.contains("set") -> "Consumables"

      // Treat drops as Topical unless clearly an oral/antipyretic/vitamin formulation (e.g., Renova Para drop 80mg/ml)
      n.contains("cream") || n.contains("ointment") || n.contains("gel") || n.contains("spray") || n.contains("lotion") ||
      df.contains("cream") || df.contains("ointment") ||
      ((n.contains("drop") || df.contains("drop")) &&
        !n.contains("oral") && !df.contains("oral") && !n.contains("para") && !n.contains("paracetamol") &&
        !n.contains("vitamin") && !n.contains("pediatric") && !n.contains("infant") && !n.contains("syrup") &&
        !c.contains("antipyretic") && !c.contains("analgesic") && !c.contains("vitamin") && !c.contains("oral")) -> "Topical"

      else -> "Oral"
    }
  }
  val totalStock: Double get() = maxOf(0.0, batches.sumOf { maxOf(0.0, it.quantity) })
  val totalStockInt: Int get() = totalStock.toInt()
  val totalStockDisplay: String get() = if (totalStock % 1.0 == 0.0) totalStock.toInt().toString() else String.format(Locale.US, "%.1f", totalStock)
  val isLowStock: Boolean get() = minStockThreshold > 0 && totalStock <= minStockThreshold
  val isOutOfStock: Boolean get() = totalStock <= 0.0
  val sortedBatches: List<StockBatch> get() = batches.filter { it.quantity > 0.0 }.sortedBy { it.expiryDate }
  val allBatches: List<StockBatch> get() = batches.sortedBy { it.expiryDate }
  val earliestExpiry: String get() = sortedBatches.firstOrNull()?.expiryDate ?: (batches.firstOrNull()?.expiryDate ?: "N/A")
  val activeBatch: StockBatch? get() = sortedBatches.firstOrNull() ?: batches.firstOrNull()
  val activeSupplierName: String get() = activeBatch?.supplierName?.takeIf { it.isNotBlank() } ?: primarySupplier
  val latestCostPrice: Double get() = sortedBatches.firstOrNull()?.costPricePerUnit ?: (batches.firstOrNull()?.costPricePerUnit ?: 0.0)
  val calculatedSellingPrice: Double get() {
    val activeBatchPrice = sortedBatches.firstOrNull()?.sellingPricePerUnit
    if (activeBatchPrice != null && activeBatchPrice > 0.0) return kotlin.math.round(activeBatchPrice)
    if (customSellingPrice != null && customSellingPrice > 0.0) return kotlin.math.round(customSellingPrice)
    val cost = latestCostPrice
    return kotlin.math.round(cost + (cost * (profitMarginPercent / 100.0)))
  }
  val currentSellingPrice: Double get() = calculatedSellingPrice
  val effectiveCostPrice: Double get() = latestCostPrice
  val sellingPrice: Double get() = calculatedSellingPrice
}

data class PrescribedDrug(
  val medicineId: String = "",
  val medicineName: String = "",
  val name: String = medicineName,
  val genericName: String = "",
  val dosage: String = "",
  val frequency: String = "",
  val duration: String = "",
  val quantity: Int = 1,
  val unitPrice: Double = 0.0,
  val instructions: String = "",
  val isExternal: Boolean = false,
  val isCst: Boolean = false,
  val isStopped: Boolean = false
) {
  val effectiveName: String get() = if (name.isNotBlank()) name else medicineName
  val isStoppedEffective: Boolean get() = isStopped || medicineId.startsWith("STOP-") || medicineId == "EXT-STOP" || duration.equals("STOP", ignoreCase = true)
  val isCstEffective: Boolean get() = !isStoppedEffective && (isCst || medicineId.startsWith("CST-") || medicineId == "EXT-CST" || name.startsWith("CST") || name.contains("သောက်နေကြဆေး") || instructions.contains("သောက်လက်စ"))
  val fullDisplayName: String get() {
    val trade = effectiveName.trim()
    val generic = genericName.trim()
    return if (generic.isNotBlank() && !trade.contains(generic, ignoreCase = true)) {
      "$trade ($generic)"
    } else {
      trade
    }
  }
  val totalPrice: Double get() = if (isCst || isStopped) 0.0 else (quantity * unitPrice)

  fun toReferralSummaryLine(): String {
    val disp = if (dosage.isNotBlank() && !effectiveName.contains(dosage, ignoreCase = true)) "$effectiveName $dosage" else effectiveName
    return when {
      isStoppedEffective -> "• [STOP - ဆေးရပ်ရန်] $disp"
      isCstEffective -> "• [CST - ဆက်သောက်] $disp - $frequency"
      else -> "• $effectiveName $dosage - $frequency ($duration)".replace("  ", " ").trim()
    }
  }

  constructor(
    medicineId: String,
    medicineName: String,
    dosage: String,
    frequency: String,
    duration: String,
    quantity: Int,
    unitPrice: Double,
    instructions: String,
    isExternal: Boolean = false,
    isCst: Boolean = false,
    isStopped: Boolean = false
  ) : this(
    medicineId = medicineId,
    medicineName = medicineName,
    name = medicineName,
    genericName = "",
    dosage = dosage,
    frequency = frequency,
    duration = duration,
    quantity = quantity,
    unitPrice = unitPrice,
    instructions = instructions,
    isExternal = isExternal,
    isCst = isCst,
    isStopped = isStopped
  )
}

data class ProcedureConsumable(
  val id: String = UUID.randomUUID().toString(),
  val name: String,
  val quantity: Int = 1,
  val unitType: String = "Item",
  val unitPrice: Double = 0.0,
  val medicineId: String? = null
) {
  val totalPrice: Double get() = quantity * unitPrice
}

data class ProcedureItem(
  val id: String = UUID.randomUUID().toString(),
  val code: String = id,
  val name: String,
  val myanmarName: String = name,
  val category: String = "Minor Surgery",
  val price: Double = 0.0,
  val standardFee: Double = price,
  val consumableCost: Double = 0.0,
  val notes: String = "",
  val dateTime: String = "",
  val isCustom: Boolean = false,
  val consumableItems: List<ProcedureConsumable> = emptyList(),
  val description: String = ""
) {
  val totalProcedureFee: Double get() = standardFee + consumableItems.sumOf { it.totalPrice } + consumableCost
  val consumables: List<String> get() = consumableItems.map { it.name }
}

data class DrawPoint(val x: Float, val y: Float) {
  val asOffset: Offset get() = Offset(x, y)
}

data class DrawStroke(
  val points: List<DrawPoint> = emptyList(),
  val colorHex: Long = 0xFF000000,
  val strokeWidth: Float = 4.0f
) {
  val color: Color get() = Color(colorHex)
  val offsets: List<Offset> get() = points.map { Offset(it.x, it.y) }
}

data class DrawingPage(
  val pageIndex: Int = 0,
  val strokes: MutableList<DrawStroke> = mutableListOf(),
  val template: AnatomyGuideTemplate = AnatomyGuideTemplate.BLANK,
  val notes: String = "",
  var baseWidth: Float = 800f,
  var baseHeight: Float = 1131f
)

data class MedicalLeaveCertificate(
  val id: String = UUID.randomUUID().toString(),
  val patientId: String = "",
  val patientName: String,
  val leaveDays: Int = 3,
  val startDate: String,
  val endDate: String,
  val diagnosis: String,
  val doctorName: String = "Dr. Nyan Kaung Sett M.B.,B.S(MDY)",
  val samaNumber: String = "ဆမ-၂၄၅၈၉",
  val dutyStatus: String = "Unfit for duty",
  val patientAge: Int = 30,
  val patientGender: String = "Male",
  val patientHn: String = "",
  val remarks: String = "",
  val issueDate: String = startDate,
  val certificateNo: String = "MC-${id.take(6).uppercase()}",
  val fitnessStatus: String = dutyStatus
)

typealias MedicalLeaveRecord = MedicalLeaveCertificate

data class ReferralRecord(
  val id: String = UUID.randomUUID().toString(),
  val referralNo: String = "REF-${id.take(6).uppercase()}",
  val patientId: String = "",
  val patientName: String,
  val referralTo: String,
  val specialty: String = "General Medicine / Specialist",
  val hospitalOrClinic: String = "Mandalay General Hospital (MGH)",
  val clinicalSummary: String,
  val reasonForReferral: String,
  val doctorName: String,
  val doctorSama: String = "ဆမ-၂၄၅၈၉",
  val patientAge: Int = 30,
  val patientGender: String = "Male",
  val patientHn: String = "",
  val referralDate: String = "",
  val urgencyLevel: String = "Routine",
  val provisionalDiagnosis: String = "",
  val currentMedicationsGiven: String = "",
  val specialInstructions: String = ""
)

data class ConsultationRecord(
  val id: String = UUID.randomUUID().toString(),
  val patientId: String,
  val patientHn: String = "",
  val patientName: String,
  val patientAddress: String = "",
  val clinicName: String = "Shwe Khit Clinic",
  val doctorName: String = "Dr. Nyan Kaung Sett M.B.,B.S(MDY)",
  val doctorDegree: String = "M.B.,B.S(MDY)",
  val doctorSama: String = "ဆမ-၂၄၅၈၉",
  val subjective: String = "",
  val objective: String = "",
  val assessment: String = "",
  val plan: String = "",
  val diagnosisList: List<String> = emptyList(),
  val prescriptions: List<PrescribedDrug> = emptyList(),
  val selectedProcedures: List<ProcedureItem> = emptyList(),
  val suggestedInvestigations: List<String> = emptyList(),
  val consultationFee: Double = 8000.0,
  val drawingPages: List<DrawingPage> = emptyList(),
  val canvasNotes: String = "",
  val followUpAppointment: String = "",
  val followUpDueDate: String? = null,
  val nextVaccineSchedule: String = "",
  val patientInstructions: String = "",
  val medicalLeave: MedicalLeaveCertificate? = null,
  val referralRecord: ReferralRecord? = null,
  val attachments: List<MedicalAttachment> = emptyList(),
  val vitals: VitalSigns = VitalSigns(),
  val treatmentOrderDetails: List<String> = emptyList(),
  val draftTreatmentCards: List<com.example.ui.screens.treatment.TreatmentCard> = emptyList(),
  val timestamp: String = "",
  val updatedAt: Long = 0L
) {
  fun buildReferralClinicalSummary(): String = buildString {
    if (subjective.isNotBlank()) append("History & Presentation:\n${subjective.replace("[BR]", "\n")}\n")
    if (objective.isNotBlank()) append("Clinical Examination: $objective\n")
    if (assessment.isNotBlank()) append("Assessment: $assessment")
  }.trim().ifBlank { assessment }

  fun buildReferralMedicationsSummary(): String = buildList {
    prescriptions.forEach { add(it.toReferralSummaryLine()) }
    treatmentOrderDetails.forEach { line ->
      add(if (line.startsWith("•")) line else "• $line")
    }
    selectedProcedures.filter { it.name.isNotBlank() }.forEach { proc ->
      val notePart = if (proc.notes.isNotBlank()) " — ${proc.notes}" else ""
      add("• Procedure: ${proc.name}$notePart")
    }
  }.joinToString("\n")
}

data class InvoiceItem(
  val name: String,
  val quantity: Int,
  val unitPrice: Double,
  val totalPrice: Double,
  val isProcedure: Boolean = false,
  val category: String = if (isProcedure) "Procedure" else "Pharmacy",
  val isAddOn: Boolean = false,
  val medicineId: String = "",
  val servicePortion: Double = 0.0,
  val pharmacyPortion: Double = 0.0
) {
  val description: String get() = name
  val total: Double get() = totalPrice

  private val isDocumentationFeeItem: Boolean
    get() = name.contains("Documentation Fee", ignoreCase = true) ||
      name.contains("Document Fee", ignoreCase = true) ||
      name.contains("Medical Certificate", ignoreCase = true)

  val hasExplicitRevenueSplit: Boolean
    get() = servicePortion > 0.0 || pharmacyPortion > 0.0

  /** Net doctor/service share of this line item (excludes medication/consumable costs when split). */
  val effectiveServiceAmount: Double
    get() = when {
      hasExplicitRevenueSplit -> servicePortion
      isDocumentationFeeItem -> totalPrice
      isProcedure -> totalPrice
      else -> 0.0
    }

  /** Net pharmacy/medication/consumables share of this line item. */
  val effectivePharmacyAmount: Double
    get() = when {
      hasExplicitRevenueSplit -> pharmacyPortion
      isDocumentationFeeItem -> 0.0
      !isProcedure -> totalPrice
      else -> 0.0
    }
}

data class DoctorServiceRevenueSplit(
  val netConsultation: Double,
  val consultationDiscount: Double,
  val netService: Double,
  val serviceDiscount: Double,
  val pharmacyCost: Double,
  val pharmacyProfit: Double,
  val netPharmacy: Double,
  val pharmacyDiscount: Double,
  val totalDiscount: Double,
  val totalNetIncome: Double
) {
  val netDoctorService: Double get() = netConsultation + netService
  val doctorServiceDiscount: Double get() = consultationDiscount + serviceDiscount
}

data class InvoicePharmacyAuditLine(
  val invoiceId: String,
  val receiptNumber: String,
  val patientName: String,
  val dateString: String,
  val grossPharmacy: Double,
  val netPharmacy: Double,
  val pharmacyCost: Double,
  val pharmacyProfit: Double,
  val pharmacyDiscount: Double,
  val overallDiscountShare: Double,
  val billedItemLines: List<String> = emptyList(),
  val costBreakdownLines: List<String> = emptyList(),
  val diagnosticNote: String? = null
)

object ClinicFinancialCalculator {
  internal fun findMedicineByNameOrId(
    medicineId: String?,
    rawName: String,
    medById: Map<String, Medicine>,
    medicines: List<Medicine>
  ): Medicine? {
    if (!medicineId.isNullOrBlank()) {
      medById[medicineId]?.let { return it }
    }
    val trimmed = rawName.trim()
    if (trimmed.isBlank()) return null
    val base = trimmed.split(" x ").firstOrNull()?.split("(")?.firstOrNull()?.trim() ?: trimmed
    val noRouteBase = base
      .replace(Regex("(?i)^(inj\\.?|tab\\.?|cap\\.?|syr\\.?|iv\\s*push|iv\\s*infusion|iv\\s*drip|iv|im|sc|neb)\\s*"), "")
      .trim()
    return medicines.firstOrNull { med ->
      med.name.equals(trimmed, ignoreCase = true) ||
        med.name.equals(base, ignoreCase = true) ||
        (noRouteBase.isNotBlank() && med.name.equals(noRouteBase, ignoreCase = true)) ||
        (base.length >= 4 && med.name.trim().length >= 4 && (base.contains(med.name, ignoreCase = true) || med.name.contains(base, ignoreCase = true)))
    }
  }

  private fun findMedicineForItem(
    item: InvoiceItem,
    medById: Map<String, Medicine>,
    medicines: List<Medicine>
  ): Medicine? = findMedicineByNameOrId(item.medicineId, item.name, medById, medicines)

  /**
   * Computes Option B Procedure consumable (retailSellingValue, batchCost) across priced [ProcedureConsumable] items,
   * unpriced/comma-separated consumables matching store [Medicine] items, and legacy [ProcedureItem.consumableCost].
   */
  fun resolveProcedureConsumablesRetailAndCost(
    proc: ProcedureItem,
    medById: Map<String, Medicine>,
    medicines: List<Medicine>
  ): Pair<Double, Double> {
    val consList = if (proc.consumableItems.isNotEmpty()) {
      proc.consumableItems
    } else if (proc.consumables.isNotEmpty()) {
      proc.consumables.map { ProcedureConsumable(name = it, quantity = 1) }
    } else emptyList()

    var retailSum = proc.consumableCost.coerceAtLeast(0.0)
    var costSum = if (proc.consumableCost > 0.0) proc.consumableCost / 1.25 else 0.0

    consList.forEach { c ->
      val qty = c.quantity.coerceAtLeast(1)
      val med = findMedicineByNameOrId(c.medicineId, c.name, medById, medicines)
      val unitRetail = when {
        c.unitPrice > 0.0 -> c.unitPrice
        med != null && med.currentSellingPrice > 0.0 -> med.currentSellingPrice
        med != null && med.latestCostPrice > 0.0 -> {
          val margin = med.profitMarginPercent.takeIf { it > 0.0 } ?: 25.0
          med.latestCostPrice * (1.0 + margin / 100.0)
        }
        else -> 0.0
      }
      val unitCost = when {
        med != null -> resolveUnitCost(med, unitRetail)
        unitRetail > 0.0 -> unitRetail / 1.25
        else -> 0.0
      }
      retailSum += qty * unitRetail
      costSum += qty * unitCost
    }
    return retailSum to costSum
  }

  private fun resolveUnitCost(med: Medicine, matchingItemUnitPrice: Double = 0.0): Double {
    val batchesWithCost = med.allBatches.filter { it.costPricePerUnit > 0.0 }
    if (matchingItemUnitPrice > 0.0 && batchesWithCost.isNotEmpty()) {
      // Match historical batch whose sellingPricePerUnit equals the invoice item's unitPrice (even if batch Qty is now 0)
      batchesWithCost.firstOrNull { b ->
        b.sellingPricePerUnit != null && b.sellingPricePerUnit > 0.0 &&
          kotlin.math.abs(b.sellingPricePerUnit - matchingItemUnitPrice) <= 2.0
      }?.let { return it.costPricePerUnit }

      // Guard against batch cost inflation when cheaper historical batch is depleted
      val expectedCost = if (med.profitMarginPercent > 0.0) {
        matchingItemUnitPrice / (1.0 + (med.profitMarginPercent / 100.0))
      } else matchingItemUnitPrice
      batchesWithCost
        .filter { it.costPricePerUnit <= matchingItemUnitPrice }
        .minByOrNull { kotlin.math.abs(it.costPricePerUnit - expectedCost) }
        ?.let { return it.costPricePerUnit }

      if (med.profitMarginPercent > 0.0) {
        return expectedCost
      }
    }
    return med.sortedBatches.firstOrNull { it.costPricePerUnit > 0.0 }?.costPricePerUnit
      ?: med.batches.firstOrNull { it.costPricePerUnit > 0.0 }?.costPricePerUnit
      ?: 0.0
  }

  private fun findMatchingItemUnitPrice(med: Medicine, inv: Invoice): Double {
    val exactById = inv.items.firstOrNull { it.medicineId.isNotBlank() && it.medicineId == med.id }
    if (exactById != null && exactById.unitPrice > 0.0) return exactById.unitPrice
    val nonProc = inv.items.firstOrNull { item ->
      !item.isProcedure && item.unitPrice > 0.0 &&
        (item.name.contains(med.name, ignoreCase = true) || med.name.contains(item.name.split(" x ").firstOrNull()?.trim() ?: "", ignoreCase = true))
    }?.unitPrice
    if (nonProc != null && nonProc > 0.0) return nonProc
    return inv.items.firstOrNull { item ->
      item.isProcedure && item.effectivePharmacyAmount > 0.0 &&
        (item.name.contains(med.name, ignoreCase = true) || med.name.contains(item.name.split(" x ").firstOrNull()?.trim() ?: "", ignoreCase = true))
    }?.let { item ->
      if (item.quantity > 0) item.effectivePharmacyAmount / item.quantity else item.effectivePharmacyAmount
    } ?: 0.0
  }

  private fun resolveInvoicePharmacyCost(
    inv: Invoice,
    medById: Map<String, Medicine>,
    medicines: List<Medicine>,
    linkedCards: List<TreatmentCard>
  ): Double {
    // 1. Prefer exact FIFO batch cost locked at dispense/billing time
    if (inv.pharmacyCostTotal > 0.0) return inv.pharmacyCostTotal

    // Patient-supplied medication IDs should never be charged as clinic drug COGS unless also billed orally
    val patientSuppliedMedIds = linkedCards
      .filter { it.isPatientSupplied && it.medicationId.isNotBlank() }
      .map { it.medicationId }
      .toSet()

    // 2. Fallback for historical invoices using deductedDrugQuantities map
    if (inv.deductedDrugQuantities.isNotEmpty() && medById.isNotEmpty()) {
      var sum = 0.0
      inv.deductedDrugQuantities.forEach { (medId, qty) ->
        if (qty > 0.0 && !patientSuppliedMedIds.contains(medId)) {
          val med = medById[medId]
          if (med != null) {
            val matchedSell = findMatchingItemUnitPrice(med, inv)
            sum += qty * resolveUnitCost(med, matchedSell)
          }
        }
      }
      if (sum > 0.0) return sum
    }

    // 3. Fallback by matching pharmacy/consumable invoice items against store medicines
    if (medicines.isNotEmpty()) {
      var sum = 0.0
      inv.items.forEach { item ->
        if (item.effectivePharmacyAmount > 0.0 && !item.isProcedure) {
          val med = findMedicineForItem(item, medById, medicines)
          if (med != null) {
            sum += item.quantity.coerceAtLeast(1) * resolveUnitCost(med, item.unitPrice)
          }
        }
      }
      return sum
    }
    return 0.0
  }

  /**
   * Resolves (serviceAmount, pharmacyAmount) for an invoice item, applying Option B procedure consumable
   * carving (pharmacy retail separated from pure service fee) and reconstructing historical procedure/injection items.
   */
  private fun resolveItemSplitForInvoice(
    inv: Invoice,
    medById: Map<String, Medicine>,
    medicines: List<Medicine>,
    linkedCards: List<TreatmentCard>,
    linkedConsultation: ConsultationRecord?,
    procedures: List<ProcedureItem>,
    invCost: Double
  ): List<Pair<Double, Double>> {
    val hasProcedureToInspect = inv.items.any { it.isProcedure && (!it.hasExplicitRevenueSplit || it.pharmacyPortion <= 0.0) }
    if (!hasProcedureToInspect) {
      return inv.items.map { it.effectiveServiceAmount to it.effectivePharmacyAmount }
    }

    var oralItemsCost = 0.0
    var resolvedFromCardsCost = 0.0
    val unresolvedIndices = mutableSetOf<Int>()

    val initialSplits = inv.items.mapIndexed { idx, item ->
      if (!item.isProcedure || (item.hasExplicitRevenueSplit && item.pharmacyPortion > 0.0)) {
        if (!item.isProcedure && item.effectivePharmacyAmount > 0.0) {
          val med = findMedicineForItem(item, medById, medicines)
          if (med != null) {
            oralItemsCost += item.quantity.coerceAtLeast(1) * resolveUnitCost(med, item.unitPrice)
          }
        }
        item.effectiveServiceAmount to item.effectivePharmacyAmount
      } else {
        // Procedure item either without explicit split OR with pharmacyPortion == 0.0 -> check Option B consumables & linked TreatmentCard
        val matchedCard = linkedCards.firstOrNull { card ->
          val cleanMed = card.medicationName.trim()
          (cleanMed.isNotBlank() && item.name.contains(cleanMed, ignoreCase = true)) ||
            card.cocktailItems.any { ci -> ci.name.isNotBlank() && item.name.contains(ci.name, ignoreCase = true) }
        } ?: if (linkedCards.size == 1 && inv.items.count { it.isProcedure } == 1) linkedCards.first() else null

        if (matchedCard != null) {
          val perDoseMed = when {
            matchedCard.isPatientSupplied -> 0.0
            matchedCard.isCocktail && matchedCard.cocktailItems.isNotEmpty() ->
              matchedCard.medicationFee.takeIf { it > 0.0 } ?: matchedCard.cocktailItems.sumOf { it.totalPrice }
            matchedCard.medicationFee > 0.0 -> matchedCard.medicationFee
            else -> 0.0
          }
          val perDoseCons = matchedCard.consumables.sumOf { it.totalPrice }
          val totalPharm = ((perDoseMed + perDoseCons) * item.quantity.coerceAtLeast(1)).coerceAtMost(item.totalPrice)
          val totalSvc = (item.totalPrice - totalPharm).coerceAtLeast(0.0)
          resolvedFromCardsCost += totalPharm / 1.25
          totalSvc to totalPharm
        } else {
          val matchedProc = linkedConsultation?.selectedProcedures?.firstOrNull { p ->
            p.name.isNotBlank() && item.name.startsWith(p.name.trim(), ignoreCase = true)
          } ?: procedures.firstOrNull { p ->
            p.name.isNotBlank() && item.name.startsWith(p.name.trim(), ignoreCase = true)
          }
          if (matchedProc != null) {
            val hasExplicitPricedCons = matchedProc.consumableItems.any { it.unitPrice > 0.0 } || matchedProc.consumableCost > 0.0
            val shouldApplyOptionB = hasExplicitPricedCons ||
              inv.deductedDrugQuantities.isNotEmpty() ||
              inv.pharmacyCostTotal > 0.0 ||
              linkedConsultation != null
            if (shouldApplyOptionB) {
              val (consRetail, consCost) = resolveProcedureConsumablesRetailAndCost(matchedProc, medById, medicines)
              val pharmPart = consRetail.coerceAtLeast(0.0).coerceAtMost(item.totalPrice)
              val svcPart = (item.totalPrice - pharmPart).coerceAtLeast(0.0)
              resolvedFromCardsCost += consCost
              svcPart to pharmPart
            } else {
              item.effectiveServiceAmount to item.effectivePharmacyAmount
            }
          } else {
            if (!item.hasExplicitRevenueSplit) {
              unresolvedIndices.add(idx)
              item.totalPrice to 0.0
            } else {
              item.effectiveServiceAmount to item.effectivePharmacyAmount
            }
          }
        }
      }
    }.toMutableList()

    // If unmatched legacy procedure items remain AND invoice still has unexplained COGS, allocate pharmacy share cleanly
    val excessCost = (invCost - oralItemsCost - resolvedFromCardsCost).coerceAtLeast(0.0)
    if (unresolvedIndices.isNotEmpty() && excessCost > 0.0) {
      val unresolvedTotal = unresolvedIndices.sumOf { inv.items[it].totalPrice }
      if (unresolvedTotal > 0.0) {
        val estPharmSales = (excessCost * 1.25).coerceAtMost(unresolvedTotal)
        val ratio = estPharmSales / unresolvedTotal
        unresolvedIndices.forEach { idx ->
          val itemPrice = inv.items[idx].totalPrice
          val allocPharm = (itemPrice * ratio).coerceAtMost(itemPrice)
          val allocSvc = (itemPrice - allocPharm).coerceAtLeast(0.0)
          initialSplits[idx] = allocSvc to allocPharm
        }
      }
    }

    return initialSplits
  }

  private data class InvoiceFinancialLine(
    val netCons: Double,
    val discCons: Double,
    val netSvc: Double,
    val discSvc: Double,
    val grossPharm: Double,
    val netPharm: Double,
    val discPharm: Double,
    val overallDiscToPharm: Double,
    val pharmacyCost: Double,
    val billedItemLines: List<String>,
    val costBreakdownLines: List<String>,
    val diagnosticNote: String?
  )

  private fun computeInvoiceFinancialLine(
    inv: Invoice,
    medById: Map<String, Medicine>,
    medicines: List<Medicine>,
    treatmentCardsByInvoiceId: Map<String, List<TreatmentCard>>,
    consultationsById: Map<String, ConsultationRecord>,
    procedures: List<ProcedureItem>,
    includeAuditDetails: Boolean = false
  ): InvoiceFinancialLine {
    val linkedCards = treatmentCardsByInvoiceId[inv.id].orEmpty()
    val linkedConsultation = if (inv.consultationId.isNotBlank()) consultationsById[inv.consultationId] else null
    val rawInvCost = resolveInvoicePharmacyCost(inv, medById, medicines, linkedCards)
    val itemSplits = resolveItemSplitForInvoice(
      inv = inv,
      medById = medById,
      medicines = medicines,
      linkedCards = linkedCards,
      linkedConsultation = linkedConsultation,
      procedures = procedures,
      invCost = rawInvCost
    )

    val gCons = inv.consultationFee
    val gSvc = inv.serviceFee + itemSplits.sumOf { it.first }
    val gPharm = itemSplits.sumOf { it.second }
    val gSub = gCons + gSvc + gPharm

    // Build expected/ceiling COGS from actually billed items to heal historical saved inv.pharmacyCostTotal polluted by CST/STOP/Recall/Procedure bugs
    val billedItemLines = if (includeAuditDetails) mutableListOf<String>() else null
    val costLines = if (includeAuditDetails) mutableListOf<String>() else null
    val billedMedIds = HashSet<String>()
    var reconstructedCost = 0.0
    var ceilingCost = 0.0
    var hasBatchCostAboveSell = false

    inv.items.forEachIndexed { idx, item ->
      val (svcAmt, pharmAmt) = itemSplits[idx]
      if (!item.isProcedure) {
        if (pharmAmt > 0.0) {
          val qty = item.quantity.coerceAtLeast(1)
          val med = findMedicineForItem(item, medById, medicines)
          if (med != null) {
            billedMedIds.add(med.id)
            val uCost = resolveUnitCost(med, item.unitPrice)
            val maxBatch = med.allBatches.filter { it.costPricePerUnit > 0.0 }.maxOfOrNull { it.costPricePerUnit } ?: uCost
            val itemCost = qty * uCost
            reconstructedCost += itemCost
            ceilingCost += qty * maxOf(uCost, maxBatch)
            val costGtSell = item.unitPrice > 0.0 && uCost > item.unitPrice + 0.5
            if (costGtSell) hasBatchCostAboveSell = true
            billedItemLines?.add("• ${item.name} → ဆေး=${pharmAmt.toInt()} Ks (${qty} x ${item.unitPrice.toInt()})")
            costLines?.add(
              "• ${med.name} × $qty | 1ခုအရင်း=${uCost.toInt()} Ks → စုစုပေါင်း=${itemCost.toInt()} Ks" +
                if (costGtSell) " ⚠️ (အရင်း > ရောင်းစျေး)" else ""
            )
          } else {
            val est = pharmAmt / 1.25
            reconstructedCost += est
            ceilingCost += pharmAmt
            billedItemLines?.add("• ${item.name} → ဆေး=${pharmAmt.toInt()} Ks")
            costLines?.add("• ${item.name} (Catalog မတွေ့) | ခန့်မှန်းအရင်း=${est.toInt()} Ks")
          }
        } else if (includeAuditDetails && svcAmt > 0.0) {
          billedItemLines?.add("• ${item.name} → ဝန်ဆောင်ခ=${svcAmt.toInt()} Ks")
        }
      } else {
        // Procedure or TreatmentCard item
        if (pharmAmt > 0.0) {
          billedItemLines?.add("• [Procedure] ${item.name.replace("\n", " ")} → ဆေး=${pharmAmt.toInt()} Ks, အလွတ်ဝန်ဆောင်ခ=${svcAmt.toInt()} Ks")
          val matchedProc = linkedConsultation?.selectedProcedures?.firstOrNull { p ->
            p.name.isNotBlank() && item.name.startsWith(p.name.trim(), ignoreCase = true)
          } ?: procedures.firstOrNull { p ->
            p.name.isNotBlank() && item.name.startsWith(p.name.trim(), ignoreCase = true)
          }
          val matchedCard = linkedCards.firstOrNull { card ->
            val cleanMed = card.medicationName.trim()
            (cleanMed.isNotBlank() && item.name.contains(cleanMed, ignoreCase = true)) ||
              card.cocktailItems.any { ci -> ci.name.isNotBlank() && item.name.contains(ci.name, ignoreCase = true) }
          }
          when {
            matchedCard != null && !matchedCard.isPatientSupplied -> {
              val qtyMult = item.quantity.coerceAtLeast(1)
              if (matchedCard.isCocktail && matchedCard.cocktailItems.isNotEmpty()) {
                matchedCard.cocktailItems.forEach { ci ->
                  val m = findMedicineByNameOrId(ci.medicineId, ci.name, medById, medicines)
                  val q = ci.quantity.coerceAtLeast(1) * qtyMult
                  if (m != null) {
                    billedMedIds.add(m.id)
                    val uc = resolveUnitCost(m, ci.unitPrice)
                    val maxB = m.allBatches.filter { it.costPricePerUnit > 0.0 }.maxOfOrNull { it.costPricePerUnit } ?: uc
                    reconstructedCost += q * uc
                    ceilingCost += q * maxOf(uc, maxB)
                    costLines?.add("• [Cocktail] ${m.name} × $q | အရင်း=${(q * uc).toInt()} Ks")
                  }
                }
              } else if (matchedCard.medicationName.isNotBlank()) {
                val m = findMedicineByNameOrId(matchedCard.medicationId, matchedCard.medicationName, medById, medicines)
                if (m != null) {
                  billedMedIds.add(m.id)
                  val uc = resolveUnitCost(m, matchedCard.medicationFee)
                  val maxB = m.allBatches.filter { it.costPricePerUnit > 0.0 }.maxOfOrNull { it.costPricePerUnit } ?: uc
                  reconstructedCost += qtyMult * uc
                  ceilingCost += qtyMult * maxOf(uc, maxB)
                  costLines?.add("• [Inj] ${m.name} × $qtyMult | အရင်း=${(qtyMult * uc).toInt()} Ks")
                }
              }
              matchedCard.consumables.forEach { tc ->
                val m = findMedicineByNameOrId(tc.medicineId, tc.name, medById, medicines)
                if (m != null) {
                  billedMedIds.add(m.id)
                  val q = tc.quantity.coerceAtLeast(1)
                  val uc = resolveUnitCost(m, tc.unitPrice)
                  val maxB = m.allBatches.filter { it.costPricePerUnit > 0.0 }.maxOfOrNull { it.costPricePerUnit } ?: uc
                  reconstructedCost += q * uc
                  ceilingCost += q * maxOf(uc, maxB)
                  costLines?.add("• [Cons] ${m.name} × $q | အရင်း=${(q * uc).toInt()} Ks")
                }
              }
            }
            matchedProc != null -> {
              val consList = if (matchedProc.consumableItems.isNotEmpty()) {
                matchedProc.consumableItems
              } else {
                matchedProc.consumables.map { ProcedureConsumable(name = it, quantity = 1) }
              }
              var procCostAdded = 0.0
              consList.forEach { pc ->
                val m = findMedicineByNameOrId(pc.medicineId, pc.name, medById, medicines)
                val q = pc.quantity.coerceAtLeast(1)
                if (m != null) {
                  billedMedIds.add(m.id)
                  val uSell = if (pc.unitPrice > 0.0) pc.unitPrice else m.currentSellingPrice
                  val uc = resolveUnitCost(m, uSell)
                  val maxB = m.allBatches.filter { it.costPricePerUnit > 0.0 }.maxOfOrNull { it.costPricePerUnit } ?: uc
                  val subCost = q * uc
                  reconstructedCost += subCost
                  ceilingCost += q * maxOf(uc, maxB)
                  procCostAdded += subCost
                  costLines?.add("• [Proc Cons] ${m.name} × $q | အရင်း=${subCost.toInt()} Ks")
                }
              }
              if (procCostAdded == 0.0) {
                val est = pharmAmt / 1.25
                reconstructedCost += est
                ceilingCost += pharmAmt
                costLines?.add("• [Proc Cons] ${matchedProc.name} | ခန့်မှန်းအရင်း=${est.toInt()} Ks")
              }
            }
            else -> {
              val est = pharmAmt / 1.25
              reconstructedCost += est
              ceilingCost += pharmAmt
              costLines?.add("• [Procedure] ${item.name} | ခန့်မှန်းအရင်း=${est.toInt()} Ks")
            }
          }
        } else if (includeAuditDetails) {
          billedItemLines?.add("• [Procedure] ${item.name.replace("\n", " ")} → အလွတ်ဝန်ဆောင်ခ=${svcAmt.toInt()} Ks")
        }
      }
    }

    // Detect unbilled / CST / STOP / recalled drug IDs that had stock cost previously baked into inv.pharmacyCostTotal
    val unbilledDeductedIds = inv.deductedDrugQuantities.entries.filter { (medId, qty) ->
      qty > 0.0 && !billedMedIds.contains(medId)
    }
    if (includeAuditDetails && unbilledDeductedIds.isNotEmpty()) {
      unbilledDeductedIds.forEach { (medId, qty) ->
        val mName = medById[medId]?.name ?: medId
        costLines?.add("• ⛔ CST/STOP/Recall ချန်လှပ်: $mName × $qty (ဘောင်ချာ၌ မရောင်းထား)")
      }
    }

    // Guard: an invoice with zero billed pharmacy revenue has zero pharmacy COGS.
    // Also sanitize historical inv.pharmacyCostTotal if unbilled drugs or Recall edits inflated it above ceilingCost.
    val isSavedCogsInflated = inv.pharmacyCostTotal > 0.0 && (
      unbilledDeductedIds.isNotEmpty() ||
        (ceilingCost > 0.0 && inv.pharmacyCostTotal > ceilingCost + 1.0)
      )
    val invCost = when {
      gPharm <= 0.0 -> 0.0
      inv.pharmacyCostTotal > 0.0 && !isSavedCogsInflated -> inv.pharmacyCostTotal
      reconstructedCost > 0.0 -> reconstructedCost
      else -> rawInvCost.coerceAtMost(gPharm)
    }

    if (includeAuditDetails && isSavedCogsInflated) {
      costLines?.add(
        0,
        "⚠️ Saved COGS ဟောင်း (${inv.pharmacyCostTotal.toInt()} Ks) ထဲတွင် Unbilled/CST/Recall အပိုပါနေ၍ Item အမှန်အရင်း (${invCost.toInt()} Ks) သို့ ပြင်တွက်ထားသည်"
      )
    }

    // Split procedureDiscount proportionally between procedure items' service & pharmacy/consumable portions
    var procSvcGross = 0.0
    var procPharmGross = 0.0
    inv.items.forEachIndexed { idx, item ->
      if (item.isProcedure) {
        procSvcGross += itemSplits[idx].first
        procPharmGross += itemSplits[idx].second
      }
    }
    val procGrossTotal = procSvcGross + procPharmGross
    val procDiscToSvc = if (procGrossTotal > 0.0 && inv.procedureDiscount > 0.0) {
      inv.procedureDiscount * (procSvcGross / procGrossTotal)
    } else {
      inv.procedureDiscount
    }
    val procDiscToPharm = if (procGrossTotal > 0.0 && inv.procedureDiscount > 0.0) {
      inv.procedureDiscount - procDiscToSvc
    } else {
      0.0
    }

    val dCons = inv.doctorFeeDiscount
    val dSvc = procDiscToSvc
    val dPharm = inv.pharmacyDiscount + procDiscToPharm
    val remDisc = (inv.discountAmount - (dCons + dSvc + dPharm)).coerceAtLeast(0.0)

    val remToCons = if (gSub > 0 && remDisc > 0) remDisc * (gCons / gSub) else 0.0
    val remToSvc = if (gSub > 0 && remDisc > 0) remDisc * (gSvc / gSub) else 0.0
    val remToPharm = if (gSub > 0 && remDisc > 0) remDisc * (gPharm / gSub) else 0.0

    val rawSplitCons = dCons + remToCons
    val rawSplitSvc = dSvc + remToSvc
    val rawSplitPharm = dPharm + remToPharm

    // Clamp pharmacy discount to gross pharmacy per-invoice so any legacy DocFee discount cannot bleed into other invoices' pharmacy profit
    val effDiscPharm = rawSplitPharm.coerceAtMost(gPharm)
    val pharmDiscOverflow = (rawSplitPharm - effDiscPharm).coerceAtLeast(0.0)
    val effDiscSvc = (rawSplitSvc + pharmDiscOverflow).coerceAtMost(gSvc)
    val effDiscCons = rawSplitCons.coerceAtMost(gCons)

    val netInvCons = (gCons - effDiscCons).coerceAtLeast(0.0)
    val netInvSvc = (gSvc - effDiscSvc).coerceAtLeast(0.0)
    val netInvPharm = (gPharm - effDiscPharm).coerceAtLeast(0.0)

    val diagnosticNote = if (includeAuditDetails) {
      val invProfit = netInvPharm - invCost
      when {
        invProfit >= 0.0 -> null
        hasBatchCostAboveSell -> "Batch ဝယ်ရင်းစျေးက ရောင်းစျေးထက် များနေသည့် ဆေးပါဝင်နေပါသည် (အောက်တွင် ကြည့်ပါ)"
        effDiscPharm > 0.5 -> "FOC / လျှော့ငွေ (-${effDiscPharm.toInt()} Ks) ပေးထားသဖြင့် အရင်းအောက်ရောက်နေပါသည်"
        invCost > netInvPharm -> "FIFO Batch Saved COGS (${invCost.toInt()} Ks) က ရောင်းရငွေ (${netInvPharm.toInt()} Ks) ထက် များနေပါသည် (Item နှင့် Batch စျေး စစ်ဆေးပါ)"
        else -> null
      }
    } else null

    return InvoiceFinancialLine(
      netCons = netInvCons,
      discCons = effDiscCons,
      netSvc = netInvSvc,
      discSvc = effDiscSvc,
      grossPharm = gPharm,
      netPharm = netInvPharm,
      discPharm = effDiscPharm,
      overallDiscToPharm = remToPharm.coerceAtMost(effDiscPharm),
      pharmacyCost = invCost,
      billedItemLines = billedItemLines ?: emptyList(),
      costBreakdownLines = costLines ?: emptyList(),
      diagnosticNote = diagnosticNote
    )
  }

  private fun buildTreatmentCardsByInvoiceMap(treatmentCards: List<TreatmentCard>): Map<String, List<TreatmentCard>> {
    if (treatmentCards.isEmpty()) return emptyMap()
    val map = HashMap<String, MutableList<TreatmentCard>>(treatmentCards.size * 2)
    treatmentCards.forEach { card ->
      if (!card.consultationInvoiceId.isNullOrBlank()) {
        map.getOrPut(card.consultationInvoiceId) { mutableListOf() }.add(card)
      }
      card.sessions.forEach { s ->
        val sInvId = s.invoiceId
        if (!sInvId.isNullOrBlank() && sInvId != card.consultationInvoiceId) {
          map.getOrPut(sInvId) { mutableListOf() }.add(card)
        }
      }
    }
    return map
  }

  fun calculateDoctorServiceSplit(
    paidInvoices: List<Invoice>,
    medicines: List<Medicine> = emptyList(),
    treatmentCards: List<TreatmentCard> = emptyList(),
    procedures: List<ProcedureItem> = emptyList(),
    consultations: List<ConsultationRecord> = emptyList()
  ): DoctorServiceRevenueSplit {
    val medById = medicines.associateBy { it.id }
    val cardsByInvoice = buildTreatmentCardsByInvoiceMap(treatmentCards)
    val consultationsById = if (consultations.isNotEmpty()) consultations.associateBy { it.id } else emptyMap()

    var netCons = 0.0
    var discCons = 0.0
    var netSvc = 0.0
    var discSvc = 0.0
    var netP = 0.0
    var discPharm = 0.0
    var totalPharmacyCost = 0.0

    paidInvoices.forEach { inv ->
      val line = computeInvoiceFinancialLine(
        inv = inv,
        medById = medById,
        medicines = medicines,
        treatmentCardsByInvoiceId = cardsByInvoice,
        consultationsById = consultationsById,
        procedures = procedures,
        includeAuditDetails = false
      )
      netCons += line.netCons
      discCons += line.discCons
      netSvc += line.netSvc
      discSvc += line.discSvc
      netP += line.netPharm
      discPharm += line.discPharm
      totalPharmacyCost += line.pharmacyCost
    }

    val pharmProfit = netP - totalPharmacyCost
    val totalD = discCons + discSvc + discPharm
    val totalN = netCons + netSvc + netP

    return DoctorServiceRevenueSplit(
      netConsultation = netCons,
      consultationDiscount = discCons,
      netService = netSvc,
      serviceDiscount = discSvc,
      pharmacyCost = totalPharmacyCost,
      pharmacyProfit = pharmProfit,
      netPharmacy = netP,
      pharmacyDiscount = discPharm,
      totalDiscount = totalD,
      totalNetIncome = totalN
    )
  }

  /**
   * Returns per-invoice pharmacy profit audit rows sorted from lowest/negative profit first,
   * sharing the exact same calculation as [calculateDoctorServiceSplit] with itemized COGS breakdown.
   */
  fun inspectInvoicesForProfit(
    paidInvoices: List<Invoice>,
    medicines: List<Medicine> = emptyList(),
    treatmentCards: List<TreatmentCard> = emptyList(),
    procedures: List<ProcedureItem> = emptyList(),
    consultations: List<ConsultationRecord> = emptyList()
  ): List<InvoicePharmacyAuditLine> {
    val medById = medicines.associateBy { it.id }
    val cardsByInvoice = buildTreatmentCardsByInvoiceMap(treatmentCards)
    val consultationsById = if (consultations.isNotEmpty()) consultations.associateBy { it.id } else emptyMap()

    return paidInvoices.mapNotNull { inv ->
      val line = computeInvoiceFinancialLine(
        inv = inv,
        medById = medById,
        medicines = medicines,
        treatmentCardsByInvoiceId = cardsByInvoice,
        consultationsById = consultationsById,
        procedures = procedures,
        includeAuditDetails = true
      )
      if (line.grossPharm <= 0.0 && line.pharmacyCost <= 0.0) return@mapNotNull null
      val profit = line.netPharm - line.pharmacyCost
      InvoicePharmacyAuditLine(
        invoiceId = inv.id,
        receiptNumber = inv.invoiceNumber,
        patientName = inv.patientName.ifBlank { "Walk-In" },
        dateString = inv.dateString,
        grossPharmacy = line.grossPharm,
        netPharmacy = line.netPharm,
        pharmacyCost = line.pharmacyCost,
        pharmacyProfit = profit,
        pharmacyDiscount = line.discPharm,
        overallDiscountShare = line.overallDiscToPharm,
        billedItemLines = line.billedItemLines,
        costBreakdownLines = line.costBreakdownLines,
        diagnosticNote = line.diagnosticNote
      )
    }.sortedBy { it.pharmacyProfit }
  }
}

enum class PaymentMethod(val label: String, val myanmarLabel: String = label) {
  CASH("Cash", "ငွေသား"),
  KBZPAY("KPay", "KBZPay"),
  WAVEPAY("Wave", "WavePay"),
  OTHER("Other", "အခြား");

  companion object {
    val KPAY get() = KBZPAY
    val CBPAY get() = OTHER
    val KBZ_PAY get() = KBZPAY
    val WAVE_PAY get() = WAVEPAY
    val BANK_TRANSFER get() = OTHER
    fun fromString(value: String): PaymentMethod {
      return entries.firstOrNull {
        it.name.equals(value, ignoreCase = true) ||
        it.label.equals(value, ignoreCase = true)
      } ?: CASH
    }
  }
}

data class Invoice(
  val id: String = UUID.randomUUID().toString(),
  val invoiceNumber: String = "INV-${System.currentTimeMillis()}",
  val consultationId: String = "",
  val patientId: String = "",
  val patientName: String = "",
  val items: List<InvoiceItem> = emptyList(),
  val consultationFee: Double = 8000.0,
  val serviceFee: Double = 0.0,
  val discount: Double = 0.0,
  val tax: Double = 0.0,
  val totalAmount: Double = 0.0,
  val paymentMethod: PaymentMethod = PaymentMethod.CASH,
  val paymentStatus: String = "Unpaid",
  val paidAmount: Double = 0.0,
  val changeAmount: Double = 0.0,
  val cashierName: String = "Counter Staff",
  val timestamp: String = "",
  val isPaid: Boolean = paymentStatus.equals("Paid", ignoreCase = true),
  val discountPercent: Double = 0.0,
  val doctorFeeDiscount: Double = 0.0,
  val pharmacyDiscount: Double = 0.0,
  val procedureDiscount: Double = 0.0,
  val isInventoryDeducted: Boolean = false,
  val isPrescriptionsDeducted: Boolean = false,
  val deductedDrugQuantities: Map<String, Double> = emptyMap(),
  val pharmacyCostTotal: Double = 0.0,
  val updatedAt: Long = 0L
) {
  val invoiceNo: String get() = invoiceNumber
  val createdAt: String get() = timestamp
  val dateString: String get() = if (timestamp.length >= 10) timestamp.take(10) else timestamp
  val grandTotal: Double get() = totalAmount
  val subTotal: Double get() = items.sumOf { it.totalPrice } + consultationFee + serviceFee
  val totalGranularDiscount: Double get() = doctorFeeDiscount + pharmacyDiscount + procedureDiscount
  val discountAmount: Double get() = if (discount > 0.0) discount else if (totalGranularDiscount > 0.0) totalGranularDiscount else (subTotal * (discountPercent / 100.0))
  val taxAmount: Double get() = tax
  val taxPercent: Double get() = if (subTotal > 0 && tax > 0) (tax / subTotal) * 100.0 else 0.0
  val balanceDue: Double get() = (totalAmount - paidAmount).coerceAtLeast(0.0)
}

enum class UserRole(val displayName: String, val myanmarName: String = displayName) {
  ADMIN("Administrator", "မန်နေဂျာ"),
  DOCTOR("Doctor", "ဆရာဝန်"),
  PHARMACIST("Pharmacist", "ဆေးဝါးကျွမ်းကျင်"),
  CASHIER("Cashier / Pharmacy", "ငွေကိုင် / ဆေးပေး"),
  NURSE("Nurse", "သူနာပြု"),
  RECEPTIONIST("Receptionist", "ဧည့်ကြို / စာရင်းသွင်း"),
  LAB_TECHNICIAN("Lab Technician", "ဓာတ်ခွဲကျွမ်းကျင်");

  val description: String get() = "$displayName ($myanmarName)"
}

enum class TabAccessLevel(val code: String, val label: String, val myanmarLabel: String) {
  SEALED("SEALED", "Seal (Hidden)", "မမြင်ရ (Seal)"),
  VIEW_ONLY("VIEW_ONLY", "View Only", "ကြည့်ရှုခွင့်သာ"),
  ALLOW_EDIT("ALLOW_EDIT", "Allow to Edit", "ပြင်ဆင်ခွင့်");

  val isSealed: Boolean get() = this == SEALED
  val canView: Boolean get() = this == VIEW_ONLY || this == ALLOW_EDIT
  val canEdit: Boolean get() = this == ALLOW_EDIT

  companion object {
    fun fromCode(code: String?, default: TabAccessLevel = ALLOW_EDIT): TabAccessLevel {
      if (code == null) return default
      return entries.find { it.name.equals(code, ignoreCase = true) || it.code.equals(code, ignoreCase = true) } ?: default
    }
  }
}

data class UserRolePermissions(
  val queueAccess: TabAccessLevel = TabAccessLevel.ALLOW_EDIT,
  val doctorEmrAccess: TabAccessLevel = TabAccessLevel.ALLOW_EDIT,
  val pharmacyAccess: TabAccessLevel = TabAccessLevel.ALLOW_EDIT,
  val billingAccess: TabAccessLevel = TabAccessLevel.ALLOW_EDIT,
  val treatmentAccess: TabAccessLevel = TabAccessLevel.ALLOW_EDIT,
  val proceduresAccess: TabAccessLevel = TabAccessLevel.ALLOW_EDIT,
  val inventoryAccess: TabAccessLevel = TabAccessLevel.ALLOW_EDIT,
  val financialLedgerAccess: TabAccessLevel = TabAccessLevel.ALLOW_EDIT,
  val medicalRecordsAccess: TabAccessLevel = TabAccessLevel.ALLOW_EDIT,
  val userManagementAccess: TabAccessLevel = TabAccessLevel.SEALED,
  val labAccess: TabAccessLevel = TabAccessLevel.ALLOW_EDIT
) {
  // Navigation / View access checks (backward compatibility)
  val canAccessDoctorEmr: Boolean get() = doctorEmrAccess.canView
  val canAccessPharmacy: Boolean get() = pharmacyAccess.canView
  val canAccessBilling: Boolean get() = billingAccess.canView
  val canAccessPatientQueue: Boolean get() = queueAccess.canView
  val canAccessProcedures: Boolean get() = proceduresAccess.canView
  val canAccessVaccineTracker: Boolean get() = proceduresAccess.canView
  val canAccessInventoryMaster: Boolean get() = inventoryAccess.canView
  val canAccessFinancialLedger: Boolean get() = financialLedgerAccess.canView
  val canAccessTreatment: Boolean get() = treatmentAccess.canView
  val canAccessMedicalRecords: Boolean get() = medicalRecordsAccess.canView
  val canAccessLab: Boolean get() = labAccess.canView
  val canManageUsers: Boolean get() = userManagementAccess.canView
  val canExportData: Boolean get() = financialLedgerAccess.canView

  // Granular Edit permissions
  val canEditDoctorEmr: Boolean get() = doctorEmrAccess.canEdit
  val canEditPharmacy: Boolean get() = pharmacyAccess.canEdit
  val canEditBilling: Boolean get() = billingAccess.canEdit
  val canEditPatientQueue: Boolean get() = queueAccess.canEdit
  val canEditTreatment: Boolean get() = treatmentAccess.canEdit
  val canEditProcedures: Boolean get() = proceduresAccess.canEdit
  val canEditInventoryMaster: Boolean get() = inventoryAccess.canEdit
  val canEditFinancialLedger: Boolean get() = financialLedgerAccess.canEdit
  val canEditMedicalRecords: Boolean get() = medicalRecordsAccess.canEdit
  val canEditUserManagement: Boolean get() = userManagementAccess.canEdit
  val canEditLab: Boolean get() = labAccess.canEdit

  companion object {
    fun defaultFor(role: UserRole): UserRolePermissions {
      return when (role) {
        UserRole.ADMIN -> UserRolePermissions(
          queueAccess = TabAccessLevel.ALLOW_EDIT,
          doctorEmrAccess = TabAccessLevel.ALLOW_EDIT,
          pharmacyAccess = TabAccessLevel.ALLOW_EDIT,
          billingAccess = TabAccessLevel.ALLOW_EDIT,
          treatmentAccess = TabAccessLevel.ALLOW_EDIT,
          proceduresAccess = TabAccessLevel.ALLOW_EDIT,
          inventoryAccess = TabAccessLevel.ALLOW_EDIT,
          financialLedgerAccess = TabAccessLevel.ALLOW_EDIT,
          medicalRecordsAccess = TabAccessLevel.ALLOW_EDIT,
          userManagementAccess = TabAccessLevel.ALLOW_EDIT,
          labAccess = TabAccessLevel.ALLOW_EDIT
        )
        UserRole.DOCTOR -> UserRolePermissions(
          queueAccess = TabAccessLevel.ALLOW_EDIT,
          doctorEmrAccess = TabAccessLevel.ALLOW_EDIT,
          pharmacyAccess = TabAccessLevel.VIEW_ONLY,
          billingAccess = TabAccessLevel.VIEW_ONLY,
          treatmentAccess = TabAccessLevel.ALLOW_EDIT,
          proceduresAccess = TabAccessLevel.ALLOW_EDIT,
          inventoryAccess = TabAccessLevel.VIEW_ONLY,
          financialLedgerAccess = TabAccessLevel.VIEW_ONLY,
          medicalRecordsAccess = TabAccessLevel.ALLOW_EDIT,
          userManagementAccess = TabAccessLevel.SEALED,
          labAccess = TabAccessLevel.ALLOW_EDIT
        )
        UserRole.PHARMACIST -> UserRolePermissions(
          queueAccess = TabAccessLevel.VIEW_ONLY,
          doctorEmrAccess = TabAccessLevel.SEALED,
          pharmacyAccess = TabAccessLevel.ALLOW_EDIT,
          billingAccess = TabAccessLevel.ALLOW_EDIT,
          treatmentAccess = TabAccessLevel.SEALED,
          proceduresAccess = TabAccessLevel.SEALED,
          inventoryAccess = TabAccessLevel.ALLOW_EDIT,
          financialLedgerAccess = TabAccessLevel.SEALED,
          medicalRecordsAccess = TabAccessLevel.SEALED,
          userManagementAccess = TabAccessLevel.SEALED,
          labAccess = TabAccessLevel.SEALED
        )
        UserRole.CASHIER -> UserRolePermissions(
          queueAccess = TabAccessLevel.VIEW_ONLY,
          doctorEmrAccess = TabAccessLevel.SEALED,
          pharmacyAccess = TabAccessLevel.VIEW_ONLY,
          billingAccess = TabAccessLevel.ALLOW_EDIT,
          treatmentAccess = TabAccessLevel.SEALED,
          proceduresAccess = TabAccessLevel.SEALED,
          inventoryAccess = TabAccessLevel.SEALED,
          financialLedgerAccess = TabAccessLevel.ALLOW_EDIT,
          medicalRecordsAccess = TabAccessLevel.SEALED,
          userManagementAccess = TabAccessLevel.SEALED,
          labAccess = TabAccessLevel.VIEW_ONLY
        )
        UserRole.NURSE -> UserRolePermissions(
          queueAccess = TabAccessLevel.ALLOW_EDIT,
          doctorEmrAccess = TabAccessLevel.VIEW_ONLY,
          pharmacyAccess = TabAccessLevel.SEALED,
          billingAccess = TabAccessLevel.SEALED,
          treatmentAccess = TabAccessLevel.ALLOW_EDIT,
          proceduresAccess = TabAccessLevel.ALLOW_EDIT,
          inventoryAccess = TabAccessLevel.VIEW_ONLY,
          financialLedgerAccess = TabAccessLevel.SEALED,
          medicalRecordsAccess = TabAccessLevel.VIEW_ONLY,
          userManagementAccess = TabAccessLevel.SEALED,
          labAccess = TabAccessLevel.VIEW_ONLY
        )
        UserRole.RECEPTIONIST -> UserRolePermissions(
          queueAccess = TabAccessLevel.ALLOW_EDIT,
          doctorEmrAccess = TabAccessLevel.SEALED,
          pharmacyAccess = TabAccessLevel.SEALED,
          billingAccess = TabAccessLevel.SEALED,
          treatmentAccess = TabAccessLevel.SEALED,
          proceduresAccess = TabAccessLevel.SEALED,
          inventoryAccess = TabAccessLevel.SEALED,
          financialLedgerAccess = TabAccessLevel.SEALED,
          medicalRecordsAccess = TabAccessLevel.VIEW_ONLY,
          userManagementAccess = TabAccessLevel.SEALED,
          labAccess = TabAccessLevel.SEALED
        )
        UserRole.LAB_TECHNICIAN -> UserRolePermissions(
          queueAccess = TabAccessLevel.ALLOW_EDIT,
          doctorEmrAccess = TabAccessLevel.SEALED,
          pharmacyAccess = TabAccessLevel.SEALED,
          billingAccess = TabAccessLevel.SEALED,
          treatmentAccess = TabAccessLevel.SEALED,
          proceduresAccess = TabAccessLevel.SEALED,
          inventoryAccess = TabAccessLevel.SEALED,
          financialLedgerAccess = TabAccessLevel.SEALED,
          medicalRecordsAccess = TabAccessLevel.SEALED,
          userManagementAccess = TabAccessLevel.SEALED,
          labAccess = TabAccessLevel.ALLOW_EDIT
        )
      }
    }
  }
}

data class UserAccount(
  val id: String = UUID.randomUUID().toString(),
  val username: String,
  val fullName: String,
  val role: UserRole,
  val samaNumber: String = "",
  val degree: String = "",
  val pinCode: String = "1234",
  val passwordHash: String = "123456",
  val isActive: Boolean = true,
  val phone: String = "",
  val email: String = "",
  val department: String = "",
  val lastLoginAt: String = "",
  val customPermissions: UserRolePermissions = UserRolePermissions.defaultFor(role)
) {
  val effectivePermissions: UserRolePermissions
    get() = customPermissions
  val displayName: String get() = fullName.ifBlank { username }
}

data class Supplier(
  val id: String = UUID.randomUUID().toString(),
  val name: String,
  val contactPerson: String = "",
  val phone: String = "",
  val address: String = "Mandalay",
  val email: String = ""
)

data class SyncLog(
  val id: String = UUID.randomUUID().toString(),
  val timestamp: String,
  val action: String,
  val status: String,
  val details: String = ""
)

data class VaccineRecord(
  val id: String = UUID.randomUUID().toString(),
  val patientId: String,
  val patientName: String,
  val vaccineName: String,
  val doseNumber: String = "Dose 1",
  val givenDate: String = "",
  val dateAdministered: String = givenDate,
  val nextDueDate: String? = null,
  val batchNumber: String = "",
  val batchLotNumber: String = batchNumber,
  val givenBy: String = "Nurse",
  val remarks: String = "",
  val regimeName: String = vaccineName,
  val isReminderSent: Boolean = false
) {
  constructor(
    id: String = UUID.randomUUID().toString(),
    patientId: String,
    patientName: String,
    vaccineName: String,
    doseNumber: Int,
    givenDate: String = "",
    nextDueDate: String? = null,
    batchNumber: String = "",
    givenBy: String = "Nurse"
  ) : this(
    id = id,
    patientId = patientId,
    patientName = patientName,
    vaccineName = vaccineName,
    doseNumber = "Dose $doseNumber",
    givenDate = givenDate,
    dateAdministered = givenDate,
    nextDueDate = nextDueDate,
    batchNumber = batchNumber,
    batchLotNumber = batchNumber,
    givenBy = givenBy,
    remarks = "",
    regimeName = vaccineName
  )
}

data class ExpenseRecord(
  val id: String = UUID.randomUUID().toString(),
  val title: String = "",
  val category: String = "Supplies",
  val amount: Double = 0.0,
  val description: String = title,
  val date: String = "",
  val recordedBy: String = "Staff",
  val timestamp: String = date,
  val voucherNo: String = "EXP-${id.take(6).uppercase()}",
  val payee: String = "",
  val paymentMethod: PaymentMethod = PaymentMethod.CASH,
  val notes: String = ""
) {
  constructor(
    id: String = UUID.randomUUID().toString(),
    category: String,
    amount: Double,
    description: String,
    date: String,
    recordedBy: String = "Staff"
  ) : this(
    id = id,
    title = description,
    category = category,
    amount = amount,
    description = description,
    date = date,
    recordedBy = recordedBy
  )
}

typealias ClinicExpense = ExpenseRecord

data class VitalHistoryPoint(
  val id: String = UUID.randomUUID().toString(),
  val date: String = "",
  val bpSystolic: Int = 120,
  val bpDiastolic: Int = 80,
  val pulse: Int = 76,
  val rbs: Double? = null,
  val weightKg: Double? = null,
  val notes: String = ""
)

data class MedicalAttachment(
  val id: String = UUID.randomUUID().toString(),
  val title: String = "",
  val category: String = "Lab Report",
  val date: String = "",
  val imageUri: String = "",
  val filePath: String = imageUri,
  val fileType: String = "Image",
  val fileName: String = title,
  val notes: String = ""
)

data class InstructionPreset(
  val code: String,
  val title: String,
  val text: String
)

val DEFAULT_INSTRUCTION_PRESETS = listOf(
  InstructionPreset("CST", "CST (ဆက်သောက်ရန်)", "• သောက်လက်စသောက်ဆေးများ ပုံမှန်အတိုင်းဆက်သောက်ရန်"),
  InstructionPreset("1", "ဖျားနာ", "• ရေများများသောက်ပါ\n• အနားယူပါ\n• ဆေးကို အစာစားပြီးမှ သောက်ပါ\n• အဖျားမကျပါက ၃ ရက်အကြာ ဆေးခန်းပြန်ပြပါ"),
  InstructionPreset("2", "သွေးတိုး", "• ဆားနှင့် ငံပြာရည် လျှော့စားပါ\n• နေ့စဉ် သွေးပေါင်ချိန် မှတ်တမ်းတင်ပါ\n• သွေးတိုးကျဆေးကို နေ့စဉ်ပုံမှန် သောက်ပါ"),
  InstructionPreset("3", "ဆီးချို", "• အချိုနှင့် ကစီဓာတ် လျှော့စားပါ\n• လေ့ကျင့်ခန်း ပုံမှန်ပြုလုပ်ပါ\n• ခြေထောက်ဒဏ်ရာမဖြစ်အောင် ဂရုစိုက်ပါ"),
  InstructionPreset("4", "အစာအိမ်", "• အစပ်၊ အချဉ်၊ အဆီကြော် ရှောင်ပါ\n• အစာကို အချိန်မှန် စားပါ\n• ဆေးကို အစာမစားမီ ကြိုသောက်ပါ"),
  InstructionPreset("5", "ချောင်းဆိုး", "• ရေနွေးနွေး သောက်ပါ\n• အအေးနှင့် ဖုန်မှုန့် ရှောင်ပါ\n• ရင်ကျပ်လာပါက ချက်ချင်း ဆေးရုံ/ဆေးခန်း ပြသပါ"),
  InstructionPreset("6", "ဒဏ်ရာ", "• ဒဏ်ရာကို ရေမစိုစေရန် သတိပြုပါ\n• နေ့စဉ် ဆေးထည့်ပတ်တီးလဲပါ\n• ပိုးသတ်ဆေးကို ရက်ပြည့်အောင် သောက်ပါ")
)

typealias SyncLogEntry = com.example.sync.SyncAuditEntry

