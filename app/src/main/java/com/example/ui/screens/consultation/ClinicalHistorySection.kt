package com.example.ui.screens.consultation
import com.example.ui.components.ClinicOutlinedTextField

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.*

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ClinicalHistorySection(
  patientId: String?,
  patientChiefComplaint: String,
  patientAllergies: List<String> = emptyList(),
  subjectiveNotes: String,
  onSubjectiveNotesChange: (String) -> Unit,
  onActiveComplaintsCountChange: (Int) -> Unit = {}
) {
  var historySaveFeedback by remember { mutableStateOf<String?>(null) }

  // 1. History State & Cascading Complaints
  val activeComplaints = remember(patientId) { mutableStateListOf<ComplaintItem>() }
  var expandedComplaintId by remember(patientId) { mutableStateOf<String?>(null) }
  var historyRemarks by remember(patientId) { mutableStateOf("") }
  var showHistoryRemarksPopup by remember { mutableStateOf(false) }
  var tempHistoryRemarksPopupText by remember { mutableStateOf("") }
  var showAddCustomComplaintDialog by remember { mutableStateOf(false) }

  // Background Histories State (collapsed by default to keep Complaint & History card compact)
  var showBackgroundSection by remember(patientId) { mutableStateOf(false) }
  val pastMedicalHistory = remember(patientId) { mutableStateListOf<String>() }
  var customPmhx by remember(patientId) { mutableStateOf("") }

  val pastSurgicalHistory = remember(patientId) { mutableStateListOf<String>() }
  var customPshx by remember(patientId) { mutableStateOf("") }

  val drugAllergies = remember(patientId, patientAllergies) {
    mutableStateListOf<String>().apply {
      patientAllergies.forEach { alg ->
        if (alg.isNotBlank() && !contains(alg.trim())) {
          add(alg.trim())
        }
      }
    }
  }
  var customDrugAllergy by remember(patientId) { mutableStateOf("") }

  val regularMedicationsList = remember(patientId) { mutableStateListOf<String>() }
  var customRegularMedInput by remember(patientId) { mutableStateOf("") }
  var menstrualHistory by remember(patientId) { mutableStateOf("") }

  val socialHabits = remember(patientId) { mutableStateListOf<String>() }
  var customSocial by remember(patientId) { mutableStateOf("") }

  val traumaHistory = remember(patientId) { mutableStateListOf<String>() }
  var customTrauma by remember(patientId) { mutableStateOf("") }

  // Section Conceal / Expand states (Default Concealed 👁️)
  var isPmhxExpanded by remember(patientId) { mutableStateOf<Boolean?>(null) }
  var isPshxExpanded by remember(patientId) { mutableStateOf<Boolean?>(null) }
  var isAllergiesExpanded by remember(patientId) { mutableStateOf<Boolean?>(null) }
  var isRegularMedsExpanded by remember(patientId) { mutableStateOf<Boolean?>(null) }
  var isObgynExpanded by remember(patientId) { mutableStateOf<Boolean?>(null) }
  var isSocialExpanded by remember(patientId) { mutableStateOf<Boolean?>(null) }
  var isTraumaExpanded by remember(patientId) { mutableStateOf<Boolean?>(null) }

  val showPmhx = isPmhxExpanded ?: pastMedicalHistory.isNotEmpty()
  val showPshx = isPshxExpanded ?: pastSurgicalHistory.isNotEmpty()
  val showAllergies = isAllergiesExpanded ?: drugAllergies.isNotEmpty()
  val showRegularMeds = isRegularMedsExpanded ?: regularMedicationsList.isNotEmpty()
  val showObgyn = isObgynExpanded ?: menstrualHistory.isNotBlank()
  val showSocial = isSocialExpanded ?: socialHabits.isNotEmpty()
  val showTrauma = isTraumaExpanded ?: traumaHistory.isNotEmpty()

  var saveFeedbackMessage by remember { mutableStateOf<String?>(null) }
  var initializedFromExisting by remember(patientId) { mutableStateOf(false) }
  var lastHydratedSubjective by remember(patientId) { mutableStateOf("") }
  var lastEmittedCompiled by remember(patientId) { mutableStateOf("") }
  var hasLocalEdits by remember(patientId) { mutableStateOf(false) }

  // Notify parent of count
  LaunchedEffect(activeComplaints.size) {
    onActiveComplaintsCountChange(activeComplaints.size)
  }

  // Auto-init and re-hydrate full clinical history from existing subjective notes (handles late Frame 2 recall/draft hydration)
  LaunchedEffect(patientId, subjectiveNotes) {
    if (subjectiveNotes.isBlank()) return@LaunchedEffect
    if (subjectiveNotes == lastEmittedCompiled || subjectiveNotes == lastHydratedSubjective || hasLocalEdits) {
      initializedFromExisting = true
      return@LaunchedEffect
    }
    try {
        activeComplaints.clear()
        val lines = subjectiveNotes.lines()
        var currentSection = ""
        var currentComplaint: ComplaintItem? = null

        var i = 0
        while (i < lines.size) {
          val rawLine = lines[i]
          val line = rawLine.trim()

          if (line == "[CHIEF COMPLAINTS & HPI]") {
            currentSection = "COMPLAINTS"
            if (currentComplaint != null) {
              activeComplaints.add(currentComplaint)
              currentComplaint = null
            }
            i++
            continue
          } else if (line == "[BACKGROUND MEDICAL HISTORY]") {
            if (currentComplaint != null) {
              activeComplaints.add(currentComplaint)
              currentComplaint = null
            }
            currentSection = "BACKGROUND"
            i++
            continue
          } else if (line == "[CLINICAL REMARKS]") {
            if (currentComplaint != null) {
              activeComplaints.add(currentComplaint)
              currentComplaint = null
            }
            currentSection = "REMARKS"
            historyRemarks = lines.subList(i + 1, lines.size).joinToString("\n").trim()
            break
          }

          when (currentSection) {
            "COMPLAINTS" -> {
              if (line.matches(Regex("""^#\d+\..*"""))) {
                if (currentComplaint != null) {
                  activeComplaints.add(currentComplaint)
                  currentComplaint = null
                }
                val afterNum = line.substringAfter(". ").trim()
                val name = afterNum.substringBefore(" - ").trim()
                val rem = afterNum.substringAfter(" - ", "")
                val dur = rem.substringBefore(" [").trim()
                val insideBrackets = if (rem.contains("[") && rem.contains("]")) rem.substringAfter("[").substringBefore("]") else ""
                val bracketParts = insideBrackets.split(",").map { it.trim() }.filter { it.isNotEmpty() }

                var sev = "Moderate"
                var charStr = ""
                var onsetStr = "Gradual"
                if (bracketParts.isNotEmpty()) {
                  sev = bracketParts[0]
                  if (bracketParts.size == 2) {
                    onsetStr = bracketParts[1]
                  } else if (bracketParts.size >= 3) {
                    charStr = bracketParts[1]
                    onsetStr = bracketParts[2]
                  }
                }

                currentComplaint = ComplaintItem(
                  id = "loaded_${System.currentTimeMillis()}_${activeComplaints.size}_$i",
                  name = name,
                  duration = dur,
                  severity = sev,
                  character = charStr,
                  onset = onsetStr
                )
              } else if (currentComplaint != null && (line.startsWith("→") || line.startsWith("->") || rawLine.contains("→"))) {
                val clean = rawLine.substringAfter("→").trim()
                if (clean.contains("Relieved by:") || clean.contains("Aggravated by:")) {
                  val parts = clean.split("|")
                  for (p in parts) {
                    val pt = p.trim()
                    if (pt.startsWith("Relieved by:")) {
                      val items = pt.substringAfter("Relieved by:").split(",").map { it.trim() }.filter { it.isNotEmpty() }
                      currentComplaint.relievingFactors.addAll(items)
                    } else if (pt.startsWith("Aggravated by:")) {
                      val items = pt.substringAfter("Aggravated by:").split(",").map { it.trim() }.filter { it.isNotEmpty() }
                      currentComplaint.aggravatingFactors.addAll(items)
                    }
                  }
                }
                if (clean.startsWith("Associated:")) {
                  val items = clean.substringAfter("Associated:").split(",").map { it.trim() }.filter { it.isNotEmpty() }
                  currentComplaint.associatedSymptoms.addAll(items)
                }
                if (clean.startsWith("Notes:")) {
                  currentComplaint.notes = clean.substringAfter("Notes:").replace("[BR]", "\n").trim()
                }
              } else if (currentComplaint != null && !rawLine.startsWith("#") && !rawLine.startsWith("[")) {
                // Continuation line for multi-line notes (failsafe for unescaped newlines)
                if (currentComplaint.notes.isNotBlank()) {
                  currentComplaint.notes += "\n" + rawLine.trim()
                } else {
                  currentComplaint.notes = rawLine.trim()
                }
              }
            }
            "BACKGROUND" -> {
              if (line.startsWith("• PMHx:")) {
                val items = line.substringAfter("• PMHx:").split(",").map { it.trim() }.filter { it.isNotEmpty() }
                pastMedicalHistory.clear()
                pastMedicalHistory.addAll(items)
              } else if (line.startsWith("• PSHx:")) {
                val items = line.substringAfter("• PSHx:").split(",").map { it.trim() }.filter { it.isNotEmpty() }
                pastSurgicalHistory.clear()
                pastSurgicalHistory.addAll(items)
              } else if (line.startsWith("• Drug Allergies:")) {
                val items = line.substringAfter("• Drug Allergies:").split(",").map { it.trim() }.filter { it.isNotEmpty() }
                drugAllergies.clear()
                drugAllergies.addAll(items)
              } else if (line.startsWith("• Regular Daily Meds")) {
                val items = line.substringAfter(":").split(",").map { it.trim() }.filter { it.isNotEmpty() }
                regularMedicationsList.clear()
                regularMedicationsList.addAll(items)
              } else if (line.startsWith("• Menstrual/OBGYN:")) {
                menstrualHistory = line.substringAfter("• Menstrual/OBGYN:").trim()
              } else if (line.startsWith("• Social History:")) {
                val items = line.substringAfter("• Social History:").split(",").map { it.trim() }.filter { it.isNotEmpty() }
                socialHabits.clear()
                socialHabits.addAll(items)
              } else if (line.startsWith("• Trauma/Injury:")) {
                val items = line.substringAfter("• Trauma/Injury:").split(",").map { it.trim() }.filter { it.isNotEmpty() }
                traumaHistory.clear()
                traumaHistory.addAll(items)
              }
            }
            else -> {
              if (!subjectiveNotes.contains("[CHIEF COMPLAINTS & HPI]") && !subjectiveNotes.contains("[BACKGROUND MEDICAL HISTORY]")) {
                val trimmed = subjectiveNotes.trim()
                if (trimmed.isNotBlank() && trimmed != patientChiefComplaint.trim() && !trimmed.startsWith("Follow-up visit:")) {
                  historyRemarks = trimmed
                }
                break
              }
            }
          }
          i++
        }
        if (currentComplaint != null) {
          activeComplaints.add(currentComplaint)
        }
      } catch (e: Exception) {
        val trimmed = subjectiveNotes.trim()
        if (historyRemarks.isBlank() && trimmed.isNotBlank() && trimmed != patientChiefComplaint.trim()) {
          historyRemarks = trimmed
        }
      }
    lastHydratedSubjective = subjectiveNotes
    initializedFromExisting = true
  }

  // Synchronize history into subjective notes
  fun syncHistory(showSavedBadge: Boolean = false) {
    val sections = mutableListOf<String>()

    // 1. Chief Complaints & Cascading HPI
    if (activeComplaints.isNotEmpty()) {
      val compLines = mutableListOf<String>()
      compLines.add("[CHIEF COMPLAINTS & HPI]")
      activeComplaints.forEachIndexed { idx, c ->
        val dur = c.customDuration.trim().ifBlank { c.duration }
        val charStr = c.customCharacter.trim().ifBlank { c.character }
        val charPart = if (charStr.isNotBlank()) ", $charStr" else ""
        val sevPart = "[${c.severity}$charPart, ${c.onset}]"

        compLines.add("#${idx + 1}. ${c.name} - $dur $sevPart")

        val factors = mutableListOf<String>()
        val relList = c.relievingFactors.toMutableList()
        if (c.customRelieving.isNotBlank()) relList.add(c.customRelieving.trim())
        if (relList.isNotEmpty()) factors.add("Relieved by: ${relList.joinToString(", ")}")

        val aggList = c.aggravatingFactors.toMutableList()
        if (c.customAggravating.isNotBlank()) aggList.add(c.customAggravating.trim())
        if (aggList.isNotEmpty()) factors.add("Aggravated by: ${aggList.joinToString(", ")}")

        val assocList = c.associatedSymptoms.toMutableList()
        if (c.customAssociated.isNotBlank()) assocList.add(c.customAssociated.trim())
        if (assocList.isNotEmpty()) factors.add("Associated: ${assocList.joinToString(", ")}")

        if (factors.isNotEmpty()) {
          compLines.add("   → ${factors.joinToString(" | ")}")
        }

        if (c.notes.isNotBlank()) {
          val escapedNotes = c.notes.trim().replace("\r\n", "[BR]").replace("\n", "[BR]")
          compLines.add("   → Notes: $escapedNotes")
        }
      }
      sections.add(compLines.joinToString("\n"))
    }

    // 2. Background Medical Histories
    val bgLines = mutableListOf<String>()

    val pmhxList = pastMedicalHistory.toMutableList()
    if (customPmhx.isNotBlank()) pmhxList.add(customPmhx.trim())
    if (pmhxList.isNotEmpty()) bgLines.add("• PMHx: ${pmhxList.joinToString(", ")}")

    val pshxList = pastSurgicalHistory.toMutableList()
    if (customPshx.isNotBlank()) pshxList.add(customPshx.trim())
    if (pshxList.isNotEmpty()) bgLines.add("• PSHx: ${pshxList.joinToString(", ")}")

    val allergyList = drugAllergies.toMutableList()
    if (customDrugAllergy.isNotBlank()) allergyList.add(customDrugAllergy.trim())
    if (allergyList.isNotEmpty()) bgLines.add("• Drug Allergies: ${allergyList.joinToString(", ")}")

    val allRegMeds = regularMedicationsList.toMutableList()
    if (customRegularMedInput.isNotBlank()) allRegMeds.add(customRegularMedInput.trim())
    if (allRegMeds.isNotEmpty()) bgLines.add("• Regular Daily Meds (${allRegMeds.size}): ${allRegMeds.joinToString(", ")}")

    if (menstrualHistory.isNotBlank()) bgLines.add("• Menstrual/OBGYN: ${menstrualHistory.trim()}")

    val socialList = socialHabits.toMutableList()
    if (customSocial.isNotBlank()) socialList.add(customSocial.trim())
    if (socialList.isNotEmpty()) bgLines.add("• Social History: ${socialList.joinToString(", ")}")

    val traumaList = traumaHistory.toMutableList()
    if (customTrauma.isNotBlank()) traumaList.add(customTrauma.trim())
    if (traumaList.isNotEmpty()) bgLines.add("• Trauma/Injury: ${traumaList.joinToString(", ")}")

    if (bgLines.isNotEmpty()) {
      sections.add("[BACKGROUND MEDICAL HISTORY]\n" + bgLines.joinToString("\n"))
    }

    // 3. Additional Remarks
    if (historyRemarks.isNotBlank()) {
      sections.add("[CLINICAL REMARKS]\n$historyRemarks")
    }

    val compiled = sections.joinToString("\n\n")
    if (compiled.isNotBlank()) {
      lastEmittedCompiled = compiled
      hasLocalEdits = true
      onSubjectiveNotesChange(compiled)
    } else if (subjectiveNotes.isBlank() || hasLocalEdits) {
      lastEmittedCompiled = compiled
      onSubjectiveNotesChange(compiled)
    }

    if (showSavedBadge) {
      saveFeedbackMessage = "History Saved to Record ✓"
      historySaveFeedback = "History Saved to Record ✓"
    }
  }

  // Debounced background sync (avoids recomposing the entire Consultation screen on every keystroke)
  var typingSyncNonce by remember(patientId) { mutableIntStateOf(0) }
  val hasAnyLocalHistoryContent = typingSyncNonce > 0 ||
    hasLocalEdits ||
    activeComplaints.isNotEmpty() ||
    pastMedicalHistory.isNotEmpty() ||
    pastSurgicalHistory.isNotEmpty() ||
    drugAllergies.isNotEmpty() ||
    regularMedicationsList.isNotEmpty() ||
    socialHabits.isNotEmpty() ||
    traumaHistory.isNotEmpty() ||
    customPmhx.isNotBlank() ||
    customPshx.isNotBlank() ||
    customDrugAllergy.isNotBlank() ||
    customRegularMedInput.isNotBlank() ||
    menstrualHistory.isNotBlank() ||
    customSocial.isNotBlank() ||
    customTrauma.isNotBlank() ||
    historyRemarks.isNotBlank()
  val latestHasAnyLocalHistory by rememberUpdatedState(hasAnyLocalHistoryContent)

  DisposableEffect(patientId) {
    onDispose {
      if (latestHasAnyLocalHistory) {
        syncHistory(showSavedBadge = false)
      }
    }
  }
  LaunchedEffect(
    typingSyncNonce,
    activeComplaints.toList(),
    pastMedicalHistory.toList(),
    pastSurgicalHistory.toList(),
    drugAllergies.toList(),
    regularMedicationsList.toList(),
    socialHabits.toList(),
    traumaHistory.toList(),
    historyRemarks,
    customPmhx,
    customPshx,
    customDrugAllergy,
    customRegularMedInput,
    menstrualHistory,
    customSocial,
    customTrauma
  ) {
    if (hasAnyLocalHistoryContent) {
      kotlinx.coroutines.delay(150)
      syncHistory(showSavedBadge = false)
    }
  }

  Column(modifier = Modifier.padding(top = 6.dp)) {
    // Chief Complaint registered from Reception / Triage
    if (patientChiefComplaint.isNotBlank()) {
      Surface(
        modifier = Modifier
          .fillMaxWidth()
          .padding(bottom = 8.dp),
        shape = RoundedCornerShape(8.dp),
        color = Color(0xFFEFF6FF),
        border = BorderStroke(1.dp, Color(0xFF93C5FD))
      ) {
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp, vertical = 7.dp),
          verticalAlignment = Alignment.CenterVertically
        ) {
          Icon(Icons.Default.Info, contentDescription = null, tint = Color(0xFF1976D2), modifier = Modifier.size(16.dp))
          Spacer(modifier = Modifier.width(8.dp))
          Column(modifier = Modifier.weight(1f)) {
            Text("Triage / Reception Chief Complaint (လူနာစာရင်းသွင်းစဉ်က လက္ခဏာ):", fontSize = 9.sp, fontWeight = FontWeight.Bold, color = SlateMuted)
            Text(patientChiefComplaint, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, color = SlateDark)
          }
          TextButton(
            onClick = {
              if (!historyRemarks.contains(patientChiefComplaint)) {
                historyRemarks = if (historyRemarks.isBlank()) patientChiefComplaint else "$historyRemarks\n$patientChiefComplaint"
                syncHistory()
              }
            },
            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp),
            modifier = Modifier.height(24.dp)
          ) {
            Text("Add to Notes", fontSize = 9.5.sp, color = Color(0xFF1976D2), fontWeight = FontWeight.Bold)
          }
        }
      }
    }

    // Top action row for Complaints: Title, Preset Toggle, + Add Custom Complaint, Clear All
    var showPresetComplaints by remember(patientId) { mutableStateOf(false) }
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically
    ) {
      Text(
        "Chief Complaints (${activeComplaints.size}):",
        fontSize = 11.sp,
        fontWeight = FontWeight.Bold,
        color = SlateDark
      )

      Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
        OutlinedButton(
          onClick = { showPresetComplaints = !showPresetComplaints },
          contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
          modifier = Modifier.height(26.dp),
          border = BorderStroke(1.dp, if (showPresetComplaints) MedicalGreen else BorderGray),
          colors = ButtonDefaults.outlinedButtonColors(
            containerColor = if (showPresetComplaints) SoftGreenContainer else PureWhite
          )
        ) {
          Icon(
            if (showPresetComplaints) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
            contentDescription = null,
            tint = MedicalGreenDark,
            modifier = Modifier.size(13.dp)
          )
          Spacer(modifier = Modifier.width(2.dp))
          Text(
            if (showPresetComplaints) "Hide Presets" else "Presets (${CLINIC_COMMON_SYMPTOMS.size})",
            fontSize = 9.5.sp,
            fontWeight = FontWeight.Bold,
            color = MedicalGreenDark
          )
        }

        FilledTonalButton(
          onClick = { showAddCustomComplaintDialog = true },
          contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
          modifier = Modifier.height(26.dp),
          colors = ButtonDefaults.filledTonalButtonColors(containerColor = SoftGreenContainer)
        ) {
          Icon(Icons.Default.Add, contentDescription = null, tint = MedicalGreenDark, modifier = Modifier.size(12.dp))
          Spacer(modifier = Modifier.width(3.dp))
          Text("Custom", fontSize = 9.5.sp, fontWeight = FontWeight.Bold, color = MedicalGreenDark)
        }

        if (activeComplaints.isNotEmpty()) {
          TextButton(
            onClick = {
              activeComplaints.clear()
              syncHistory()
            },
            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp),
            modifier = Modifier.height(26.dp)
          ) {
            Text("Clear", fontSize = 9.5.sp, color = Color(0xFFD32F2F))
          }
        }
      }
    }

    // Common Symptom Selection Chips (Pure English) - Collapsed until needed!
    if (showPresetComplaints) {
      Spacer(modifier = Modifier.height(6.dp))
      FlowRow(
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp),
        modifier = Modifier.fillMaxWidth()
      ) {
        CLINIC_COMMON_SYMPTOMS.forEach { symName ->
          val isSelected = activeComplaints.any { it.name.equals(symName, ignoreCase = true) }
          FilterChip(
            selected = isSelected,
            onClick = {
              if (isSelected) {
                activeComplaints.removeAll { it.name.equals(symName, ignoreCase = true) }
                if (expandedComplaintId != null && activeComplaints.none { it.id == expandedComplaintId }) {
                  expandedComplaintId = null
                }
              } else {
                val newItem = ComplaintItem(
                  id = "sym_${System.currentTimeMillis()}_${symName.hashCode()}",
                  name = symName
                )
                activeComplaints.add(newItem)
                expandedComplaintId = newItem.id
              }
              syncHistory()
            },
            label = {
              Text(
                symName,
                fontSize = 10.sp,
                fontWeight = FontWeight.Medium
              )
            },
            colors = FilterChipDefaults.filterChipColors(
              selectedContainerColor = SoftGreenContainer,
              selectedLabelColor = MedicalGreenDark
            ),
            border = FilterChipDefaults.filterChipBorder(
              enabled = true,
              selected = isSelected,
              borderColor = if (isSelected) MedicalGreen else BorderGray
            )
          )
        }
      }
    }

    // CASCADING DRILL-DOWN BOXES
    if (activeComplaints.isNotEmpty()) {
      Spacer(modifier = Modifier.height(12.dp))
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
      ) {
        Text(
          "Active Complaints & Detailed HPI (${activeComplaints.size}):",
          fontSize = 11.5.sp,
          fontWeight = FontWeight.Bold,
          color = MedicalGreenDark
        )
        Text("Drill-down forms stacked sequentially", fontSize = 9.sp, color = SlateMuted)
      }
      Spacer(modifier = Modifier.height(6.dp))

      Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        activeComplaints.forEachIndexed { index, complaint ->
          key(complaint.id) {
            ComplaintDetailCard(
              index = index,
              complaint = complaint,
              isCardExpanded = expandedComplaintId == complaint.id,
              onToggleExpand = {
                expandedComplaintId = if (expandedComplaintId == complaint.id) null else complaint.id
              },
              onSync = { syncHistory() },
              onTypingSync = { typingSyncNonce++ },
              onRemove = {
                if (expandedComplaintId == complaint.id) expandedComplaintId = null
                activeComplaints.removeAt(index)
                syncHistory()
              }
            )
          }
        }
      }
    }

    Spacer(modifier = Modifier.height(10.dp))

    // SECTION: BACKGROUND MEDICAL HISTORIES
    val bgCount = pastMedicalHistory.size + (if (customPmhx.isNotBlank()) 1 else 0) +
      pastSurgicalHistory.size + (if (customPshx.isNotBlank()) 1 else 0) +
      drugAllergies.size + (if (customDrugAllergy.isNotBlank()) 1 else 0) +
      regularMedicationsList.size + (if (customRegularMedInput.isNotBlank()) 1 else 0) +
      (if (menstrualHistory.isNotBlank()) 1 else 0) +
      socialHabits.size + (if (customSocial.isNotBlank()) 1 else 0) +
      traumaHistory.size + (if (customTrauma.isNotBlank()) 1 else 0)

    Surface(
      modifier = Modifier.fillMaxWidth(),
      shape = RoundedCornerShape(10.dp),
      color = PureWhite,
      border = BorderStroke(1.2.dp, if (bgCount > 0) Color(0xFF90CAF9) else Color(0xFFCFD8DC))
    ) {
      Column(modifier = Modifier.padding(10.dp)) {
        // Main Accordion Header
        Surface(
          modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .clickable { showBackgroundSection = !showBackgroundSection },
          color = if (showBackgroundSection) Color(0xFFF0F7FF) else Color(0xFFF8FAFC)
        ) {
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .padding(horizontal = 10.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
          ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
              Box(
                modifier = Modifier
                  .size(26.dp)
                  .clip(RoundedCornerShape(6.dp))
                  .background(Color(0xFF1976D2)),
                contentAlignment = Alignment.Center
              ) {
                Icon(
                  if (showBackgroundSection) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                  contentDescription = null,
                  tint = PureWhite,
                  modifier = Modifier.size(18.dp)
                )
              }
              Spacer(modifier = Modifier.width(8.dp))
              Column {
                Text(
                  "Background Medical History (အထွေထွေ ကျန်းမာရေး ရာဇဝင်)",
                  fontSize = 12.sp,
                  fontWeight = FontWeight.Bold,
                  color = Color(0xFF0D47A1)
                )
                Text(
                  "PMHx • PSHx • Drug Allergies • Regular Meds • OBGYN • Social • Trauma",
                  fontSize = 9.sp,
                  color = SlateMedium
                )
              }
            }

            if (bgCount > 0) {
              Spacer(modifier = Modifier.width(6.dp))
              Surface(
                shape = RoundedCornerShape(10.dp),
                color = Color(0xFFE3F2FD),
                border = BorderStroke(0.5.dp, Color(0xFF90CAF9))
              ) {
                Text(
                  "✓ $bgCount documented",
                  fontSize = 9.5.sp,
                  fontWeight = FontWeight.Bold,
                  color = Color(0xFF1565C0),
                  maxLines = 1,
                  softWrap = false,
                  modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                )
              }
            }
          }
        }

        if (showBackgroundSection) {
          Spacer(modifier = Modifier.height(10.dp))

          // 1. PAST MEDICAL HISTORY (PMHx)
          Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(8.dp),
            color = Color(0xFFF4F9FF),
            border = BorderStroke(1.dp, Color(0xFFBBDEFB))
          ) {
            Column(modifier = Modifier.padding(10.dp)) {
              Row(
                modifier = Modifier
                  .fillMaxWidth()
                  .clickable { isPmhxExpanded = !showPmhx },
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
              ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                  Box(
                    modifier = Modifier
                      .size(24.dp)
                      .clip(RoundedCornerShape(5.dp))
                      .background(Color(0xFF1976D2)),
                    contentAlignment = Alignment.Center
                  ) {
                    Icon(Icons.Default.MedicalInformation, contentDescription = null, tint = PureWhite, modifier = Modifier.size(14.dp))
                  }
                  Spacer(modifier = Modifier.width(8.dp))
                  Column {
                    Text("1. Past Medical History (PMHx)", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = Color(0xFF0D47A1))
                    Text("နာတာရှည်နှင့် ယခင်ခံစားခဲ့ရသော ရောဂါများ", fontSize = 9.sp, color = SlateMedium)
                  }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                  if (pastMedicalHistory.isNotEmpty()) {
                    Surface(shape = RoundedCornerShape(8.dp), color = Color(0xFFBBDEFB)) {
                      Text("${pastMedicalHistory.size} selected", fontSize = 8.5.sp, fontWeight = FontWeight.Bold, color = Color(0xFF0D47A1), modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                  }
                  Icon(
                    if (showPmhx) Icons.Default.Visibility else Icons.Default.VisibilityOff,
                    contentDescription = null,
                    tint = if (showPmhx) Color(0xFF1976D2) else SlateMuted,
                    modifier = Modifier.size(18.dp)
                  )
                }
              }

              if (showPmhx) {
                Spacer(modifier = Modifier.height(6.dp))
                val defaultPmhxList = listOf("None", "Hypertension (HTN)", "Diabetes Mellitus (T2DM)", "Asthma / COPD", "IHD / CAD", "CKD", "Dyslipidemia", "Stroke / CVA", "GERD / Gastritis", "Thyroid disorder", "Gout", "Epilepsy")
                val customPmhxList = pastMedicalHistory.filter { it !in defaultPmhxList }

                FlowRow(
                  horizontalArrangement = Arrangement.spacedBy(4.dp),
                  verticalArrangement = Arrangement.spacedBy(3.dp),
                  modifier = Modifier.fillMaxWidth()
                ) {
                  defaultPmhxList.forEach { dis ->
                    val isPicked = pastMedicalHistory.contains(dis)
                    FilterChip(
                      selected = isPicked,
                      onClick = {
                        if (isPicked) {
                          pastMedicalHistory.remove(dis)
                        } else {
                          if (dis == "None") pastMedicalHistory.clear()
                          else pastMedicalHistory.remove("None")
                          pastMedicalHistory.add(dis)
                        }
                        syncHistory()
                      },
                      label = { Text(dis, fontSize = 9.sp, fontWeight = if (isPicked) FontWeight.Bold else FontWeight.Normal) },
                      colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = Color(0xFF1976D2),
                        selectedLabelColor = PureWhite
                      )
                    )
                  }
                  customPmhxList.forEach { customDis ->
                    FilterChip(
                      selected = true,
                      onClick = {
                        pastMedicalHistory.remove(customDis)
                        syncHistory()
                      },
                      label = { Text("$customDis \u2715", fontSize = 9.sp, fontWeight = FontWeight.Bold) },
                      colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = Color(0xFF0D47A1),
                        selectedLabelColor = PureWhite
                      )
                    )
                  }
                }
                Spacer(modifier = Modifier.height(4.dp))
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.spacedBy(6.dp),
                  verticalAlignment = Alignment.CenterVertically
                ) {
                  ClinicOutlinedTextField(
                    value = customPmhx,
                    onValueChange = { customPmhx = it },
                    placeholder = { Text("Custom PMHx (e.g. Hepatitis B, CKD Stage 3...)", fontSize = 9.5.sp, color = SlateMuted) },
                    modifier = Modifier.weight(1f),
                    textStyle = TextStyle(fontSize = 10.sp, color = DarkGrayText),
                    shape = RoundedCornerShape(4.dp),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text, imeAction = ImeAction.Done),
                    singleLine = true
                  )
                  Button(
                    onClick = {
                      if (customPmhx.isNotBlank()) {
                        pastMedicalHistory.remove("None")
                        pastMedicalHistory.add(customPmhx.trim())
                        customPmhx = ""
                        syncHistory()
                      }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1976D2)),
                    shape = RoundedCornerShape(4.dp),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                    modifier = Modifier.height(36.dp)
                  ) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(13.dp))
                    Spacer(modifier = Modifier.width(2.dp))
                    Text("Add", fontSize = 9.5.sp, fontWeight = FontWeight.Bold)
                  }
                }
              }
            }
          }

          Spacer(modifier = Modifier.height(8.dp))

          // 2. PAST SURGICAL HISTORY (PSHx)
          Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(8.dp),
            color = Color(0xFFFAF5FF),
            border = BorderStroke(1.dp, Color(0xFFE1BEE7))
          ) {
            Column(modifier = Modifier.padding(10.dp)) {
              Row(
                modifier = Modifier
                  .fillMaxWidth()
                  .clickable { isPshxExpanded = !showPshx },
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
              ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                  Box(
                    modifier = Modifier
                      .size(24.dp)
                      .clip(RoundedCornerShape(5.dp))
                      .background(Color(0xFF7B1FA2)),
                    contentAlignment = Alignment.Center
                  ) {
                    Icon(Icons.Default.Healing, contentDescription = null, tint = PureWhite, modifier = Modifier.size(14.dp))
                  }
                  Spacer(modifier = Modifier.width(8.dp))
                  Column {
                    Text("2. Past Surgical History (PSHx)", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = Color(0xFF4A148C))
                    Text("ယခင်ခွဲစိတ်ကုသမှု ခံယူခဲ့ဖူးသော ရာဇဝင်", fontSize = 9.sp, color = SlateMedium)
                  }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                  if (pastSurgicalHistory.isNotEmpty()) {
                    Surface(shape = RoundedCornerShape(8.dp), color = Color(0xFFE1BEE7)) {
                      Text("${pastSurgicalHistory.size} selected", fontSize = 8.5.sp, fontWeight = FontWeight.Bold, color = Color(0xFF4A148C), modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                  }
                  Icon(
                    if (showPshx) Icons.Default.Visibility else Icons.Default.VisibilityOff,
                    contentDescription = null,
                    tint = if (showPshx) Color(0xFF7B1FA2) else SlateMuted,
                    modifier = Modifier.size(18.dp)
                  )
                }
              }

              if (showPshx) {
                Spacer(modifier = Modifier.height(6.dp))
                val defaultPshxList = listOf("None", "Appendectomy", "Cholecystectomy", "C-Section (LSCS)", "Herniorrhaphy", "Orthopedic Fixation", "Cataract Surgery", "Tonsillectomy")
                val customPshxList = pastSurgicalHistory.filter { it !in defaultPshxList }

                FlowRow(
                  horizontalArrangement = Arrangement.spacedBy(4.dp),
                  verticalArrangement = Arrangement.spacedBy(3.dp),
                  modifier = Modifier.fillMaxWidth()
                ) {
                  defaultPshxList.forEach { surg ->
                    val isPicked = pastSurgicalHistory.contains(surg)
                    FilterChip(
                      selected = isPicked,
                      onClick = {
                        if (isPicked) {
                          pastSurgicalHistory.remove(surg)
                        } else {
                          if (surg == "None") pastSurgicalHistory.clear()
                          else pastSurgicalHistory.remove("None")
                          pastSurgicalHistory.add(surg)
                        }
                        syncHistory()
                      },
                      label = { Text(surg, fontSize = 9.sp, fontWeight = if (isPicked) FontWeight.Bold else FontWeight.Normal) },
                      colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = Color(0xFF7B1FA2),
                        selectedLabelColor = PureWhite
                      )
                    )
                  }
                  customPshxList.forEach { customSurg ->
                    FilterChip(
                      selected = true,
                      onClick = {
                        pastSurgicalHistory.remove(customSurg)
                        syncHistory()
                      },
                      label = { Text("$customSurg \u2715", fontSize = 9.sp, fontWeight = FontWeight.Bold) },
                      colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = Color(0xFF4A148C),
                        selectedLabelColor = PureWhite
                      )
                    )
                  }
                }
                Spacer(modifier = Modifier.height(4.dp))
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.spacedBy(6.dp),
                  verticalAlignment = Alignment.CenterVertically
                ) {
                  ClinicOutlinedTextField(
                    value = customPshx,
                    onValueChange = { customPshx = it },
                    placeholder = { Text("Custom surgical details (e.g. Laparoscopic Appendectomy 2021...)", fontSize = 9.5.sp, color = SlateMuted) },
                    modifier = Modifier.weight(1f),
                    textStyle = TextStyle(fontSize = 10.sp, color = DarkGrayText),
                    shape = RoundedCornerShape(4.dp),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text, imeAction = ImeAction.Done),
                    singleLine = true
                  )
                  Button(
                    onClick = {
                      if (customPshx.isNotBlank()) {
                        pastSurgicalHistory.remove("None")
                        pastSurgicalHistory.add(customPshx.trim())
                        customPshx = ""
                        syncHistory()
                      }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF7B1FA2)),
                    shape = RoundedCornerShape(4.dp),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                    modifier = Modifier.height(36.dp)
                  ) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(13.dp))
                    Spacer(modifier = Modifier.width(2.dp))
                    Text("Add", fontSize = 9.5.sp, fontWeight = FontWeight.Bold)
                  }
                }
              }
            }
          }

          Spacer(modifier = Modifier.height(8.dp))

          // 3. DRUG ALLERGIES
          Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(8.dp),
            color = Color(0xFFFFF5F5),
            border = BorderStroke(1.2.dp, Color(0xFFEF9A9A))
          ) {
            Column(modifier = Modifier.padding(10.dp)) {
              Row(
                modifier = Modifier
                  .fillMaxWidth()
                  .clickable { isAllergiesExpanded = !showAllergies },
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
              ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                  Box(
                    modifier = Modifier
                      .size(24.dp)
                      .clip(RoundedCornerShape(5.dp))
                      .background(Color(0xFFC62828)),
                    contentAlignment = Alignment.Center
                  ) {
                    Icon(Icons.Default.WarningAmber, contentDescription = null, tint = PureWhite, modifier = Modifier.size(15.dp))
                  }
                  Spacer(modifier = Modifier.width(8.dp))
                  Column {
                    Text("3. Drug Allergies (ဆေးမတည့်မှု သတိပေးချက်)", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = Color(0xFFB71C1C))
                    Text("လူနာနှင့် ဓါတ်မတည့်သော ဆေးဝါးများ (အရေးကြီး)", fontSize = 9.sp, color = Color(0xFFC62828))
                  }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                  if (drugAllergies.isNotEmpty()) {
                    Surface(shape = RoundedCornerShape(8.dp), color = Color(0xFFFFCDD2)) {
                      Text("${drugAllergies.size} recorded", fontSize = 8.5.sp, fontWeight = FontWeight.Bold, color = Color(0xFFB71C1C), modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                  }
                  Icon(
                    if (showAllergies) Icons.Default.Visibility else Icons.Default.VisibilityOff,
                    contentDescription = null,
                    tint = if (showAllergies) Color(0xFFC62828) else SlateMuted,
                    modifier = Modifier.size(18.dp)
                  )
                }
              }

              if (showAllergies) {
                Spacer(modifier = Modifier.height(6.dp))
                val defaultAllergyList = listOf("NKDA (No Known Allergies)", "Penicillin", "Cephalosporins", "NSAIDs / Ibuprofen", "Sulfa drugs", "Aspirin", "Paracetamol", "Ciprofloxacin")
                val customAllergyList = drugAllergies.filter { it !in defaultAllergyList }

                FlowRow(
                  horizontalArrangement = Arrangement.spacedBy(4.dp),
                  verticalArrangement = Arrangement.spacedBy(3.dp),
                  modifier = Modifier.fillMaxWidth()
                ) {
                  defaultAllergyList.forEach { alg ->
                    val isPicked = drugAllergies.contains(alg)
                    FilterChip(
                      selected = isPicked,
                      onClick = {
                        if (isPicked) {
                          drugAllergies.remove(alg)
                        } else {
                          if (alg.startsWith("NKDA")) drugAllergies.clear()
                          else drugAllergies.removeAll { it.startsWith("NKDA") }
                          drugAllergies.add(alg)
                        }
                        syncHistory()
                      },
                      label = { Text(alg, fontSize = 9.sp, fontWeight = if (isPicked) FontWeight.Bold else FontWeight.Normal) },
                      colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = Color(0xFFC62828),
                        selectedLabelColor = PureWhite
                      )
                    )
                  }
                  customAllergyList.forEach { customAlg ->
                    FilterChip(
                      selected = true,
                      onClick = {
                        drugAllergies.remove(customAlg)
                        syncHistory()
                      },
                      label = { Text("$customAlg \u2715", fontSize = 9.sp, fontWeight = FontWeight.Bold) },
                      colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = Color(0xFFB71C1C),
                        selectedLabelColor = PureWhite
                      )
                    )
                  }
                }
                Spacer(modifier = Modifier.height(4.dp))
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.spacedBy(6.dp),
                  verticalAlignment = Alignment.CenterVertically
                ) {
                  ClinicOutlinedTextField(
                    value = customDrugAllergy,
                    onValueChange = { customDrugAllergy = it },
                    placeholder = { Text("Custom allergy (e.g. Paracetamol severe urticaria, Augmentin rash...)", fontSize = 9.5.sp, color = SlateMuted) },
                    modifier = Modifier.weight(1f),
                    textStyle = TextStyle(fontSize = 10.sp, color = DarkGrayText),
                    shape = RoundedCornerShape(4.dp),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text, imeAction = ImeAction.Done),
                    singleLine = true
                  )
                  Button(
                    onClick = {
                      if (customDrugAllergy.isNotBlank()) {
                        drugAllergies.removeAll { it.startsWith("NKDA") }
                        drugAllergies.add(customDrugAllergy.trim())
                        customDrugAllergy = ""
                        syncHistory()
                      }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFC62828)),
                    shape = RoundedCornerShape(4.dp),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                    modifier = Modifier.height(36.dp)
                  ) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(13.dp))
                    Spacer(modifier = Modifier.width(2.dp))
                    Text("Add", fontSize = 9.5.sp, fontWeight = FontWeight.Bold)
                  }
                }
              }
            }
          }

          Spacer(modifier = Modifier.height(8.dp))

          // 4. REGULAR DAILY MEDICATIONS
          Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(8.dp),
            color = Color(0xFFF0FDF4),
            border = BorderStroke(1.2.dp, Color(0xFFA7F3D0))
          ) {
            Column(modifier = Modifier.padding(10.dp)) {
              Row(
                modifier = Modifier
                  .fillMaxWidth()
                  .clickable { isRegularMedsExpanded = !showRegularMeds },
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
              ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                  Box(
                    modifier = Modifier
                      .size(24.dp)
                      .clip(RoundedCornerShape(5.dp))
                      .background(Color(0xFF00796B)),
                    contentAlignment = Alignment.Center
                  ) {
                    Icon(Icons.Default.Medication, contentDescription = null, tint = PureWhite, modifier = Modifier.size(15.dp))
                  }
                  Spacer(modifier = Modifier.width(8.dp))
                  Column {
                    Text("4. Regular Daily Medications (ပုံမှန်သောက်ဆေးများ)", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = Color(0xFF004D40))
                    Text("လက်ရှိနေ့စဉ် သောက်သုံးနေသော ဆေးဝါးများ (တမျိုးမက ထည့်သွင်းနိုင်ပါသည်)", fontSize = 9.sp, color = SlateMedium)
                  }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                  if (regularMedicationsList.isNotEmpty()) {
                    Surface(shape = RoundedCornerShape(8.dp), color = Color(0xFFA7F3D0)) {
                      Text("${regularMedicationsList.size} meds", fontSize = 8.5.sp, fontWeight = FontWeight.Bold, color = Color(0xFF004D40), modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                  }
                  Icon(
                    if (showRegularMeds) Icons.Default.Visibility else Icons.Default.VisibilityOff,
                    contentDescription = null,
                    tint = if (showRegularMeds) Color(0xFF00796B) else SlateMuted,
                    modifier = Modifier.size(18.dp)
                  )
                }
              }

              if (showRegularMeds) {
                Spacer(modifier = Modifier.height(6.dp))

                Text("အသုံးများသော ပုံမှန်သောက်ဆေးများ (နှိပ်၍ ထည့်နိုင်ပါသည်):", fontSize = 9.5.sp, color = SlateDark)
                Spacer(modifier = Modifier.height(3.dp))
                FlowRow(
                  horizontalArrangement = Arrangement.spacedBy(4.dp),
                  verticalArrangement = Arrangement.spacedBy(3.dp),
                  modifier = Modifier.fillMaxWidth()
                ) {
                  listOf(
                    "Amlodipine 5mg OD",
                    "Metformin 500mg BD",
                    "Losartan 50mg OD",
                    "Telmisartan 40mg OD",
                    "Atorvastatin 20mg ON",
                    "Aspirin 75mg OD",
                    "Omeprazole 20mg AC",
                    "Glimepiride 2mg OD",
                    "Salbutamol Inhaler PRN",
                    "Levothyroxine 50mcg OD"
                  ).forEach { medPreset ->
                    val isAdded = regularMedicationsList.contains(medPreset)
                    FilterChip(
                      selected = isAdded,
                      onClick = {
                        if (isAdded) {
                          regularMedicationsList.remove(medPreset)
                        } else {
                          regularMedicationsList.add(medPreset)
                        }
                        syncHistory()
                      },
                      label = { Text(medPreset, fontSize = 8.5.sp) },
                      colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = Color(0xFF00796B),
                        selectedLabelColor = PureWhite
                      )
                    )
                  }
                }

                Spacer(modifier = Modifier.height(6.dp))

                if (regularMedicationsList.isNotEmpty()) {
                  Text("လက်ရှိ သောက်နေသော ဆေးစာရင်း:", fontSize = 9.5.sp, fontWeight = FontWeight.Bold, color = Color(0xFF004D40))
                  Spacer(modifier = Modifier.height(4.dp))
                  FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.fillMaxWidth()
                  ) {
                    regularMedicationsList.forEachIndexed { idx, med ->
                      Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = PureWhite,
                        border = BorderStroke(1.dp, Color(0xFF00796B))
                      ) {
                        Row(
                          modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                          verticalAlignment = Alignment.CenterVertically
                        ) {
                          Icon(Icons.Default.Medication, contentDescription = null, tint = Color(0xFF00796B), modifier = Modifier.size(12.dp))
                          Spacer(modifier = Modifier.width(4.dp))
                          Text(med, fontSize = 9.5.sp, fontWeight = FontWeight.SemiBold, color = DarkGrayText)
                          Spacer(modifier = Modifier.width(4.dp))
                          IconButton(
                            onClick = {
                              regularMedicationsList.removeAt(idx)
                              syncHistory()
                            },
                            modifier = Modifier.size(14.dp)
                          ) {
                            Icon(Icons.Default.Close, contentDescription = "Remove", tint = Color(0xFFD32F2F), modifier = Modifier.size(10.dp))
                          }
                        }
                      }
                    }
                  }
                  Spacer(modifier = Modifier.height(6.dp))
                }

                Row(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.spacedBy(6.dp),
                  verticalAlignment = Alignment.CenterVertically
                ) {
                  ClinicOutlinedTextField(
                    value = customRegularMedInput,
                    onValueChange = { customRegularMedInput = it },
                    placeholder = { Text("ဆေးအမည်၊ ပမာဏနှင့် သောက်ရမည့်အကြိမ် ရိုက်ထည့်ပါ (ဥပမာ- Enalapril 5mg 1 tab OD)...", fontSize = 9.5.sp, color = SlateMuted) },
                    modifier = Modifier.weight(1f),
                    textStyle = TextStyle(fontSize = 10.sp, color = DarkGrayText),
                    shape = RoundedCornerShape(4.dp),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text, imeAction = ImeAction.Default),
                    singleLine = false, minLines = 1, maxLines = 3
                  )

                  Button(
                    onClick = {
                      if (customRegularMedInput.isNotBlank()) {
                        regularMedicationsList.add(customRegularMedInput.trim())
                        customRegularMedInput = ""
                        syncHistory()
                      }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF00796B)),
                    shape = RoundedCornerShape(4.dp),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                    modifier = Modifier.height(34.dp)
                  ) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(13.dp))
                    Spacer(modifier = Modifier.width(2.dp))
                    Text("Add Med", fontSize = 9.5.sp, fontWeight = FontWeight.Bold)
                  }
                }
              }
            }
          }

          Spacer(modifier = Modifier.height(8.dp))

          // 5. MENSTRUAL & OBGYN HISTORY
          Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(8.dp),
            color = Color(0xFFFDF2F8),
            border = BorderStroke(1.dp, Color(0xFFFBCFE8))
          ) {
            Column(modifier = Modifier.padding(10.dp)) {
              Row(
                modifier = Modifier
                  .fillMaxWidth()
                  .clickable { isObgynExpanded = !showObgyn },
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
              ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                  Box(
                    modifier = Modifier
                      .size(24.dp)
                      .clip(RoundedCornerShape(5.dp))
                      .background(Color(0xFFC2185B)),
                    contentAlignment = Alignment.Center
                  ) {
                    Icon(Icons.Default.Favorite, contentDescription = null, tint = PureWhite, modifier = Modifier.size(13.dp))
                  }
                  Spacer(modifier = Modifier.width(8.dp))
                  Column {
                    Text("5. Menstrual & OBGYN History (မီးယပ် & သားဖွားရာဇဝင်)", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = Color(0xFF880E4F))
                    Text("ရာသီလာမှုရက်စွဲ (LMP)၊ စက်ဝန်းမှန်/မမှန် နှင့် သားဖွားမှတ်တမ်း", fontSize = 9.sp, color = SlateMedium)
                  }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                  if (menstrualHistory.isNotBlank()) {
                    Surface(shape = RoundedCornerShape(8.dp), color = Color(0xFFFBCFE8)) {
                      Text("Noted", fontSize = 8.5.sp, fontWeight = FontWeight.Bold, color = Color(0xFF880E4F), modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                  }
                  Icon(
                    if (showObgyn) Icons.Default.Visibility else Icons.Default.VisibilityOff,
                    contentDescription = null,
                    tint = if (showObgyn) Color(0xFFC2185B) else SlateMuted,
                    modifier = Modifier.size(18.dp)
                  )
                }
              }

              if (showObgyn) {
                Spacer(modifier = Modifier.height(6.dp))
                ClinicOutlinedTextField(
                  value = menstrualHistory,
                  onValueChange = { 
                    menstrualHistory = it
                    typingSyncNonce++
                  },
                  placeholder = { Text("e.g. LMP: 05/10/2026, Regular 28-day cycle, G2P1, No dysmenorrhea...", fontSize = 9.5.sp, color = SlateMuted) },
                  modifier = Modifier.fillMaxWidth(),
                  textStyle = TextStyle(fontSize = 10.sp, color = DarkGrayText),
                  shape = RoundedCornerShape(4.dp),
                  keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text, imeAction = ImeAction.Default),
                  singleLine = false, minLines = 1, maxLines = 3
                )
              }
            }
          }

          Spacer(modifier = Modifier.height(8.dp))

          // 6. PERSONAL & SOCIAL HABITS
          Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(8.dp),
            color = Color(0xFFF8FAFC),
            border = BorderStroke(1.dp, Color(0xFFCFD8DC))
          ) {
            Column(modifier = Modifier.padding(10.dp)) {
              Row(
                modifier = Modifier
                  .fillMaxWidth()
                  .clickable { isSocialExpanded = !showSocial },
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
              ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                  Box(
                    modifier = Modifier
                      .size(24.dp)
                      .clip(RoundedCornerShape(5.dp))
                      .background(Color(0xFF455A64)),
                    contentAlignment = Alignment.Center
                  ) {
                    Icon(Icons.Default.Person, contentDescription = null, tint = PureWhite, modifier = Modifier.size(14.dp))
                  }
                  Spacer(modifier = Modifier.width(8.dp))
                  Column {
                    Text("6. Personal & Social Habits (လူမှုရေး & စွဲလမ်းမှုအလေ့အထ)", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = Color(0xFF263238))
                    Text("ဆေးလိပ်၊ အရက်၊ ကွမ်းစားခြင်းနှင့် နေထိုင်မှုပုံစံ", fontSize = 9.sp, color = SlateMedium)
                  }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                  if (socialHabits.isNotEmpty()) {
                    Surface(shape = RoundedCornerShape(8.dp), color = Color(0xFFCFD8DC)) {
                      Text("${socialHabits.size} selected", fontSize = 8.5.sp, fontWeight = FontWeight.Bold, color = Color(0xFF263238), modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                  }
                  Icon(
                    if (showSocial) Icons.Default.Visibility else Icons.Default.VisibilityOff,
                    contentDescription = null,
                    tint = if (showSocial) Color(0xFF455A64) else SlateMuted,
                    modifier = Modifier.size(18.dp)
                  )
                }
              }

              if (showSocial) {
                Spacer(modifier = Modifier.height(6.dp))
                val defaultSocialList = listOf("Non-smoker", "Current Smoker", "Ex-smoker", "Non-drinker", "Social Alcohol", "Regular Alcohol", "Betel Chewer", "Sedentary", "Active Exercise")
                val customSocialList = socialHabits.filter { it !in defaultSocialList }

                FlowRow(
                  horizontalArrangement = Arrangement.spacedBy(4.dp),
                  verticalArrangement = Arrangement.spacedBy(3.dp),
                  modifier = Modifier.fillMaxWidth()
                ) {
                  defaultSocialList.forEach { habit ->
                    val isPicked = socialHabits.contains(habit)
                    FilterChip(
                      selected = isPicked,
                      onClick = {
                        if (isPicked) socialHabits.remove(habit) else socialHabits.add(habit)
                        syncHistory()
                      },
                      label = { Text(habit, fontSize = 9.sp, fontWeight = if (isPicked) FontWeight.Bold else FontWeight.Normal) },
                      colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = Color(0xFF455A64),
                        selectedLabelColor = PureWhite
                      )
                    )
                  }
                  customSocialList.forEach { customHabit ->
                    FilterChip(
                      selected = true,
                      onClick = {
                        socialHabits.remove(customHabit)
                        syncHistory()
                      },
                      label = { Text("$customHabit \u2715", fontSize = 9.sp, fontWeight = FontWeight.Bold) },
                      colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = Color(0xFF263238),
                        selectedLabelColor = PureWhite
                      )
                    )
                  }
                }
                Spacer(modifier = Modifier.height(4.dp))
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.spacedBy(6.dp),
                  verticalAlignment = Alignment.CenterVertically
                ) {
                  ClinicOutlinedTextField(
                    value = customSocial,
                    onValueChange = { customSocial = it },
                    placeholder = { Text("Custom social history (e.g. 10 pack-years, office worker...)", fontSize = 9.5.sp, color = SlateMuted) },
                    modifier = Modifier.weight(1f),
                    textStyle = TextStyle(fontSize = 10.sp, color = DarkGrayText),
                    shape = RoundedCornerShape(4.dp),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text, imeAction = ImeAction.Done),
                    singleLine = true
                  )
                  Button(
                    onClick = {
                      if (customSocial.isNotBlank()) {
                        socialHabits.add(customSocial.trim())
                        customSocial = ""
                        syncHistory()
                      }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF455A64)),
                    shape = RoundedCornerShape(4.dp),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                    modifier = Modifier.height(36.dp)
                  ) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(13.dp))
                    Spacer(modifier = Modifier.width(2.dp))
                    Text("Add", fontSize = 9.5.sp, fontWeight = FontWeight.Bold)
                  }
                }
              }
            }
          }

          Spacer(modifier = Modifier.height(8.dp))

          // 7. TRAUMA & INJURY HISTORY
          Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(8.dp),
            color = Color(0xFFFFF8E1),
            border = BorderStroke(1.dp, Color(0xFFFFE082))
          ) {
            Column(modifier = Modifier.padding(10.dp)) {
              Row(
                modifier = Modifier
                  .fillMaxWidth()
                  .clickable { isTraumaExpanded = !showTrauma },
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
              ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                  Box(
                    modifier = Modifier
                      .size(24.dp)
                      .clip(RoundedCornerShape(5.dp))
                      .background(Color(0xFFE65100)),
                    contentAlignment = Alignment.Center
                  ) {
                    Icon(Icons.Default.HealthAndSafety, contentDescription = null, tint = PureWhite, modifier = Modifier.size(14.dp))
                  }
                  Spacer(modifier = Modifier.width(8.dp))
                  Column {
                    Text("7. Trauma & Injury History (မတော်တဆ & ထိခိုက်ဒဏ်ရာ)", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = Color(0xFFBF360C))
                    Text("ယခင်နှင့် လတ်တလော မတော်တဆ ထိခိုက်မှုရာဇဝင်", fontSize = 9.sp, color = SlateMedium)
                  }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                  if (traumaHistory.isNotEmpty()) {
                    Surface(shape = RoundedCornerShape(8.dp), color = Color(0xFFFFE082)) {
                      Text("${traumaHistory.size} recorded", fontSize = 8.5.sp, fontWeight = FontWeight.Bold, color = Color(0xFFBF360C), modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                  }
                  Icon(
                    if (showTrauma) Icons.Default.Visibility else Icons.Default.VisibilityOff,
                    contentDescription = null,
                    tint = if (showTrauma) Color(0xFFE65100) else SlateMuted,
                    modifier = Modifier.size(18.dp)
                  )
                }
              }

              if (showTrauma) {
                Spacer(modifier = Modifier.height(6.dp))
                val defaultTraumaList = listOf("No trauma", "RTA (Road Traffic Accident)", "Slip & Fall", "Blunt Trauma", "Laceration / Cut", "Burn / Scald", "Head Injury (No LOC)", "Fracture history")
                val customTraumaList = traumaHistory.filter { it !in defaultTraumaList }

                FlowRow(
                  horizontalArrangement = Arrangement.spacedBy(4.dp),
                  verticalArrangement = Arrangement.spacedBy(3.dp),
                  modifier = Modifier.fillMaxWidth()
                ) {
                  defaultTraumaList.forEach { tr ->
                    val isPicked = traumaHistory.contains(tr)
                    FilterChip(
                      selected = isPicked,
                      onClick = {
                        if (isPicked) traumaHistory.remove(tr) else traumaHistory.add(tr)
                        syncHistory()
                      },
                      label = { Text(tr, fontSize = 9.sp, fontWeight = if (isPicked) FontWeight.Bold else FontWeight.Normal) },
                      colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = Color(0xFFE65100),
                        selectedLabelColor = PureWhite
                      )
                    )
                  }
                  customTraumaList.forEach { customTr ->
                    FilterChip(
                      selected = true,
                      onClick = {
                        traumaHistory.remove(customTr)
                        syncHistory()
                      },
                      label = { Text("$customTr \u2715", fontSize = 9.sp, fontWeight = FontWeight.Bold) },
                      colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = Color(0xFFBF360C),
                        selectedLabelColor = PureWhite
                      )
                    )
                  }
                }
                Spacer(modifier = Modifier.height(4.dp))
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.spacedBy(6.dp),
                  verticalAlignment = Alignment.CenterVertically
                ) {
                  ClinicOutlinedTextField(
                    value = customTrauma,
                    onValueChange = { customTrauma = it },
                    placeholder = { Text("Injury details (e.g. yesterday motorcycle slip, knee abrasion...)", fontSize = 9.5.sp, color = SlateMuted) },
                    modifier = Modifier.weight(1f),
                    textStyle = TextStyle(fontSize = 10.sp, color = DarkGrayText),
                    shape = RoundedCornerShape(4.dp),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text, imeAction = ImeAction.Done),
                    singleLine = true
                  )
                  Button(
                    onClick = {
                      if (customTrauma.isNotBlank()) {
                        traumaHistory.add(customTrauma.trim())
                        customTrauma = ""
                        syncHistory()
                      }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFE65100)),
                    shape = RoundedCornerShape(4.dp),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                    modifier = Modifier.height(36.dp)
                  ) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(13.dp))
                    Spacer(modifier = Modifier.width(2.dp))
                    Text("Add", fontSize = 9.5.sp, fontWeight = FontWeight.Bold)
                  }
                }
              }
            }
          }
        }
      }
    }

    Spacer(modifier = Modifier.height(10.dp))

    // Single Text Field for Additional Remarks
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically
    ) {
      Text("Additional Remarks / Free Text:", fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = SlateDark)
      Row(
        modifier = Modifier
          .clip(RoundedCornerShape(4.dp))
          .clickable {
            tempHistoryRemarksPopupText = historyRemarks
            showHistoryRemarksPopup = true
          }
          .padding(horizontal = 4.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically
      ) {
        Icon(Icons.Default.Fullscreen, contentDescription = "Expand", tint = MedicalGreen, modifier = Modifier.size(13.dp))
        Spacer(modifier = Modifier.width(3.dp))
        Text("အကြီးချဲ့ရေးမည် (Pop-up)", fontSize = 9.sp, fontWeight = FontWeight.Bold, color = MedicalGreen)
      }
    }
    Spacer(modifier = Modifier.height(4.dp))
    ClinicOutlinedTextField(
      value = historyRemarks,
      onValueChange = { historyRemarks = it },
      singleLine = false, minLines = 2, maxLines = 5,
      placeholder = { Text("ရောဂါရာဇဝင် အသေးစိတ်၊ လူနာပြောပြချက်များနှင့် အထွေထွေမှတ်ချက်များကို လွတ်လပ်စွာ ရိုက်ထည့်နိုင်ပါသည်...", fontSize = 11.sp, color = SlateMuted) },
      modifier = Modifier
        .fillMaxWidth()
        .heightIn(min = 70.dp, max = 140.dp),
      textStyle = TextStyle(fontSize = 11.sp, color = DarkGrayText),
      shape = RoundedCornerShape(8.dp),
      keyboardOptions = KeyboardOptions(
        keyboardType = KeyboardType.Text,
        imeAction = ImeAction.Default
      ),
      colors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = MedicalGreen,
        unfocusedBorderColor = BorderGray,
        focusedContainerColor = PureWhite,
        unfocusedContainerColor = Color(0xFFFAFAFA)
      )
    )

    if (showHistoryRemarksPopup) {
      AlertDialog(
        onDismissRequest = { showHistoryRemarksPopup = false },
        icon = { Icon(Icons.Default.EditNote, contentDescription = null, tint = MedicalGreen, modifier = Modifier.size(28.dp)) },
        title = { Text("Additional Remarks / ရောဂါရာဇဝင် မှတ်ချက် အပြည့်အစုံ", fontWeight = FontWeight.Bold, fontSize = 13.5.sp, color = DarkGrayText) },
        text = {
          Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("ရောဂါရာဇဝင်အသေးစိတ်၊ လူနာပြောပြချက်များနှင့် အထွေထွေမှတ်ချက်များကို နေရာကျယ်ကျယ်ဖြင့် စိတ်ကြိုက်ရိုက်ထည့်ပါ:", fontSize = 11.sp, color = SlateDark)
            ClinicOutlinedTextField(
              value = tempHistoryRemarksPopupText,
              onValueChange = { tempHistoryRemarksPopupText = it },
              placeholder = { Text("ရောဂါရာဇဝင် အသေးစိတ်၊ လူနာပြောပြချက်များနှင့် အထွေထွေမှတ်ချက်များကို လွတ်လပ်စွာ ရိုက်ထည့်နိုင်ပါသည်...", fontSize = 11.5.sp, color = SlateMuted) },
              modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 160.dp, max = 300.dp),
              shape = RoundedCornerShape(6.dp),
              singleLine = false,
              textStyle = TextStyle(fontSize = 11.5.sp, color = DarkGrayText),
              keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text, imeAction = ImeAction.Default)
            )
          }
        },
        confirmButton = {
          Button(
            onClick = {
              historyRemarks = tempHistoryRemarksPopupText
              syncHistory(showSavedBadge = true)
              showHistoryRemarksPopup = false
            },
            colors = ButtonDefaults.buttonColors(containerColor = MedicalGreen),
            shape = RoundedCornerShape(6.dp)
          ) {
            Text("သိမ်းဆည်းမည် (Save Remarks)", fontSize = 11.sp, fontWeight = FontWeight.Bold)
          }
        },
        dismissButton = {
          OutlinedButton(
            onClick = { showHistoryRemarksPopup = false },
            shape = RoundedCornerShape(6.dp)
          ) {
            Text("Cancel", fontSize = 11.sp)
          }
        }
      )
    }

    Spacer(modifier = Modifier.height(8.dp))

    // Save / Sync Action Bar with Feedback
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically
    ) {
      if (saveFeedbackMessage != null) {
        Row(verticalAlignment = Alignment.CenterVertically) {
          Icon(Icons.Default.CheckCircle, contentDescription = null, tint = MedicalGreen, modifier = Modifier.size(14.dp))
          Spacer(modifier = Modifier.width(4.dp))
          Text(saveFeedbackMessage ?: "", fontSize = 10.sp, color = MedicalGreenDark, fontWeight = FontWeight.Bold)
        }
      } else {
        Text("Auto-synced to consultation record", fontSize = 9.5.sp, color = SlateMuted)
      }

      Button(
        onClick = {
          expandedComplaintId = null
          syncHistory(showSavedBadge = true)
        },
        colors = ButtonDefaults.buttonColors(containerColor = MedicalGreen),
        shape = RoundedCornerShape(6.dp),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
        modifier = Modifier.height(30.dp)
      ) {
        Icon(Icons.Default.Save, contentDescription = null, modifier = Modifier.size(13.dp))
        Spacer(modifier = Modifier.width(4.dp))
        Text("Save History", fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
      }
    }
  }

  // MODULARIZED DIALOGS
  if (showAddCustomComplaintDialog) {
    AddCustomComplaintDialog(
      onDismiss = { showAddCustomComplaintDialog = false },
      onAddComplaint = { name, dur, sev ->
        val customItem = ComplaintItem(
          id = "custom_${System.currentTimeMillis()}",
          name = name,
          duration = dur,
          severity = sev,
          isCustom = true
        )
        activeComplaints.add(customItem)
        expandedComplaintId = customItem.id
        syncHistory()
      }
    )
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ComplaintDetailCard(
  index: Int,
  complaint: ComplaintItem,
  isCardExpanded: Boolean,
  onToggleExpand: () -> Unit,
  onSync: () -> Unit,
  onTypingSync: () -> Unit,
  onRemove: () -> Unit
) {
  var selectedDuration by remember(complaint.id, complaint.duration) { mutableStateOf(complaint.duration) }
  var selectedSeverity by remember(complaint.id, complaint.severity) { mutableStateOf(complaint.severity) }
  var selectedOnset by remember(complaint.id, complaint.onset) { mutableStateOf(complaint.onset) }
  var selectedCharacter by remember(complaint.id, complaint.character) { mutableStateOf(complaint.character) }

  val relievingList = remember(complaint.id) { mutableStateListOf<String>().apply { addAll(complaint.relievingFactors) } }
  val aggravatingList = remember(complaint.id) { mutableStateListOf<String>().apply { addAll(complaint.aggravatingFactors) } }
  val associatedList = remember(complaint.id) { mutableStateListOf<String>().apply { addAll(complaint.associatedSymptoms) } }

  var localDuration by remember(complaint.id) { mutableStateOf(complaint.customDuration) }
  var localCharacter by remember(complaint.id) { mutableStateOf(complaint.customCharacter) }
  var localRelieving by remember(complaint.id) { mutableStateOf(complaint.customRelieving) }
  var localAggravating by remember(complaint.id) { mutableStateOf(complaint.customAggravating) }
  var localAssociated by remember(complaint.id) { mutableStateOf(complaint.customAssociated) }
  var localNotes by remember(complaint.id) { mutableStateOf(complaint.notes) }
  var isFactorsExpanded by remember(complaint.id) { mutableStateOf(false) }
  var showNotesPopup by remember { mutableStateOf(false) }
  var tempNotesPopupText by remember { mutableStateOf("") }

  val summaryParts = remember(selectedDuration, localDuration, selectedSeverity, selectedOnset, localNotes) {
    listOfNotNull(
      localDuration.ifBlank { selectedDuration }.takeIf { it.isNotBlank() },
      selectedSeverity.takeIf { it.isNotBlank() },
      selectedOnset.takeIf { it.isNotBlank() },
      if (localNotes.isNotBlank()) "Notes ✓" else null
    ).joinToString(" • ")
  }

  Card(
    modifier = Modifier.fillMaxWidth(),
    shape = RoundedCornerShape(8.dp),
    colors = CardDefaults.cardColors(containerColor = Color(0xFFFBFDFB)),
    border = BorderStroke(1.dp, Color(0xFFC8E6C9))
  ) {
    Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)) {
      // Header for Complaint #N (Tap row to expand/collapse HPI drill-down)
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .clip(RoundedCornerShape(6.dp))
          .clickable { onToggleExpand() },
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
      ) {
        Row(
          modifier = Modifier.weight(1f),
          verticalAlignment = Alignment.CenterVertically
        ) {
          Surface(
            shape = RoundedCornerShape(4.dp),
            color = MedicalGreen
          ) {
            Text(
              "#${index + 1}",
              fontSize = 9.5.sp,
              fontWeight = FontWeight.Bold,
              color = PureWhite,
              modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
            )
          }
          Spacer(modifier = Modifier.width(6.dp))
          Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
              Text(
                complaint.name,
                fontWeight = FontWeight.Bold,
                fontSize = 11.5.sp,
                color = DarkGrayText,
                maxLines = 1
              )
              if (complaint.isCustom) {
                Spacer(modifier = Modifier.width(4.dp))
                Text("[Custom]", fontSize = 8.5.sp, color = Color(0xFFE65100), fontWeight = FontWeight.Bold)
              }
            }
            if (!isCardExpanded && summaryParts.isNotBlank()) {
              Text(
                summaryParts,
                fontSize = 9.sp,
                color = SlateMedium,
                maxLines = 1
              )
            }
          }
        }

        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
          Surface(
            shape = RoundedCornerShape(4.dp),
            color = if (isCardExpanded) SoftGreenContainer else Color(0xFFF1F5F9)
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
              verticalAlignment = Alignment.CenterVertically
            ) {
              Text(
                if (isCardExpanded) "Hide" else "Details",
                fontSize = 8.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = if (isCardExpanded) MedicalGreenDark else SlateMedium
              )
              Icon(
                if (isCardExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                contentDescription = null,
                tint = if (isCardExpanded) MedicalGreenDark else SlateMedium,
                modifier = Modifier.size(14.dp)
              )
            }
          }
          IconButton(
            onClick = onRemove,
            modifier = Modifier.size(22.dp)
          ) {
            Icon(Icons.Default.Close, contentDescription = "Remove", tint = SlateMedium, modifier = Modifier.size(15.dp))
          }
        }
      }

      if (isCardExpanded) {
        Column(
          modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = 320.dp)
            .verticalScroll(rememberScrollState())
        ) {
          Spacer(modifier = Modifier.height(6.dp))

      // 1. Duration
      Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth()
      ) {
        Text("Duration:", fontSize = 9.5.sp, fontWeight = FontWeight.Bold, color = SlateDark, modifier = Modifier.width(68.dp))
        Row(
          horizontalArrangement = Arrangement.spacedBy(4.dp),
          modifier = Modifier.horizontalScroll(rememberScrollState())
        ) {
          listOf("1 day", "2-3 days", "5 days", "1 week", "2 weeks", "> 1 month").forEach { dur ->
            val isDurSelected = selectedDuration == dur && localDuration.isBlank()
            Surface(
              shape = RoundedCornerShape(4.dp),
              color = if (isDurSelected) MedicalGreen else Color(0xFFE2E8F0),
              modifier = Modifier.clickable {
                selectedDuration = if (isDurSelected) "" else dur
                complaint.duration = selectedDuration
                complaint.customDuration = ""
                localDuration = ""
                onSync()
              }
            ) {
              Text(
                dur,
                fontSize = 9.sp,
                fontWeight = if (isDurSelected) FontWeight.Bold else FontWeight.Normal,
                color = if (isDurSelected) PureWhite else DarkGrayText,
                modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
              )
            }
          }
        }
      }
      Spacer(modifier = Modifier.height(3.dp))
      ClinicOutlinedTextField(
        value = localDuration,
        onValueChange = {
          localDuration = it
          complaint.customDuration = it
          onTypingSync()
        },
        placeholder = { Text("Custom duration (e.g. 4 hours, 3 weeks, since morning...)", fontSize = 9.5.sp, color = SlateMuted) },
        modifier = Modifier
          .fillMaxWidth()
          .padding(start = 68.dp),
        textStyle = TextStyle(fontSize = 10.sp, color = DarkGrayText),
        shape = RoundedCornerShape(4.dp),
        singleLine = false, minLines = 1, maxLines = 3,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text, imeAction = ImeAction.Default)
      )

      Spacer(modifier = Modifier.height(6.dp))

      // 2. Severity & Onset
      Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth()
      ) {
        Text("Severity:", fontSize = 9.5.sp, fontWeight = FontWeight.Bold, color = SlateDark, modifier = Modifier.width(68.dp))
        Row(
          horizontalArrangement = Arrangement.spacedBy(4.dp),
          modifier = Modifier.horizontalScroll(rememberScrollState())
        ) {
          listOf("Mild (+)", "Moderate (++)", "Severe (+++)").forEach { sev ->
            val isSevSelected = selectedSeverity == sev
            Surface(
              shape = RoundedCornerShape(4.dp),
              color = if (isSevSelected) Color(0xFF0288D1) else Color(0xFFE2E8F0),
              modifier = Modifier.clickable {
                selectedSeverity = if (isSevSelected) "" else sev
                complaint.severity = selectedSeverity
                onSync()
              }
            ) {
              Text(
                sev,
                fontSize = 9.sp,
                fontWeight = if (isSevSelected) FontWeight.Bold else FontWeight.Normal,
                color = if (isSevSelected) PureWhite else DarkGrayText,
                modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
              )
            }
          }
        }
      }

      Spacer(modifier = Modifier.height(4.dp))
      Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth()
      ) {
        Text("Onset:", fontSize = 9.5.sp, fontWeight = FontWeight.Bold, color = SlateDark, modifier = Modifier.width(68.dp))
        Row(
          horizontalArrangement = Arrangement.spacedBy(4.dp),
          modifier = Modifier.horizontalScroll(rememberScrollState())
        ) {
          listOf("Sudden / Acute", "Gradual", "Intermittent", "Chronic").forEach { ons ->
            val isOnsetSelected = selectedOnset == ons
            Surface(
              shape = RoundedCornerShape(4.dp),
              color = if (isOnsetSelected) Color(0xFF7E22CE) else Color(0xFFE2E8F0),
              modifier = Modifier.clickable {
                selectedOnset = if (isOnsetSelected) "" else ons
                complaint.onset = selectedOnset
                onSync()
              }
            ) {
              Text(
                ons,
                fontSize = 9.sp,
                fontWeight = if (isOnsetSelected) FontWeight.Bold else FontWeight.Normal,
                color = if (isOnsetSelected) PureWhite else DarkGrayText,
                modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
              )
            }
          }
        }
      }

      Spacer(modifier = Modifier.height(6.dp))

      // 3. Pain / Symptom Character
      Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth()
      ) {
        Text("Character:", fontSize = 9.5.sp, fontWeight = FontWeight.Bold, color = SlateDark, modifier = Modifier.width(68.dp))
        Row(
          horizontalArrangement = Arrangement.spacedBy(4.dp),
          modifier = Modifier.horizontalScroll(rememberScrollState())
        ) {
          listOf("Sharp / Stabbing", "Dull aching", "Burning", "Throbbing", "Colicky", "Tightness / Pressure", "Cramping", "Dry", "Productive").forEach { char ->
            val isCharSelected = selectedCharacter == char
            Surface(
              shape = RoundedCornerShape(4.dp),
              color = if (isCharSelected) Color(0xFFE65100) else Color(0xFFE2E8F0),
              modifier = Modifier.clickable {
                selectedCharacter = if (isCharSelected) "" else char
                complaint.character = selectedCharacter
                onSync()
              }
            ) {
              Text(
                char,
                fontSize = 9.sp,
                fontWeight = if (isCharSelected) FontWeight.Bold else FontWeight.Normal,
                color = if (isCharSelected) PureWhite else DarkGrayText,
                modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
              )
            }
          }
        }
      }
      Spacer(modifier = Modifier.height(3.dp))
      ClinicOutlinedTextField(
        value = localCharacter,
        onValueChange = {
          localCharacter = it
          complaint.customCharacter = it
          onTypingSync()
        },
        placeholder = { Text("Custom character (e.g. nocturnal, barking, crushing, radiating...)", fontSize = 9.5.sp, color = SlateMuted) },
        modifier = Modifier
          .fillMaxWidth()
          .padding(start = 68.dp),
        textStyle = TextStyle(fontSize = 10.sp, color = DarkGrayText),
        shape = RoundedCornerShape(4.dp),
        singleLine = false, minLines = 1, maxLines = 3,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text, imeAction = ImeAction.Default)
      )

      Spacer(modifier = Modifier.height(6.dp))

      // 4. Complaint Specific Notes / Free text (Placed immediately after Character)
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
      ) {
        Text("Complaint Notes / Specific Details (မှတ်ချက်):", fontSize = 9.5.sp, fontWeight = FontWeight.Bold, color = SlateDark)
        Row(
          modifier = Modifier
            .clip(RoundedCornerShape(4.dp))
            .clickable {
              tempNotesPopupText = localNotes
              showNotesPopup = true
            }
            .padding(horizontal = 4.dp, vertical = 2.dp),
          verticalAlignment = Alignment.CenterVertically
        ) {
          Icon(Icons.Default.Fullscreen, contentDescription = "Expand", tint = MedicalGreen, modifier = Modifier.size(13.dp))
          Spacer(modifier = Modifier.width(3.dp))
          Text("အကြီးချဲ့ရေးမည် (Pop-up)", fontSize = 9.sp, fontWeight = FontWeight.Bold, color = MedicalGreen)
        }
      }
      Spacer(modifier = Modifier.height(3.dp))
      ClinicOutlinedTextField(
        value = localNotes,
        onValueChange = {
          localNotes = it
          complaint.notes = it
          onTypingSync()
        },
        placeholder = { Text("Specific notes for this complaint (Space & Enter supported)...", fontSize = 9.5.sp, color = SlateMuted) },
        modifier = Modifier.fillMaxWidth(),
        textStyle = TextStyle(fontSize = 10.sp, color = DarkGrayText),
        shape = RoundedCornerShape(4.dp),
        singleLine = false, minLines = 2, maxLines = 6,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text, imeAction = ImeAction.Default)
      )

      if (showNotesPopup) {
        AlertDialog(
          onDismissRequest = { showNotesPopup = false },
          icon = { Icon(Icons.Default.EditNote, contentDescription = null, tint = MedicalGreen, modifier = Modifier.size(28.dp)) },
          title = { Text("${complaint.name} - မှတ်ချက် အပြည့်အစုံ ရေးရန်", fontWeight = FontWeight.Bold, fontSize = 13.5.sp, color = DarkGrayText) },
          text = {
            Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
              Text("လက္ခဏာအသေးစိတ်၊ စတင်ဖြစ်ပွားပုံနှင့် လူနာပြောပြချက်များကို နေရာကျယ်ကျယ်ဖြင့် စိတ်ကြိုက်ရိုက်ထည့်ပါ:", fontSize = 11.sp, color = SlateDark)
              ClinicOutlinedTextField(
                value = tempNotesPopupText,
                onValueChange = { tempNotesPopupText = it },
                placeholder = { Text("ဥပမာ- မနက်ပိုင်းတွင် ပိုဆိုးပြီး ချောင်းဆိုးလျှင် သလိပ်မထွက်ဘဲ အသံဝင်နေပါသည်...", fontSize = 11.sp, color = SlateMuted) },
                modifier = Modifier
                  .fillMaxWidth()
                  .heightIn(min = 140.dp, max = 260.dp),
                shape = RoundedCornerShape(6.dp),
                singleLine = false,
                textStyle = TextStyle(fontSize = 11.5.sp, color = DarkGrayText),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text, imeAction = ImeAction.Default)
              )
            }
          },
          confirmButton = {
            Button(
              onClick = {
                localNotes = tempNotesPopupText
                complaint.notes = tempNotesPopupText
                onSync()
                showNotesPopup = false
              },
              colors = ButtonDefaults.buttonColors(containerColor = MedicalGreen),
              shape = RoundedCornerShape(6.dp)
            ) {
              Text("သိမ်းဆည်းမည် (Save Notes)", fontSize = 11.sp, fontWeight = FontWeight.Bold)
            }
          },
          dismissButton = {
            OutlinedButton(
              onClick = { showNotesPopup = false },
              shape = RoundedCornerShape(6.dp)
            ) {
              Text("Cancel", fontSize = 11.sp)
            }
          }
        )
      }

      Spacer(modifier = Modifier.height(6.dp))

      // 5. Aggravating, Relieving & Associated Factors (Default Concealed 👁️‍🗨️)
      val factorsCount = relievingList.size + aggravatingList.size + associatedList.size +
        (if (localRelieving.isNotBlank()) 1 else 0) + (if (localAggravating.isNotBlank()) 1 else 0) + (if (localAssociated.isNotBlank()) 1 else 0)

      Surface(
        modifier = Modifier
          .fillMaxWidth()
          .clip(RoundedCornerShape(6.dp))
          .clickable { isFactorsExpanded = !isFactorsExpanded },
        color = if (isFactorsExpanded) Color(0xFFF1F5F9) else Color(0xFFF8FAFC),
        border = BorderStroke(0.8.dp, Color(0xFFE2E8F0))
      ) {
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 6.dp),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically
        ) {
          Text(
            "Aggravating, Relieving & Associated Factors (သက်သာစေ/ဆိုးစေ/တွဲဖက်လက္ခဏာများ)",
            fontSize = 9.5.sp,
            fontWeight = FontWeight.SemiBold,
            color = SlateDark
          )
          Row(verticalAlignment = Alignment.CenterVertically) {
            if (factorsCount > 0) {
              Surface(shape = RoundedCornerShape(8.dp), color = Color(0xFFE0F2FE)) {
                Text("$factorsCount recorded", fontSize = 8.sp, fontWeight = FontWeight.Bold, color = Color(0xFF0369A1), modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp))
              }
              Spacer(modifier = Modifier.width(4.dp))
            }
            Icon(
              if (isFactorsExpanded) Icons.Default.Visibility else Icons.Default.VisibilityOff,
              contentDescription = null,
              tint = if (isFactorsExpanded) MedicalGreenDark else SlateMuted,
              modifier = Modifier.size(16.dp)
            )
          }
        }
      }

      if (isFactorsExpanded) {
        Spacer(modifier = Modifier.height(6.dp))

        // Relieving Factors
        Text("Relieving Factors:", fontSize = 9.5.sp, fontWeight = FontWeight.Bold, color = MedicalGreenDark)
        Spacer(modifier = Modifier.height(3.dp))
        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(4.dp),
          verticalArrangement = Arrangement.spacedBy(3.dp),
          modifier = Modifier.fillMaxWidth()
        ) {
          listOf("Rest", "Medication / Analgesic", "Sitting forward", "Food / Eating", "Fasting", "Warm compress", "Lying flat").forEach { factor ->
            val isPicked = relievingList.contains(factor)
            FilterChip(
              selected = isPicked,
              onClick = {
                if (isPicked) {
                  relievingList.remove(factor)
                  complaint.relievingFactors.remove(factor)
                } else {
                  relievingList.add(factor)
                  if (!complaint.relievingFactors.contains(factor)) complaint.relievingFactors.add(factor)
                }
                onSync()
              },
              label = { Text(factor, fontSize = 9.sp) },
              colors = FilterChipDefaults.filterChipColors(selectedContainerColor = Color(0xFFE8F5E9), selectedLabelColor = MedicalGreenDark)
            )
          }
        }
        Spacer(modifier = Modifier.height(3.dp))
        ClinicOutlinedTextField(
          value = localRelieving,
          onValueChange = {
            localRelieving = it
            complaint.customRelieving = it
            onTypingSync()
          },
          placeholder = { Text("Custom relieving factor (e.g. Antacids, cool air, cold drink...)", fontSize = 9.5.sp, color = SlateMuted) },
          modifier = Modifier.fillMaxWidth(),
          textStyle = TextStyle(fontSize = 10.sp, color = DarkGrayText),
          shape = RoundedCornerShape(4.dp),
          singleLine = false, minLines = 1, maxLines = 3,
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text, imeAction = ImeAction.Default)
        )

        Spacer(modifier = Modifier.height(6.dp))

        // Aggravating Factors
        Text("Aggravating Factors:", fontSize = 9.5.sp, fontWeight = FontWeight.Bold, color = Color(0xFFC62828))
        Spacer(modifier = Modifier.height(3.dp))
        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(4.dp),
          verticalArrangement = Arrangement.spacedBy(3.dp),
          modifier = Modifier.fillMaxWidth()
        ) {
          listOf("Movement / Exertion", "Deep breathing", "After meals", "Night / Cold air", "Stress", "Palpation / Pressure", "Walking").forEach { factor ->
            val isPicked = aggravatingList.contains(factor)
            FilterChip(
              selected = isPicked,
              onClick = {
                if (isPicked) {
                  aggravatingList.remove(factor)
                  complaint.aggravatingFactors.remove(factor)
                } else {
                  aggravatingList.add(factor)
                  if (!complaint.aggravatingFactors.contains(factor)) complaint.aggravatingFactors.add(factor)
                }
                onSync()
              },
              label = { Text(factor, fontSize = 9.sp) },
              colors = FilterChipDefaults.filterChipColors(selectedContainerColor = Color(0xFFFFEBEE), selectedLabelColor = Color(0xFFC62828))
            )
          }
        }
        Spacer(modifier = Modifier.height(3.dp))
        ClinicOutlinedTextField(
          value = localAggravating,
          onValueChange = {
            localAggravating = it
            complaint.customAggravating = it
            onTypingSync()
          },
          placeholder = { Text("Custom aggravating factor (e.g. oily food, bending forward...)", fontSize = 9.5.sp, color = SlateMuted) },
          modifier = Modifier.fillMaxWidth(),
          textStyle = TextStyle(fontSize = 10.sp, color = DarkGrayText),
          shape = RoundedCornerShape(4.dp),
          singleLine = false, minLines = 1, maxLines = 3,
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text, imeAction = ImeAction.Default)
        )

        Spacer(modifier = Modifier.height(6.dp))

        // Associated Symptoms
        Text("Associated Symptoms:", fontSize = 9.5.sp, fontWeight = FontWeight.Bold, color = Color(0xFF0277BD))
        Spacer(modifier = Modifier.height(3.dp))
        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(4.dp),
          verticalArrangement = Arrangement.spacedBy(3.dp),
          modifier = Modifier.fillMaxWidth()
        ) {
          listOf("Nausea / Vomiting", "Fever", "Chills & Rigors", "Sweating (+)", "Radiation", "Dizziness", "Diarrhea", "Anorexia", "Palpitations").forEach { factor ->
            val isPicked = associatedList.contains(factor)
            FilterChip(
              selected = isPicked,
              onClick = {
                if (isPicked) {
                  associatedList.remove(factor)
                  complaint.associatedSymptoms.remove(factor)
                } else {
                  associatedList.add(factor)
                  if (!complaint.associatedSymptoms.contains(factor)) complaint.associatedSymptoms.add(factor)
                }
                onSync()
              },
              label = { Text(factor, fontSize = 9.sp) },
              colors = FilterChipDefaults.filterChipColors(selectedContainerColor = Color(0xFFE1F5FE), selectedLabelColor = Color(0xFF0277BD))
            )
          }
        }
        Spacer(modifier = Modifier.height(3.dp))
        ClinicOutlinedTextField(
          value = localAssociated,
          onValueChange = {
            localAssociated = it
            complaint.customAssociated = it
            onTypingSync()
          },
          placeholder = { Text("Custom associated symptom (e.g. radiates to back, yellowish sputum...)", fontSize = 9.5.sp, color = SlateMuted) },
          modifier = Modifier.fillMaxWidth(),
          textStyle = TextStyle(fontSize = 10.sp, color = DarkGrayText),
          shape = RoundedCornerShape(4.dp),
          singleLine = false, minLines = 1, maxLines = 3,
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text, imeAction = ImeAction.Default)
        )
        }
      }
      }
    }
  }
}