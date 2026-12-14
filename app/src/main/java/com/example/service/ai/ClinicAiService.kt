package com.example.service.ai

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Base64
import com.example.model.*
import com.example.ui.screens.treatment.TreatmentCard
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

enum class AiResponseLanguage(val label: String, val instruction: String) {
  BILINGUAL(
    "English Med + မြန်မာရှင်းလင်းချက်",
    "Use standard English medical terminology for drugs, dosages, diagnoses, and labs, paired with clear concise Burmese (မြန်မာ) clinical explanations."
  ),
  ENGLISH(
    "English Only",
    "Respond in concise, structured clinical English suitable for point-of-care reference."
  ),
  MYANMAR(
    "မြန်မာ (Burmese Primary)",
    "Explain clearly in Burmese (မြန်မာ) while keeping exact English generic drug names and dose numbers."
  )
}

data class ClinicAiConfig(
  val apiKey: String = "",
  val modelName: String = "gemini-2.5-flash",
  val enableGoogleSearch: Boolean = true,
  val customNotebookUrl: String = "",
  val responseLanguage: AiResponseLanguage = AiResponseLanguage.BILINGUAL
) {
  val hasApiKey: Boolean get() = apiKey.trim().isNotBlank()
}

data class ClinicAiAttachment(
  val uriString: String,
  val displayName: String,
  val mimeType: String,
  val sizeBytes: Long
)

data class ClinicKnowledgeSnippet(
  val id: String = UUID.randomUUID().toString(),
  val title: String,
  val sourceNote: String = "Clinic Guideline",
  val content: String,
  val createdAt: String = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
)

data class ClinicAiMessage(
  val id: String = UUID.randomUUID().toString(),
  val isUser: Boolean,
  val text: String,
  val timestamp: String = SimpleDateFormat("hh:mm a", Locale.US).format(Date()),
  val citations: List<String> = emptyList(),
  val usedOnlineSearch: Boolean = false,
  val attachmentName: String? = null,
  val isError: Boolean = false,
  val resolvedModelName: String? = null
)

data class GeminiModelOption(
  val id: String,
  val displayName: String
)

/**
 * Strictly de-identified clinical context snapshot.
 * NEVER includes patient Name, HN, Phone, or Address.
 */
data class ClinicAiConsultationContext(
  val patientLabel: String = "", // Strictly non-identifying label like "Selected Queue Case" (NO Name/HN)
  val ageText: String = "",
  val gender: String = "",
  val weightKg: Double? = null,
  val bloodType: String = "",
  val bloodPressure: String = "",
  val pulseRate: String = "",
  val tempFahrenheit: String = "",
  val spo2Percent: String = "",
  val rbsMgDl: String = "",
  val allergies: List<String> = emptyList(),
  val chronicDiseases: List<String> = emptyList(),
  val chiefComplaintAndHistory: String = "",
  val examNotes: String = "",
  val assessmentSummary: String = "",
  val planSummary: String = "",
  val diagnoses: List<String> = emptyList(),
  val currentPrescriptions: List<String> = emptyList(),
  val pendingInvestigations: List<String> = emptyList(),
  val labResultsSummary: List<String> = emptyList(),
  val proceduresAndTreatments: List<String> = emptyList(),
  val pastVisitHistory: List<String> = emptyList()
) {
  fun toDeidentifiedSummary(
    includeHistoryAndExam: Boolean = true,
    includeInvestigationsAndLabs: Boolean = true,
    includeCurrentTreatment: Boolean = true
  ): String {
    val lines = mutableListOf<String>()
    val demo = listOfNotNull(
      ageText.takeIf { it.isNotBlank() }?.let { "Age: $it" },
      gender.takeIf { it.isNotBlank() }?.let { "Sex: $it" },
      weightKg?.takeIf { it > 0.0 }?.let { "Weight: $it kg" },
      bloodType.takeIf { it.isNotBlank() && !it.equals("Unknown", true) }?.let { "Blood Group: $it" }
    )
    if (demo.isNotEmpty()) lines.add("Patient (De-identified): ${demo.joinToString(", ")}")

    val vitals = listOfNotNull(
      bloodPressure.takeIf { it.isNotBlank() }?.let { "BP $it" },
      pulseRate.takeIf { it.isNotBlank() }?.let { "PR $it" },
      tempFahrenheit.takeIf { it.isNotBlank() }?.let { "Temp ${it}°F" },
      spo2Percent.takeIf { it.isNotBlank() }?.let { "SpO2 ${it}%" },
      rbsMgDl.takeIf { it.isNotBlank() }?.let { "RBS $it mg/dL" }
    )
    if (vitals.isNotEmpty()) lines.add("Vitals: ${vitals.joinToString(" | ")}")

    if (allergies.isNotEmpty()) {
      lines.add("DRUG ALLERGIES: ${allergies.joinToString(", ")}")
    } else {
      lines.add("Drug Allergies: None recorded")
    }
    if (chronicDiseases.isNotEmpty()) {
      lines.add("Chronic Conditions / PMH: ${chronicDiseases.joinToString(", ")}")
    }

    if (includeHistoryAndExam) {
      if (chiefComplaintAndHistory.isNotBlank()) {
        lines.add("\n[HISTORY / CHIEF COMPLAINT]\n${chiefComplaintAndHistory.trim()}")
      }
      if (examNotes.isNotBlank()) {
        lines.add("\n[PHYSICAL EXAMINATION / OBJECTIVE]\n${examNotes.trim()}")
      }
      if (pastVisitHistory.isNotEmpty()) {
        lines.add("\n[RECENT PAST CLINIC VISITS]\n${pastVisitHistory.joinToString("\n") { "  • $it" }}")
      }
      if (diagnoses.isNotEmpty()) {
        lines.add("\nWorking Diagnoses: ${diagnoses.joinToString(", ")}")
      }
      if (assessmentSummary.isNotBlank()) {
        lines.add("Clinical Assessment: ${assessmentSummary.trim()}")
      }
      if (planSummary.isNotBlank()) {
        lines.add("Initial Plan: ${planSummary.trim()}")
      }
    }

    if (includeInvestigationsAndLabs) {
      if (labResultsSummary.isNotEmpty()) {
        lines.add("\n[LABORATORY & INVESTIGATION RESULTS]\n${labResultsSummary.joinToString("\n") { "  • $it" }}")
      }
      if (pendingInvestigations.isNotEmpty()) {
        lines.add("\nOrdered / Suggested Investigations: ${pendingInvestigations.joinToString(", ")}")
      }
    }

    if (includeCurrentTreatment) {
      if (currentPrescriptions.isNotEmpty()) {
        lines.add("\n[CURRENT PRESCRIPTIONS (Rx)]\n${currentPrescriptions.joinToString("\n") { "  - $it" }}")
      }
      if (proceduresAndTreatments.isNotEmpty()) {
        lines.add("\n[INJECTIONS / IV / PROCEDURES ORDERED]\n${proceduresAndTreatments.joinToString("\n") { "  - $it" }}")
      }
    }
    return lines.joinToString("\n")
  }
}

