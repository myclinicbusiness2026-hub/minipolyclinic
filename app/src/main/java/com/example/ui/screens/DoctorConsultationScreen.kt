package com.example.ui.screens
import com.example.service.ai.ClinicAiConsultationContext
import com.example.ui.screens.ai.ClinicAiAssistantModal
import com.example.ui.screens.consultation.*
import com.example.ui.components.StructuredClinicalEditDialog
import com.example.ui.screens.treatment.*
import com.example.util.BurmeseDateUtils

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.example.model.*
import com.example.util.LabPrintHelper
import com.example.ui.components.A4AnatomyCanvasDialog
import com.example.ui.components.A4HandwritingNotesCanvasView
import com.example.ui.components.AllergyWarningBadge
import com.example.ui.components.ChronicDiseaseTrendsDialog
import com.example.ui.components.ClinicalDiagnosisSection
import com.example.ui.components.MedicalAttachmentsDialog
import com.example.ui.components.PatientSelectorDialog
import com.example.ui.components.ReferralFormModal
import com.example.ui.components.VaccinationTrackerDialog
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.foundation.horizontalScroll
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.drop
import com.example.ui.theme.*
import com.example.viewmodel.ClinicViewModel
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.UUID
import androidx.compose.foundation.BorderStroke

private fun calculateFollowUpDueDate(followUpText: String): String? {
  if (followUpText.isBlank() || followUpText.contains("PRN", ignoreCase = true) || followUpText.contains("မသက်သာမှ")) return null

  // 1. Check for explicit ISO Date pattern: [2026-10-25] or 2026-10-25
  val isoRegex = Regex("""\b(\d{4}-\d{2}-\d{2})\b""")
  val isoMatch = isoRegex.find(followUpText)
  if (isoMatch != null) {
    return isoMatch.value
  }

  // 2. Check for Burmese/English DD/MM/YYYY pattern: e.g. 25/10/2026 or ၂၅/၁၀/၂၀၂၆
  val normalized = followUpText
    .replace('၀', '0').replace('၁', '1').replace('၂', '2').replace('၃', '3').replace('၄', '4')
    .replace('၅', '5').replace('၆', '6').replace('၇', '7').replace('၈', '8').replace('၉', '9')
  val dmyRegex = Regex("""\b(\d{1,2})/(\d{1,2})/(\d{4})\b""")
  val dmyMatch = dmyRegex.find(normalized)
  if (dmyMatch != null) {
    val d = dmyMatch.groupValues[1].toIntOrNull() ?: 1
    val m = dmyMatch.groupValues[2].toIntOrNull() ?: 1
    val y = dmyMatch.groupValues[3].toIntOrNull() ?: 2026
    return String.format("%04d-%02d-%02d", y, m, d)
  }

  // 3. Duration keywords fallback
  val daysToAdd = when {
    followUpText.contains("Daily", ignoreCase = true) || followUpText.contains("နေ့စဉ်") || followUpText.contains("၁ ရက်") || followUpText.contains("မနက်ဖြန်") -> 1
    followUpText.contains("3 Days", ignoreCase = true) || followUpText.contains("၃ ရက်") -> 3
    followUpText.contains("5 Days", ignoreCase = true) || followUpText.contains("၅ ရက်") -> 5
    followUpText.contains("1 Week", ignoreCase = true) || followUpText.contains("၁ ပတ်") -> 7
    followUpText.contains("2 Weeks", ignoreCase = true) || followUpText.contains("၂ ပတ်") -> 14
    followUpText.contains("3 Weeks", ignoreCase = true) || followUpText.contains("၃ ပတ်") -> 21
    followUpText.contains("1 Month", ignoreCase = true) || followUpText.contains("၁ လ") -> 30
    followUpText.contains("2 Months", ignoreCase = true) || followUpText.contains("၂ လ") -> 60
    followUpText.contains("3 Months", ignoreCase = true) || followUpText.contains("၃ လ") -> 90
    followUpText.contains("6 Months", ignoreCase = true) || followUpText.contains("၆ လ") -> 180
    followUpText.contains("1 Year", ignoreCase = true) || followUpText.contains("၁ နှစ်") -> 365
    else -> 7
  }
  val cal = java.util.Calendar.getInstance()
  cal.add(java.util.Calendar.DAY_OF_YEAR, daysToAdd)
  return java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(cal.time)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DoctorConsultationScreen(
  viewModel: ClinicViewModel,
  onConsultationCompleted: () -> Unit,
  isReadOnly: Boolean = false
) {
  val context = LocalContext.current
  val patients by viewModel.patients.collectAsState()
  val medicines by viewModel.medicines.collectAsState()
  val procedures by viewModel.procedures.collectAsState()
  val vaccineRecords by viewModel.vaccineRecords.collectAsState()
  val selectedPatientId by viewModel.selectedPatientId.collectAsState()
  val clinicSettings by viewModel.clinicSettings.collectAsState()
  val users by viewModel.users.collectAsState()
  val currentUser by viewModel.currentUser.collectAsState()
  val selectedAttendingDoctor by viewModel.selectedAttendingDoctor.collectAsState()
  val labOrders by viewModel.labOrders.collectAsState()
  val invoices by viewModel.invoices.collectAsState()
  val lastConsultedPatientId by viewModel.lastConsultedPatientId.collectAsState()
  val customAttendingDoctor by viewModel.customAttendingDoctor.collectAsState()
  var showAttendingDoctorDialog by remember { mutableStateOf(false) }

  val effectiveDoctor = remember(selectedAttendingDoctor, customAttendingDoctor, currentUser, clinicSettings) {
    viewModel.getEffectiveDoctor()
  }

  val consultationQueuePatients = remember(patients) {
    patients.filter { it.status == QueueStatus.IN_CONSULTATION || it.status == QueueStatus.WAITING }
  }

  val activePatient = remember(patients, consultationQueuePatients, selectedPatientId) {
    if (!selectedPatientId.isNullOrBlank()) {
      patients.find { it.id == selectedPatientId } ?: consultationQueuePatients.firstOrNull()
    } else {
      consultationQueuePatients.firstOrNull()
    }
  }

  val patientId = activePatient?.id
  val patientHn = activePatient?.hn ?: ""
  val isFollowUpPatient = activePatient?.isFollowUp == true
  val followUpReasonText = activePatient?.followUpReason ?: ""
  val chiefComplaintText = activePatient?.chiefComplaint ?: ""

  val activeComplaint = remember(patientId, isFollowUpPatient, followUpReasonText, chiefComplaintText) {
    if (isFollowUpPatient && followUpReasonText.isNotBlank()) {
      followUpReasonText
    } else {
      chiefComplaintText
    }
  }

  // Stable Scroll States to prevent jumping
  val leftScrollState = rememberScrollState()
  val rightScrollState = rememberScrollState()
  val mobileScrollState = rememberScrollState()

  val draftConsultations by viewModel.draftConsultations.collectAsState()
  val consultations by viewModel.consultations.collectAsState()
  val recallingPatients by viewModel.recallingPatients.collectAsState()
  val recalledConsId = activePatient?.id?.let { recallingPatients[it] }
  val isRecallEditMode = activePatient != null && recallingPatients.containsKey(activePatient.id)
  val sessionKey = "${patientId ?: ""}_${recalledConsId ?: ""}"

  // Single memoized initial record retrieval (prefer recalled record in Recall Edit Mode)
  val activeDraft: ConsultationRecord? = remember(sessionKey) {
    if (activePatient == null) null
    else if (isRecallEditMode && !recalledConsId.isNullOrBlank()) {
      consultations.find { it.id == recalledConsId } ?: viewModel.getDraftConsultation(activePatient.id)
    } else {
      viewModel.getDraftConsultation(activePatient.id)
    }
  }

  // Mutable holder so DisposableEffect flushes order-independently when switching tabs
  val draftFlushHolder = remember(sessionKey) {
    object {
      var isDisposed = false
      var isDirty = false
      var latestSubjective = activeDraft?.subjective ?: ""
      var latestObjective = activeDraft?.objective?.ifBlank { activeDraft.canvasNotes } ?: ""
      var flushFn: ((String?, String?) -> Unit)? = null
    }
  }

  // Clinical Notes & SOAP State
  var subjective by remember(sessionKey) {
    val initialComplaint = if (activeDraft != null && activeDraft.subjective.isNotBlank()) {
      activeDraft.subjective
    } else {
      ""
    }
    mutableStateOf(initialComplaint)
  }
  var objective by remember(sessionKey) {
    mutableStateOf(activeDraft?.objective?.ifBlank { activeDraft.canvasNotes } ?: "")
  }
  var assessment by remember(sessionKey) {
    mutableStateOf(activeDraft?.assessment ?: "")
  }
  var plan by remember(sessionKey) {
    mutableStateOf(activeDraft?.plan ?: "")
  }

  // Editable Vitals State for Active Consultation
  val patientVitals = activePatient?.vitals
  var bpText by remember(sessionKey) { mutableStateOf(patientVitals?.bloodPressure ?: "120/80 mmHg") }
  var pulseText by remember(sessionKey) { mutableStateOf(patientVitals?.pulseRate?.toString() ?: "76") }
  var tempText by remember(sessionKey) {
    val t = patientVitals?.temperatureFahrenheit ?: 98.4
    mutableStateOf(String.format(java.util.Locale.US, "%.1f", t))
  }
  var spo2Text by remember(sessionKey) { mutableStateOf(patientVitals?.oxygenSaturation?.toString() ?: "98") }
  var weightText by remember(sessionKey) { mutableStateOf(patientVitals?.weightKg?.toString() ?: "62.5") }
  var rbsText by remember(sessionKey) {
    val rVal = patientVitals?.rbs
    val rStr = if (rVal == null) "" else if (rVal % 1.0 == 0.0) rVal.toInt().toString() else rVal.toString()
    mutableStateOf(rStr)
  }
  var isEditingVitals by remember(sessionKey) { mutableStateOf(false) }

  val selectedDiagnoses = remember(sessionKey) { mutableStateListOf<String>() }
  val prescribedDrugs = remember(sessionKey) { mutableStateListOf<PrescribedDrug>() }
  val selectedProcedures = remember(sessionKey) { mutableStateListOf<ProcedureItem>() }
  val selectedInvestigations = remember(sessionKey) { mutableStateListOf<String>() }
  val orderedTreatmentCards = remember(sessionKey) { mutableStateListOf<TreatmentCard>() }
  var showAddTreatmentOrderModal by remember { mutableStateOf(false) }
  var editingTreatmentIndex by remember { mutableStateOf<Int?>(null) }
  val initialConsultationFee = remember(clinicSettings.defaultConsultationFee, procedures) {
    val masterDocFee = procedures.find {
      it.name.contains("Consultation", ignoreCase = true) ||
      it.name.contains("Doctor Fee", ignoreCase = true) ||
      it.myanmarName.contains("ဆေးကုသခ", ignoreCase = true) ||
      it.category.contains("Consultation", ignoreCase = true)
    }?.standardFee
    if (masterDocFee != null && masterDocFee > 0.0) {
      masterDocFee.toInt().toString()
    } else if (clinicSettings.defaultConsultationFee > 0) {
      clinicSettings.defaultConsultationFee.toInt().toString()
    } else {
      "8000"
    }
  }
  var consultationFeeText by remember(sessionKey, initialConsultationFee) { mutableStateOf(initialConsultationFee) }
  var serviceFeeText by remember(sessionKey) { mutableStateOf("0") }
  var followUpAppointmentText by remember(sessionKey) { mutableStateOf("") }

  val defaultInstructions = """၁။ ဆရာဝန်ညွှန်ကြားသည့်အတိုင်း ဆေးများကို အချိန်မှန်၊ ရက်ပြည့်အောင် သောက်သုံးပါ။ ရေများများသောက်ပါ။
၂။ ပဋိဇီဝဆေး (Antibiotics) များကို ရောဂါသက်သာသော်လည်း ရက်ပြည့်အောင် ဆက်သောက်ပါ။
၃။ ဆေးသောက်ပြီး ဓါတ်မတည့်ခြင်း (သို့မဟုတ်) ထူးခြားသော လက္ခဏာများ ခံစားရပါက ဆေးခန်းသို့ ချက်ချင်း ပြန်လည်ပြသပါ။"""

  var patientInstructionsState by remember(sessionKey) { mutableStateOf(defaultInstructions) }
  var medicalLeaveState by remember(sessionKey) { mutableStateOf<MedicalLeaveRecord?>(null) }
  var referralState by remember(sessionKey) { mutableStateOf<ReferralRecord?>(null) }
  var showMedicalLeaveModal by remember { mutableStateOf(false) }
  var showReferralModal by remember { mutableStateOf(false) }
  var showInstructionsModal by remember { mutableStateOf(false) }

  // Modals & Anatomy Canvas state
  var showAddDrugModal by remember { mutableStateOf(false) }
  var showDiscardConfirmation by remember { mutableStateOf(false) }
  var showCustomProcedureModal by remember { mutableStateOf(false) }
  var showScribbleExpanded by remember { mutableStateOf(false) }
  var showPatientSelectorDialog by remember { mutableStateOf(false) }
  val attachmentsState = remember(sessionKey) { mutableStateListOf<MedicalAttachment>() }
  var showAttachmentsModal by remember { mutableStateOf(false) }
  var showTrendsModal by remember { mutableStateOf(false) }
  var showVaccinesModal by remember { mutableStateOf(false) }
  var showAiAssistantModal by remember { mutableStateOf(false) }
  var showConfirmSaveDialog by remember { mutableStateOf(false) }
  val anatomyStrokes = remember(sessionKey) { mutableStateListOf<DrawStroke>() }
  val drawingPagesState = remember(sessionKey) { mutableStateListOf<DrawingPage>() }
  var canvasNotesState by remember(sessionKey) { mutableStateOf("") }
  var anatomyPageCount by remember(sessionKey) { mutableStateOf(1) }
  var editingConsultation by remember { mutableStateOf<ConsultationRecord?>(null) }

  LaunchedEffect(sessionKey) {
    if (activePatient != null) {
      val recalledRecord = if (!recalledConsId.isNullOrBlank()) consultations.find { it.id == recalledConsId } else null
      val draft = viewModel.getDraftConsultation(activePatient.id)
      val lastCompleted = consultations.filter { it.patientId == activePatient.id }.maxByOrNull { it.timestamp }
      val targetRecord = if (isRecallEditMode) (recalledRecord ?: draft ?: lastCompleted) else (draft ?: lastCompleted)
      if (targetRecord != null) {
        val src = targetRecord
        if (src.subjective.isNotBlank()) {
          subjective = src.subjective
          draftFlushHolder.latestSubjective = src.subjective
        }
        val restoredNotes = src.objective.ifBlank { src.canvasNotes }
        if (restoredNotes.isNotBlank()) {
          objective = restoredNotes
          canvasNotesState = restoredNotes
          draftFlushHolder.latestObjective = restoredNotes
        }
        if (src.assessment.isNotBlank()) assessment = src.assessment
        if (src.plan.isNotBlank()) plan = src.plan
        if (src.patientInstructions.isNotBlank()) patientInstructionsState = src.patientInstructions
        if (src.medicalLeave != null) medicalLeaveState = src.medicalLeave
        if (src.referralRecord != null) referralState = src.referralRecord
        if (src.followUpAppointment.isNotBlank()) followUpAppointmentText = src.followUpAppointment
        if (isRecallEditMode || activeDraft != null) {
          val feeDouble = src.consultationFee
          if (feeDouble >= 0.0) {
            consultationFeeText = if (feeDouble % 1.0 == 0.0) feeDouble.toInt().toString() else feeDouble.toString()
          }
          val linkedSvc = invoices.find { it.consultationId == targetRecord.id }?.serviceFee ?: 0.0
          if (linkedSvc > 0.0) {
            serviceFeeText = if (linkedSvc % 1.0 == 0.0) linkedSvc.toInt().toString() else linkedSvc.toString()
          }
        }
        if (src.drawingPages.isNotEmpty()) {
          drawingPagesState.clear()
          drawingPagesState.addAll(src.drawingPages)
          if (src.drawingPages.first().strokes.isNotEmpty()) {
            anatomyStrokes.clear()
            anatomyStrokes.addAll(src.drawingPages.first().strokes)
          }
        }
        if (src.diagnosisList.isNotEmpty() && selectedDiagnoses.isEmpty()) {
          selectedDiagnoses.addAll(src.diagnosisList)
        }
        if (src.prescriptions.isNotEmpty() && prescribedDrugs.isEmpty()) {
          prescribedDrugs.addAll(src.prescriptions)
        }
        if (src.selectedProcedures.isNotEmpty() && selectedProcedures.isEmpty()) {
          selectedProcedures.addAll(src.selectedProcedures)
        }
        if (src.suggestedInvestigations.isNotEmpty() && selectedInvestigations.isEmpty()) {
          selectedInvestigations.addAll(src.suggestedInvestigations)
        }
        val mergedAtt = ((recalledRecord?.attachments ?: emptyList()) + (draft?.attachments ?: emptyList()) + src.attachments).distinctBy { it.id }
        if (mergedAtt.isNotEmpty() && attachmentsState.isEmpty()) {
          attachmentsState.addAll(mergedAtt)
        }
        if (src.draftTreatmentCards.isNotEmpty() && orderedTreatmentCards.isEmpty()) {
          orderedTreatmentCards.addAll(src.draftTreatmentCards)
        }
        // Fallback for recalled completed consultations whose injections are stored as invoice-linked TreatmentCards
        if (orderedTreatmentCards.isEmpty()) {
          val linkedInvId = invoices.find { it.consultationId == targetRecord.id }?.id
          if (!linkedInvId.isNullOrBlank()) {
            val linkedCards = viewModel.treatmentCards.value.filter { it.consultationInvoiceId == linkedInvId }
            if (linkedCards.isNotEmpty()) {
              orderedTreatmentCards.addAll(linkedCards)
            }
          }
        }
      }
      val pendingCards = viewModel.treatmentCards.value.filter {
        it.patientId == activePatient.id && !it.isFullyCompleted && !it.isDiscontinued && it.consultationInvoiceId.isNullOrBlank()
      }
      if (pendingCards.isNotEmpty() && orderedTreatmentCards.isEmpty()) {
        orderedTreatmentCards.addAll(pendingCards)
      }
    }
  }

  val flushDraftNow: (String?, String?) -> Unit = { subjOverride, objOverride ->
    val p = activePatient
    if (p != null && (p.status == QueueStatus.WAITING || p.status == QueueStatus.IN_CONSULTATION)) {
      val resolvedPages = if (drawingPagesState.isNotEmpty()) {
        drawingPagesState.toList()
      } else if (anatomyStrokes.isNotEmpty()) {
        listOf(DrawingPage(pageIndex = 0, strokes = anatomyStrokes.toMutableList()))
      } else {
        emptyList()
      }
      val effSubj = subjOverride ?: draftFlushHolder.latestSubjective.ifBlank { subjective }
      val effObj = objOverride ?: draftFlushHolder.latestObjective.ifBlank {
        if (objective.isNotBlank()) objective else canvasNotesState
      }
      val parsedTempF = tempText.toDoubleOrNull()
      val parsedTempC = if (parsedTempF != null && parsedTempF > 50.0) (parsedTempF - 32.0) * 5.0 / 9.0 else p.vitals.temperatureCelsius
      val liveDraftVitals = VitalSigns(
        bloodPressure = bpText.ifBlank { p.vitals.bloodPressure },
        pulseRate = pulseText.toIntOrNull() ?: p.vitals.pulseRate,
        temperatureCelsius = parsedTempC,
        oxygenSaturation = spo2Text.toIntOrNull() ?: p.vitals.oxygenSaturation,
        weightKg = weightText.toDoubleOrNull() ?: p.vitals.weightKg,
        rbs = rbsText.toDoubleOrNull() ?: p.vitals.rbs
      )
      viewModel.saveDraftClinicalNotes(
        patientId = p.id,
        patientName = p.name,
        subjective = effSubj,
        objective = effObj,
        assessment = assessment,
        plan = plan,
        diagnosisList = selectedDiagnoses.toList(),
        prescriptions = prescribedDrugs.toList(),
        selectedProcedures = selectedProcedures.toList(),
        suggestedInvestigations = selectedInvestigations.toList(),
        drawingPages = resolvedPages,
        canvasNotes = effObj,
        followUpAppointment = followUpAppointmentText,
        patientInstructions = patientInstructionsState,
        medicalLeave = medicalLeaveState,
        referralRecord = referralState,
        attachments = attachmentsState.toList(),
        vitals = liveDraftVitals,
        doctorNameOverride = effectiveDoctor.first,
        doctorDegreeOverride = effectiveDoctor.second,
        doctorSamaOverride = effectiveDoctor.third,
        treatmentOrders = orderedTreatmentCards.toList(),
        hasExplicitTreatmentOrders = true,
        hasExplicitConsultationLists = true
      )
    }
  }
  draftFlushHolder.flushFn = flushDraftNow
  draftFlushHolder.latestSubjective = subjective
  draftFlushHolder.latestObjective = if (objective.isNotBlank()) objective else canvasNotesState

  // Flush draft when leaving Consultation screen ONLY if clinical state actually changed
  DisposableEffect(sessionKey) {
    onDispose {
      draftFlushHolder.isDisposed = true
      if (draftFlushHolder.isDirty) {
        draftFlushHolder.flushFn?.invoke(null, null)
      }
    }
  }

  // Auto-save clinical notes draft using snapshotFlow (avoids allocating .toList() on every recomposition)
  LaunchedEffect(sessionKey) {
    snapshotFlow {
      listOf(
        subjective,
        objective,
        assessment,
        plan,
        canvasNotesState,
        followUpAppointmentText,
        patientInstructionsState,
        medicalLeaveState,
        referralState,
        bpText,
        pulseText,
        tempText,
        spo2Text,
        weightText,
        rbsText,
        prescribedDrugs.toList(),
        orderedTreatmentCards.toList(),
        selectedProcedures.toList(),
        selectedDiagnoses.toList(),
        selectedInvestigations.toList(),
        attachmentsState.toList(),
        drawingPagesState.toList(),
        anatomyStrokes.toList()
      )
    }
      .drop(1)
      .collectLatest {
        draftFlushHolder.isDirty = true
        delay(350L)
        if (!draftFlushHolder.isDisposed) {
          flushDraftNow(null, null)
          draftFlushHolder.isDirty = false
        }
      }
  }

  // Past consultations for 2nd visit / follow-up review (exclude the record currently being edited in Recall mode)
  val pastConsultations = remember(patientId, patientHn, isRecallEditMode, recalledConsId) {
    if (activePatient != null) {
      val allHistory = viewModel.getPatientConsultationHistory(activePatient.id, activePatient.hn)
      if (isRecallEditMode && !recalledConsId.isNullOrBlank()) {
        allHistory.filterNot { it.id == recalledConsId }
      } else {
        allHistory
      }
    } else {
      emptyList()
    }
  }

  val currencyFmt = remember { NumberFormat.getNumberInstance(Locale.US) }

  val doCompleteConsultation = {
    if (activePatient != null) {
      val resolvedPages = if (drawingPagesState.isNotEmpty()) {
        drawingPagesState.toList()
      } else if (anatomyStrokes.isNotEmpty()) {
        listOf(DrawingPage(pageIndex = 0, strokes = anatomyStrokes.toMutableList()))
      } else {
        emptyList()
      }

      val dueDate = calculateFollowUpDueDate(followUpAppointmentText)
      if (!dueDate.isNullOrBlank()) {
        viewModel.setPatientFollowUpDueDate(activePatient.id, dueDate, followUpAppointmentText)
      }

      val patientVaccines = viewModel.getVaccinesForPatient(activePatient.id)
      val upcomingVaccine = patientVaccines.lastOrNull { !it.nextDueDate.isNullOrBlank() }
      val nextVaccineScheduleText = upcomingVaccine?.let {
        com.example.util.BurmeseDateUtils.formatNextVaccineSchedule(it.vaccineName, it.doseNumber, it.nextDueDate)
      } ?: ""

      val currentNotes = if (objective.isNotBlank()) objective else canvasNotesState
      val pVitC = activePatient.vitals
      val bpVitC = bpText
      val pulseVitC = pulseText.toIntOrNull() ?: pVitC.pulseRate
      val parsedTempC = tempText.toDoubleOrNull() ?: pVitC.temperatureFahrenheit
      val calculatedTempCelsiusC = if (parsedTempC > 50.0) (parsedTempC - 32.0) * 5.0 / 9.0 else parsedTempC
      val spo2VitC = spo2Text.toIntOrNull() ?: pVitC.oxygenSaturation
      val weightVitC = weightText.toDoubleOrNull() ?: pVitC.weightKg
      val rbsVitC = rbsText.toDoubleOrNull() ?: pVitC.rbs
      val currentVitals = VitalSigns(
        bloodPressure = bpVitC,
        pulseRate = pulseVitC,
        temperatureCelsius = calculatedTempCelsiusC,
        oxygenSaturation = spo2VitC,
        weightKg = weightVitC,
        rbs = rbsVitC
      )

      // Collect all treatment orders (explicit + injectable Rx)
      val finalTreatmentCards = orderedTreatmentCards.toMutableList()
      prescribedDrugs.forEach { drug ->
        val isInjection = drug.effectiveName.contains("Inj", ignoreCase = true) ||
            drug.dosage.contains("Inj", ignoreCase = true) ||
            drug.medicineName.contains("Inj", ignoreCase = true) ||
            drug.instructions.contains("IM", ignoreCase = true) ||
            drug.instructions.contains("IV", ignoreCase = true) ||
            drug.instructions.contains("Drip", ignoreCase = true) ||
            drug.instructions.contains("Infusion", ignoreCase = true) ||
            drug.instructions.contains("Neb", ignoreCase = true)
        if (isInjection) {
          val cleanDrug = drug.effectiveName.replace(Regex("(?i)^inj\\.?\\s*"), "").trim().lowercase()
          val alreadyInCards = finalTreatmentCards.any { card ->
            (card.medicationId.isNotBlank() && card.medicationId == drug.medicineId) ||
            (cleanDrug.isNotBlank() && card.medicationName.lowercase().contains(cleanDrug))
          }
          if (!alreadyInCards) {
            val route = when {
              drug.instructions.contains("Drip", ignoreCase = true) || drug.instructions.contains("Infusion", ignoreCase = true) -> TreatmentRoute.IV_INFUSION
              drug.instructions.contains("IV", ignoreCase = true) -> TreatmentRoute.IV_PUSH
              drug.instructions.contains("Neb", ignoreCase = true) -> TreatmentRoute.NEBULIZATION
              else -> TreatmentRoute.IM
            }
            val days = drug.duration.filter { it.isDigit() }.toIntOrNull() ?: 1
            val effectiveRouteFee = route.getEffectiveFee(clinicSettings, procedures)
            val sessions = TreatmentCardFactory.generateSessions(
              startDateStr = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date()),
              frequency = drug.frequency.ifBlank { "Stat" },
              days = days,
              medicationFee = drug.unitPrice,
              sessionFee = effectiveRouteFee,
              skipPassedSlotsToday = true,
              preserveTotalDoses = true
            )
            val card = TreatmentCard(
              patientId = activePatient.id,
              patientName = activePatient.name,
              patientHn = activePatient.hn,
              doctorName = effectiveDoctor.first,
              medicationId = drug.medicineId,
              medicationName = drug.effectiveName.ifBlank { drug.name.ifBlank { drug.medicineName } },
              dosage = drug.dosage,
              route = route,
              frequency = drug.frequency.ifBlank { "Stat" },
              totalDays = days,
              totalSessions = sessions.size,
              sessions = sessions,
              sessionFee = effectiveRouteFee,
              medicationFee = drug.unitPrice,
              instructions = drug.instructions,
              isPayPerVisit = true,
              isPrepaidFullCourse = false
            )
            finalTreatmentCards.add(card)
          }
        }
      }

      // Complete consultation with combined injection fees
      viewModel.completeConsultation(
        patientId = activePatient.id,
        subjective = subjective,
        objective = currentNotes,
        assessment = assessment,
        plan = plan,
        diagnosisList = selectedDiagnoses.toList(),
        prescriptions = prescribedDrugs.toList(),
        selectedProcedures = selectedProcedures.toList(),
        consultationFee = consultationFeeText.toDoubleOrNull() ?: 8000.0,
        serviceFee = serviceFeeText.toDoubleOrNull() ?: 0.0,
        suggestedInvestigations = selectedInvestigations.toList(),
        drawingPages = resolvedPages,
        canvasNotes = currentNotes,
        followUpAppointment = followUpAppointmentText,
        followUpDueDate = dueDate,
        nextVaccineSchedule = nextVaccineScheduleText,
        patientInstructions = patientInstructionsState,
        medicalLeave = medicalLeaveState,
        referralRecord = referralState,
        attachments = attachmentsState.toList(),
        vitals = currentVitals,
        doctorNameOverride = effectiveDoctor.first,
        doctorDegreeOverride = effectiveDoctor.second,
        doctorSamaOverride = effectiveDoctor.third,
        treatmentOrders = finalTreatmentCards
      )

      onConsultationCompleted()
    }
  }

  BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
    val isTabletLayout = maxWidth >= 760.dp

    Column(
      modifier = Modifier
        .fillMaxSize()
        .background(BackgroundSurface)
        .padding(10.dp)
    ) {
      if (isReadOnly) {
        Surface(
          shape = RoundedCornerShape(6.dp),
          color = Color(0xFFFEF3C7),
          border = BorderStroke(1.dp, Color(0xFFD97706)),
          modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp)
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically
          ) {
            Icon(Icons.Default.Visibility, contentDescription = null, tint = Color(0xFFB45309), modifier = Modifier.size(15.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text(
              "VIEW ONLY (ကြည့်ရှုခွင့်သာ) - ဆေးမှတ်တမ်း ရေးသွင်း/သိမ်းဆည်းခွင့် မရှိပါ",
              fontSize = 10.sp,
              fontWeight = FontWeight.Bold,
              color = Color(0xFF92400E)
            )
          }
        }
      }
      // Top Bar: Clean, Full-Width Patient Selector with Dropdown Picker & Quick Nav
      Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(8.dp),
        color = PureWhite,
        border = androidx.compose.foundation.BorderStroke(1.dp, BorderGray)
      ) {
        Column(modifier = Modifier.fillMaxWidth()) {
          // Tier 1: Patient Identity & Contact (Left) + Attending Doctor Chip (Right)
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .padding(horizontal = 8.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
          ) {
            if (activePatient != null) {
              Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically
              ) {
                // Queue Number badge
                Box(
                  modifier = Modifier
                    .clip(RoundedCornerShape(4.dp))
                    .background(if (activePatient.isFollowUp) Color(0xFFF3E8FF) else SoftGreenContainer)
                    .padding(horizontal = 6.dp, vertical = 2.5.dp)
                ) {
                  Text(
                    if (activePatient.isFollowUp) "#${activePatient.queueNumber} Follow-up" else "#${activePatient.queueNumber}",
                    fontWeight = FontWeight.Bold,
                    fontSize = 11.sp,
                    color = if (activePatient.isFollowUp) Color(0xFF7E22CE) else MedicalGreenDark
                  )
                }

                Spacer(modifier = Modifier.width(6.dp))

                Column(modifier = Modifier.weight(1f)) {
                  Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                      activePatient.name,
                      fontWeight = FontWeight.Bold,
                      fontSize = 13.5.sp,
                      color = DarkGrayText,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                      modifier = Modifier.weight(1f, fill = false)
                    )

                    Spacer(modifier = Modifier.width(4.dp))

                    Text(
                      "• ${activePatient.hn} • ${activePatient.formattedAgeShort}/${activePatient.gender.name.first()}",
                      fontSize = 11.sp,
                      color = SlateMuted,
                      maxLines = 1
                    )

                    if (activePatient.phone.isNotBlank()) {
                      Spacer(modifier = Modifier.width(6.dp))
                      Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                          .clip(RoundedCornerShape(4.dp))
                          .clickable {
                            try {
                              val cleanPhone = activePatient.phone.replace(Regex("[^0-9+]"), "")
                              context.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:$cleanPhone")))
                            } catch (e: Exception) {
                              Toast.makeText(context, "Could not open dialer: ${e.message}", Toast.LENGTH_SHORT).show()
                            }
                          }
                          .padding(horizontal = 2.dp, vertical = 1.dp)
                      ) {
                        Icon(
                          Icons.Default.Phone,
                          contentDescription = "Direct Call ${activePatient.phone}",
                          tint = MedicalGreenDark,
                          modifier = Modifier.size(11.dp)
                        )
                        Spacer(modifier = Modifier.width(2.dp))
                        Text(
                          activePatient.phone,
                          fontSize = 11.sp,
                          fontWeight = FontWeight.SemiBold,
                          color = MedicalGreenDark,
                          textDecoration = TextDecoration.Underline,
                          maxLines = 1
                        )
                      }
                    }
                  }
                  if (activePatient.address.isNotBlank()) {
                    Text(
                      "🏠 ${activePatient.address}",
                      fontSize = 10.sp,
                      color = Color(0xFF0D9488),
                      fontWeight = FontWeight.Medium,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis
                    )
                  }
                }
              }
            } else {
              Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically
              ) {
                Icon(Icons.Default.PersonOff, contentDescription = null, tint = SlateMuted, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("လူနာ ရွေးချယ်ပါ (Select Patient)", fontSize = 12.sp, color = SlateMuted, fontWeight = FontWeight.Medium)
              }
            }

            Spacer(modifier = Modifier.width(6.dp))

            // Attending Doctor Selector Chip (Top-Right)
            Surface(
              modifier = Modifier
                .clip(RoundedCornerShape(4.dp))
                .clickable { showAttendingDoctorDialog = true },
              color = SoftIceBlue,
              border = androidx.compose.foundation.BorderStroke(0.8.dp, SkyBluePrimary.copy(alpha = 0.6f))
            ) {
              Row(
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
                verticalAlignment = Alignment.CenterVertically
              ) {
                Icon(Icons.Default.MedicalInformation, contentDescription = null, modifier = Modifier.size(12.dp), tint = SkyBluePrimary)
                Spacer(modifier = Modifier.width(3.dp))
                Column {
                  Text("ဆရာဝန် (Doctor)", fontSize = 7.5.sp, color = SlateMedium, lineHeight = 9.sp)
                  Text(
                    effectiveDoctor.first.replace("Dr. ", "").split(" ").take(2).joinToString(" "),
                    fontSize = 9.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = SlateDark,
                    maxLines = 1
                  )
                }
                Spacer(modifier = Modifier.width(2.dp))
                Icon(Icons.Default.ArrowDropDown, contentDescription = null, modifier = Modifier.size(12.dp), tint = SkyBluePrimary)
              }
            }
          }

          HorizontalDivider(color = BorderGray.copy(alpha = 0.6f), thickness = 0.8.dp)

          // Tier 2: Chief Complaint / Clinical Note (Left) + Queue Navigation & Recall (Right)
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .padding(horizontal = 8.dp, vertical = 3.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
          ) {
            if (activePatient != null) {
              Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically
              ) {
                Text(
                  if (activePatient.isFollowUp && activePatient.followUpReason.isNotBlank())
                    "Follow-up: ${activePatient.followUpReason}"
                  else
                    "Chief Complaint: ${activePatient.chiefComplaint.ifBlank { "မရှိပါ" }}",
                  fontSize = 11.5.sp,
                  fontWeight = FontWeight.SemiBold,
                  color = if (activePatient.isFollowUp) Color(0xFF7E22CE) else MedicalGreenDark,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis
                )
              }
            } else {
              Spacer(modifier = Modifier.weight(1f))
            }

            Spacer(modifier = Modifier.width(6.dp))

            // Compact Navigation & Select Dialog Controls
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
              val activePatId = activePatient?.id
              val currentIndex = consultationQueuePatients.indexOfFirst { it.id == activePatId }

              // Prev Patient Button
              IconButton(
                onClick = {
                  if (consultationQueuePatients.isNotEmpty()) {
                    val prevIdx = if (currentIndex <= 0) consultationQueuePatients.size - 1 else currentIndex - 1
                    val target = consultationQueuePatients[prevIdx]
                    viewModel.selectPatient(target.id)
                    viewModel.updatePatientStatus(target.id, QueueStatus.IN_CONSULTATION)
                  }
                },
                enabled = consultationQueuePatients.size > 1,
                modifier = Modifier.size(26.dp)
              ) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Prev", modifier = Modifier.size(14.dp), tint = if (consultationQueuePatients.size > 1) DarkGrayText else SlateLight)
              }

              // Compact Select Button
              OutlinedButton(
                onClick = { showPatientSelectorDialog = true },
                shape = RoundedCornerShape(4.dp),
                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp),
                modifier = Modifier.height(26.dp),
                border = androidx.compose.foundation.BorderStroke(1.dp, MedicalGreen)
              ) {
                Icon(Icons.Default.People, contentDescription = null, modifier = Modifier.size(12.dp), tint = MedicalGreen)
                Spacer(modifier = Modifier.width(2.dp))
                Text(
                  "Queue (${if (currentIndex >= 0) currentIndex + 1 else 0}/${consultationQueuePatients.size})",
                  fontSize = 10.sp,
                  fontWeight = FontWeight.Bold,
                  color = MedicalGreen,
                  maxLines = 1
                )
              }

              // Next Patient Button
              IconButton(
                onClick = {
                  if (consultationQueuePatients.isNotEmpty()) {
                    val nextIdx = if (currentIndex < 0 || currentIndex >= consultationQueuePatients.size - 1) 0 else currentIndex + 1
                    val target = consultationQueuePatients[nextIdx]
                    viewModel.selectPatient(target.id)
                    viewModel.updatePatientStatus(target.id, QueueStatus.IN_CONSULTATION)
                  }
                },
                enabled = consultationQueuePatients.size > 1,
                modifier = Modifier.size(26.dp)
              ) {
                Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = "Next", modifier = Modifier.size(14.dp), tint = if (consultationQueuePatients.size > 1) DarkGrayText else SlateLight)
              }

              Spacer(modifier = Modifier.width(4.dp))

              // Recall Completed Patient Button
              var showRecallMenu by remember { mutableStateOf(false) }
              val completedPatientsToday = remember(patients, consultations, lastConsultedPatientId) {
                val todayKey = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
                patients.filter { p ->
                  p.status != QueueStatus.IN_CONSULTATION && p.status != QueueStatus.WAITING &&
                  (p.id == lastConsultedPatientId || p.registrationDate == todayKey || consultations.any { c -> c.patientId == p.id && c.timestamp.startsWith(todayKey) })
                }.sortedByDescending { if (it.id == lastConsultedPatientId) 1 else 0 }.take(15)
              }

              Box {
                Surface(
                  modifier = Modifier
                    .clip(RoundedCornerShape(4.dp))
                    .clickable { showRecallMenu = true },
                  color = Color(0xFFFEF3C7),
                  border = BorderStroke(0.8.dp, Color(0xFFF59E0B))
                ) {
                  Row(
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                  ) {
                    Icon(Icons.Default.History, contentDescription = "Recall", modifier = Modifier.size(12.dp), tint = Color(0xFFD97706))
                    Spacer(modifier = Modifier.width(3.dp))
                    Text("ပြန်ခေါ်", fontSize = 9.sp, fontWeight = FontWeight.Bold, color = Color(0xFF92400E))
                  }
                }
                DropdownMenu(
                  expanded = showRecallMenu,
                  onDismissRequest = { showRecallMenu = false }
                ) {
                  Text(
                    "မကြာသေးမီကလူနာ ပြန်ခေါ်ရန် (Recall)",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = SlateDark,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                  )
                  HorizontalDivider()
                  if (completedPatientsToday.isEmpty()) {
                    DropdownMenuItem(
                      text = { Text("ယနေ့ ပြီးဆုံးလူနာ မရှိသေးပါ", fontSize = 11.sp, color = SlateMuted) },
                      onClick = { showRecallMenu = false }
                    )
                  } else {
                    completedPatientsToday.forEach { p ->
                      DropdownMenuItem(
                        text = {
                          Column {
                            val isLast = p.id == lastConsultedPatientId
                            Row(verticalAlignment = Alignment.CenterVertically) {
                              Text("${p.name} (${p.hn})", fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, color = DarkGrayText)
                              if (isLast) {
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("(နောက်ဆုံးကြည့်)", fontSize = 9.sp, fontWeight = FontWeight.Bold, color = Color(0xFFD97706))
                              }
                            }
                            Text("အခြေအနေ: ${p.status.myanmarName}", fontSize = 9.5.sp, color = SlateMuted)
                          }
                        },
                        onClick = {
                          showRecallMenu = false
                          viewModel.recallPatientToConsultation(p.id)
                        }
                      )
                    }
                  }
                }
              }
            }
          }

        // Missing / Deleted Invoice Restore Banner
        val activePatientCons = remember(consultations, activePatient?.id) {
          if (activePatient != null) consultations.filter { it.patientId == activePatient.id }.maxByOrNull { it.timestamp }
          else null
        }
        val hasInvoiceForActive = remember(invoices, activePatientCons) {
          activePatientCons != null && invoices.any { it.consultationId == activePatientCons.id }
        }

        if (activePatient != null && activePatientCons != null && !hasInvoiceForActive) {
          Surface(
            shape = RoundedCornerShape(4.dp),
            color = Color(0xFFFEF2F2),
            border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFFCA5A5)),
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 2.dp)
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp).fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically
            ) {
              Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                Icon(Icons.Default.ReceiptLong, contentDescription = null, tint = Color(0xFFDC2626), modifier = Modifier.size(14.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("⚠️ ဤလူနာ၏ ငွေတောင်းခံလွှာ (Invoice) မရှိသေးပါ (သို့မဟုတ် ဖျက်မိထားပါသည်)", fontSize = 10.sp, color = Color(0xFF991B1B), fontWeight = FontWeight.SemiBold)
              }
              Button(
                onClick = {
                  viewModel.recreateInvoiceForConsultation(activePatientCons.id)
                  Toast.makeText(context, "ဘောင်ချာ အသစ် ပြန်လည်ထုတ်ပေးပြီးပါပြီ (Invoice Re-created)", Toast.LENGTH_SHORT).show()
                },
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFDC2626)),
                shape = RoundedCornerShape(4.dp),
                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp),
                modifier = Modifier.height(24.dp)
              ) {
                Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(11.dp))
                Spacer(modifier = Modifier.width(2.dp))
                Text("ဘောင်ချာ အသစ် ပြန်ဖွင့်မည် (Re-open)", fontSize = 9.5.sp, fontWeight = FontWeight.Bold)
              }
            }
          }
        }

        // Recall Edit Mode Banner with Cancel Edit button
        if (activePatient != null && isRecallEditMode) {
          Surface(
            shape = RoundedCornerShape(4.dp),
            color = Color(0xFFFEF3C7),
            border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFF59E0B)),
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 2.dp)
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp).fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically
            ) {
              Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                Icon(Icons.Default.EditNote, contentDescription = null, tint = Color(0xFFB45309), modifier = Modifier.size(15.dp))
                Spacer(modifier = Modifier.width(5.dp))
                Text(
                  "✏️ မှတ်တမ်းပြင်ဆင်နေဆဲ (Recall Edit — မှားယွင်းမှုပြင်ရန်သာ • ထပ်လာပြခြင်းမဟုတ်ပါ)",
                  fontSize = 10.sp,
                  color = Color(0xFF92400E),
                  fontWeight = FontWeight.Bold
                )
              }
              Spacer(modifier = Modifier.width(6.dp))
              OutlinedButton(
                onClick = {
                  viewModel.cancelRecallPatientConsultation(activePatient.id)
                  Toast.makeText(context, "ပြင်ဆင်မှု ပယ်ဖျက်ပြီး မူလနေရာသို့ ပြန်ပို့ပြီးပါပြီ", Toast.LENGTH_SHORT).show()
                },
                shape = RoundedCornerShape(4.dp),
                border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFD97706)),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                modifier = Modifier.height(25.dp)
              ) {
                Icon(Icons.Default.Close, contentDescription = null, tint = Color(0xFF92400E), modifier = Modifier.size(12.dp))
                Spacer(modifier = Modifier.width(3.dp))
                Text("Cancel Edit (မပြင်တော့ပါ)", fontSize = 9.5.sp, fontWeight = FontWeight.Bold, color = Color(0xFF92400E))
              }
            }
          }
        }

        // Sticky Allergy Alert Banner (Always visible in Header!)
        if (activePatient != null && activePatient.effectiveAllergies.isNotEmpty()) {
          Surface(
            shape = RoundedCornerShape(4.dp),
            color = Color(0xFFFEF2F2),
            border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFFCA5A5)),
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 2.dp)
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
              verticalAlignment = Alignment.CenterVertically
            ) {
              Icon(Icons.Default.Warning, contentDescription = null, tint = Color(0xFFDC2626), modifier = Modifier.size(13.dp))
              Spacer(modifier = Modifier.width(5.dp))
              Text(
                "⚠️ မတည့်သောဆေးများ (Drug Allergies): ${activePatient.effectiveAllergies.joinToString(", ")}",
                color = Color(0xFFDC2626),
                fontSize = 10.5.sp,
                fontWeight = FontWeight.Bold
              )
            }
          }
        }

        // Sticky Vitals Strip (Always visible in Header!)
        if (activePatient != null) {
          Surface(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 2.dp),
            shape = RoundedCornerShape(4.dp),
            color = Color(0xFFF1F5F9),
            border = androidx.compose.foundation.BorderStroke(0.6.dp, Color(0xFFCBD5E1))
          ) {
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 3.dp),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically
            ) {
              Row(
                modifier = Modifier.weight(1f).horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
              ) {
                val abnormalRed = Color(0xFFDC2626)
                val normalDark = Color(0xFF0F172A)
                val normalSlate = Color(0xFF334155)
                val bpAbnormal = VitalSignThresholds.isBpAbnormal(bpText)
                val prVal = pulseText.toIntOrNull() ?: activePatient.vitals.pulseRate
                val prAbnormal = VitalSignThresholds.isPulseAbnormal(prVal)
                val tempRaw = tempText.toDoubleOrNull() ?: activePatient.vitals.temperatureFahrenheit
                val tempFVal = if (tempRaw in 1.0..50.0) (tempRaw * 9.0 / 5.0) + 32.0 else tempRaw
                val tempAbnormal = VitalSignThresholds.isTempAbnormal(tempFVal)
                val spo2Val = spo2Text.toIntOrNull() ?: activePatient.vitals.oxygenSaturation
                val spo2Abnormal = VitalSignThresholds.isSpo2Abnormal(spo2Val)
                val rbsVal = rbsText.toDoubleOrNull()
                val rbsAbnormal = VitalSignThresholds.isRbsAbnormal(rbsVal)

                Surface(shape = RoundedCornerShape(3.dp), color = Color(0xFFE2E8F0)) {
                  Text("Vitals", fontSize = 8.5.sp, fontWeight = FontWeight.Bold, color = Color(0xFF475569), modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp))
                }
                Text("BP: $bpText", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = if (bpAbnormal) abnormalRed else normalDark)
                Text("PR: $pulseText bpm", fontSize = 9.5.sp, fontWeight = if (prAbnormal) FontWeight.Bold else FontWeight.SemiBold, color = if (prAbnormal) abnormalRed else normalSlate)
                Text("Temp: ${tempText}°F", fontSize = 9.5.sp, fontWeight = if (tempAbnormal) FontWeight.Bold else FontWeight.SemiBold, color = if (tempAbnormal) abnormalRed else normalSlate)
                Text("SpO2: $spo2Text%", fontSize = 9.5.sp, fontWeight = if (spo2Abnormal) FontWeight.Bold else FontWeight.SemiBold, color = if (spo2Abnormal) abnormalRed else normalSlate)
                Text("Wt: ${weightText}kg", fontSize = 9.5.sp, fontWeight = FontWeight.SemiBold, color = normalSlate)
                if (rbsText.isNotBlank() && (rbsVal ?: 0.0) > 0) {
                  Surface(shape = RoundedCornerShape(3.dp), color = if (rbsAbnormal) Color(0xFFFEE2E2) else Color(0xFFFEF3C7)) {
                    Text(
                      "RBS: $rbsText mg/dL",
                      fontSize = 9.5.sp,
                      fontWeight = FontWeight.Bold,
                      color = if (rbsAbnormal) abnormalRed else Color(0xFFB45309),
                      modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                    )
                  }
                }
              }
              Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                OutlinedButton(
                  onClick = { showTrendsModal = true },
                  shape = RoundedCornerShape(3.dp),
                  contentPadding = PaddingValues(horizontal = 5.dp, vertical = 0.dp),
                  border = androidx.compose.foundation.BorderStroke(0.8.dp, Color(0xFF0284C7)),
                  modifier = Modifier.height(22.dp)
                ) {
                  Icon(Icons.Default.ShowChart, contentDescription = null, modifier = Modifier.size(11.dp), tint = Color(0xFF0284C7))
                  Spacer(modifier = Modifier.width(2.dp))
                  Text("Trends", fontSize = 9.sp, fontWeight = FontWeight.Bold, color = Color(0xFF0284C7))
                }
                OutlinedButton(
                  onClick = { isEditingVitals = !isEditingVitals },
                  shape = RoundedCornerShape(3.dp),
                  contentPadding = PaddingValues(horizontal = 5.dp, vertical = 0.dp),
                  border = androidx.compose.foundation.BorderStroke(0.8.dp, MedicalGreen),
                  modifier = Modifier.height(22.dp)
                ) {
                  Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(11.dp), tint = MedicalGreen)
                  Spacer(modifier = Modifier.width(2.dp))
                  Text("Edit", fontSize = 9.sp, fontWeight = FontWeight.Bold, color = MedicalGreen)
                }
              }
            }
          }
        }
      }
    }

      // Quick Horizontal Queue Strip for 1-Tap Switching (Active Queue only)
      if (consultationQueuePatients.isNotEmpty()) {
        Spacer(modifier = Modifier.height(3.dp))
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
          horizontalArrangement = Arrangement.spacedBy(4.dp),
          verticalAlignment = Alignment.CenterVertically
        ) {
          Text("Queue:", fontSize = 9.5.sp, fontWeight = FontWeight.Bold, color = SlateMedium)
          val activePatId = activePatient?.id
          consultationQueuePatients.forEach { p ->
            val isActive = activePatId != null && p.id == activePatId
            Surface(
              modifier = Modifier
                .clip(RoundedCornerShape(4.dp))
                .clickable {
                  viewModel.selectPatient(p.id)
                  viewModel.updatePatientStatus(p.id, QueueStatus.IN_CONSULTATION)
                },
              shape = RoundedCornerShape(4.dp),
              color = if (isActive) MedicalGreen else PureWhite,
              border = androidx.compose.foundation.BorderStroke(0.6.dp, if (isActive) MedicalGreen else BorderGray)
            ) {
              Row(
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically
              ) {
                Text(
                  "#${p.queueNumber} ${p.name}",
                  fontSize = 10.sp,
                  fontWeight = if (isActive) FontWeight.Bold else FontWeight.Medium,
                  color = if (isActive) PureWhite else DarkGrayText,
                  maxLines = 1
                )
              }
            }
          }
        }
      }

      val buildCurrentConsultationSnapshot: () -> ConsultationRecord? = {
        val patient = activePatient
        if (patient == null) null else {
          val resolvedPages = if (drawingPagesState.isNotEmpty()) {
            drawingPagesState.toList()
          } else if (anatomyStrokes.isNotEmpty()) {
            listOf(DrawingPage(pageIndex = 0, strokes = anatomyStrokes.toMutableList()))
          } else {
            emptyList()
          }

          val dueDate = calculateFollowUpDueDate(followUpAppointmentText)
          if (!dueDate.isNullOrBlank()) {
            viewModel.setPatientFollowUpDueDate(patient.id, dueDate, followUpAppointmentText)
          }

          val patientVaccines = viewModel.getVaccinesForPatient(patient.id)
          val upcomingVaccine = patientVaccines.lastOrNull { !it.nextDueDate.isNullOrBlank() }
          val nextVaccineScheduleText = upcomingVaccine?.let {
            com.example.util.BurmeseDateUtils.formatNextVaccineSchedule(it.vaccineName, it.doseNumber, it.nextDueDate)
          } ?: ""

          val currentNotes = if (objective.isNotBlank()) objective else canvasNotesState
          val pV = patient.vitals
          val bpV = bpText
          val pulseV = pulseText.toIntOrNull() ?: pV.pulseRate
          val rawTempV = tempText.toDoubleOrNull() ?: pV.temperatureFahrenheit
          val tempCelV = if (rawTempV > 50.0) (rawTempV - 32.0) * 5.0 / 9.0 else rawTempV
          val spo2V = spo2Text.toIntOrNull() ?: pV.oxygenSaturation
          val weightV = weightText.toDoubleOrNull() ?: pV.weightKg
          val rbsV = rbsText.toDoubleOrNull() ?: pV.rbs
          val currentVitals = VitalSigns(
            bloodPressure = bpV,
            pulseRate = pulseV,
            temperatureCelsius = tempCelV,
            oxygenSaturation = spo2V,
            weightKg = weightV,
            rbs = rbsV
          )

          val docFullName = if (effectiveDoctor.second.isNotBlank() && !effectiveDoctor.first.contains(effectiveDoctor.second, ignoreCase = true)) {
            "${effectiveDoctor.first} ${effectiveDoctor.second}".trim()
          } else effectiveDoctor.first

          ConsultationRecord(
            patientId = patient.id,
            patientHn = patient.hn,
            patientName = patient.name,
            patientAddress = patient.address,
            doctorName = docFullName,
            doctorDegree = effectiveDoctor.second,
            doctorSama = effectiveDoctor.third,
            subjective = subjective,
            objective = currentNotes,
            assessment = assessment.ifBlank { selectedDiagnoses.joinToString(", ") },
            plan = plan,
            diagnosisList = if (selectedDiagnoses.isNotEmpty()) selectedDiagnoses.toList() else if (assessment.isNotBlank()) listOf(assessment) else emptyList(),
            prescriptions = prescribedDrugs.toList(),
            selectedProcedures = selectedProcedures.toList(),
            suggestedInvestigations = selectedInvestigations.toList(),
            treatmentOrderDetails = orderedTreatmentCards.map { it.orderSummaryText },
            consultationFee = consultationFeeText.toDoubleOrNull() ?: 8000.0,
            drawingPages = resolvedPages,
            canvasNotes = currentNotes,
            followUpAppointment = followUpAppointmentText,
            followUpDueDate = dueDate,
            nextVaccineSchedule = nextVaccineScheduleText,
            patientInstructions = patientInstructionsState,
            medicalLeave = medicalLeaveState,
            referralRecord = referralState,
            attachments = attachmentsState.toList(),
            vitals = currentVitals,
            timestamp = BurmeseDateUtils.getNowFormatted()
          )
        }
      }

      val handlePreviewA4Doc: () -> Unit = {
        buildCurrentConsultationSnapshot()?.let { snapshot ->
          viewModel.showA4DocPreview(snapshot)
        }
      }

      val handleShareA4Pdf = {
        val snapshot = buildCurrentConsultationSnapshot()
        if (snapshot != null && activePatient != null) {
          com.example.ui.components.shareConsultationAsA4Pdf(
            context = context,
            consultation = snapshot,
            patient = activePatient,
            clinicSettings = clinicSettings
          )
        }
      }

      val handleSendToPharmacy = {
        if (isReadOnly) {
          Toast.makeText(context, "VIEW ONLY: ဆေးမှတ်တမ်း ရေးသွင်းခွင့် ကန့်သတ်ထားပါသည်", Toast.LENGTH_SHORT).show()
        } else {
          showConfirmSaveDialog = true
        }
      }

      if (activePatient != null) {
        val patient = activePatient
        val onSaveVitalsAction = {
          val pVit = patient.vitals
          val bpVit = bpText
          val pulseVit = pulseText.toIntOrNull() ?: pVit.pulseRate
          val rawTempVit = tempText.toDoubleOrNull() ?: pVit.temperatureFahrenheit
          val tempCelVit = if (rawTempVit > 50.0) (rawTempVit - 32.0) * 5.0 / 9.0 else rawTempVit
          val spo2Vit = spo2Text.toIntOrNull() ?: pVit.oxygenSaturation
          val weightVit = weightText.toDoubleOrNull() ?: pVit.weightKg
          val rbsVit = rbsText.toDoubleOrNull() ?: pVit.rbs
          val newVitals = VitalSigns(
            bloodPressure = bpVit,
            pulseRate = pulseVit,
            temperatureCelsius = tempCelVit,
            oxygenSaturation = spo2Vit,
            weightKg = weightVit,
            rbs = rbsVit
          )
          viewModel.updatePatientVitals(patient.id, newVitals)
          isEditingVitals = false
        }

        if (isTabletLayout) {
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .weight(1f),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
          ) {
            Column(
              modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .verticalScroll(leftScrollState),
              verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
              key(sessionKey) {
              ConsultationClinicalRecordPane(
                patient = patient,
                viewModel = viewModel,
                activeComplaint = activeComplaint,
                isEditingVitals = isEditingVitals,
                onToggleEditVitals = { isEditingVitals = !isEditingVitals },
                onSaveVitals = onSaveVitalsAction,
                bpText = bpText,
                onBpChange = { bpText = it },
                pulseText = pulseText,
                onPulseChange = { pulseText = it },
                tempText = tempText,
                onTempChange = { tempText = it },
                spo2Text = spo2Text,
                onSpo2Change = { spo2Text = it },
                weightText = weightText,
                onWeightChange = { weightText = it },
                rbsText = rbsText,
                onRbsChange = { rbsText = it },
                onOpenTrends = { showTrendsModal = true },
                onOpenVaccines = { showVaccinesModal = true },
                onOpenAttachments = { showAttachmentsModal = true },
                attachmentsState = attachmentsState,
                onOpenAiConsult = { showAiAssistantModal = true },
                pastConsultations = pastConsultations,
                prescribedDrugs = prescribedDrugs,
                selectedDiagnoses = selectedDiagnoses,
                selectedProcedures = selectedProcedures,
                selectedInvestigations = selectedInvestigations,
                onUpdateAssessment = { assessment = it },
                onUpdatePlan = { plan = it },
                onUpdateObjective = {
                  objective = it
                  canvasNotesState = it
                  draftFlushHolder.latestObjective = it
                  if (draftFlushHolder.isDisposed) {
                    draftFlushHolder.flushFn?.invoke(null, it)
                  }
                },
                subjective = subjective,
                onSubjectiveChange = {
                  subjective = it
                  draftFlushHolder.latestSubjective = it
                  if (draftFlushHolder.isDisposed) {
                    draftFlushHolder.flushFn?.invoke(it, null)
                  }
                },
                anatomyStrokes = anatomyStrokes,
                drawingPagesState = drawingPagesState,
                anatomyPageCount = anatomyPageCount,
                objective = objective,
                canvasNotesState = canvasNotesState,
                onOpenFullscreenCanvas = { showScribbleExpanded = true },
                onEditRecord = { record -> if (!isReadOnly) editingConsultation = record },
                isReadOnly = isReadOnly,
                isRecallEditMode = isRecallEditMode
              )
              }

              val patientLabOrders = remember(activePatient, labOrders) {
                if (activePatient == null) emptyList()
                else labOrders.filter { ord ->
                  val idMatches = activePatient.id.isNotBlank() && activePatient.id != "WALK-IN" && ord.patientId == activePatient.id
                  val hnMatches = activePatient.hn.isNotBlank() && !activePatient.hn.equals("WALK-IN", ignoreCase = true) && ord.patientHn.equals(activePatient.hn, ignoreCase = true)
                  val nameMatches = ord.patientName.isBlank() ||
                                    ord.patientName.equals(activePatient.name, ignoreCase = true) ||
                                    activePatient.name.contains(ord.patientName, ignoreCase = true) ||
                                    ord.patientName.contains(activePatient.name, ignoreCase = true)
                  (idMatches || hnMatches) && nameMatches
                }
              }
              ConsultationLabResultsCard(patientLabOrders, clinicSettings, context)
            }

            Column(
              modifier = Modifier
                .weight(1.1f)
                .fillMaxHeight()
                .verticalScroll(rightScrollState),
              verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
              ConsultationPrescriptionAndBillingPane(
                prescribedDrugs = prescribedDrugs,
                onOpenAddDrug = { showAddDrugModal = true },
                orderedTreatmentCards = orderedTreatmentCards,
                onOpenAddTreatmentOrder = {
                  editingTreatmentIndex = null
                  showAddTreatmentOrderModal = true
                },
                onEditTreatmentOrder = { idx ->
                  editingTreatmentIndex = idx
                  showAddTreatmentOrderModal = true
                },
                procedures = procedures,
                selectedProcedures = selectedProcedures,
                medicines = medicines,
                onOpenCustomProcedure = { showCustomProcedureModal = true },
                consultationFeeText = consultationFeeText,
                onConsultationFeeChange = { consultationFeeText = it },
                serviceFeeText = serviceFeeText,
                onServiceFeeChange = { serviceFeeText = it },
                followUpAppointmentText = followUpAppointmentText,
                onFollowUpAppointmentChange = { followUpAppointmentText = it },
                medicalLeaveState = medicalLeaveState,
                onOpenMedicalLeave = { showMedicalLeaveModal = true },
                referralState = referralState,
                onOpenReferral = { showReferralModal = true },
                patientInstructionsState = patientInstructionsState,
                onPatientInstructionsChange = { patientInstructionsState = it },
                onOpenInstructions = { showInstructionsModal = true },
                onPreviewA4Doc = handlePreviewA4Doc,
                onShareA4Pdf = handleShareA4Pdf,
                onSendToPharmacy = handleSendToPharmacy,
                currencyFmt = currencyFmt,
                patient = activePatient,
                pastConsultations = pastConsultations,
                subjective = subjective,
                isReadOnly = isReadOnly,
                isRecallEditMode = isRecallEditMode,
                onCancelRecall = {
                  activePatient?.id?.let { id ->
                    viewModel.cancelRecallPatientConsultation(id)
                    Toast.makeText(context, "ပြင်ဆင်မှု ပယ်ဖျက်ပြီး မူလနေရာသို့ ပြန်ပို့ပြီးပါပြီ", Toast.LENGTH_SHORT).show()
                  }
                }
              )
            }
          }
        } else {
          Column(
            modifier = Modifier
              .fillMaxWidth()
              .weight(1f)
              .verticalScroll(mobileScrollState),
            verticalArrangement = Arrangement.spacedBy(8.dp)
          ) {
            key(sessionKey) {
            ConsultationClinicalRecordPane(
              patient = patient,
              viewModel = viewModel,
              activeComplaint = activeComplaint,
              isEditingVitals = isEditingVitals,
              onToggleEditVitals = { isEditingVitals = !isEditingVitals },
              onSaveVitals = onSaveVitalsAction,
              bpText = bpText,
              onBpChange = { bpText = it },
              pulseText = pulseText,
              onPulseChange = { pulseText = it },
              tempText = tempText,
              onTempChange = { tempText = it },
              spo2Text = spo2Text,
              onSpo2Change = { spo2Text = it },
              weightText = weightText,
              onWeightChange = { weightText = it },
              rbsText = rbsText,
              onRbsChange = { rbsText = it },
              onOpenTrends = { showTrendsModal = true },
              onOpenVaccines = { showVaccinesModal = true },
              onOpenAttachments = { showAttachmentsModal = true },
              attachmentsState = attachmentsState,
              onOpenAiConsult = { showAiAssistantModal = true },
              pastConsultations = pastConsultations,
              prescribedDrugs = prescribedDrugs,
              selectedDiagnoses = selectedDiagnoses,
              selectedProcedures = selectedProcedures,
              selectedInvestigations = selectedInvestigations,
              onUpdateAssessment = { assessment = it },
              onUpdatePlan = { plan = it },
              onUpdateObjective = {
                objective = it
                canvasNotesState = it
                draftFlushHolder.latestObjective = it
                if (draftFlushHolder.isDisposed) {
                  draftFlushHolder.flushFn?.invoke(null, it)
                }
              },
              subjective = subjective,
              onSubjectiveChange = {
                subjective = it
                draftFlushHolder.latestSubjective = it
                if (draftFlushHolder.isDisposed) {
                  draftFlushHolder.flushFn?.invoke(it, null)
                }
              },
              anatomyStrokes = anatomyStrokes,
              drawingPagesState = drawingPagesState,
              anatomyPageCount = anatomyPageCount,
              objective = objective,
              canvasNotesState = canvasNotesState,
              onOpenFullscreenCanvas = { showScribbleExpanded = true },
              onEditRecord = { record -> if (!isReadOnly) editingConsultation = record },
              isReadOnly = isReadOnly,
              isRecallEditMode = isRecallEditMode
            )
            }

            val mobilePatientLabOrders = remember(activePatient, labOrders) {
              if (activePatient == null) emptyList()
              else labOrders.filter { ord ->
                val idMatches = activePatient.id.isNotBlank() && activePatient.id != "WALK-IN" && ord.patientId == activePatient.id
                val hnMatches = activePatient.hn.isNotBlank() && !activePatient.hn.equals("WALK-IN", ignoreCase = true) && ord.patientHn.equals(activePatient.hn, ignoreCase = true)
                val nameMatches = ord.patientName.isBlank() ||
                                  ord.patientName.equals(activePatient.name, ignoreCase = true) ||
                                  activePatient.name.contains(ord.patientName, ignoreCase = true) ||
                                  ord.patientName.contains(activePatient.name, ignoreCase = true)
                (idMatches || hnMatches) && nameMatches
              }
            }
            ConsultationLabResultsCard(mobilePatientLabOrders, clinicSettings, context)

            ConsultationPrescriptionAndBillingPane(
              prescribedDrugs = prescribedDrugs,
              onOpenAddDrug = { showAddDrugModal = true },
              orderedTreatmentCards = orderedTreatmentCards,
              onOpenAddTreatmentOrder = {
                editingTreatmentIndex = null
                showAddTreatmentOrderModal = true
              },
              onEditTreatmentOrder = { idx ->
                editingTreatmentIndex = idx
                showAddTreatmentOrderModal = true
              },
              procedures = procedures,
              selectedProcedures = selectedProcedures,
              medicines = medicines,
              onOpenCustomProcedure = { showCustomProcedureModal = true },
              consultationFeeText = consultationFeeText,
              onConsultationFeeChange = { consultationFeeText = it },
              serviceFeeText = serviceFeeText,
              onServiceFeeChange = { serviceFeeText = it },
              followUpAppointmentText = followUpAppointmentText,
              onFollowUpAppointmentChange = { followUpAppointmentText = it },
              medicalLeaveState = medicalLeaveState,
              onOpenMedicalLeave = { showMedicalLeaveModal = true },
              referralState = referralState,
              onOpenReferral = { showReferralModal = true },
              patientInstructionsState = patientInstructionsState,
              onPatientInstructionsChange = { patientInstructionsState = it },
              onOpenInstructions = { showInstructionsModal = true },
              onPreviewA4Doc = handlePreviewA4Doc,
              onShareA4Pdf = handleShareA4Pdf,
              onSendToPharmacy = handleSendToPharmacy,
              currencyFmt = currencyFmt,
              patient = activePatient,
              pastConsultations = pastConsultations,
              subjective = subjective,
              isReadOnly = isReadOnly,
              isRecallEditMode = isRecallEditMode,
              onCancelRecall = {
                activePatient?.id?.let { id ->
                  viewModel.cancelRecallPatientConsultation(id)
                  Toast.makeText(context, "ပြင်ဆင်မှု ပယ်ဖျက်ပြီး မူလနေရာသို့ ပြန်ပို့ပြီးပါပြီ", Toast.LENGTH_SHORT).show()
                }
              }
            )
          }
        }
      } else {
        // No patient currently active in consultation queue
        Card(
          modifier = Modifier
            .fillMaxWidth()
            .padding(top = 12.dp),
          shape = RoundedCornerShape(8.dp),
          colors = CardDefaults.cardColors(containerColor = PureWhite),
          border = CardDefaults.outlinedCardBorder()
        ) {
          Column(
            modifier = Modifier
              .fillMaxWidth()
              .padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
          ) {
            Icon(Icons.Default.MedicalServices, contentDescription = null, tint = MedicalGreen, modifier = Modifier.size(44.dp))
            Spacer(modifier = Modifier.height(10.dp))
            Text(
              "ဆရာဝန် ပြသရန် စောင့်ဆိုင်းနေသော လူနာမရှိပါ",
              fontWeight = FontWeight.Bold,
              fontSize = 14.sp,
              color = DarkGrayText
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
              "လူနာသစ် (New Patient) သို့မဟုတ် ရက်ချိန်းပြန်ပြ (Follow-up) စာရင်းသွင်းပြီးမှသာ ဆရာဝန်ဆေးမှတ်တမ်း စတင်နိုင်ပါမည်။",
              fontSize = 11.sp,
              color = SlateMuted,
              textAlign = androidx.compose.ui.text.style.TextAlign.Center
            )
            Spacer(modifier = Modifier.height(14.dp))
            if (isTabletLayout) {
              Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(
                  onClick = { viewModel.setTab(1) },
                  colors = ButtonDefaults.buttonColors(containerColor = MedicalGreen),
                  shape = RoundedCornerShape(6.dp)
                ) {
                  Icon(Icons.Default.People, contentDescription = null, modifier = Modifier.size(14.dp))
                  Spacer(modifier = Modifier.width(5.dp))
                  Text("လူနာစာရင်းသို့ သွားရန် (Queue)", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
                OutlinedButton(
                  onClick = { viewModel.setTab(8) },
                  shape = RoundedCornerShape(6.dp),
                  border = BorderStroke(1.dp, SkyBluePrimary)
                ) {
                  Icon(Icons.Default.FolderShared, contentDescription = null, tint = SkyBlueDark, modifier = Modifier.size(14.dp))
                  Spacer(modifier = Modifier.width(5.dp))
                  Text("ဆေးမှတ်တမ်းဟောင်းများ (EMR Archive)", fontSize = 11.sp, color = SkyBlueDark, fontWeight = FontWeight.Bold)
                }
              }
            } else {
              Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
              ) {
                Button(
                  onClick = { viewModel.setTab(1) },
                  colors = ButtonDefaults.buttonColors(containerColor = MedicalGreen),
                  shape = RoundedCornerShape(6.dp),
                  modifier = Modifier.fillMaxWidth().height(40.dp)
                ) {
                  Icon(Icons.Default.People, contentDescription = null, modifier = Modifier.size(15.dp))
                  Spacer(modifier = Modifier.width(6.dp))
                  Text("လူနာစာရင်းသို့ သွားရန် (Queue)", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
                OutlinedButton(
                  onClick = { viewModel.setTab(8) },
                  shape = RoundedCornerShape(6.dp),
                  border = BorderStroke(1.dp, SkyBluePrimary),
                  modifier = Modifier.fillMaxWidth().height(40.dp)
                ) {
                  Icon(Icons.Default.FolderShared, contentDescription = null, tint = SkyBlueDark, modifier = Modifier.size(15.dp))
                  Spacer(modifier = Modifier.width(6.dp))
                  Text("ဆေးမှတ်တမ်းဟောင်းများ (EMR Archive)", fontSize = 12.sp, color = SkyBlueDark, fontWeight = FontWeight.Bold)
                }
              }
            }

            if (consultationQueuePatients.isNotEmpty()) {
              Spacer(modifier = Modifier.height(16.dp))
              HorizontalDivider(color = BorderGrey, thickness = 0.6.dp)
              Spacer(modifier = Modifier.height(10.dp))
              Text("စောင့်ဆိုင်းနေသော လူနာများ (${consultationQueuePatients.size}):", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = SlateDark)
              Spacer(modifier = Modifier.height(6.dp))
              LazyColumn(
                modifier = Modifier
                  .fillMaxWidth()
                  .heightIn(max = 280.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
              ) {
                items(consultationQueuePatients, key = { it.id }) { p ->
                  Surface(
                    modifier = Modifier
                      .fillMaxWidth()
                      .clip(RoundedCornerShape(6.dp))
                      .clickable {
                        viewModel.selectPatient(p.id)
                        viewModel.updatePatientStatus(p.id, QueueStatus.IN_CONSULTATION)
                      },
                    shape = RoundedCornerShape(6.dp),
                    color = BackgroundSurface,
                    border = BorderStroke(0.5.dp, BorderGray)
                  ) {
                    Row(
                      modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 7.dp),
                      horizontalArrangement = Arrangement.SpaceBetween,
                      verticalAlignment = Alignment.CenterVertically
                    ) {
                      Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Box(
                          modifier = Modifier
                            .size(26.dp)
                            .clip(CircleShape)
                            .background(if (p.isFollowUp) Color(0xFFF3E8FF) else SoftGreenContainer),
                          contentAlignment = Alignment.Center
                        ) {
                          Text(
                            "#${p.queueNumber}",
                            fontWeight = FontWeight.Bold,
                            fontSize = 11.sp,
                            color = if (p.isFollowUp) Color(0xFF7E22CE) else MedicalGreenDark
                          )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Column {
                          Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(p.name, fontWeight = FontWeight.Bold, fontSize = 13.sp, color = DarkGrayText)
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("• ${p.hn} • ${p.formattedAgeShort}/${p.gender.name.first()}", fontSize = 10.5.sp, color = SlateMuted)
                          }
                          Text(p.chiefComplaint, fontSize = 10.sp, color = SlateMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                      }
                      Button(
                        onClick = {
                          viewModel.selectPatient(p.id)
                          viewModel.updatePatientStatus(p.id, QueueStatus.IN_CONSULTATION)
                        },
                        shape = RoundedCornerShape(4.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = MedicalGreen),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                        modifier = Modifier.height(28.dp)
                      ) {
                        Text("Consult", fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
                      }
                    }
                  }
                }
              }
            }
          }
        }
      }
    }
  }

  // Modals
  if (showPatientSelectorDialog) {
    PatientSelectorDialog(
      patients = patients,
      activePatientId = activePatient?.id,
      onSelectPatient = { patientId ->
        viewModel.selectPatient(patientId)
        val p = patients.find { it.id == patientId }
        if (p != null && (p.status == QueueStatus.WAITING || p.status == QueueStatus.IN_CONSULTATION)) {
          viewModel.updatePatientStatus(patientId, QueueStatus.IN_CONSULTATION)
        }
      },
      onDismiss = { showPatientSelectorDialog = false }
    )
  }

  if (showAttendingDoctorDialog) {
    val doctorUsers = users.filter { it.role == UserRole.DOCTOR }
    val defaultDoc = Triple(clinicSettings.doctorName, clinicSettings.doctorDegree, clinicSettings.doctorSama)
    AttendingDoctorSelectorDialog(
      currentDoctor = effectiveDoctor,
      doctorUsers = doctorUsers,
      defaultClinicDoctor = defaultDoc,
      onSelectDoctorAccount = { doc ->
        viewModel.setAttendingDoctor(doc)
      },
      onSetCustomDoctor = { name, degree, sama ->
        viewModel.setCustomAttendingDoctor(name, degree, sama)
      },
      onResetToDefault = {
        viewModel.setAttendingDoctor(null)
      },
      onDismiss = { showAttendingDoctorDialog = false }
    )
  }

  if (showDiscardConfirmation && activePatient != null) {
    AlertDialog(
      onDismissRequest = { showDiscardConfirmation = false },
      icon = {
        Icon(Icons.Default.Cancel, contentDescription = null, tint = Color(0xFFDC2626), modifier = Modifier.size(32.dp))
      },
      title = {
        Text("ဆေးစစ်ချက် ပယ်ဖျက်ရန် အတည်ပြုပါ", fontSize = 13.5.sp, fontWeight = FontWeight.Bold, color = SlateDark)
      },
      text = {
        Text(
          "လူနာ \"${activePatient.name}\" (${activePatient.hn}) ၏ လက်ရှိ စစ်ဆေးနေသော မှတ်စုများကို မသိမ်းဆည်းဘဲ စာရင်းမှ ပယ်ဖျက်၍ Waiting Queue သို့ ပြန်လည်ပို့ဆောင်ပါမည်လား?",
          fontSize = 11.sp,
          color = DarkGrayText,
          lineHeight = 16.sp
        )
      },
      confirmButton = {
        Button(
          onClick = {
            viewModel.discardCurrentConsultation(activePatient.id)
            showDiscardConfirmation = false
          },
          colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFDC2626)),
          shape = RoundedCornerShape(6.dp)
        ) {
          Text("ပယ်ဖျက်မည် (Discard Draft)", fontSize = 11.sp, fontWeight = FontWeight.Bold)
        }
      },
      dismissButton = {
        OutlinedButton(
          onClick = { showDiscardConfirmation = false },
          shape = RoundedCornerShape(6.dp)
        ) {
          Text("ဆက်လက်စစ်ဆေးမည် (Keep)", fontSize = 11.sp)
        }
      }
    )
  }

  if (showAddDrugModal && activePatient != null) {
    DrugPickerModal(
      patient = activePatient,
      medicines = medicines,
      onDismiss = { showAddDrugModal = false },
      onDrugAdded = { drug ->
        prescribedDrugs.add(drug)
        showAddDrugModal = false
      }
    )
  }

  if (showAddTreatmentOrderModal && activePatient != null) {
    AddTreatmentOrderModal(
      patient = activePatient,
      medicines = medicines,
      clinicSettings = clinicSettings,
      procedures = procedures,
      doctorName = effectiveDoctor.first,
      initialCard = editingTreatmentIndex?.let { orderedTreatmentCards.getOrNull(it) },
      onDismiss = {
        editingTreatmentIndex = null
        showAddTreatmentOrderModal = false
      },
      onConfirm = { card ->
        val idx = editingTreatmentIndex
        if (idx != null && idx in orderedTreatmentCards.indices) {
          orderedTreatmentCards[idx] = card
        } else {
          orderedTreatmentCards.add(card)
        }
        editingTreatmentIndex = null
        showAddTreatmentOrderModal = false
      }
    )
  }

  if (showCustomProcedureModal) {
    CustomProcedureModal(
      medicines = medicines,
      onDismiss = { showCustomProcedureModal = false },
      onSaveProcedure = { name, myanmarName, category, fee, notes, dt, consumables, consItems ->
        val newProc = viewModel.addCustomProcedure(
          name = name,
          myanmarName = myanmarName,
          category = category,
          fee = fee,
          notes = notes,
          consumables = consumables,
          dateTime = dt,
          consumableItems = consItems
        )
        if (category.isNotBlank()) {
          viewModel.addProcedureCategory(category)
        }
        selectedProcedures.add(newProc)
        showCustomProcedureModal = false
      }
    )
  }

  if (showScribbleExpanded) {
    A4AnatomyCanvasDialog(
      patient = activePatient,
      initialStrokes = anatomyStrokes,
      initialPages = drawingPagesState,
      initialNotes = canvasNotesState,
      onDismiss = { showScribbleExpanded = false },
      onSave = { updatedStrokes, count ->
        anatomyStrokes.clear()
        anatomyStrokes.addAll(updatedStrokes)
        anatomyPageCount = count
      },
      onSavePages = { pages, notes ->
        drawingPagesState.clear()
        drawingPagesState.addAll(pages)
        canvasNotesState = notes
      }
    )
  }

  if (showMedicalLeaveModal) {
    MedicalLeaveModal(
      patient = activePatient,
      initialRecord = medicalLeaveState,
      diagnosisDefault = selectedDiagnoses.firstOrNull() ?: assessment,
      onDismiss = { showMedicalLeaveModal = false },
      onSave = { record ->
        medicalLeaveState = record
        showMedicalLeaveModal = false
      },
      onRemove = {
        medicalLeaveState = null
        showMedicalLeaveModal = false
      }
    )
  }

  if (showReferralModal) {
    ReferralFormModal(
      patient = activePatient,
      initialRecord = referralState,
      diagnosisDefault = selectedDiagnoses.firstOrNull() ?: assessment,
      clinicalSummaryDefault = buildString {
        if (subjective.isNotBlank()) append("History & Presentation:\n${subjective.replace("[BR]", "\n")}\n")
        if (objective.isNotBlank()) append("Clinical Examination: $objective\n")
        if (assessment.isNotBlank()) append("Assessment: $assessment")
      }.trim().ifBlank { assessment },
      currentMedicationsDefault = buildList {
        prescribedDrugs.forEach { add(it.toReferralSummaryLine()) }
        orderedTreatmentCards.forEach { tc ->
          val line = tc.orderSummaryText
          add(if (line.startsWith("•")) line else "• $line")
        }
        selectedProcedures.filter { it.name.isNotBlank() }.forEach { proc ->
          val notePart = if (proc.notes.isNotBlank()) " — ${proc.notes}" else ""
          add("• Procedure: ${proc.name}$notePart")
        }
      }.joinToString("\n"),
      onDismiss = { showReferralModal = false },
      onSave = { record ->
        referralState = record
        showReferralModal = false
      },
      onRemove = {
        referralState = null
        showReferralModal = false
      }
    )
  }

  if (showInstructionsModal) {
    PatientInstructionsModal(
      instructions = patientInstructionsState,
      onDismiss = { showInstructionsModal = false },
      onSave = { updated ->
        patientInstructionsState = updated
        showInstructionsModal = false
      }
    )
  }

  if (showAttachmentsModal && activePatient != null) {
    MedicalAttachmentsDialog(
      patient = activePatient,
      attachments = attachmentsState.toList(),
      onDismiss = { showAttachmentsModal = false },
      isReadOnly = isReadOnly,
      onAddAttachment = { att ->
        if (!isReadOnly) {
          if (attachmentsState.none { it.id == att.id }) {
            attachmentsState.add(att)
          }
          viewModel.syncConsultationAttachments(
            patientId = activePatient.id,
            recalledConsultationId = recalledConsId,
            attachments = attachmentsState.toList()
          )
        }
      },
      onDeleteAttachment = { id ->
        if (!isReadOnly) {
          attachmentsState.removeAll { it.id == id }
          viewModel.syncConsultationAttachments(
            patientId = activePatient.id,
            recalledConsultationId = recalledConsId,
            attachments = attachmentsState.toList()
          )
        }
      },
      onUpdateAttachment = { updatedAtt ->
        if (!isReadOnly) {
          val idx = attachmentsState.indexOfFirst { it.id == updatedAtt.id }
          if (idx >= 0) {
            attachmentsState[idx] = updatedAtt
          } else {
            attachmentsState.add(updatedAtt)
          }
          viewModel.syncConsultationAttachments(
            patientId = activePatient.id,
            recalledConsultationId = recalledConsId,
            attachments = attachmentsState.toList()
          )
        }
      }
    )
  }

  if (showTrendsModal && activePatient != null) {
    val vitalHistory = viewModel.getPatientVitalsHistory(activePatient.id)
    ChronicDiseaseTrendsDialog(
      patient = activePatient,
      vitalHistory = vitalHistory,
      onDismiss = { showTrendsModal = false },
      onAddVitalPoint = { point -> viewModel.addVitalHistoryPoint(activePatient.id, point) }
    )
  }

  if (showAiAssistantModal && activePatient != null) {
    val liveAiCtx = remember(
      activePatient.id,
      bpText,
      pulseText,
      tempText,
      spo2Text,
      weightText,
      rbsText,
      subjective,
      objective,
      canvasNotesState,
      assessment,
      plan,
      selectedDiagnoses.toList(),
      prescribedDrugs.toList(),
      selectedProcedures.toList(),
      selectedInvestigations.toList(),
      orderedTreatmentCards.toList(),
      labOrders,
      pastConsultations
    ) {
      val parsedTempF = tempText.toDoubleOrNull()
      val parsedTempC = if (parsedTempF != null && parsedTempF > 50.0) (parsedTempF - 32.0) * 5.0 / 9.0 else activePatient.vitals.temperatureCelsius
      val liveVitals = VitalSigns(
        bloodPressure = bpText.ifBlank { activePatient.vitals.bloodPressure },
        pulseRate = pulseText.toIntOrNull() ?: activePatient.vitals.pulseRate,
        temperatureCelsius = parsedTempC,
        oxygenSaturation = spo2Text.toIntOrNull() ?: activePatient.vitals.oxygenSaturation,
        weightKg = weightText.toDoubleOrNull() ?: activePatient.vitals.weightKg,
        rbs = rbsText.toDoubleOrNull() ?: activePatient.vitals.rbs
      )
      val liveRecord = ConsultationRecord(
        id = recalledConsId ?: "LIVE-${activePatient.id}",
        patientId = activePatient.id,
        patientName = "",
        patientHn = activePatient.hn,
        subjective = subjective,
        objective = objective.ifBlank { canvasNotesState },
        canvasNotes = canvasNotesState,
        assessment = assessment,
        plan = plan,
        diagnosisList = selectedDiagnoses.toList(),
        prescriptions = prescribedDrugs.toList(),
        selectedProcedures = selectedProcedures.toList(),
        suggestedInvestigations = selectedInvestigations.toList(),
        draftTreatmentCards = orderedTreatmentCards.toList(),
        vitals = liveVitals
      )
      com.example.service.ai.ClinicAiService.buildConsultationContext(
        patient = activePatient,
        record = liveRecord,
        labOrders = labOrders,
        pastConsultations = pastConsultations,
        treatmentCards = orderedTreatmentCards.toList(),
        vitalsOverride = liveVitals
      )
    }
    ClinicAiAssistantModal(
      viewModel = viewModel,
      livePatientContext = liveAiCtx,
      onInsertIntoNotes = { aiText ->
        val cleanAdd = "[AI Clinical Note]\n${aiText.trim()}"
        val updatedObj = if (objective.isBlank()) cleanAdd else "${objective.trim()}\n\n$cleanAdd"
        objective = updatedObj
        canvasNotesState = updatedObj
        draftFlushHolder.latestObjective = updatedObj
      },
      onDismiss = { showAiAssistantModal = false }
    )
  }

  if (showVaccinesModal && activePatient != null) {
    val patientVaccines = remember(vaccineRecords, activePatient.id) {
      viewModel.getVaccinesForPatient(activePatient.id)
    }
    VaccinationTrackerDialog(
      patient = activePatient,
      vaccines = patientVaccines,
      onDismiss = { showVaccinesModal = false },
      onAddVaccine = { rec ->
        viewModel.addVaccineRecord(rec)
        if (!rec.nextDueDate.isNullOrBlank()) {
          followUpAppointmentText = "ကာကွယ်ဆေး (${rec.vaccineName} - ${rec.doseNumber}): ${rec.nextDueDate}"
        }
      },
      onUpdateVaccine = { rec ->
        viewModel.saveOrUpdateVaccineRecord(rec)
        if (!rec.nextDueDate.isNullOrBlank()) {
          followUpAppointmentText = "ကာကွယ်ဆေး (${rec.vaccineName} - ${rec.doseNumber}): ${rec.nextDueDate}"
        }
      },
      onDeleteVaccine = { id -> viewModel.deleteVaccineRecord(id) }
    )
  }

  if (showConfirmSaveDialog && activePatient != null) {
    AlertDialog(
      onDismissRequest = { showConfirmSaveDialog = false },
      icon = {
        Icon(Icons.Default.Save, contentDescription = null, tint = MedicalGreen, modifier = Modifier.size(28.dp))
      },
      title = {
        Text(
          if (isRecallEditMode) "ပြင်ဆင်မှု သိမ်းဆည်းမည် (Update Recalled Record)" else "Save & Finalize Consultation",
          fontWeight = FontWeight.Bold,
          fontSize = 15.sp,
          color = DarkGrayText
        )
      },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
          Text(
            if (isRecallEditMode) {
              "လူနာအသစ်ထည့်ခြင်းမဟုတ်ဘဲ ယခင်ဆေးကုသမှုမှတ်တမ်းနှင့် ဘောင်ချာအား ပြင်ဆင်သိမ်းဆည်းမည်ဖြစ်ပါသည်:"
            } else {
              "ဆေးကုသမှုမှတ်တမ်း သိမ်းဆည်းပြီး ဘောင်ချာထုတ်ရန် ငွေရှင်းကောင်တာသို့ ပို့ဆောင်ရန် အတည်ပြုပါ:"
            },
            fontSize = 11.sp,
            color = SlateDark
          )
          Surface(
            shape = RoundedCornerShape(6.dp),
            color = Color(0xFFF1F5F9),
            modifier = Modifier.fillMaxWidth()
          ) {
            Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
              Text("• Patient: ${activePatient.name} (${activePatient.hn})", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = DarkGrayText)
              if (selectedDiagnoses.isNotEmpty()) {
                Text("• Diagnosis: ${selectedDiagnoses.joinToString(", ")}", fontSize = 10.5.sp, color = SlateDark)
              }
              Text("• Prescriptions: ${prescribedDrugs.size} items", fontSize = 10.5.sp, color = SlateDark)
              if (selectedProcedures.isNotEmpty()) {
                Text("• Procedures: ${selectedProcedures.size} items", fontSize = 10.5.sp, color = SlateDark)
              }
              if (followUpAppointmentText.isNotBlank()) {
                Text("• Follow-up: $followUpAppointmentText", fontSize = 10.5.sp, color = MedicalGreenDark)
              }
            }
          }
        }
      },
      confirmButton = {
        Button(
          onClick = {
            showConfirmSaveDialog = false
            doCompleteConsultation()
          },
          colors = ButtonDefaults.buttonColors(containerColor = if (isRecallEditMode) Color(0xFFD97706) else MedicalGreen),
          shape = RoundedCornerShape(6.dp)
        ) {
          Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp))
          Spacer(modifier = Modifier.width(4.dp))
          Text(
            if (isRecallEditMode) "ပြင်ဆင်မှု သိမ်းမည် (Save Edit)" else "Confirm & Save File",
            fontWeight = FontWeight.Bold,
            fontSize = 11.5.sp
          )
        }
      },
      dismissButton = {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          if (isRecallEditMode) {
            OutlinedButton(
              onClick = {
                showConfirmSaveDialog = false
                viewModel.cancelRecallPatientConsultation(activePatient.id)
                Toast.makeText(context, "ပြင်ဆင်မှု ပယ်ဖျက်ပြီး မူလနေရာသို့ ပြန်ပို့ပြီးပါပြီ", Toast.LENGTH_SHORT).show()
              },
              shape = RoundedCornerShape(6.dp),
              border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFD97706))
            ) {
              Text("Cancel Edit (မပြင်တော့ပါ)", fontSize = 11.sp, color = Color(0xFF92400E))
            }
          }
          OutlinedButton(
            onClick = { showConfirmSaveDialog = false },
            shape = RoundedCornerShape(6.dp)
          ) {
            Text(if (isRecallEditMode) "Back" else "Cancel", fontSize = 11.5.sp)
          }
        }
      }
    )
  }

  // Edit Past Consultation Dialog
  editingConsultation?.let { record ->
    StructuredClinicalEditDialog(
      record = record,
      onDismiss = { editingConsultation = null },
      onSave = { updated ->
        viewModel.updateConsultation(updated)
        editingConsultation = null
        Toast.makeText(context, "ဆေးမှတ်တမ်း အောင်မြင်စွာ ပြင်ဆင်သိမ်းဆည်းပြီးပါပြီ", Toast.LENGTH_SHORT).show()
      }
    )
  }
}

