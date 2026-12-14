package com.example.ui.screens.ai

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.model.Gender
import com.example.model.Medicine
import com.example.model.Patient
import com.example.model.QueueStatus
import com.example.service.ai.*
import com.example.ui.components.ClinicOutlinedTextField
import com.example.ui.theme.*
import com.example.viewmodel.ClinicViewModel
import java.util.Locale

private enum class AiAssistantTab(val label: String) {
  CONSULT("💬 AI Consult"),
  EMERGENCY("🚨 Emergency"),
  LIBRARY("📚 Library"),
  SETTINGS("⚙️ Settings & Guide")
}

@Composable
fun ClinicAiAssistantModal(
  viewModel: ClinicViewModel,
  livePatientContext: ClinicAiConsultationContext?,
  onInsertIntoNotes: ((String) -> Unit)? = null,
  onDismiss: () -> Unit
) {
  Dialog(
    onDismissRequest = onDismiss,
    properties = DialogProperties(usePlatformDefaultWidth = false)
  ) {
    Surface(
      modifier = Modifier
        .fillMaxWidth(0.96f)
        .fillMaxHeight(0.92f),
      shape = RoundedCornerShape(12.dp),
      color = BackgroundSurface,
      border = BorderStroke(1.dp, MedicalGreen.copy(alpha = 0.4f))
    ) {
      ClinicAiAssistantScreen(
        viewModel = viewModel,
        livePatientContext = livePatientContext,
        onInsertIntoNotes = onInsertIntoNotes,
        onClose = onDismiss
      )
    }
  }
}

@Composable
fun ClinicAiAssistantScreen(
  viewModel: ClinicViewModel,
  modifier: Modifier = Modifier,
  livePatientContext: ClinicAiConsultationContext? = null,
  onInsertIntoNotes: ((String) -> Unit)? = null,
  onClose: (() -> Unit)? = null
) {
  val context = LocalContext.current
  val aiConfig by viewModel.aiConfig.collectAsState()
  val aiMessages by viewModel.aiMessages.collectAsState()
  val isLoading by viewModel.isAiLoading.collectAsState()
  val snippets by viewModel.aiKnowledgeSnippets.collectAsState()
  val medicines by viewModel.medicines.collectAsState()
  val availableModels by viewModel.availableAiModels.collectAsState()
  val keyTestStatus by viewModel.aiKeyTestStatus.collectAsState()
  val isTestingKey by viewModel.isTestingAiKey.collectAsState()

  // When opened standalone from Navigation Drawer (livePatientContext == null),
  // build complete de-identified History + Exam + Labs + Treatment context for the chosen patient.
  val patients by viewModel.patients.collectAsState()
  val selectedPatientId by viewModel.selectedPatientId.collectAsState()
  val consultations by viewModel.consultations.collectAsState()
  val drafts by viewModel.draftConsultations.collectAsState()
  val labOrders by viewModel.labOrders.collectAsState()
  val treatmentCards by viewModel.treatmentCards.collectAsState()

  var pickedPatientId by remember(selectedPatientId) { mutableStateOf(selectedPatientId) }

  // Build complete searchable list across ALL patients in Queue + Live Unsaved Drafts + EMR Archive + Lab Orders
  val allSearchableCases = remember(
    livePatientContext,
    patients,
    consultations,
    drafts,
    labOrders
  ) {
    if (livePatientContext != null) {
      emptyList()
    } else {
      val consByPid = consultations.groupBy { it.patientId }
      val consByHn = consultations.filter { it.patientHn.isNotBlank() && !it.patientHn.equals("WALK-IN", true) }
        .groupBy { it.patientHn.trim().lowercase(Locale.US) }
      val labsByPid = labOrders.groupBy { it.patientId }
      val labsByHn = labOrders.filter { it.patientHn.isNotBlank() && !it.patientHn.equals("WALK-IN", true) }
        .groupBy { it.patientHn.trim().lowercase(Locale.US) }

      val mergedPatientsMap = LinkedHashMap<String, Patient>(patients.size + drafts.size + 16)
      patients.forEach { p -> mergedPatientsMap[p.id] = p }

      // Include any patient with an unsaved draft or saved EMR/Lab even if missing from active queue list
      drafts.values.forEach { d ->
        if (d.patientId.isNotBlank() && !mergedPatientsMap.containsKey(d.patientId)) {
          mergedPatientsMap[d.patientId] = Patient(
            id = d.patientId,
            hn = d.patientHn,
            name = d.patientName.ifBlank { "Live Consultation Case" },
            age = 0,
            status = QueueStatus.IN_CONSULTATION,
            vitals = d.vitals,
            chiefComplaint = d.subjective.take(120)
          )
        }
      }
      consultations.forEach { c ->
        if (c.patientId.isNotBlank() && !mergedPatientsMap.containsKey(c.patientId)) {
          mergedPatientsMap[c.patientId] = Patient(
            id = c.patientId,
            hn = c.patientHn,
            name = c.patientName.ifBlank { "EMR Record" },
            age = 0,
            status = QueueStatus.COMPLETED,
            vitals = c.vitals,
            chiefComplaint = c.subjective.take(120)
          )
        }
      }
      labOrders.forEach { ord ->
        if (ord.patientId.isNotBlank() && !mergedPatientsMap.containsKey(ord.patientId)) {
          mergedPatientsMap[ord.patientId] = Patient(
            id = ord.patientId,
            hn = ord.patientHn,
            name = ord.patientName.ifBlank { "Lab Patient" },
            age = ord.patientAge,
            gender = ord.patientGender,
            phone = ord.patientPhone,
            address = ord.patientAddress,
            status = QueueStatus.COMPLETED
          )
        }
      }

      mergedPatientsMap.values.map { p ->
        val hnKey = p.hn.trim().lowercase(Locale.US)
        val draftRec = drafts[p.id]
        val matchingCons = (consByPid[p.id].orEmpty() + if (hnKey.isNotBlank() && hnKey != "walk-in") consByHn[hnKey].orEmpty() else emptyList())
          .distinctBy { it.id }
          .sortedByDescending { it.timestamp }
        val matchingLabs = (labsByPid[p.id].orEmpty() + if (hnKey.isNotBlank() && hnKey != "walk-in") labsByHn[hnKey].orEmpty() else emptyList())
          .distinctBy { it.id }
        val latestRec = draftRec ?: matchingCons.firstOrNull()
        val diagSummary = latestRec?.diagnosisList?.joinToString(", ")
          .orEmpty()
          .ifBlank { latestRec?.assessment.orEmpty() }
        val complaintPreview = draftRec?.subjective?.ifBlank { null }
          ?: p.chiefComplaint.ifBlank { latestRec?.subjective.orEmpty() }
        val latestTs = maxOf(
          draftRec?.timestamp.orEmpty(),
          matchingCons.firstOrNull()?.timestamp.orEmpty(),
          p.registrationTime
        )
        val tier = when {
          draftRec != null || p.status == QueueStatus.IN_CONSULTATION -> 0
          p.status == QueueStatus.WAITING || p.status == QueueStatus.AT_PHARMACY || p.status == QueueStatus.AT_BILLING -> 1
          else -> 2
        }
        AiSearchablePatientCase(
          patient = p,
          hasLiveDraft = draftRec != null,
          savedEmrCount = matchingCons.size,
          labCount = matchingLabs.size,
          subtitlePreview = listOfNotNull(
            complaintPreview.takeIf { it.isNotBlank() }?.take(70),
            diagSummary.takeIf { it.isNotBlank() }?.let { "Dx: ${it.take(60)}" }
          ).joinToString(" • "),
          latestTimestamp = latestTs,
          sortTier = tier,
          searchBlob = "${p.name} ${p.hn} ${p.phone} $complaintPreview $diagSummary ${p.notes}".lowercase(Locale.US)
        )
      }.sortedWith(
        compareBy<AiSearchablePatientCase> { it.sortTier }
          .thenByDescending { it.latestTimestamp }
          .thenBy { it.patient.name.lowercase(Locale.US) }
      )
    }
  }

  val selectedSearchableCase = remember(livePatientContext, allSearchableCases, pickedPatientId) {
    if (livePatientContext != null) null
    else {
      allSearchableCases.find { it.patient.id == pickedPatientId }
        ?: allSearchableCases.firstOrNull()
    }
  }
  val standalonePatient = selectedSearchableCase?.patient

  val resolvedPatientContext = remember(
    livePatientContext,
    standalonePatient,
    consultations,
    drafts,
    labOrders,
    treatmentCards
  ) {
    if (livePatientContext != null) {
      livePatientContext
    } else if (standalonePatient != null) {
      val p = standalonePatient
      val draftRec = drafts[p.id]
      val pastList = consultations
        .filter { it.patientId == p.id || (p.hn.isNotBlank() && !p.hn.equals("WALK-IN", true) && it.patientHn.equals(p.hn, true)) }
        .sortedByDescending { it.timestamp }
      val latestRec = draftRec ?: pastList.firstOrNull()
      ClinicAiService.buildConsultationContext(
        patient = p,
        record = latestRec,
        labOrders = labOrders,
        pastConsultations = pastList,
        treatmentCards = treatmentCards
      )
    } else {
      null
    }
  }

  var selectedTab by remember { mutableStateOf(AiAssistantTab.CONSULT) }
  var questionInput by remember { mutableStateOf("") }

  Column(
    modifier = modifier
      .fillMaxSize()
      .background(BackgroundSurface)
  ) {
    // Compact Header + 4-Tab Bar
    Surface(
      color = PureWhite,
      shadowElevation = 1.dp,
      modifier = Modifier.fillMaxWidth()
    ) {
      Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically
        ) {
          Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
            Surface(
              shape = RoundedCornerShape(6.dp),
              color = SoftGreenContainer
            ) {
              Icon(
                Icons.Default.AutoAwesome,
                contentDescription = null,
                tint = MedicalGreenDark,
                modifier = Modifier
                  .padding(5.dp)
                  .size(16.dp)
              )
            }
            Spacer(modifier = Modifier.width(7.dp))
            Column {
              Text(
                "Clinic AI Assistant (ဆေးခန်း AI လက်ထောက်)",
                fontSize = 12.5.sp,
                fontWeight = FontWeight.Bold,
                color = DarkGrayText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
              )
              Text(
                if (aiConfig.hasApiKey) {
                  "Mode: ${aiConfig.modelName} • ${if (aiConfig.enableGoogleSearch) "Online Search ON" else "Direct"} • Privacy Safe"
                } else {
                  "Mode: Gemini Pro / NotebookLM Hybrid (0 Ks) + Offline Emergency"
                },
                fontSize = 9.sp,
                color = if (aiConfig.hasApiKey) MedicalGreenDark else SlateMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
              )
            }
          }

          if (onClose != null) {
            IconButton(onClick = onClose, modifier = Modifier.size(28.dp)) {
              Icon(Icons.Default.Close, contentDescription = "Close", tint = SlateMedium)
            }
          }
        }

        Spacer(modifier = Modifier.height(6.dp))

        Row(
          modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
          horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
          AiAssistantTab.entries.forEach { tab ->
            val isSel = selectedTab == tab
            Surface(
              shape = RoundedCornerShape(6.dp),
              color = if (isSel) MedicalGreen else SoftLightGray,
              border = if (isSel) null else BorderStroke(0.8.dp, BorderGrey),
              modifier = Modifier
                .clip(RoundedCornerShape(6.dp))
                .clickable { selectedTab = tab }
            ) {
              Text(
                tab.label,
                fontSize = 10.sp,
                fontWeight = if (isSel) FontWeight.Bold else FontWeight.Medium,
                color = if (isSel) PureWhite else DarkGrayText,
                modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
              )
            }
          }
        }
      }
    }

    when (selectedTab) {
      AiAssistantTab.CONSULT -> AiConsultTabContent(
        context = context,
        viewModel = viewModel,
        aiConfig = aiConfig,
        aiMessages = aiMessages,
        isLoading = isLoading,
        snippets = snippets,
        medicines = medicines,
        livePatientContext = resolvedPatientContext,
        searchableCases = allSearchableCases,
        selectedSearchableCase = selectedSearchableCase,
        onSelectStandalonePatient = { p -> pickedPatientId = p.id },
        questionInput = questionInput,
        onQuestionInputChange = { questionInput = it },
        onInsertIntoNotes = onInsertIntoNotes,
        onOpenSettings = { selectedTab = AiAssistantTab.SETTINGS },
        modifier = Modifier.weight(1f)
      )

      AiAssistantTab.EMERGENCY -> EmergencyProtocolTabContent(
        initialWeightKg = resolvedPatientContext?.weightKg ?: 60.0,
        modifier = Modifier.weight(1f)
      )

      AiAssistantTab.LIBRARY -> ClinicKnowledgeLibraryTab(
        context = context,
        viewModel = viewModel,
        snippets = snippets,
        customNotebookUrl = aiConfig.customNotebookUrl,
        onAskAiWithSnippet = { sn ->
          questionInput = "Guideline '${sn.title}' အပေါ်အခြေခံ၍ အရေးကြီးအချက်များနှင့် ဆေးပေးပုံကို အကျဉ်းချုပ်ပေးပါ။"
          selectedTab = AiAssistantTab.CONSULT
        },
        modifier = Modifier.weight(1f)
      )

      AiAssistantTab.SETTINGS -> AiSettingsAndGuideTab(
        context = context,
        aiConfig = aiConfig,
        availableModels = availableModels,
        keyTestStatus = keyTestStatus,
        isTestingKey = isTestingKey,
        onTestApiKey = { rawKey -> viewModel.testAndLoadAiModels(rawKey) },
        onSaveConfig = { updated ->
          viewModel.updateAiConfig(updated)
          Toast.makeText(context, "AI Settings သိမ်းဆည်းပြီးပါပြီ", Toast.LENGTH_SHORT).show()
        },
        modifier = Modifier.weight(1f)
      )
    }
  }
}