data class EmergencyProtocolItem(
  val id: String,
  val title: String,
  val myanmarTitle: String,
  val redFlags: String,
  val weightBasedFormula: (Double) -> List<String>,
  val steps: List<String>
)

object ClinicEmergencyProtocols {
  val all: List<EmergencyProtocolItem> = listOf(
    EmergencyProtocolItem(
      id = "anaphylaxis",
      title = "Anaphylaxis",
      myanmarTitle = "ပြင်းထန်ဓာတ်မတည့် Shock (Anaphylaxis)",
      redFlags = "Sudden hypotension, stridor/wheeze, angioedema, generalized urticaria after drug/food",
      weightBasedFormula = { wt ->
        val adrMg = (wt * 0.01).coerceIn(0.05, 0.5)
        val adrMl = adrMg // 1:1000 = 1 mg/ml
        val nsBolus = (wt * 20.0).coerceAtMost(1000.0)
        val hydroMg = when {
          wt < 10 -> 25.0
          wt < 25 -> 50.0
          wt < 45 -> 100.0
          else -> 200.0
        }
        val cpmMg = if (wt < 12) 2.5 else if (wt < 35) 5.0 else 10.0
        listOf(
          String.format(Locale.US, "Adrenaline 1:1000 (1 mg/mL) IM anterolateral thigh: %.2f mL (%.2f mg) q5-15min PRN", adrMl, adrMg),
          String.format(Locale.US, "0.9%% Normal Saline IV rapid bolus (if hypotensive): %.0f mL (20 mL/kg)", nsBolus),
          String.format(Locale.US, "Hydrocortisone IV slow: %.0f mg", hydroMg),
          String.format(Locale.US, "Chlorpheniramine (CPM) IM/slow IV: %.1f mg", cpmMg)
        )
      },
      steps = listOf(
        "1. Stop suspected allergen immediately; call for help; lie flat with legs elevated (unless respiratory distress).",
        "2. IM Adrenaline 1:1000 into mid-outer thigh immediately (DO NOT delay for antihistamine/steroid).",
        "3. High-flow Oxygen 10–15 L/min via non-rebreather mask; prepare airway/IV access.",
        "4. Repeat IM Adrenaline every 5–15 min if symptoms/hypotension persist.",
        "5. Give NS 20 mL/kg bolus, IV Hydrocortisone + CPM; observe ≥ 4–6 hours / transfer to Hospital."
      )
    ),
    EmergencyProtocolItem(
      id = "acute_asthma",
      title = "Acute Severe Asthma / Bronchospasm",
      myanmarTitle = "ပြင်းထန်ပန်းနာရင်ကျပ် (Acute Asthma / COPD)",
      redFlags = "SpO2 < 92%, cannot complete sentences, silent chest, RR > 30, exhaustion",
      weightBasedFormula = { wt ->
        val salbMg = if (wt < 20) 2.5 else 5.0
        val predMg = (wt * 1.0).coerceIn(10.0, 50.0)
        val hydroMg = (wt * 4.0).coerceIn(50.0, 100.0)
        val mgSo4G = if (wt >= 40) "2 g IV over 20 min (if life-threatening)" else String.format(Locale.US, "%.0f mg IV (40 mg/kg) over 20 min", (wt * 40.0).coerceAtMost(2000.0))
        listOf(
          String.format(Locale.US, "Salbutamol Nebulizer: %.1f mg + Ipratropium 0.25-0.5 mg q20min x 3 doses (O2 driven)", salbMg),
          String.format(Locale.US, "Prednisolone PO: %.0f mg stat OR Hydrocortisone IV: %.0f mg stat", predMg, hydroMg),
          "Refractory / Life-threatening: Magnesium Sulfate $mgSo4G"
        )
      },
      steps = listOf(
        "1. Sit patient upright; Oxygen to keep SpO2 94–98% (or 88–92% if known COPD).",
        "2. Back-to-back Salbutamol + Ipratropium nebulization (every 20 min x 3 in 1st hour).",
        "3. Early systemic corticosteroid (Oral Prednisolone or IV Hydrocortisone) — takes 4 hr for full effect.",
        "4. Check response at 15–30 min; refer immediately if poor response, exhaustion, or rising CO2."
      )
    ),
    EmergencyProtocolItem(
      id = "hypoglycemia",
      title = "Severe Hypoglycemia",
      myanmarTitle = "သွေးတွင်းသကြားဓာတ် အလွန်ကျခြင်း (Hypoglycemia)",
      redFlags = "RBS < 70 mg/dL (< 54 urgent) + confusion, seizure, or coma",
      weightBasedFormula = { wt ->
        val d10ChildMl = (wt * 2.0).coerceAtMost(250.0)
        val d50AdultMl = if (wt >= 40) "25–50 mL IV slow (or D10% 150–250 mL)" else String.format(Locale.US, "D10%% IV %.0f mL (2 mL/kg) slow bolus", d10ChildMl)
        listOf(
          "IV Dextrose: $d50AdultMl",
          "If NO IV access & conscious: 15–20 g fast-acting oral glucose (3–4 tsp sugar / juice)",
          "Re-check RBS at 15 min; repeat bolus if still < 70 mg/dL, then start D5%/D10% infusion."
        )
      },
      steps = listOf(
        "1. Confirm RBS immediately; protect airway if drowsy/unconscious (lateral recovery position; DO NOT give oral food/drink if altered consciousness).",
        "2. Give IV Dextrose bolus per weight; flush vein carefully (D50% is hypertonic/vesicant).",
        "3. Re-check RBS after 15 minutes; give oral complex carb meal once fully awake.",
        "4. If on Sulfonylurea (e.g. Glibenclamide) or long-acting insulin: monitor/admit for recurrent hypoglycemia."
      )
    ),
    EmergencyProtocolItem(
      id = "seizure",
      title = "Status Epilepticus / Acute Seizure",
      myanmarTitle = "တက်ခြင်း / မရပ်ဘဲဆက်တိုက်တက်ခြင်း",
      redFlags = "Seizure > 5 minutes or recurrent seizures without regaining consciousness",
      weightBasedFormula = { wt ->
        val diazIvMg = (wt * 0.25).coerceAtMost(10.0)
        val diazPrMg = (wt * 0.5).coerceAtMost(20.0)
        val levetiracetamMg = (wt * 40.0).coerceAtMost(3000.0)
        listOf(
          String.format(Locale.US, "Diazepam IV slow (max 2 mg/min): %.1f mg (0.25 mg/kg, max 10 mg)", diazIvMg),
          String.format(Locale.US, "OR Diazepam Rectal (no IV): %.1f mg (0.5 mg/kg, max 20 mg)", diazPrMg),
          String.format(Locale.US, "2nd-line if persists >10 min: Levetiracetam %.0f mg IV (40 mg/kg) over 10 min OR Phenobarbitone 15-20 mg/kg", levetiracetamMg)
        )
      },
      steps = listOf(
        "1. Turn patient to left lateral position; suction airway if needed; high-flow O2; protect head; DO NOT force anything into mouth.",
        "2. Check RBS immediately (rule out hypoglycemia!).",
        "3. If seizure > 5 min: give Diazepam IV slow or Rectal (or IM Midazolam if available). Watch for respiratory depression.",
        "4. Repeat 1 dose after 5 min if still seizing, then arrange urgent hospital referral with airway support."
      )
    ),
    EmergencyProtocolItem(
      id = "dss",
      title = "Dengue Shock / Warning Signs",
      myanmarTitle = "သွေးလွန်တုပ်ကွေး Shock (DHF / DSS)",
      redFlags = "Severe abdominal pain, persistent vomiting, mucosal bleed, restlessness/lethargy, narrow PP <= 20 mmHg, rising HCT + rapid PLT drop",
      weightBasedFormula = { wt ->
        val bolus10 = wt * 10.0
        val bolus20 = wt * 20.0
        val maint = when {
          wt <= 10 -> wt * 4.0
          wt <= 20 -> 40.0 + (wt - 10) * 2.0
          else -> 60.0 + (wt - 20) * 1.0
        }
        listOf(
          String.format(Locale.US, "Compensated Shock (Ringer Lactate / 0.9%% NS): %.0f–%.0f mL over 1 hour (10–20 mL/kg/hr)", bolus10, bolus20),
          String.format(Locale.US, "Decompensated Shock (unrecordable BP): %.0f mL rapid bolus over 15–30 min (20 mL/kg)", bolus20),
          String.format(Locale.US, "Baseline Maintenance Rate (4-2-1 rule): ~%.0f mL/hr", maint)
        )
      },
      steps = listOf(
        "1. Obtain baseline HCT, CBC, RBS, vital signs + pulse pressure (SBP - DBP) & capillary refill time.",
        "2. AVOID NSAIDs / Aspirin / IM injections.",
        "3. If shock/warning signs: start isotonic crystalloid (RL or 0.9% NS) strictly per weight & titrate down q1–2h based on HCT, urine output (>= 0.5 mL/kg/hr), and vitals.",
        "4. Refer promptly to inpatient facility for continuous HCT & fluid monitoring (watch for fluid overload)."
      )
    ),
    EmergencyProtocolItem(
      id = "htn_emergency",
      title = "Hypertensive Emergency",
      myanmarTitle = "သွေးတိုးအရေးပေါ် (BP >= 180/120 + Organ Damage)",
      redFlags = "BP >= 180/120 with chest pain, dyspnea/pulmonary edema, focal neuro deficit, severe headache/papilledema, AKI",
      weightBasedFormula = { _ ->
        listOf(
          "Target BP reduction (NOT Stroke): Reduce MAP by max 15–25% in 1st hour (DO NOT drop abruptly to normal!)",
          "Hypertensive Urgency (NO organ damage): Gradual oral control over 24–48 hours (Amlodipine/Captopril/Losartan; AVOID sublingual Nifedipine!)",
          "Acute Ischemic Stroke rule: Do NOT lower BP unless > 220/120 mmHg (or > 185/110 if thrombolysis candidate)."
        )
      },
      steps = listOf(
        "1. Repeat BP both arms after 5 min rest; check focal neuro signs, heart/lungs, ECG, RBS, urine/creatinine.",
        "2. NEVER give Sublingual Nifedipine (causes precipitous cerebral/coronary ischemia!).",
        "3. True Emergency (pulmonary edema / ACS / aortic dissection / encephalopathy): stabilize airway/O2 + IV therapy & immediate hospital transfer."
      )
    ),
    EmergencyProtocolItem(
      id = "dka",
      title = "Diabetic Ketoacidosis (DKA) Initial Stabilization",
      myanmarTitle = "ဆီးချိုအဆိပ်တက်ခြင်း (DKA)",
      redFlags = "RBS > 250 mg/dL, Kussmaul rapid deep breathing, fruity breath, vomiting/abdominal pain, dehydration",
      weightBasedFormula = { wt ->
        val nsHour1 = (wt * 15.0).coerceIn(250.0, 1000.0)
        val insulinPerHr = wt * 0.1
        listOf(
          String.format(Locale.US, "1st Hour 0.9%% Normal Saline (if no cardiac failure): %.0f mL over 1 hour (15–20 mL/kg)", nsHour1),
          String.format(Locale.US, "Regular Insulin IV Infusion (ONLY after checking K+ >= 3.3 mmol/L): %.1f Units/hr (0.1 U/kg/hr)", insulinPerHr),
          "CRITICAL: If serum K+ < 3.3 mmol/L, HOLD insulin and replace Potassium first!"
        )
      },
      steps = listOf(
        "1. Check RBS, urine/blood ketones, electrolytes (especially K+), ECG, infection trigger (UTI/pneumonia).",
        "2. Start IV 0.9% NS hydration immediately to restore tissue perfusion.",
        "3. Refer to hospital HDU/ICU for hourly RBS, electrolyte-guided K+ replacement, and insulin infusion."
      )
    ),
    EmergencyProtocolItem(
      id = "acs_pulm_edema",
      title = "Suspected ACS / Acute Pulmonary Edema",
      myanmarTitle = "နှလုံးသွေးကြောပိတ် / အဆုတ်ရေဝင် အရေးပေါ်",
      redFlags = "Crushing chest pain > 15 min, diaphoresis, pink frothy sputum, bilateral basal crackles, SpO2 < 90%",
      weightBasedFormula = { _ ->
        listOf(
          "Aspirin 300 mg PO chewed stat (if no allergy / active GI bleed / aortic dissection)",
          "Clopidogrel 300 mg PO stat (if ACS suspected and not high bleed risk)",
          "GTN 0.4–0.5 mg SL q5min x 3 ONLY IF SBP > 90–100 mmHg (CONTRAINDICATED in RV infarct / PDE-5 use)",
          "Acute Pulmonary Edema: Sit upright + O2 (keep SpO2 > 94%) + IV Furosemide 40–80 mg slow"
        )
      },
      steps = listOf(
        "1. Immediate 12-lead ECG within 10 minutes + vitals + SpO2 + RBS.",
        "2. Give Aspirin 300 mg chewed stat (if ACS and no contraindication); check BP before GTN.",
        "3. Urgent ambulance/hospital transfer for PCI / Thrombolysis / CCU."
      )
    )
  )
}