/**
 * Dialog to edit previously saved consultation record (Delegates to StructuredClinicalEditDialog)
 */
@Composable
fun EditConsultationDialog(
  record: ConsultationRecord,
  onDismiss: () -> Unit,
  onSave: (ConsultationRecord) -> Unit
) {
  StructuredClinicalEditDialog(record = record, onDismiss = onDismiss, onSave = onSave)
}


@Composable
private fun ConsultationLabResultsCard(
  patientLabOrders: List<LabOrder>,
  clinicSettings: ClinicSettings,
  context: android.content.Context
) {
  if (patientLabOrders.isEmpty()) return
  Surface(
    modifier = Modifier.fillMaxWidth(),
    shape = RoundedCornerShape(8.dp),
    color = PureWhite,
    border = BorderStroke(1.dp, Color(0xFFCBD5E1))
  ) {
    Column(modifier = Modifier.padding(10.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
      ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
          Icon(Icons.Default.Science, contentDescription = null, tint = OceanGreenPrimary, modifier = Modifier.size(16.dp))
          Spacer(modifier = Modifier.width(6.dp))
          Text(
            "ဓာတ်ခွဲစစ်ဆေးချက် အဖြေများ / Lab Results (${patientLabOrders.size})",
            fontWeight = FontWeight.Bold,
            fontSize = 11.5.sp,
            color = DarkGrayText
          )
        }
      }
      Spacer(modifier = Modifier.height(6.dp))
      patientLabOrders.forEach { order ->
        Surface(
          modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
          shape = RoundedCornerShape(6.dp),
          color = Color(0xFFF8FAFC),
          border = BorderStroke(0.6.dp, Color(0xFFE2E8F0))
        ) {
          Column(modifier = Modifier.padding(8.dp)) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically
            ) {
              Column {
                Text(order.formattedItemNames.ifBlank { order.orderNumber }, fontWeight = FontWeight.Bold, fontSize = 11.sp, color = OceanGreenPrimary)
                Text("Date: ${order.orderDate} • Status: ${order.status.name}", fontSize = 9.sp, color = SlateMuted)
              }
              IconButton(
                onClick = { LabPrintHelper.printLabReportA4(context, order, null, clinicSettings) },
                modifier = Modifier.size(24.dp)
              ) {
                Icon(Icons.Default.Print, contentDescription = "Print Lab", tint = OceanGreenPrimary, modifier = Modifier.size(14.dp))
              }
            }
            order.items.forEach { testItem ->
              if (testItem.parameters.isNotEmpty()) {
                Spacer(modifier = Modifier.height(3.dp))
                Text(testItem.testName, fontSize = 10.sp, fontWeight = FontWeight.SemiBold, color = SlateDark)
                val isCbcPanel = testItem.isHematologyCbcPanel()
                testItem.parameters.forEach { res ->
                  val isHigh = res.flag.contains("High", ignoreCase = true)
                  val isLow = res.flag.contains("Low", ignoreCase = true)
                  val isCbcHeadline = isCbcPanel && res.isCbcMainHeadline()
                  Row(
                    modifier = Modifier
                      .fillMaxWidth()
                      .then(
                        if (isCbcHeadline) {
                          Modifier
                            .background(Color(0xFFE0F2FE), RoundedCornerShape(4.dp))
                            .padding(horizontal = 5.dp, vertical = 2.dp)
                        } else {
                          Modifier.padding(start = if (isCbcPanel) 10.dp else 0.dp, top = 1.dp, bottom = 1.dp)
                        }
                      ),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                  ) {
                    Text(
                      res.name,
                      fontSize = 9.5.sp,
                      fontWeight = if (isCbcHeadline) FontWeight.Bold else FontWeight.Normal,
                      color = if (isCbcHeadline) Color(0xFF0C4A6E) else DarkGrayText,
                      modifier = Modifier.weight(1.2f)
                    )
                    Row(modifier = Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                      Text(
                        res.result,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (isHigh) Color(0xFFDC2626) else if (isLow) Color(0xFF2563EB) else DarkGrayText
                      )
                      if (isHigh) {
                        Text(" ▲", fontSize = 9.sp, fontWeight = FontWeight.Bold, color = Color(0xFFDC2626))
                      } else if (isLow) {
                        Text(" ▼", fontSize = 9.sp, fontWeight = FontWeight.Bold, color = Color(0xFF2563EB))
                      }
                      if (res.unit.isNotBlank()) {
                        Text(" ${res.unit}", fontSize = 8.5.sp, color = SlateMuted)
                      }
                    }
                    if (res.referenceRange.isNotBlank()) {
                      val refText = if (res.referenceRange.contains("\n")) {
                        res.referenceRange.trim()
                      } else {
                        "(${res.referenceRange.trim()})"
                      }
                      Text(
                        refText,
                        fontSize = 8.5.sp,
                        lineHeight = 11.5.sp,
                        color = SlateMuted,
                        modifier = Modifier.weight(0.8f)
                      )
                    }
                  }
                }
              }
            }
            if (order.notes.isNotBlank()) {
              Spacer(modifier = Modifier.height(3.dp))
              Text("Note: ${order.notes}", fontSize = 9.sp, color = SlateDark)
            }
          }
        }
      }
    }
  }
}