private data class AiSearchablePatientCase(
  val patient: Patient,
  val hasLiveDraft: Boolean,
  val savedEmrCount: Int,
  val labCount: Int,
  val subtitlePreview: String,
  val latestTimestamp: String,
  val sortTier: Int,
  val searchBlob: String
)

@Composable
private fun AiConsultTabContent(
  context: Context,
  viewModel: ClinicViewModel,
  aiConfig: ClinicAiConfig,
  aiMessages: List<ClinicAiMessage>,
  isLoading: Boolean,
  snippets: List<ClinicKnowledgeSnippet>,
  medicines: List<Medicine>,
  livePatientContext: ClinicAiConsultationContext?,
  searchableCases: List<AiSearchablePatientCase> = emptyList(),
  selectedSearchableCase: AiSearchablePatientCase? = null,
  onSelectStandalonePatient: (Patient) -> Unit = {},
  questionInput: String,
  onQuestionInputChange: (String) -> Unit,
  onInsertIntoNotes: ((String) -> Unit)?,
  onOpenSettings: () -> Unit,
  modifier: Modifier = Modifier
) {
  var includePatientContext by remember(livePatientContext != null) { mutableStateOf(livePatientContext != null) }
  var includeHistoryAndExam by remember { mutableStateOf(true) }
  var includeLabsAndInv by remember { mutableStateOf(true) }
  var includeClinicStock by remember { mutableStateOf(true) }
  var includeLocalLibrary by remember { mutableStateOf(true) }
  var showCasePreview by remember { mutableStateOf(false) }
  var showPatientSearchDialog by remember { mutableStateOf(false) }
  var selectedAttachment by remember { mutableStateOf<ClinicAiAttachment?>(null) }

  val filePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
    if (uri != null) {
      val meta = ClinicAiService.readAttachmentMetadata(context, uri)
      if (meta != null) {
        selectedAttachment = meta
        Toast.makeText(context, "Attached: ${meta.displayName}", Toast.LENGTH_SHORT).show()
      }
    }
  }

  val listState = rememberLazyListState()
  LaunchedEffect(aiMessages.size) {
    if (aiMessages.isNotEmpty()) {
      listState.animateScrollToItem(aiMessages.size - 1)
    }
  }

  val activeContext = if (includePatientContext) livePatientContext else null

  val buildCurrentPrompt: () -> String = {
    val defaultClinicalQuestion =
      "Please review this patient's history, vitals, examination findings, and laboratory/investigation results. " +
        "Provide: (1) Top differential diagnoses & urgent red flags, " +
        "(2) Interpretation of lab/investigation results & further workup if needed, " +
        "(3) Evidence-based outpatient treatment plan & exact weight/age-adjusted dosing prioritizing available clinic pharmacy stock."
    val q = questionInput.trim().ifBlank { defaultClinicalQuestion }
    ClinicAiService.buildDeidentifiedPrompt(
      ctx = activeContext,
      question = q,
      matchingSnippets = if (includeLocalLibrary) viewModel.findMatchingKnowledgeSnippets(q) else emptyList(),
      includeClinicStock = includeClinicStock,
      medicines = medicines,
      language = aiConfig.responseLanguage,
      includeHistoryAndExam = includeHistoryAndExam,
      includeInvestigationsAndLabs = includeLabsAndInv,
      includeCurrentTreatment = true
    )
  }

  val caseSummaryPreview = remember(
    activeContext,
    includeHistoryAndExam,
    includeLabsAndInv
  ) {
    activeContext?.toDeidentifiedSummary(
      includeHistoryAndExam = includeHistoryAndExam,
      includeInvestigationsAndLabs = includeLabsAndInv,
      includeCurrentTreatment = true
    ).orEmpty()
  }

  Column(modifier = modifier.fillMaxWidth()) {
    // Scrollable chat area with setup/controls header inside LazyColumn so mobile screens never clip
    LazyColumn(
      state = listState,
      modifier = Modifier
        .fillMaxWidth()
        .weight(1f),
      contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
      item(key = "ai_controls_card") {
        Surface(
          shape = RoundedCornerShape(8.dp),
          color = PureWhite,
          border = BorderStroke(0.8.dp, BorderGrey),
          modifier = Modifier.fillMaxWidth()
        ) {
          Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            // Standalone Searchable Patient Picker across ALL Queue + Live Unsaved Drafts + EMR + Lab Orders
            if (searchableCases.isNotEmpty()) {
              val selCase = selectedSearchableCase
              val selPat = selCase?.patient
              Surface(
                shape = RoundedCornerShape(6.dp),
                color = Color(0xFFF0FDF4),
                border = BorderStroke(0.8.dp, MedicalGreen.copy(alpha = 0.45f)),
                modifier = Modifier
                  .fillMaxWidth()
                  .clip(RoundedCornerShape(6.dp))
                  .clickable { showPatientSearchDialog = true }
              ) {
                Row(
                  modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.SpaceBetween
                ) {
                  Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                      Text(
                        "👤 ${selPat?.let { "${it.name} (${it.hn}) • ${it.formattedAgeShort} ${it.gender.name}" } ?: "လူနာရွေးချယ်ရန် နှိပ်ပါ"}",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = MedicalGreenDark,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                      )
                      if (selCase?.hasLiveDraft == true) {
                        Surface(shape = RoundedCornerShape(4.dp), color = Color(0xFFDCFCE7)) {
                          Text(
                            "LIVE DRAFT",
                            fontSize = 7.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF15803D),
                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                          )
                        }
                      }
                    }
                    Text(
                      "စုစုပေါင်းလူနာ ${searchableCases.size} ဦး (Queue + Live + EMR + Lab) မှ နာမည်ရိုက်ရှာရန် နှိပ်ပါ",
                      fontSize = 8.5.sp,
                      color = SlateMedium
                    )
                  }
                  Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Search, contentDescription = null, tint = MedicalGreen, modifier = Modifier.size(14.dp))
                    Spacer(modifier = Modifier.width(2.dp))
                    Text("ရှာ/ပြောင်း", fontSize = 9.5.sp, fontWeight = FontWeight.Bold, color = MedicalGreen)
                  }
                }
              }
            }

            // Context + Privacy Badge
            if (livePatientContext != null) {
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
              ) {
                Text(
                  "🩺 Patient Clinical Brief (Privacy-Safe: Name/HN မပါ)",
                  fontSize = 9.5.sp,
                  fontWeight = FontWeight.Bold,
                  color = MedicalGreenDark,
                  modifier = Modifier.weight(1f)
                )
                Switch(
                  checked = includePatientContext,
                  onCheckedChange = { includePatientContext = it },
                  modifier = Modifier.height(22.dp)
                )
              }

              if (includePatientContext) {
                val hasHx = livePatientContext.chiefComplaintAndHistory.isNotBlank() || livePatientContext.pastVisitHistory.isNotEmpty()
                val hasEx = livePatientContext.examNotes.isNotBlank()
                val labCount = livePatientContext.labResultsSummary.size + livePatientContext.pendingInvestigations.size
                val rxCount = livePatientContext.currentPrescriptions.size
                Row(
                  modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                  horizontalArrangement = Arrangement.spacedBy(5.dp),
                  verticalAlignment = Alignment.CenterVertically
                ) {
                  FilterChip(
                    selected = includeHistoryAndExam,
                    onClick = { includeHistoryAndExam = !includeHistoryAndExam },
                    label = {
                      Text(
                        "📝 History & Exam${if (hasHx || hasEx) " ✓" else ""}",
                        fontSize = 9.sp
                      )
                    },
                    modifier = Modifier.height(27.dp)
                  )
                  FilterChip(
                    selected = includeLabsAndInv,
                    onClick = { includeLabsAndInv = !includeLabsAndInv },
                    label = {
                      Text(
                        "🔬 Labs / Inv${if (labCount > 0) " ($labCount)" else ""}",
                        fontSize = 9.sp
                      )
                    },
                    modifier = Modifier.height(27.dp)
                  )
                  if (rxCount > 0) {
                    Surface(shape = RoundedCornerShape(6.dp), color = SoftGreenContainer) {
                      Text(
                        "Rx ($rxCount)",
                        fontSize = 8.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = MedicalGreenDark,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp)
                      )
                    }
                  }
                }
              }
            }

            // Toggle Chips Row
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
              horizontalArrangement = Arrangement.spacedBy(5.dp),
              verticalAlignment = Alignment.CenterVertically
            ) {
              FilterChip(
                selected = includeClinicStock,
                onClick = { includeClinicStock = !includeClinicStock },
                label = { Text("💊 Clinic Stock (${medicines.count { it.totalStock > 0.0 }})", fontSize = 9.5.sp) },
                modifier = Modifier.height(28.dp)
              )
              FilterChip(
                selected = includeLocalLibrary,
                onClick = { includeLocalLibrary = !includeLocalLibrary },
                label = { Text("📚 Library (${snippets.size})", fontSize = 9.5.sp) },
                modifier = Modifier.height(28.dp)
              )
              if (caseSummaryPreview.isNotBlank()) {
                AssistChip(
                  onClick = { showCasePreview = !showCasePreview },
                  label = {
                    Text(
                      if (showCasePreview) "🔼 Hide Case Preview" else "👁️ Preview Case Brief",
                      fontSize = 9.sp,
                      fontWeight = FontWeight.SemiBold
                    )
                  },
                  modifier = Modifier.height(28.dp)
                )
              }
              if (aiMessages.isNotEmpty()) {
                AssistChip(
                  onClick = { viewModel.clearAiMessages() },
                  label = { Text("Clear Chat", fontSize = 9.sp) },
                  modifier = Modifier.height(28.dp)
                )
              }
            }

            if (showCasePreview && caseSummaryPreview.isNotBlank()) {
              Surface(
                shape = RoundedCornerShape(6.dp),
                color = Color(0xFFF8FAFC),
                border = BorderStroke(0.6.dp, BorderGrey),
                modifier = Modifier.fillMaxWidth()
              ) {
                Text(
                  text = caseSummaryPreview,
                  fontSize = 9.sp,
                  color = DarkGrayText,
                  lineHeight = 13.sp,
                  modifier = Modifier.padding(8.dp)
                )
              }
            }

            // Primary Gemini Pro & Drive/NotebookLM Action Bar (0 Ks, Always Ready!)
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
              horizontalArrangement = Arrangement.spacedBy(5.dp),
              verticalAlignment = Alignment.CenterVertically
            ) {
              Button(
                onClick = {
                  val targetGeminiUrl = aiConfig.customNotebookUrl.trim().takeIf {
                    it.contains("gemini.google.com", ignoreCase = true)
                  } ?: "https://gemini.google.com/app"
                  val opened = ClinicAiService.copyPromptAndOpenExternal(
                    context = context,
                    promptText = buildCurrentPrompt(),
                    targetUrl = targetGeminiUrl
                  )
                  Toast.makeText(
                    context,
                    if (opened) "Case (History/Exam/Labs) Copy ကူးပြီး Gemini ဖွင့်နေပါသည် — Paste ချ၍မေးပါ"
                    else "Clipboard သို့ Copy ကူးပြီးပါပြီ (Gemini App ထဲ Paste ချမေးပါ)",
                    Toast.LENGTH_LONG
                  ).show()
                },
                colors = ButtonDefaults.buttonColors(containerColor = SkyBluePrimary),
                shape = RoundedCornerShape(6.dp),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                modifier = Modifier.height(30.dp)
              ) {
                Icon(Icons.Default.OpenInNew, contentDescription = null, modifier = Modifier.size(13.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("🚀 Ask in Gemini Pro", fontSize = 9.5.sp, fontWeight = FontWeight.Bold)
              }

              Button(
                onClick = {
                  ClinicAiService.sharePromptExternally(
                    context = context,
                    promptText = buildCurrentPrompt()
                  )
                },
                colors = ButtonDefaults.buttonColors(containerColor = MedicalGreen),
                shape = RoundedCornerShape(6.dp),
                contentPadding = PaddingValues(horizontal = 9.dp, vertical = 2.dp),
                modifier = Modifier.height(30.dp)
              ) {
                Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(13.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("📤 Share to App", fontSize = 9.5.sp, fontWeight = FontWeight.Bold)
              }

              Button(
                onClick = {
                  val nbUrl = aiConfig.customNotebookUrl.ifBlank { "https://notebooklm.google.com/" }
                  ClinicAiService.copyPromptAndOpenExternal(
                    context = context,
                    promptText = buildCurrentPrompt(),
                    targetUrl = nbUrl
                  )
                  Toast.makeText(context, "Case Prompt Copy ကူးပြီး Drive / NotebookLM ဖွင့်နေပါသည်", Toast.LENGTH_LONG).show()
                },
                colors = ButtonDefaults.buttonColors(containerColor = MedicalGreenDark),
                shape = RoundedCornerShape(6.dp),
                contentPadding = PaddingValues(horizontal = 9.dp, vertical = 2.dp),
                modifier = Modifier.height(30.dp)
              ) {
                Icon(Icons.Default.MenuBook, contentDescription = null, modifier = Modifier.size(13.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("📚 Drive / NotebookLM", fontSize = 9.sp, fontWeight = FontWeight.Bold)
              }

              OutlinedButton(
                onClick = {
                  val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                  clipboard.setPrimaryClip(ClipData.newPlainText("Clinic AI Prompt", buildCurrentPrompt()))
                  Toast.makeText(context, "Case Prompt (History/Exam/Labs) Copy ကူးပြီးပါပြီ", Toast.LENGTH_SHORT).show()
                },
                shape = RoundedCornerShape(6.dp),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                modifier = Modifier.height(30.dp)
              ) {
                Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(12.dp))
                Spacer(modifier = Modifier.width(3.dp))
                Text("Copy", fontSize = 9.sp, fontWeight = FontWeight.Bold)
              }
            }

            // Quick Clinical Starter Chips
            val quickPrompts = listOf(
              "Differential & Workup" to "What are the top differential diagnoses, urgent red flags to exclude, and practical OPD investigations for this case?",
              "Interpret Labs & Red Flags" to "Interpret all recorded laboratory/investigation results, highlight abnormal values, and advise next clinical steps.",
              "Rx & Dose (Clinic Stock)" to "Suggest an evidence-based treatment plan & exact weight/age-adjusted dosages, prioritizing available clinic pharmacy stock.",
              "Allergy & Interaction Check" to "Review all current medications and allergies for drug interactions, contraindications, and renal/hepatic precautions.",
              "2025/2026 Guideline Update" to "Search latest 2025–2026 clinical guidelines for this presentation and highlight any new management changes."
            )
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
              horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
              quickPrompts.forEach { (chipTitle, promptBody) ->
                Surface(
                  shape = RoundedCornerShape(14.dp),
                  color = SkyBlueLight.copy(alpha = 0.55f),
                  border = BorderStroke(0.6.dp, SkyBluePrimary.copy(alpha = 0.4f)),
                  modifier = Modifier
                    .clip(RoundedCornerShape(14.dp))
                    .clickable { onQuestionInputChange(promptBody) }
                ) {
                  Text(
                    "⚡ $chipTitle",
                    fontSize = 9.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = SkyBlueDark,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                  )
                }
              }
            }

            Surface(
              shape = RoundedCornerShape(6.dp),
              color = Color(0xFFEFF6FF),
              modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(6.dp))
                .clickable { if (!aiConfig.hasApiKey) onOpenSettings() }
            ) {
              Text(
                "✨ Gemini Pro Ready: လူနာ၏ Vitals, History, Examination, Lab Results နှင့် Clinic Stock တို့ကို Name/HN မပါဘဲ Prompt အပြည့်အစုံ စုစည်းထားပါသည်။ မေးခွန်းရွေးပြီး (သို့) တိုက်ရိုက် '🚀 Ask in Gemini Pro' / '📤 Share to App' နှိပ်၍ မေးနိုင်ပါသည်။",
                fontSize = 9.sp,
                color = SkyBlueDark,
                lineHeight = 13.sp,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
              )
            }
          }
        }
      }

      if (aiMessages.isEmpty()) {
        item(key = "ai_empty_hint") {
          Surface(
            shape = RoundedCornerShape(8.dp),
            color = PureWhite,
            border = BorderStroke(0.6.dp, BorderGrey),
            modifier = Modifier.fillMaxWidth()
          ) {
            Column(
              modifier = Modifier.padding(14.dp),
              verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
              Text(
                "Clinic AI Decision Support အသင့်ဖြစ်နေပါပြီ",
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Bold,
                color = MedicalGreenDark
              )
              Text(
                "• PDF/Guideline သို့မဟုတ် Lab/ECG ဓာတ်ပုံ Attach တွဲပြီး မေးနိုင်ပါသည် (📎 ခလုတ်)။\n" +
                  "• ဆေးခန်းစတိုထဲရှိ လက်ကျန်ဆေးများနှင့် Patient Allergy တို့ကို အလိုအလျောက် တိုက်ဆိုင်စစ်ဆေးပေးပါမည်။\n" +
                  "• ⚠️ Clinical Disclaimer: AI အကြံပြုချက်သည် ဆရာဝန်၏ ဆုံးဖြတ်ချက်ကို အထောက်အကူပြုရန်သာဖြစ်ပြီး ကိုယ်တိုင်စစ်ဆေးအတည်ပြုပြီးမှသာ Rx ထဲထည့်ပါ။",
                fontSize = 9.5.sp,
                color = SlateMedium,
                lineHeight = 14.sp
              )
            }
          }
        }
      } else {
        items(aiMessages, key = { it.id }) { msg ->
          val bgColor = when {
            msg.isError -> RedLight
            msg.isUser -> SoftGreenContainer
            else -> PureWhite
          }
          val borderColor = when {
            msg.isError -> StatusCritical.copy(alpha = 0.5f)
            msg.isUser -> MedicalGreen.copy(alpha = 0.4f)
            else -> BorderGrey
          }
          Surface(
            shape = RoundedCornerShape(8.dp),
            color = bgColor,
            border = BorderStroke(0.8.dp, borderColor),
            modifier = Modifier.fillMaxWidth()
          ) {
            Column(modifier = Modifier.padding(9.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
              ) {
                Text(
                  text = if (msg.isUser) "👨‍⚕️ Doctor (${msg.timestamp})" else "✨ Clinic AI (${msg.timestamp})",
                  fontSize = 9.5.sp,
                  fontWeight = FontWeight.Bold,
                  color = if (msg.isError) StatusCritical else if (msg.isUser) MedicalGreenDark else SkyBlueDark
                )
                if (msg.usedOnlineSearch) {
                  Surface(shape = RoundedCornerShape(4.dp), color = SkyBlueLight) {
                    Text(
                      "🌐 Online Verified",
                      fontSize = 8.sp,
                      fontWeight = FontWeight.Bold,
                      color = SkyBlueDark,
                      modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                    )
                  }
                }
              }

              msg.attachmentName?.let { att ->
                Text("📎 Attached: $att", fontSize = 8.5.sp, color = SlateMedium, fontWeight = FontWeight.SemiBold)
              }

              Text(
                text = msg.text,
                fontSize = 10.5.sp,
                color = if (msg.isError) StatusCritical else DarkGrayText,
                lineHeight = 15.sp
              )

              if (msg.citations.isNotEmpty()) {
                HorizontalDivider(color = BorderGrey.copy(alpha = 0.5f), thickness = 0.5.dp)
                Text("Sources / Guidelines:", fontSize = 8.5.sp, fontWeight = FontWeight.Bold, color = SlateMedium)
                msg.citations.forEach { cite ->
                  val parts = cite.split("\n")
                  val label = parts.firstOrNull().orEmpty()
                  val url = parts.lastOrNull().orEmpty()
                  Text(
                    text = "🔗 $label",
                    fontSize = 8.5.sp,
                    color = SkyBluePrimary,
                    modifier = Modifier.clickable {
                      if (url.startsWith("http")) {
                        try {
                          context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                        } catch (_: Exception) {}
                      }
                    }
                  )
                }
              }

              if (!msg.isUser && !msg.isError) {
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.End,
                  verticalAlignment = Alignment.CenterVertically
                ) {
                  TextButton(
                    onClick = {
                      val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                      clipboard.setPrimaryClip(ClipData.newPlainText("AI Advice", msg.text))
                      Toast.makeText(context, "Copy ကူးပြီးပါပြီ", Toast.LENGTH_SHORT).show()
                    },
                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                    modifier = Modifier.height(26.dp)
                  ) {
                    Text("📋 Copy", fontSize = 9.sp, fontWeight = FontWeight.Bold)
                  }
                  if (onInsertIntoNotes != null) {
                    TextButton(
                      onClick = {
                        onInsertIntoNotes(msg.text)
                        Toast.makeText(context, "Consultation Notes ထဲ ထည့်ပြီးပါပြီ", Toast.LENGTH_SHORT).show()
                      },
                      contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                      modifier = Modifier.height(26.dp)
                    ) {
                      Text("➕ Add to Notes", fontSize = 9.sp, fontWeight = FontWeight.Bold, color = MedicalGreenDark)
                    }
                  }
                }
              }
            }
          }
        }
      }
    }

    // Selected Attachment Pill + Input Composer
    Surface(
      color = PureWhite,
      shadowElevation = 3.dp,
      modifier = Modifier.fillMaxWidth()
    ) {
      Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)) {
        selectedAttachment?.let { att ->
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .padding(bottom = 4.dp)
              .background(SoftGreenContainer, RoundedCornerShape(6.dp))
              .padding(horizontal = 8.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
          ) {
            Text(
              "📎 ${att.displayName} (${att.sizeBytes / 1024} KB)",
              fontSize = 9.sp,
              fontWeight = FontWeight.SemiBold,
              color = MedicalGreenDark,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
              modifier = Modifier.weight(1f)
            )
            Icon(
              Icons.Default.Close,
              contentDescription = "Remove attachment",
              tint = StatusCritical,
              modifier = Modifier
                .size(15.dp)
                .clickable { selectedAttachment = null }
            )
          }
        }

        if (isLoading) {
          LinearProgressIndicator(
            modifier = Modifier
              .fillMaxWidth()
              .padding(bottom = 4.dp),
            color = MedicalGreen
          )
        }

        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
          IconButton(
            onClick = { filePicker.launch(arrayOf("application/pdf", "image/*")) },
            modifier = Modifier.size(36.dp)
          ) {
            Icon(Icons.Default.AttachFile, contentDescription = "Attach PDF or Image", tint = MedicalGreenDark)
          }

          ClinicOutlinedTextField(
            value = questionInput,
            onValueChange = onQuestionInputChange,
            placeholder = { Text("မေးလိုသည့် Clinical/Guideline မေးခွန်းရေးပါ...", fontSize = 10.5.sp, color = SlateMuted) },
            modifier = Modifier.weight(1f),
            maxLines = 3,
            shape = RoundedCornerShape(8.dp),
            colors = clinicSearchBarColors(),
            textStyle = LocalTextStyle.current.copy(fontSize = 11.sp, color = DarkGrayText)
          )

          Button(
            onClick = {
              val targetGeminiUrl = aiConfig.customNotebookUrl.trim().takeIf {
                it.contains("gemini.google.com", ignoreCase = true)
              } ?: "https://gemini.google.com/app"
              ClinicAiService.copyPromptAndOpenExternal(
                context = context,
                promptText = buildCurrentPrompt(),
                targetUrl = targetGeminiUrl
              )
              Toast.makeText(
                context,
                "Case Prompt Copy ကူးပြီး Gemini Pro ဖွင့်နေပါသည် — Paste ချ၍မေးပါ",
                Toast.LENGTH_LONG
              ).show()
            },
            colors = ButtonDefaults.buttonColors(containerColor = SkyBluePrimary),
            shape = RoundedCornerShape(8.dp),
            contentPadding = PaddingValues(horizontal = 9.dp),
            modifier = Modifier.height(40.dp)
          ) {
            Icon(Icons.Default.OpenInNew, contentDescription = "Ask in Gemini Pro", modifier = Modifier.size(14.dp))
            Spacer(modifier = Modifier.width(3.dp))
            Text("Gemini", fontSize = 10.sp, fontWeight = FontWeight.Bold)
          }

          if (aiConfig.hasApiKey) {
            Button(
              onClick = {
                val attToSend = selectedAttachment
                val qToSend = questionInput
                onQuestionInputChange("")
                selectedAttachment = null
                viewModel.sendAiQuestion(
                  question = qToSend,
                  patientContext = activeContext,
                  includeClinicStock = includeClinicStock,
                  includeLocalLibrary = includeLocalLibrary,
                  attachment = attToSend
                )
              },
              enabled = !isLoading && (questionInput.isNotBlank() || selectedAttachment != null),
              colors = ButtonDefaults.buttonColors(containerColor = MedicalGreen),
              shape = RoundedCornerShape(8.dp),
              contentPadding = PaddingValues(horizontal = 10.dp),
              modifier = Modifier.height(40.dp)
            ) {
              Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Send via API", modifier = Modifier.size(16.dp))
            }
          }
        }
      }
    }
  }

  if (showPatientSearchDialog && searchableCases.isNotEmpty()) {
    PatientCaseSearchDialog(
      cases = searchableCases,
      selectedPatientId = selectedSearchableCase?.patient?.id,
      onSelectCase = { chosen ->
        showPatientSearchDialog = false
        onSelectStandalonePatient(chosen.patient)
      },
      onDismiss = { showPatientSearchDialog = false }
    )
  }
}