object ClinicAiService {
  fun buildConsultationContext(
    patient: Patient,
    record: ConsultationRecord? = null,
    labOrders: List<LabOrder> = emptyList(),
    pastConsultations: List<ConsultationRecord> = emptyList(),
    treatmentCards: List<TreatmentCard> = emptyList(),
    vitalsOverride: VitalSigns? = null
  ): ClinicAiConsultationContext {
    val vitals = vitalsOverride ?: record?.vitals?.takeIf {
      it.bloodPressure.isNotBlank() || it.pulseRate > 0 || it.weightKg > 0.0
    } ?: patient.vitals

    val matchingLabs = labOrders
      .filter { ord ->
        val idMatches = patient.id.isNotBlank() && patient.id != "WALK-IN" && ord.patientId == patient.id
        val hnMatches = patient.hn.isNotBlank() && !patient.hn.equals("WALK-IN", ignoreCase = true) && ord.patientHn.equals(patient.hn, ignoreCase = true)
        idMatches || hnMatches
      }
      .sortedByDescending { "${it.orderDate} ${it.orderTime}" }
      .take(4)

    val labSummaries = mutableListOf<String>()
    matchingLabs.forEach { ord ->
      ord.items.forEach { item ->
        val filledParams = item.parameters.filter { it.result.isNotBlank() }
        if (filledParams.isNotEmpty()) {
          val paramsStr = filledParams.take(24).joinToString("; ") { p ->
            val unitStr = if (p.unit.isNotBlank()) " ${p.unit}" else ""
            val flagStr = if (p.flag.isNotBlank() && !p.flag.equals("Normal", true)) " [${p.flag}]" else ""
            val refStr = if (p.referenceRange.isNotBlank()) " (Ref: ${p.referenceRange})" else ""
            "${p.name}: ${p.result}$unitStr$flagStr$refStr"
          }
          val rem = if (item.remarks.isNotBlank()) " | Note: ${item.remarks}" else ""
          labSummaries.add("${item.testName} (${ord.orderDate}): $paramsStr$rem")
        } else if (item.remarks.isNotBlank()) {
          labSummaries.add("${item.testName} (${ord.orderDate}): ${item.remarks}")
        } else {
          val statusTag = if (item.isCompleted) "Completed (see slip)" else ord.status.name
          labSummaries.add("${item.testName} (${ord.orderDate}) [$statusTag]")
        }
      }
    }

    val pastSummaries = pastConsultations
      .filterNot { it.id == record?.id }
      .sortedByDescending { it.timestamp }
      .take(2)
      .mapNotNull { prev ->
        val date = prev.timestamp.take(10)
        val diag = prev.diagnosisList.ifEmpty {
          listOfNotNull(prev.assessment.takeIf { it.isNotBlank() })
        }.joinToString(", ")
        val rx = prev.prescriptions.take(5).joinToString(", ") { "${it.name} ${it.dosage}".trim() }
        val comp = prev.subjective.replace("\n", " ").take(120)
        val parts = listOfNotNull(
          date.takeIf { it.isNotBlank() },
          diag.takeIf { it.isNotBlank() }?.let { "Dx: $it" },
          comp.takeIf { it.isNotBlank() }?.let { "Hx: $it" },
          rx.takeIf { it.isNotBlank() }?.let { "Rx: $it" }
        )
        parts.takeIf { it.isNotEmpty() }?.joinToString(" | ")
      }

    val matchingCards = treatmentCards.filter { tc ->
      val idMatch = patient.id.isNotBlank() && tc.patientId == patient.id
      val hnMatch = patient.hn.isNotBlank() && !patient.hn.equals("WALK-IN", ignoreCase = true) && tc.patientHn.equals(patient.hn, ignoreCase = true)
      !tc.isDiscontinued && (idMatch || hnMatch)
    }
    val procTreatments = mutableListOf<String>()
    record?.selectedProcedures?.forEach { proc ->
      procTreatments.add("Procedure: ${proc.name}")
    }
    val seenCards = HashSet<String>()
    (record?.draftTreatmentCards.orEmpty() + matchingCards).forEach { tc ->
      val key = "${tc.medicationName}|${tc.route.name}|${tc.frequency}"
      if (seenCards.add(key)) {
        val doseStr = if (tc.dosage.isNotBlank()) " ${tc.dosage}" else ""
        procTreatments.add("Treatment: ${tc.medicationName}$doseStr (${tc.route.name}, ${tc.frequency}, ${tc.totalSessions} sessions)")
      }
    }

    val recHistory = buildString {
      val mainSubj = record?.subjective?.trim().orEmpty()
      val regComplaint = patient.chiefComplaint.trim()
      val followReason = if (patient.isFollowUp) patient.followUpReason.trim() else ""
      if (followReason.isNotBlank()) append("Follow-up Reason: $followReason\n")
      if (mainSubj.isNotBlank()) {
        append(mainSubj)
      } else if (regComplaint.isNotBlank()) {
        append(regComplaint)
      }
      if (patient.notes.isNotBlank() && !mainSubj.contains(patient.notes)) {
        if (isNotEmpty()) append("\n")
        append("Registration Note: ${patient.notes.trim()}")
      }
    }.trim()

    val recExam = record?.let { r ->
      r.objective.ifBlank { r.canvasNotes }.trim()
    }.orEmpty()

    return ClinicAiConsultationContext(
      patientLabel = "OPD Case • ${patient.formattedAgeShort} ${patient.gender.name}",
      ageText = patient.formattedAgeLong,
      gender = patient.gender.name,
      weightKg = vitals.weightKg.takeIf { it > 0.0 },
      bloodType = patient.bloodType,
      bloodPressure = vitals.bloodPressure,
      pulseRate = if (vitals.pulseRate > 0) vitals.pulseRate.toString() else "",
      tempFahrenheit = vitals.formattedTemperatureF,
      spo2Percent = if (vitals.oxygenSaturation > 0) vitals.oxygenSaturation.toString() else "",
      rbsMgDl = vitals.rbs?.takeIf { it > 0.0 }?.toInt()?.toString().orEmpty(),
      allergies = patient.effectiveAllergies,
      chronicDiseases = patient.chronicDiseases,
      chiefComplaintAndHistory = recHistory,
      examNotes = recExam,
      assessmentSummary = record?.assessment.orEmpty(),
      planSummary = record?.plan.orEmpty(),
      diagnoses = record?.diagnosisList.orEmpty(),
      currentPrescriptions = record?.prescriptions.orEmpty().map { d ->
        "${d.fullDisplayName} ${d.dosage} ${d.frequency} (${d.duration})".trim()
      },
      pendingInvestigations = record?.suggestedInvestigations.orEmpty(),
      labResultsSummary = labSummaries,
      proceduresAndTreatments = procTreatments,
      pastVisitHistory = pastSummaries
    )
  }

  fun buildDeidentifiedPrompt(
    ctx: ClinicAiConsultationContext?,
    question: String,
    matchingSnippets: List<ClinicKnowledgeSnippet>,
    includeClinicStock: Boolean,
    medicines: List<Medicine>,
    language: AiResponseLanguage,
    includeHistoryAndExam: Boolean = true,
    includeInvestigationsAndLabs: Boolean = true,
    includeCurrentTreatment: Boolean = true
  ): String {
    val sb = StringBuilder()
    sb.append("You are an evidence-based Clinic Assistant AI helping a general practice physician in Myanmar.\n")
    sb.append("Language Requirement: ${language.instruction}\n")
    sb.append("Clinical Rules: Be concise and practical. Highlight red flags, pediatric/weight or renal dose adjustments, abnormal lab interpretation, and drug allergy/interaction alerts. Cite source/guideline year when known. Never fabricate patient identity.\n\n")

    if (ctx != null) {
      val summary = ctx.toDeidentifiedSummary(
        includeHistoryAndExam = includeHistoryAndExam,
        includeInvestigationsAndLabs = includeInvestigationsAndLabs,
        includeCurrentTreatment = includeCurrentTreatment
      )
      if (summary.isNotBlank()) {
        sb.append("=== PATIENT CLINICAL CONTEXT (DE-IDENTIFIED) ===\n")
        sb.append(summary).append("\n\n")
      }
    }

    if (matchingSnippets.isNotEmpty()) {
      sb.append("=== CLINIC KNOWLEDGE LIBRARY EXCERPTS ===\n")
      matchingSnippets.take(4).forEach { sn ->
        sb.append("[${sn.title} — ${sn.sourceNote}]\n${sn.content.take(1500)}\n\n")
      }
    }

    if (includeClinicStock && medicines.isNotEmpty()) {
      val inStock = medicines
        .filter { it.totalStock > 0.0 }
        .sortedBy { it.name.lowercase(Locale.US) }
        .take(80)
      if (inStock.isNotEmpty()) {
        sb.append("=== AVAILABLE CLINIC PHARMACY STOCK (Prefer matching generics/brands when suggesting Rx) ===\n")
        sb.append(
          inStock.joinToString("; ") { m ->
            val gen = if (m.genericName.isNotBlank()) " (${m.genericName})" else ""
            "${m.name}$gen [${m.dosageForm}, ${m.totalStockDisplay} ${m.unitType}]"
          }
        ).append("\n\n")
      }
    }

    sb.append("=== PHYSICIAN QUESTION ===\n")
    sb.append(question.trim())
    return sb.toString()
  }