@Composable
private fun PatientCaseSearchDialog(
  cases: List<AiSearchablePatientCase>,
  selectedPatientId: String?,
  onSelectCase: (AiSearchablePatientCase) -> Unit,
  onDismiss: () -> Unit
) {
  var searchText by remember { mutableStateOf("") }
  var filterScope by remember { mutableStateOf(0) } // 0: All, 1: Live/Queue, 2: EMR Saved, 3: Has Labs

  val filtered = remember(cases, searchText, filterScope) {
    val q = searchText.trim().lowercase(Locale.US)
    cases.filter { c ->
      val scopeOk = when (filterScope) {
        1 -> c.hasLiveDraft || c.patient.status != QueueStatus.COMPLETED
        2 -> c.savedEmrCount > 0
        3 -> c.labCount > 0
        else -> true
      }
      scopeOk && (q.isBlank() || c.searchBlob.contains(q))
    }
  }

  Dialog(
    onDismissRequest = onDismiss,
    properties = DialogProperties(usePlatformDefaultWidth = false)
  ) {
    Surface(
      shape = RoundedCornerShape(12.dp),
      color = PureWhite,
      border = BorderStroke(1.dp, MedicalGreen.copy(alpha = 0.4f)),
      modifier = Modifier
        .fillMaxWidth(0.95f)
        .fillMaxHeight(0.84f)
    ) {
      Column(modifier = Modifier.fillMaxSize().padding(12.dp)) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Text(
              "🔍 လူနာရှာဖွေရန် (${cases.size} ဦးလုံးပါဝင်)",
              fontSize = 13.sp,
              fontWeight = FontWeight.Bold,
              color = MedicalGreenDark
            )
            Text(
              "Live Consultation (Save မလုပ်ရသေးသော Drafts), Queue နှင့် EMR Archive အားလုံးမှ ရှာနိုင်သည်",
              fontSize = 9.sp,
              color = SlateMuted
            )
          }
          IconButton(onClick = onDismiss, modifier = Modifier.size(28.dp)) {
            Icon(Icons.Default.Close, contentDescription = "Close", tint = SlateMedium)
          }
        }

        Spacer(modifier = Modifier.height(8.dp))

        ClinicOutlinedTextField(
          value = searchText,
          onValueChange = { searchText = it },
          placeholder = { Text("နာမည် / HN / ဖုန်း / ရောဂါ ရိုက်ရှာပါ...", fontSize = 11.sp, color = SlateMuted) },
          leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = MedicalGreen, modifier = Modifier.size(16.dp)) },
          trailingIcon = {
            if (searchText.isNotBlank()) {
              IconButton(onClick = { searchText = "" }, modifier = Modifier.size(22.dp)) {
                Icon(Icons.Default.Clear, contentDescription = "Clear", tint = SlateMuted, modifier = Modifier.size(14.dp))
              }
            }
          },
          singleLine = true,
          colors = clinicSearchBarColors(),
          shape = RoundedCornerShape(8.dp),
          modifier = Modifier.fillMaxWidth()
        )

        Spacer(modifier = Modifier.height(6.dp))

        Row(
          modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
          horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
          listOf(
            0 to "အားလုံး (${cases.size})",
            1 to "🟢 Live & Queue (${cases.count { it.hasLiveDraft || it.patient.status != QueueStatus.COMPLETED }})",
            2 to "📁 EMR Saved (${cases.count { it.savedEmrCount > 0 }})",
            3 to "🔬 Has Labs (${cases.count { it.labCount > 0 }})"
          ).forEach { (idx, label) ->
            FilterChip(
              selected = filterScope == idx,
              onClick = { filterScope = idx },
              label = { Text(label, fontSize = 9.sp) },
              modifier = Modifier.height(28.dp)
            )
          }
        }

        Spacer(modifier = Modifier.height(6.dp))
        HorizontalDivider(color = BorderGrey)

        if (filtered.isEmpty()) {
          Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text("ရှာဖွေမှုနှင့် ကိုက်ညီသော လူနာမတွေ့ပါ", fontSize = 11.sp, color = SlateMuted)
          }
        } else {
          LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp)
          ) {
            items(filtered, key = { it.patient.id }) { item ->
              val p = item.patient
              val isSel = p.id == selectedPatientId
              Surface(
                shape = RoundedCornerShape(8.dp),
                color = if (isSel) SoftGreenContainer else Color(0xFFF8FAFC),
                border = BorderStroke(
                  width = if (isSel) 1.4.dp else 0.7.dp,
                  color = if (isSel) MedicalGreen else BorderGrey
                ),
                modifier = Modifier
                  .fillMaxWidth()
                  .clip(RoundedCornerShape(8.dp))
                  .clickable { onSelectCase(item) }
              ) {
                Column(modifier = Modifier.padding(9.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                  Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                  ) {
                    Text(
                      "${p.name} (${p.hn.ifBlank { "No HN" }})",
                      fontSize = 11.5.sp,
                      fontWeight = FontWeight.Bold,
                      color = if (isSel) MedicalGreenDark else DarkGrayText,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                      modifier = Modifier.weight(1f)
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                      if (item.hasLiveDraft) {
                        Surface(shape = RoundedCornerShape(4.dp), color = Color(0xFFDCFCE7)) {
                          Text(
                            "🟢 Unsaved Draft",
                            fontSize = 8.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF15803D),
                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                          )
                        }
                      }
                      if (item.savedEmrCount > 0) {
                        Surface(shape = RoundedCornerShape(4.dp), color = SkyBlueLight) {
                          Text(
                            "EMR(${item.savedEmrCount})",
                            fontSize = 8.sp,
                            fontWeight = FontWeight.Bold,
                            color = SkyBlueDark,
                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                          )
                        }
                      }
                      if (item.labCount > 0) {
                        Surface(shape = RoundedCornerShape(4.dp), color = Color(0xFFFEF3C7)) {
                          Text(
                            "Lab(${item.labCount})",
                            fontSize = 8.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF92400E),
                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                          )
                        }
                      }
                    }
                  }
                  Text(
                    "${p.formattedAgeShort} ${p.gender.name} • ${p.status.myanmarName}${if (p.phone.isNotBlank()) " • ${p.phone}" else ""}",
                    fontSize = 9.5.sp,
                    color = SlateMedium
                  )
                  if (item.subtitlePreview.isNotBlank()) {
                    Text(
                      item.subtitlePreview,
                      fontSize = 9.sp,
                      color = SlateMuted,
                      maxLines = 2,
                      overflow = TextOverflow.Ellipsis
                    )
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

@Composable
private fun EmergencyProtocolTabContent(
  initialWeightKg: Double,
  modifier: Modifier = Modifier
) {
  var weightText by remember(initialWeightKg) {
    val clean = if (initialWeightKg > 0.0) {
      if (initialWeightKg % 1.0 == 0.0) initialWeightKg.toInt().toString() else initialWeightKg.toString()
    } else "60"
    mutableStateOf(clean)
  }
  val effectiveWeight = (weightText.toDoubleOrNull() ?: 60.0).coerceIn(2.0, 200.0)
  var expandedId by remember { mutableStateOf<String?>("anaphylaxis") }

  LazyColumn(
    modifier = modifier.fillMaxWidth(),
    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
    verticalArrangement = Arrangement.spacedBy(8.dp)
  ) {
    item(key = "emergency_weight_bar") {
      Surface(
        shape = RoundedCornerShape(8.dp),
        color = PureWhite,
        border = BorderStroke(1.dp, StatusCritical.copy(alpha = 0.45f)),
        modifier = Modifier.fillMaxWidth()
      ) {
        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
          Text(
            "🚨 Offline Emergency Protocols & Weight-Based Dose Calculator",
            fontSize = 11.5.sp,
            fontWeight = FontWeight.Bold,
            color = StatusCritical
          )
          Text(
            "အင်တာနက် / API Key မလိုဘဲ အရေးပေါ်အခြေအနေတွင် ကိုယ်အလေးချိန် (kg) အလိုက် ဆေးပမာဏကို ချက်ချင်းတွက်ချက်ပေးပါသည် —",
            fontSize = 9.sp,
            color = SlateMedium
          )
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
          ) {
            ClinicOutlinedTextField(
              value = weightText,
              onValueChange = { weightText = it },
              label = { Text("Weight (kg)", fontSize = 9.5.sp) },
              keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
              singleLine = true,
              modifier = Modifier.width(105.dp)
            )
            Row(
              modifier = Modifier
                .weight(1f)
                .horizontalScroll(rememberScrollState()),
              horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
              listOf("10", "15", "25", "45", "60", "75").forEach { preset ->
                FilterChip(
                  selected = weightText == preset,
                  onClick = { weightText = preset },
                  label = { Text("${preset}kg", fontSize = 9.5.sp) },
                  modifier = Modifier.height(28.dp)
                )
              }
            }
          }
        }
      }
    }

    items(ClinicEmergencyProtocols.all, key = { it.id }) { proto ->
      val isExp = expandedId == proto.id
      val doses = remember(proto.id, effectiveWeight) { proto.weightBasedFormula(effectiveWeight) }
      Card(
        modifier = Modifier
          .fillMaxWidth()
          .clip(RoundedCornerShape(8.dp))
          .clickable { expandedId = if (isExp) null else proto.id },
        shape = RoundedCornerShape(8.dp),
        colors = CardDefaults.cardColors(containerColor = PureWhite),
        border = BorderStroke(0.8.dp, if (isExp) StatusCritical else BorderGrey)
      ) {
        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
          ) {
            Column(modifier = Modifier.weight(1f)) {
              Text(proto.myanmarTitle, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = DarkGrayText)
              Text(proto.title, fontSize = 9.sp, color = SlateMuted)
            }
            Icon(
              imageVector = if (isExp) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
              contentDescription = null,
              tint = SlateMedium
            )
          }

          Text(
            "🚩 Red Flags: ${proto.redFlags}",
            fontSize = 9.sp,
            color = StatusCritical,
            fontWeight = FontWeight.Medium
          )

          if (isExp) {
            HorizontalDivider(color = BorderGrey.copy(alpha = 0.6f))
            Surface(
              shape = RoundedCornerShape(6.dp),
              color = RedLight.copy(alpha = 0.55f),
              modifier = Modifier.fillMaxWidth()
            ) {
              Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                  "💊 Weight-Based Doses (${String.format(Locale.US, "%.1f", effectiveWeight)} kg):",
                  fontSize = 10.sp,
                  fontWeight = FontWeight.Bold,
                  color = StatusCritical
                )
                doses.forEach { d ->
                  Text("• $d", fontSize = 9.5.sp, fontWeight = FontWeight.SemiBold, color = DarkGrayText)
                }
              }
            }

            Text("📋 Stabilization Steps:", fontSize = 9.5.sp, fontWeight = FontWeight.Bold, color = MedicalGreenDark)
            proto.steps.forEach { st ->
              Text(st, fontSize = 9.5.sp, color = DarkGrayText, lineHeight = 14.sp)
            }
          }
        }
      }
    }
  }
}