  fun readAttachmentMetadata(context: Context, uri: Uri): ClinicAiAttachment? {
    return try {
      val cr = context.contentResolver
      val mime = cr.getType(uri) ?: "application/pdf"
      var name = "Selected File"
      var size = 0L
      cr.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { cursor ->
        if (cursor.moveToFirst()) {
          val nIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
          val sIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
          if (nIdx >= 0) name = cursor.getString(nIdx) ?: name
          if (sIdx >= 0 && !cursor.isNull(sIdx)) size = cursor.getLong(sIdx)
        }
      }
      ClinicAiAttachment(uri.toString(), name, mime, size)
    } catch (_: Exception) {
      null
    }
  }

  private fun readUriBase64(context: Context, uriStr: String, maxBytes: Long = 15L * 1024 * 1024): Pair<String?, String?> {
    return try {
      val uri = Uri.parse(uriStr)
      val cr = context.contentResolver
      cr.openInputStream(uri)?.use { input ->
        val baos = ByteArrayOutputStream()
        val buf = ByteArray(16384)
        var total = 0L
        while (true) {
          val r = input.read(buf)
          if (r <= 0) break
          total += r
          if (total > maxBytes) {
            return null to "ဖိုင်အရွယ်အစား 15 MB ထက်ကျော်လွန်နေပါသည် (API inline limit) — Google Drive / NotebookLM Shortcut ဖြင့် တွဲသုံးပါ။"
          }
          baos.write(buf, 0, r)
        }
        Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP) to null
      } ?: (null to "ရွေးချယ်ထားသော ဖိုင်ကို ဖတ်၍မရပါ")
    } catch (e: Exception) {
      null to "ဖိုင်ဖတ်ရာတွင် အမှားဖြစ်နေပါသည်: ${e.message}"
    }
  }

  suspend fun queryGeminiApi(
    context: Context,
    config: ClinicAiConfig,
    fullPrompt: String,
    attachment: ClinicAiAttachment? = null
  ): ClinicAiMessage = withContext(Dispatchers.IO) {
    val cleanKey = config.apiKey.trim()
    if (cleanKey.isBlank()) {
      return@withContext ClinicAiMessage(
        isUser = false,
        text = "⚙️ Gemini API Key မထည့်ရသေးပါ။\n\n• API Key မသုံးသေးဘဲ သုံးလိုပါက 'Copy Prompt & Open Gemini / NotebookLM' ခလုတ်ကိုနှိပ်ပြီး ဆရာ့ Gemini Pro App ထဲ တန်းပို့မေးနိုင်ပါသည်။\n• App ထဲတွင် တိုက်ရိုက်မေးလိုပါက Settings Tab တွင် aistudio.google.com မှ Free API Key ထည့်ပေးပါ။",
        isError = true
      )
    }

    var base64Data: String? = null
    if (attachment != null) {
      val (encoded, errMsg) = readUriBase64(context, attachment.uriString)
      if (errMsg != null) {
        return@withContext ClinicAiMessage(isUser = false, text = errMsg, isError = true)
      }
      base64Data = encoded
    }

    try {
      val requestedModel = normalizeModelId(config.modelName).ifBlank { "gemini-2.5-flash" }
      var activeModel = requestedModel
      var usedSearch = config.enableGoogleSearch

      var (statusCode, rawBody) = executeGenerateContentRequest(
        cleanKey = cleanKey,
        modelId = activeModel,
        fullPrompt = fullPrompt,
        attachment = attachment,
        base64Data = base64Data,
        useGoogleSearch = usedSearch
      )

      // Some preview/legacy models reject google_search tool with 400; retry cleanly without Search tool.
      if (statusCode == 400 && usedSearch) {
        usedSearch = false
        val retryNoSearch = executeGenerateContentRequest(
          cleanKey = cleanKey,
          modelId = activeModel,
          fullPrompt = fullPrompt,
          attachment = attachment,
          base64Data = base64Data,
          useGoogleSearch = false
        )
        statusCode = retryNoSearch.first
        rawBody = retryNoSearch.second
      }

      // If model name returns HTTP 404 (not enabled/deprecated/alias unavailable),
      // query ListModels on this API key & try multiple distinct active models until one succeeds.
      var modelFetchDiag: String? = null
      val triedModels = linkedSetOf(activeModel)
      if (statusCode == 404) {
        val (availableModels, fetchErr) = fetchAvailableModels(cleanKey)
        modelFetchDiag = fetchErr
        val orderedCandidates = buildCandidateSequence(availableModels, requestedModel)
          .filterNot { it.id in triedModels }
          .take(8)

        for (candidate in orderedCandidates) {
          activeModel = candidate.id
          triedModels.add(activeModel)
          usedSearch = config.enableGoogleSearch
          val retryModel = executeGenerateContentRequest(
            cleanKey = cleanKey,
            modelId = activeModel,
            fullPrompt = fullPrompt,
            attachment = attachment,
            base64Data = base64Data,
            useGoogleSearch = usedSearch
          )
          statusCode = retryModel.first
          rawBody = retryModel.second

          if (statusCode == 400 && usedSearch) {
            usedSearch = false
            val retryFallbackNoSearch = executeGenerateContentRequest(
              cleanKey = cleanKey,
              modelId = activeModel,
              fullPrompt = fullPrompt,
              attachment = attachment,
              base64Data = base64Data,
              useGoogleSearch = false
            )
            statusCode = retryFallbackNoSearch.first
            rawBody = retryFallbackNoSearch.second
          }

          if (statusCode in 200..299 || statusCode == 401 || statusCode == 403 || statusCode == 429) {
            break
          }
        }

        // Last-resort fallback: try stable /v1 endpoint without tools if all /v1beta attempts returned 404
        if (statusCode == 404) {
          val v1Model = orderedCandidates.firstOrNull()?.id ?: requestedModel
          usedSearch = false
          val v1Res = executeGenerateContentRequest(
            cleanKey = cleanKey,
            modelId = v1Model,
            fullPrompt = fullPrompt,
            attachment = attachment,
            base64Data = base64Data,
            useGoogleSearch = false,
            apiVersion = "v1"
          )
          if (v1Res.first in 200..299) {
            activeModel = v1Model
            statusCode = v1Res.first
            rawBody = v1Res.second
          }
        }
      }

      if (statusCode !in 200..299) {
        val friendlyError = when (statusCode) {
          400 -> "Request/Attachment format မမှန်ပါ (သို့) ဤ Model ($activeModel) တွင် File format မထောက်ပံ့ပါ။\n(${rawBody.take(280)})"
          401, 403 -> "API Key မမှန်ပါ သို့မဟုတ် ခွင့်ပြုချက်မရှိပါ။ Settings Tab တွင် Key ကို ပြန်စစ်ပေးပါ။"
          404 -> buildString {
            append("Model '${triedModels.joinToString(", ")}' တို့တွင် 404 ပြန်နေပါသည်။\n")
            append("Settings Tab ရှိ '🔍 Test Key & Load Active Models' ကို နှိပ်၍ စမ်းသပ်ရွေးချယ်ပေးပါ။")
            if (!modelFetchDiag.isNullOrBlank()) {
              append("\n[Models check: $modelFetchDiag]")
            } else if (rawBody.isNotBlank()) {
              append("\n(${rawBody.take(260)})")
            }
          }
          429 -> "⏱️ ယခုတစ်မိနစ်/တစ်နေ့ Free API Limit ပြည့်သွားပါပြီ။ ၁ မိနစ်စောင့်ပြီး ပြန်မေးပါ — သို့မဟုတ် 'Open Gemini Pro' ခလုတ်ဖြင့် Gemini App ထဲ တန်းပို့မေးနိုင်ပါသည်။"
          else -> "Gemini API Error ($statusCode): ${rawBody.take(300)}"
        }
        return@withContext ClinicAiMessage(isUser = false, text = friendlyError, isError = true)
      }

      val root = JSONObject(rawBody)
      val candidates = root.optJSONArray("candidates")
      if (candidates == null || candidates.length() == 0) {
        return@withContext ClinicAiMessage(
          isUser = false,
          text = "AI မှ အဖြေပြန်မရပါ (Blocked or empty response)။",
          isError = true
        )
      }

      val firstCand = candidates.getJSONObject(0)
      val respParts = firstCand.optJSONObject("content")?.optJSONArray("parts")
      val textSb = StringBuilder()
      if (respParts != null) {
        for (i in 0 until respParts.length()) {
          val pText = respParts.getJSONObject(i).optString("text", "")
          if (pText.isNotBlank()) {
            if (textSb.isNotEmpty()) textSb.append("\n")
            textSb.append(pText)
          }
        }
      }

      val citations = mutableListOf<String>()
      val grounding = firstCand.optJSONObject("groundingMetadata")
      val chunks = grounding?.optJSONArray("groundingChunks")
      if (chunks != null) {
        for (i in 0 until chunks.length()) {
          val web = chunks.getJSONObject(i).optJSONObject("web")
          if (web != null) {
            val title = web.optString("title", "").trim()
            val uri = web.optString("uri", "").trim()
            if (uri.isNotBlank()) {
              citations.add(if (title.isNotBlank()) "$title\n$uri" else uri)
            }
          }
        }
      }

      ClinicAiMessage(
        isUser = false,
        text = textSb.toString().ifBlank { "အဖြေမတွေ့ပါ။" },
        citations = citations.distinct().take(6),
        usedOnlineSearch = usedSearch && citations.isNotEmpty(),
        resolvedModelName = activeModel
      )
    } catch (e: Exception) {
      ClinicAiMessage(
        isUser = false,
        text = "🌐 အင်တာနက်ချိတ်ဆက်မှု မရပါ (Offline) — '🚨 Emergency' နှင့် '📚 Library' Tab များကို Offline ဖြင့် အသုံးပြုနိုင်ပါသည်။\n(${e.localizedMessage})",
        isError = true
      )
    }
  }

  private fun normalizeModelId(raw: String): String {
    return raw.trim()
      .removePrefix("models/")
      .substringBefore(":")
      .trim()
  }

  private fun executeGenerateContentRequest(
    cleanKey: String,
    modelId: String,
    fullPrompt: String,
    attachment: ClinicAiAttachment?,
    base64Data: String?,
    useGoogleSearch: Boolean,
    apiVersion: String = "v1beta",
    maxOutputTokens: Int? = null
  ): Pair<Int, String> {
    val cleanModel = normalizeModelId(modelId).ifBlank { "gemini-2.5-flash" }
    val endpoint = "https://generativelanguage.googleapis.com/$apiVersion/models/$cleanModel:generateContent"
    val conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
      requestMethod = "POST"
      connectTimeout = 20000
      readTimeout = 60000
      doOutput = true
      setRequestProperty("Content-Type", "application/json; charset=UTF-8")
      setRequestProperty("x-goog-api-key", cleanKey)
    }

    val parts = JSONArray()
    if (base64Data != null && attachment != null) {
      parts.put(
        JSONObject().apply {
          put(
            "inlineData",
            JSONObject().apply {
              put("mimeType", attachment.mimeType)
              put("data", base64Data)
            }
          )
        }
      )
    }
    parts.put(JSONObject().put("text", fullPrompt))

    val payload = JSONObject().apply {
      put(
        "contents",
        JSONArray().put(
          JSONObject().apply {
            put("role", "user")
            put("parts", parts)
          }
        )
      )
      if (useGoogleSearch) {
        put("tools", JSONArray().put(JSONObject().put("google_search", JSONObject())))
      }
      put(
        "generationConfig",
        JSONObject().apply {
          put("temperature", 0.2)
          if (maxOutputTokens != null) {
            put("maxOutputTokens", maxOutputTokens)
          }
        }
      )
    }

    conn.outputStream.use { os ->
      os.write(payload.toString().toByteArray(Charsets.UTF_8))
    }

    val statusCode = conn.responseCode
    val rawBody = (if (statusCode in 200..299) conn.inputStream else conn.errorStream)
      ?.bufferedReader(Charsets.UTF_8)
      ?.use { it.readText() }
      .orEmpty()
    conn.disconnect()
    return statusCode to rawBody
  }

  private fun modelRankScore(rawId: String): Int {
    val id = normalizeModelId(rawId).lowercase(Locale.US)
    if (id == "gemini-flash-latest") return 400
    if (id == "gemini-pro-latest") return 385
    if (id == "gemini-flash-lite-latest") return 375

    val verMatch = Regex("""gemini-(\d+)(?:\.(\d+))?""").find(id)
    val major = verMatch?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 1
    val minor = verMatch?.groupValues?.getOrNull(2)?.toIntOrNull() ?: 0
    var score = major * 100 + minor * 10

    if (id.contains("flash")) score += 25
    else if (id.contains("pro")) score += 18

    if (id.contains("lite")) score -= 8
    if (id.contains("exp") || id.contains("preview") || id.contains("thinking")) score -= 12
    if (Regex("""-\d{2,4}""").containsMatchIn(id)) score -= 6 // prefer clean aliases over dated snapshots
    return score
  }

  private fun buildCandidateSequence(available: List<GeminiModelOption>, requestedModel: String): List<GeminiModelOption> {
    if (available.isEmpty()) return emptyList()
    val wantPro = requestedModel.contains("pro", ignoreCase = true)
    return available.sortedWith(
      compareByDescending<GeminiModelOption> { opt ->
        val base = modelRankScore(opt.id)
        val affinity = when {
          wantPro && opt.id.contains("pro", ignoreCase = true) -> 40
          !wantPro && opt.id.contains("flash", ignoreCase = true) -> 40
          else -> 0
        }
        base + affinity
      }.thenBy { it.id }
    )
  }

  suspend fun verifyWorkingModel(
    apiKey: String,
    available: List<GeminiModelOption>,
    preferredModelId: String
  ): Pair<GeminiModelOption?, String?> = withContext(Dispatchers.IO) {
    val cleanKey = apiKey.trim()
    if (cleanKey.isBlank() || available.isEmpty()) return@withContext null to "API Key နှင့် Models စာရင်း မရှိပါ"
    val cleanPreferred = normalizeModelId(preferredModelId)
    val ranked = buildCandidateSequence(available, cleanPreferred)
    val preferredOpt = available.firstOrNull { it.id.equals(cleanPreferred, ignoreCase = true) }
    val probeQueue = (listOfNotNull(preferredOpt) + ranked.filterNot { it.id.equals(cleanPreferred, ignoreCase = true) })
      .take(10)

    var lastErr: String? = null
    for (opt in probeQueue) {
      try {
        val (code, body) = executeGenerateContentRequest(
          cleanKey = cleanKey,
          modelId = opt.id,
          fullPrompt = "OK",
          attachment = null,
          base64Data = null,
          useGoogleSearch = false,
          maxOutputTokens = 2
        )
        if (code in 200..299) {
          return@withContext opt to null
        }
        lastErr = "HTTP $code (${opt.id}): ${body.take(160)}"
        if (code == 401 || code == 403 || code == 429) {
          return@withContext null to lastErr
        }
      } catch (e: Exception) {
        lastErr = "${opt.id}: ${e.localizedMessage}"
      }
    }
    null to (lastErr ?: "စမ်းသပ်သည့် Model များအားလုံး မအောင်မြင်ပါ")
  }

  suspend fun fetchAvailableModels(apiKey: String): Pair<List<GeminiModelOption>, String?> = withContext(Dispatchers.IO) {
    val cleanKey = apiKey.trim()
    if (cleanKey.isBlank()) {
      return@withContext emptyList<GeminiModelOption>() to "API Key မထည့်ရသေးပါ"
    }
    try {
      val endpoint = "https://generativelanguage.googleapis.com/v1beta/models?pageSize=100"
      val conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
        requestMethod = "GET"
        connectTimeout = 15000
        readTimeout = 20000
        setRequestProperty("x-goog-api-key", cleanKey)
      }
      val statusCode = conn.responseCode
      val rawBody = (if (statusCode in 200..299) conn.inputStream else conn.errorStream)
        ?.bufferedReader(Charsets.UTF_8)
        ?.use { it.readText() }
        .orEmpty()
      conn.disconnect()

      if (statusCode !in 200..299) {
        val msg = when (statusCode) {
          400, 401, 403 -> "API Key မမှန်ပါ သို့မဟုတ် Generative Language API ခွင့်ပြုချက်မရှိပါ (HTTP $statusCode)"
          else -> "HTTP $statusCode: ${rawBody.take(180)}"
        }
        return@withContext emptyList<GeminiModelOption>() to msg
      }

      val arr = JSONObject(rawBody).optJSONArray("models")
      if (arr == null || arr.length() == 0) {
        return@withContext emptyList<GeminiModelOption>() to "Active models စာရင်းမတွေ့ပါ"
      }

      val blockedTerms = listOf("tts", "image", "embedding", "aqa", "robotics", "computer-use", "veo", "imagen", "lyria", "native-audio")
      val list = mutableListOf<GeminiModelOption>()
      for (i in 0 until arr.length()) {
        val obj = arr.getJSONObject(i)
        val rawName = obj.optString("name", "")
        val id = normalizeModelId(rawName)
        if (id.isBlank()) continue
        if (!id.startsWith("gemini", ignoreCase = true)) continue
        if (blockedTerms.any { id.contains(it, ignoreCase = true) }) continue

        val methods = obj.optJSONArray("supportedGenerationMethods")
        var supportsGenerate = false
        if (methods != null) {
          for (j in 0 until methods.length()) {
            if (methods.optString(j) == "generateContent") {
              supportsGenerate = true
              break
            }
          }
        }
        if (!supportsGenerate) continue
        val display = obj.optString("displayName", id).ifBlank { id }
        list.add(GeminiModelOption(id = id, displayName = display))
      }

      val sorted = list.sortedWith(
        compareByDescending<GeminiModelOption> { modelRankScore(it.id) }.thenBy { it.id }
      )
      if (sorted.isEmpty()) {
        return@withContext emptyList<GeminiModelOption>() to "generateContent ထောက်ပံ့သည့် Gemini Model မတွေ့ပါ"
      }
      sorted to null
    } catch (e: Exception) {
      emptyList<GeminiModelOption>() to "အင်တာနက်ချိတ်ဆက်မှု မရပါ (${e.localizedMessage})"
    }
  }

  fun copyPromptAndOpenExternal(
    context: Context,
    promptText: String,
    targetUrl: String
  ): Boolean {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    clipboard.setPrimaryClip(ClipData.newPlainText("Shwe Khit Clinical AI Prompt", promptText))
    return try {
      val cleanUrl = targetUrl.trim().ifBlank { "https://gemini.google.com/app" }
      val intent = Intent(Intent.ACTION_VIEW, Uri.parse(cleanUrl)).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
      }
      context.startActivity(intent)
      true
    } catch (_: Exception) {
      false
    }
  }

  fun sharePromptExternally(
    context: Context,
    promptText: String
  ): Boolean {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    clipboard.setPrimaryClip(ClipData.newPlainText("Shwe Khit Clinical AI Prompt", promptText))
    return try {
      val sendIntent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_SUBJECT, "Clinical Case Consultation (De-identified)")
        putExtra(Intent.EXTRA_TEXT, promptText)
      }
      val chooser = Intent.createChooser(sendIntent, "Send Case Prompt to Gemini App / AI").apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
      }
      context.startActivity(chooser)
      true
    } catch (_: Exception) {
      false
    }
  }
}