@Composable
private fun ClinicKnowledgeLibraryTab(
  context: Context,
  viewModel: ClinicViewModel,
  snippets: List<ClinicKnowledgeSnippet>,
  customNotebookUrl: String,
  onAskAiWithSnippet: (ClinicKnowledgeSnippet) -> Unit,
  modifier: Modifier = Modifier
) {
  var searchQuery by remember { mutableStateOf("") }
  var showAddDialog by remember { mutableStateOf(false) }

  val txtImportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
    if (uri != null) {
      try {
        val meta = ClinicAiService.readAttachmentMetadata(context, uri)
        val raw = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }.orEmpty()
        if (raw.isNotBlank()) {
          viewModel.addAiKnowledgeSnippet(
            title = meta?.displayName ?: "Imported Guideline",
            sourceNote = "Imported File",
            content = raw.take(12000)
          )
          Toast.makeText(context, "Guideline note သိမ်းဆည်းပြီးပါပြီ", Toast.LENGTH_SHORT).show()
        } else {
          Toast.makeText(context, "ဖိုင်ထဲတွင် Text မတွေ့ပါ (PDF ဖြစ်ပါက NotebookLM သို့မဟုတ် Chat 📎 Attach ဖြင့်တိုက်ရိုက်ဖတ်ပါ)", Toast.LENGTH_LONG).show()
        }
      } catch (e: Exception) {
        Toast.makeText(context, "Import error: ${e.message}", Toast.LENGTH_SHORT).show()
      }
    }
  }

  val filtered = remember(snippets, searchQuery) {
    if (searchQuery.isBlank()) snippets
    else snippets.filter {
      it.title.contains(searchQuery, true) || it.sourceNote.contains(searchQuery, true) || it.content.contains(searchQuery, true)
    }
  }

  LazyColumn(
    modifier = modifier.fillMaxWidth(),
    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
    verticalArrangement = Arrangement.spacedBy(8.dp)
  ) {
    item(key = "library_header_card") {
      Surface(
        shape = RoundedCornerShape(8.dp),
        color = PureWhite,
        border = BorderStroke(0.8.dp, BorderGrey),
        modifier = Modifier.fillMaxWidth()
      ) {
        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
          Text(
            "📚 Clinic Guidelines & Google Drive Textbook Bridge",
            fontSize = 11.5.sp,
            fontWeight = FontWeight.Bold,
            color = MedicalGreenDark
          )
          Text(
            "• 50MB+ Textbook Ebook PDF ကြီးများကို Google Drive → NotebookLM (သို့) Gemini Pro Gem ထဲထည့်ထားပြီး အောက်ပါ 'Open Drive / NotebookLM' ခလုတ်မှ တိုက်ရိုက်ရှာနိုင်ပါသည်။\n" +
              "• အရေးကြီး Clinic Protocols / Quick Notes များကို အောက်တွင် Offline Snippet အဖြစ် သိမ်းထားပါက အင်တာနက်မရှိချိန်တွင်ပါ ချက်ချင်းရှာဖတ်နိုင်ပါသည်။",
            fontSize = 9.sp,
            color = SlateMedium,
            lineHeight = 13.5.sp
          )

          Row(
            modifier = Modifier
              .fillMaxWidth()
              .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
          ) {
            Button(
              onClick = { showAddDialog = true },
              colors = ButtonDefaults.buttonColors(containerColor = MedicalGreen),
              shape = RoundedCornerShape(6.dp),
              contentPadding = PaddingValues(horizontal = 9.dp, vertical = 2.dp),
              modifier = Modifier.height(30.dp)
            ) {
              Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(13.dp))
              Spacer(modifier = Modifier.width(3.dp))
              Text("Add Note", fontSize = 9.5.sp, fontWeight = FontWeight.Bold)
            }

            OutlinedButton(
              onClick = { txtImportLauncher.launch(arrayOf("text/plain", "text/*")) },
              shape = RoundedCornerShape(6.dp),
              contentPadding = PaddingValues(horizontal = 9.dp, vertical = 2.dp),
              modifier = Modifier.height(30.dp)
            ) {
              Icon(Icons.Default.UploadFile, contentDescription = null, modifier = Modifier.size(13.dp))
              Spacer(modifier = Modifier.width(3.dp))
              Text("Import .TXT/.MD", fontSize = 9.5.sp, fontWeight = FontWeight.Bold)
            }

            OutlinedButton(
              onClick = {
                val target = customNotebookUrl.ifBlank { "https://notebooklm.google.com/" }
                try {
                  context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(target)))
                } catch (_: Exception) {}
              },
              shape = RoundedCornerShape(6.dp),
              contentPadding = PaddingValues(horizontal = 9.dp, vertical = 2.dp),
              modifier = Modifier.height(30.dp)
            ) {
              Icon(Icons.Default.OpenInNew, contentDescription = null, modifier = Modifier.size(13.dp))
              Spacer(modifier = Modifier.width(3.dp))
              Text("Open Drive / NotebookLM", fontSize = 9.5.sp, fontWeight = FontWeight.Bold)
            }
          }

          ClinicOutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            placeholder = { Text("Offline library ထဲ ရှာရန်...", fontSize = 10.sp) },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(15.dp)) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
          )
        }
      }
    }

    if (filtered.isEmpty()) {
      item(key = "library_empty") {
        Box(
          modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 24.dp),
          contentAlignment = Alignment.Center
        ) {
          Text("သိမ်းဆည်းထားသော Guideline Snippet မရှိသေးပါ", fontSize = 10.5.sp, color = SlateMuted)
        }
      }
    } else {
      items(filtered, key = { it.id }) { sn ->
        Card(
          modifier = Modifier.fillMaxWidth(),
          shape = RoundedCornerShape(8.dp),
          colors = CardDefaults.cardColors(containerColor = PureWhite),
          border = BorderStroke(0.8.dp, BorderGrey)
        ) {
          Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically
            ) {
              Column(modifier = Modifier.weight(1f)) {
                Text(sn.title, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = DarkGrayText)
                Text("${sn.sourceNote} • ${sn.createdAt}", fontSize = 8.5.sp, color = SlateMuted)
              }
              IconButton(onClick = { viewModel.deleteAiKnowledgeSnippet(sn.id) }, modifier = Modifier.size(26.dp)) {
                Icon(Icons.Default.DeleteOutline, contentDescription = "Delete", tint = StatusCritical, modifier = Modifier.size(16.dp))
              }
            }
            Text(
              sn.content,
              fontSize = 9.5.sp,
              color = DarkGrayText,
              maxLines = 6,
              overflow = TextOverflow.Ellipsis
            )
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
              TextButton(
                onClick = { onAskAiWithSnippet(sn) },
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                modifier = Modifier.height(26.dp)
              ) {
                Text("✨ Ask AI with this", fontSize = 9.5.sp, fontWeight = FontWeight.Bold, color = MedicalGreenDark)
              }
            }
          }
        }
      }
    }
  }

  if (showAddDialog) {
    var title by remember { mutableStateOf("") }
    var source by remember { mutableStateOf("Clinic Protocol / Guideline") }
    var content by remember { mutableStateOf("") }
    AlertDialog(
      onDismissRequest = { showAddDialog = false },
      title = { Text("Add Offline Guideline / Note", fontSize = 13.5.sp, fontWeight = FontWeight.Bold) },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.verticalScroll(rememberScrollState())) {
          ClinicOutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Title (e.g. GINA 2025 Step 1-5)", fontSize = 10.sp) }, singleLine = true)
          ClinicOutlinedTextField(value = source, onValueChange = { source = it }, label = { Text("Source / Textbook / Year", fontSize = 10.sp) }, singleLine = true)
          ClinicOutlinedTextField(value = content, onValueChange = { content = it }, label = { Text("Protocol / Summary Content", fontSize = 10.sp) }, minLines = 5, maxLines = 10)
        }
      },
      confirmButton = {
        Button(
          onClick = {
            viewModel.addAiKnowledgeSnippet(title, source, content)
            showAddDialog = false
          },
          enabled = title.isNotBlank() && content.isNotBlank(),
          colors = ButtonDefaults.buttonColors(containerColor = MedicalGreen)
        ) {
          Text("Save", fontSize = 11.sp)
        }
      },
      dismissButton = {
        TextButton(onClick = { showAddDialog = false }) { Text("Cancel", fontSize = 11.sp) }
      }
    )
  }
}

@Composable
private fun AiSettingsAndGuideTab(
  context: Context,
  aiConfig: ClinicAiConfig,
  availableModels: List<GeminiModelOption>,
  keyTestStatus: String?,
  isTestingKey: Boolean,
  onTestApiKey: (String) -> Unit,
  onSaveConfig: (ClinicAiConfig) -> Unit,
  modifier: Modifier = Modifier
) {
  var apiKeyText by remember(aiConfig.apiKey) { mutableStateOf(aiConfig.apiKey) }
  var showKey by remember { mutableStateOf(false) }
  var modelName by remember(aiConfig.modelName) { mutableStateOf(aiConfig.modelName) }
  var enableOnlineSearch by remember(aiConfig.enableGoogleSearch) { mutableStateOf(aiConfig.enableGoogleSearch) }
  var customNotebookUrl by remember(aiConfig.customNotebookUrl) { mutableStateOf(aiConfig.customNotebookUrl) }
  var responseLang by remember(aiConfig.responseLanguage) { mutableStateOf(aiConfig.responseLanguage) }

  val modelChoices = remember(availableModels) {
    if (availableModels.isNotEmpty()) {
      availableModels
    } else {
      listOf(
        GeminiModelOption("gemini-2.5-flash", "Gemini 2.5 Flash (Free/Fast)"),
        GeminiModelOption("gemini-flash-latest", "Gemini Flash Latest"),
        GeminiModelOption("gemini-2.5-pro", "Gemini 2.5 Pro (Deep)")
      )
    }
  }

  LazyColumn(
    modifier = modifier.fillMaxWidth(),
    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
    verticalArrangement = Arrangement.spacedBy(8.dp)
  ) {
    item(key = "ai_settings_card") {
      Surface(
        shape = RoundedCornerShape(8.dp),
        color = PureWhite,
        border = BorderStroke(0.8.dp, BorderGrey),
        modifier = Modifier.fillMaxWidth()
      ) {
        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Text("⚙️ Clinic AI Settings (Private on This Device)", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = MedicalGreenDark)

          ClinicOutlinedTextField(
            value = apiKeyText,
            onValueChange = { apiKeyText = it },
            label = { Text("Gemini API Key (Optional - Free from aistudio.google.com)", fontSize = 9.5.sp) },
            placeholder = { Text("AIza...", fontSize = 10.sp) },
            singleLine = true,
            visualTransformation = if (showKey) VisualTransformation.None else PasswordVisualTransformation(),
            trailingIcon = {
              IconButton(onClick = { showKey = !showKey }) {
                Icon(if (showKey) Icons.Default.VisibilityOff else Icons.Default.Visibility, contentDescription = null, modifier = Modifier.size(16.dp))
              }
            },
            modifier = Modifier.fillMaxWidth()
          )

          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
          ) {
            OutlinedButton(
              onClick = {
                onSaveConfig(
                  ClinicAiConfig(
                    apiKey = apiKeyText.trim(),
                    modelName = modelName,
                    enableGoogleSearch = enableOnlineSearch,
                    customNotebookUrl = customNotebookUrl.trim(),
                    responseLanguage = responseLang
                  )
                )
                onTestApiKey(apiKeyText.trim())
              },
              enabled = apiKeyText.trim().isNotBlank() && !isTestingKey,
              shape = RoundedCornerShape(6.dp),
              contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
              modifier = Modifier.fillMaxWidth()
            ) {
              if (isTestingKey) {
                CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                Spacer(modifier = Modifier.width(6.dp))
                Text("Checking API Key & Active Models...", fontSize = 10.sp)
              } else {
                Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(14.dp))
                Spacer(modifier = Modifier.width(5.dp))
                Text("🔍 Test Key & Load Active Models", fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
              }
            }
          }

          if (!keyTestStatus.isNullOrBlank()) {
            val isOk = keyTestStatus.startsWith("✅")
            Surface(
              shape = RoundedCornerShape(6.dp),
              color = if (isOk) Color(0xFFE8F5E9) else Color(0xFFFFEBEE),
              border = BorderStroke(0.6.dp, if (isOk) MedicalGreen else Color(0xFFDC2626)),
              modifier = Modifier.fillMaxWidth()
            ) {
              Text(
                text = keyTestStatus,
                fontSize = 9.5.sp,
                color = if (isOk) MedicalGreenDark else Color(0xFFB71C1C),
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
              )
            }
          }

          Text("AI Model (Active: $modelName):", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = SlateDark)
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
          ) {
            modelChoices.forEach { opt ->
              FilterChip(
                selected = modelName == opt.id,
                onClick = {
                  modelName = opt.id
                  onSaveConfig(
                    ClinicAiConfig(
                      apiKey = apiKeyText.trim(),
                      modelName = opt.id,
                      enableGoogleSearch = enableOnlineSearch,
                      customNotebookUrl = customNotebookUrl.trim(),
                      responseLanguage = responseLang
                    )
                  )
                },
                label = { Text("${opt.displayName} (${opt.id})", fontSize = 9.5.sp) }
              )
            }
          }

          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
          ) {
            Column(modifier = Modifier.weight(1f)) {
              Text("🌐 Online Latest Guideline Search (Google Search)", fontSize = 10.sp, fontWeight = FontWeight.SemiBold, color = DarkGrayText)
              Text("နောက်ဆုံးထွက် Guidelines များကို Google Search ဖြင့် တိုက်ဆိုင်ရှာပေးမည်", fontSize = 8.5.sp, color = SlateMuted)
            }
            Switch(checked = enableOnlineSearch, onCheckedChange = { enableOnlineSearch = it })
          }

          Text("Response Language:", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = SlateDark)
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
          ) {
            AiResponseLanguage.entries.forEach { lang ->
              FilterChip(
                selected = responseLang == lang,
                onClick = { responseLang = lang },
                label = { Text(lang.label, fontSize = 9.5.sp) }
              )
            }
          }

          ClinicOutlinedTextField(
            value = customNotebookUrl,
            onValueChange = { customNotebookUrl = it },
            label = { Text("NotebookLM / Gemini Gem Link (Google Drive Ebooks ချိတ်ရန်)", fontSize = 9.5.sp) },
            placeholder = { Text("https://notebooklm.google.com/notebook/...", fontSize = 10.sp) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
          )

          Button(
            onClick = {
              onSaveConfig(
                ClinicAiConfig(
                  apiKey = apiKeyText.trim(),
                  modelName = modelName,
                  enableGoogleSearch = enableOnlineSearch,
                  customNotebookUrl = customNotebookUrl.trim(),
                  responseLanguage = responseLang
                )
              )
            },
            colors = ButtonDefaults.buttonColors(containerColor = MedicalGreen),
            shape = RoundedCornerShape(6.dp),
            modifier = Modifier.fillMaxWidth()
          ) {
            Icon(Icons.Default.Save, contentDescription = null, modifier = Modifier.size(15.dp))
            Spacer(modifier = Modifier.width(5.dp))
            Text("Save AI Settings", fontSize = 11.sp, fontWeight = FontWeight.Bold)
          }
        }
      }
    }

    item(key = "ai_guide_card") {
      Surface(
        shape = RoundedCornerShape(8.dp),
        color = PureWhite,
        border = BorderStroke(0.8.dp, BorderGrey),
        modifier = Modifier.fillMaxWidth()
      ) {
        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
          Text("📖 အသုံးပြုနည်း အသေးစိတ် (Step-by-Step Guide)", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = SkyBlueDark)
          Text(
            "၁။ API Key မဝယ်ဘဲ Gemini Pro + Google Drive စာအုပ်များ တွဲသုံးနည်း (0 Ks):\n" +
              "  • notebooklm.google.com သို့ဝင်ပြီး Notebook အသစ်ဆောက်ကာ Google Drive ထဲရှိ ဆရာ့ Ebook/Guideline PDF များ ထည့်ထားပါ။\n" +
              "  • ထို Notebook Link ကို အပေါ်က 'NotebookLM Link' တွင် Paste ထည့် Save ပါ။\n" +
              "  • Consultation ထဲမှ '✨ AI' ကိုနှိပ်ပြီး 'Open Drive/NotebookLM' (သို့) 'Open Gemini Pro' နှိပ်ရုံဖြင့် လူနာအချက်အလက် (Name/HN မပါ) + စတိုဆေးစာရင်း Copy ကူးပြီးသား တန်းပွင့်လာပါမည်။\n\n" +
              "၂။ App ထဲတွင် တိုက်ရိုက် Chat ဖြင့်သုံးနည်း (Free Gemini API Key):\n" +
              "  • Browser မှ aistudio.google.com → 'Get API key' → 'Create API key' နှိပ်၍ Key ယူပြီး အပေါ်တွင် Paste ထည့် Save ပါ (Credit card မလိုပါ)။\n" +
              "  • Consultation ထဲမှ 📎 Attach ဖြင့် Phone/Drive ထဲက PDF သို့မဟုတ် Lab/ECG ဓာတ်ပုံပါ တွဲမေးနိုင်ပါသည်။\n\n" +
              "၃။ အင်တာနက်မရှိချိန် (Offline) အသုံးပြုနည်း:\n" +
              "  • 🚨 Emergency Tab: ကိုယ်အလေးချိန် (kg) ထည့်ရုံဖြင့် Anaphylaxis, Asthma, DSS, DKA, Seizure ဆေးပမာဏများ ချက်ချင်းတွက်ပေးပါသည်။\n" +
              "  • 📚 Library Tab: ကိုယ်ပိုင် Clinic Protocols များကို Offline Note/TXT အဖြစ် သိမ်းရှာနိုင်ပါသည်။",
            fontSize = 9.5.sp,
            color = DarkGrayText,
            lineHeight = 14.sp
          )
        }
      }
    }
  }
}
