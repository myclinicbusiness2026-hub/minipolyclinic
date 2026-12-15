package com.example.ui.screens.consultation
import com.example.ui.components.ClinicOutlinedTextField

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.example.model.Medicine
import com.example.model.Patient
import com.example.model.PrescribedDrug
import com.example.ui.theme.*
import java.util.UUID

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DrugPickerModal(
  patient: Patient,
  medicines: List<Medicine>,
  onDismiss: () -> Unit,
  onDrugAdded: (PrescribedDrug) -> Unit
) {
  var activeTab by remember { mutableIntStateOf(0) } // 0 = Clinic Stock, 1 = Non-Store External Rx

  // State for Clinic Stock Tab
  val currencyFmt = remember { java.text.NumberFormat.getNumberInstance(java.util.Locale.US) }
  var searchQuery by remember { mutableStateOf("") }
  var selectedMedicine by remember { mutableStateOf<Medicine?>(null) }
  var dosage by remember { mutableStateOf("500 mg") }
  var dosePerTime by remember { mutableStateOf("1") } // "1/2", "1", "1.5", "2", "5 ml", or custom
  var isCustomDose by remember { mutableStateOf(false) }
  var customDoseText by remember { mutableStateOf("") }
  var frequency by remember { mutableStateOf("1-0-1") }
  var customFrequencyText by remember { mutableStateOf("") }
  var isCustomFreq by remember { mutableStateOf(false) }
  var durationNum by remember { mutableIntStateOf(5) }
  var durationUnit by remember { mutableStateOf("Days") }
  var duration by remember { mutableStateOf("5 Days") }
  var quantityText by remember { mutableStateOf("10") }
  var instructions by remember { mutableStateOf("") }
  var isTaperingMode by remember { mutableStateOf(false) }
  val taperSteps = remember {
    mutableStateListOf(
      Pair("2-2-2", 3),
      Pair("1-1-1", 3)
    )
  }

  // State for Non-Store External Rx Tab
  var extDrugName by remember { mutableStateOf("") }
  var extDosage by remember { mutableStateOf("1 Tab") }
  var extDosePerTime by remember { mutableStateOf("1") }
  var isExtCustomDose by remember { mutableStateOf(false) }
  var extCustomDoseText by remember { mutableStateOf("") }
  var extFrequency by remember { mutableStateOf("1-0-1") }
  var extCustomFrequencyText by remember { mutableStateOf("") }
  var isExtCustomFreq by remember { mutableStateOf(false) }
  var extDurationNum by remember { mutableIntStateOf(5) }
  var extDurationUnit by remember { mutableStateOf("Days") }
  var extDuration by remember { mutableStateOf("5 Days") }
  var extQuantityText by remember { mutableStateOf("10") }
  var extInstructions by remember { mutableStateOf("") }
  var extNotes by remember { mutableStateOf("") }
  var isExtTaperingMode by remember { mutableStateOf(false) }
  val extTaperSteps = remember {
    mutableStateListOf(
      Pair("2-2-2", 3),
      Pair("1-1-1", 3)
    )
  }

  // Stock warning dialog state
  var showOutOfStockDialog by remember { mutableStateOf(false) }
  var showQuantityExceedsStockWarning by remember { mutableStateOf<String?>(null) }

  // Helper to detect if medicine is liquid / syrup / cream / inhaler / bottle where quantity is measured per bottle/tube
  fun isLiquidOrNonUnit(med: Medicine?, drugName: String = ""): Boolean {
    val name = (med?.name ?: drugName).lowercase()
    val df = (med?.dosageForm ?: "").lowercase()
    val ut = (med?.unitType ?: "").lowercase()
    return name.contains("syrup") || name.contains("susp") || name.contains("liquid") ||
           name.contains("mixture") || name.contains("linctus") || name.contains("drops") ||
           name.contains("lotion") || name.contains("cream") || name.contains("ointment") ||
           name.contains("gel") || name.contains("spray") || name.contains("inhaler") ||
           df.contains("syrup") || df.contains("susp") || df.contains("liquid") ||
           df.contains("cream") || df.contains("ointment") || df.contains("drop") ||
           df.contains("inhaler") || df.contains("spray") ||
           ut.contains("bottle") || ut.contains("bot") || ut.contains("tube") ||
           ut.contains("vial") || ut.contains("can") || ut.contains("puff")
  }

  // Helper to detect Topical / External-application formulations (Cream, Ointment, Gel, Lotion, Eye/Ear/Nasal Drops, Spray, Inhaler)
  fun isTopicalMedicine(med: Medicine?, drugName: String = ""): Boolean {
    val explicitType = med?.effectiveMedicineType
    if (explicitType.equals("Topical", ignoreCase = true)) return true
    if (explicitType.equals("Oral", ignoreCase = true) ||
      explicitType.equals("Injection", ignoreCase = true) ||
      explicitType.equals("Consumables", ignoreCase = true)
    ) return false
    val name = (med?.name ?: drugName).lowercase()
    val df = (med?.dosageForm ?: "").lowercase()
    val ut = (med?.unitType ?: "").lowercase()
    val strongTopicalKeywords = listOf(
      "cream", "ointment", "oint", "gel", "lotion", "spray", "inhaler",
      "paste", "balm", "topical", "shampoo", "liniment", "gargle", "mouthwash", "puff", "tube"
    )
    if (strongTopicalKeywords.any { kw -> name.contains(kw) || df.contains(kw) || ut.contains(kw) }) return true
    val isDrop = name.contains("drop") || df.contains("drop") || ut.contains("drop")
    if (isDrop) {
      val looksOralDrop = name.contains("oral") || df.contains("oral") || name.contains("para") ||
        name.contains("vitamin") || name.contains("pediatric") || name.contains("infant") || name.contains("iron")
      if (!looksOralDrop) return true
    }
    return false
  }

  fun parseDoseToken(rawToken: String): Double {
    val clean = rawToken.trim().lowercase()
      .replace("tabs", "")
      .replace("tab", "")
      .replace("caps", "")
      .replace("cap", "")
      .trim()
    return when (clean) {
      "½", "1/2" -> 0.5
      "¼", "1/4" -> 0.25
      "¾", "3/4" -> 0.75
      "1½", "1 1/2" -> 1.5
      "2½", "2 1/2" -> 2.5
      "3½", "3 1/2" -> 3.5
      else -> {
        if (clean.endsWith("½")) {
          (clean.dropLast(1).toDoubleOrNull() ?: 0.0) + 0.5
        } else {
          clean.toDoubleOrNull() ?: 0.0
        }
      }
    }
  }

  fun parseDosesPerDayFromPattern(freq: String): Double {
    val trimmed = freq.trim()
    if (trimmed.isBlank()) return 2.0
    // Match multi-part dash schedules: e.g. 4-4-4, 2-2-2, 1-0-1, 1½-1½-1½, ½-0-½, 1-1-1-1
    val dashMatch = Regex("""([0-9½¼¾./]+(?:\s*-\s*[0-9½¼¾./]+){1,3})""").find(trimmed)
    if (dashMatch != null) {
      val sum = dashMatch.groupValues[1]
        .split("-")
        .sumOf { part -> parseDoseToken(part) }
      if (sum > 0.0) return sum
    }
    val leadingNum = Regex("""^\s*([0-9½¼¾./]+)""").find(trimmed)?.groupValues?.getOrNull(1)?.let { parseDoseToken(it) } ?: 1.0
    val lower = trimmed.lowercase()
    return when {
      lower.contains("qid") || lower.contains("qds") || lower.contains("four") -> leadingNum * 4.0
      lower.contains("tds") || lower.contains("tid") || lower.contains("three") || lower.contains("thrice") -> leadingNum * 3.0
      lower.contains("bd") || lower.contains("bid") || lower.contains("twice") -> leadingNum * 2.0
      lower.contains("od") || lower.contains("hs") || lower.contains("stat") || lower.contains("once") || lower.contains("night") -> leadingNum * 1.0
      leadingNum > 0.0 && trimmed.matches(Regex("""^\s*[0-9½¼¾./]+\s*$""")) -> leadingNum
      else -> 2.0
    }
  }

  // Calculation helper to auto-estimate recommended quantity based on frequency and duration
  fun calculateAutoQty(freq: String, durNum: Int, unit: String, isLiquid: Boolean = false): Int {
    if (isLiquid) return 1 // Syrups, creams, inhalers default to 1 bottle/tube!
    if (unit == "ပုံမှန်သောက်ရန်" || unit == "Regular") {
      return (durNum * 30).coerceAtLeast(30)
    }
    // Support tapering schedule string e.g. "2-2-2 (3d) → 1-1-1 (3d)"
    if (freq.contains("→") || freq.contains("->")) {
      val segments = freq.split("→", "->").map { it.trim() }.filter { it.isNotEmpty() }
      val totalTaper = segments.sumOf { seg ->
        val segDays = Regex("""\((\d+)\s*d""").find(seg)?.groupValues?.getOrNull(1)?.toIntOrNull()
          ?: Regex("""x\s*(\d+)\s*(?:d|day)""", RegexOption.IGNORE_CASE).find(seg)?.groupValues?.getOrNull(1)?.toIntOrNull()
          ?: 1
        val segPerDay = parseDosesPerDayFromPattern(seg.substringBefore("("))
        kotlin.math.ceil(segPerDay * segDays).toInt()
      }
      if (totalTaper > 0) return totalTaper
    }
    val days = when (unit) {
      "Weeks" -> durNum * 7
      "Months" -> durNum * 30
      "Stat" -> 1
      else -> durNum
    }
    val dosesPerDay = parseDosesPerDayFromPattern(freq)
    val total = kotlin.math.ceil(dosesPerDay * days).toInt()
    return total.coerceAtLeast(1)
  }

  fun parseDurationString(rawDur: String, fallbackNum: Int, fallbackUnit: String): Pair<Int, String> {
    val trimmed = rawDur.trim()
    val num = Regex("""(\d+)""").find(trimmed)?.groupValues?.getOrNull(1)?.toIntOrNull() ?: fallbackNum
    val lower = trimmed.lowercase()
    val unit = when {
      lower.contains("ပုံမှန်") || lower.contains("regular") -> "ပုံမှန်သောက်ရန်"
      lower.contains("month") || trimmed.contains("လ") -> "Months"
      lower.contains("week") || trimmed.contains("ပတ်") -> "Weeks"
      lower.contains("stat") -> "Stat"
      else -> if (trimmed.contains("day", true) || trimmed.contains("ရက်")) "Days" else fallbackUnit
    }
    return num.coerceAtLeast(1) to unit
  }

  fun computeTaperSummary(steps: List<Pair<String, Int>>): Triple<String, String, Int> {
    val valid = steps.filter { it.first.isNotBlank() && it.second > 0 }
    if (valid.isEmpty()) return Triple("1-0-1", "3 Days", 6)
    val freqStr = valid.joinToString(" → ") { (pat, d) -> "${pat.trim()} (${d}d)" }
    val totalDays = valid.sumOf { it.second }.coerceAtLeast(1)
    val totalQty = valid.sumOf { (pat, d) -> calculateAutoQty(pat, d, "Days", isLiquid = false) }.coerceAtLeast(1)
    return Triple(freqStr, "$totalDays Days", totalQty)
  }

  fun extractBasePattern(currentFreq: String): String {
    if (currentFreq.contains("လိုအပ်ပါက")) return "လိုအပ်ပါက"
    val dash = Regex("""([0-9½¼¾./]+(?:\s*-\s*[0-9½¼¾./]+){1,3})""").find(currentFreq)?.groupValues?.getOrNull(1)
    if (dash != null) {
      val parts = dash.split("-").map { it.trim() }
      return when {
        parts.size == 4 -> "1-1-1-1"
        parts.size == 3 && parts[0] == "0" && parts[1] == "0" -> "0-0-1"
        parts.size == 3 && parts[1] == "0" && parts[2] == "0" -> "1-0-0"
        parts.size == 3 && parts[1] != "0" -> "1-1-1"
        parts.size == 3 -> "1-0-1"
        else -> "1-0-1"
      }
    }
    return "1-0-1"
  }

  fun applyDoseToFreq(dose: String, basePattern: String): String {
    if (dose.contains("ml", ignoreCase = true) || dose.contains("drop", ignoreCase = true) ||
        dose.contains("puff", ignoreCase = true) || dose.contains("tsp", ignoreCase = true) ||
        dose.contains("ဇွန်း") || dose.contains("sachet", ignoreCase = true) ||
        dose.contains("လိမ်း") || dose.contains("gargle", ignoreCase = true)) {
      return if (basePattern == "လိုအပ်ပါက") "$dose လိုအပ်ပါက" else "$dose ($basePattern)"
    }
    val prefix = when (dose) {
      "1/2", "½" -> "½"
      "2" -> "2"
      "1.5", "1½" -> "1½"
      else -> dose
    }
    return when (basePattern) {
      "1-0-1" -> "$prefix-0-$prefix"
      "1-1-1" -> "$prefix-$prefix-$prefix"
      "1-0-0" -> "$prefix-0-0"
      "0-0-1" -> "0-0-$prefix"
      "1-1-1-1" -> "$prefix-$prefix-$prefix-$prefix"
      else -> if (basePattern == "လိုအပ်ပါက") "$prefix လိုအပ်ပါက" else "$prefix ($basePattern)"
    }
  }

  val filteredMedicines = medicines.filter {
    (it.effectiveMedicineType in listOf("Oral", "Topical")) &&
    (searchQuery.isBlank() ||
        it.name.contains(searchQuery, ignoreCase = true) ||
        it.genericName.contains(searchQuery, ignoreCase = true))
  }

  val baseFreqPatterns = listOf(
    "1-0-1",
    "1-1-1",
    "1-0-0",
    "1-1-1-1",
    "0-0-1",
    "လိုအပ်ပါက"
  )

  val tabletDosePresets = listOf(
    Pair("½", "½ Tab (တဝက်)"),
    Pair("1", "1 Tab (၁ လုံး)"),
    Pair("1.5", "1½ Tabs (၁ လုံးခွဲ)"),
    Pair("2", "2 Tabs (၂ လုံး)")
  )

  val liquidDosePresets = listOf(
    Pair("2.5 ml", "2.5 ml (½ ဇွန်း)"),
    Pair("5 ml", "5 ml (၁ ဇွန်း)"),
    Pair("10 ml", "10 ml (၂ ဇွန်း)"),
    Pair("15 ml", "15 ml (၁ စားပွဲဇွန်း)")
  )

  val topicalDosePresets = listOf(
    Pair("ပါးပါးလိမ်း", "Apply thinly (ပါးပါးလိမ်း)"),
    Pair("1-2 Drops", "1-2 Drops (၁-၂ စက်)"),
    Pair("1-2 Puffs", "1-2 Puffs (ရှူရန်)"),
    Pair("Gargle", "ပလုတ်ကျင်း (Gargle)")
  )

  val topicalFreqPresets = listOf(
    "OD (တစ်နေ့ ၁ ကြိမ်)",
    "BD (မနက်/ည)",
    "TDS (တစ်နေ့ ၃ ကြိမ်)",
    "QID (တစ်နေ့ ၄ ကြိမ်)",
    "HS (ညအိပ်ရာဝင်)",
    "PRN (ယား/နာပါက)"
  )

  val durationQuickNums = listOf(3, 5, 7, 10, 14, 30)
  val durationUnits = listOf(
    Pair("Days", "ရက် (Days)"),
    Pair("Weeks", "ပတ် (Weeks)"),
    Pair("Months", "လ (Months)"),
    Pair("ပုံမှန်သောက်ရန်", "ပုံမှန်သောက်ရန် (Regular)")
  )
  val quantityQuickNums = listOf(5, 10, 14, 20, 30, 60)
  val topicalQuantityQuickNums = listOf(1, 2, 3, 4, 5)

  val instructionPresetPairs = listOf(
    Pair("စားပြီး", "စားပြီး"),
    Pair("မစားမီ", "မစားမီ"),
    Pair("အစာနှင့်တွဲ၍", "အစာနှင့်တွဲ၍"),
    Pair("အိပ်ရာဝင်", "အိပ်ရာဝင်"),
    Pair("ကိုက်ခဲ/ဖျားပါက", "ကိုက်ခဲ/ဖျားပါက"),
    Pair("CST", "သောက်လက်စသောက်ဆေးများ ပုံမှန်အတိုင်းဆက်သောက်ရန်")
  )

  val topicalInstructionPresetPairs = listOf(
    Pair("ဖြစ်သောနေရာလိမ်း", "ရောဂါဖြစ်သောနေရာတွင် ပါးပါးလိမ်းရန်"),
    Pair("ပြင်ပလိမ်းသာ", "ပြင်ပလိမ်းရန်သာ (External use only)"),
    Pair("မျက်စိခတ်", "မျက်စိထဲ ခတ်ရန် (Eye drops)"),
    Pair("နားခတ်", "နားထဲ ခတ်ရန် (Ear drops)"),
    Pair("နှာခေါင်းဖျန်း", "နှာခေါင်းဖျန်းရန် (Nasal spray)"),
    Pair("CST", "သောက်လက်စသောက်ဆေးများ ပုံမှန်အတိုင်းဆက်သောက်ရန်"),
    Pair("STOP", "ဆေးရပ်နားရန် (STOP / Off)")
  )

  val commonExternalPresets = listOf(
    "CST (သောက်လက်စသောက်ဆေးများ ပုံမှန်အတိုင်းဆက်သောက်ရန်)",
    "STOP (သောက်လက်စသောက်ဆေးများ ရပ်နားရန်)",
    "Tab. Telmisartan 40mg",
    "Tab. Rosuvastatin 10mg",
    "Inj. Ceftriaxone 1g",
    "Tab. Metformin 500mg",
    "Syr. Ambroxol",
    "Eye Drops Ciprofloxacin",
    "Inhaler Salbutamol",
    "Cap. Omeprazole 20mg"
  )

  Dialog(onDismissRequest = onDismiss) {
    Card(
      modifier = Modifier
        .fillMaxWidth()
        .widthIn(max = 560.dp)
        .padding(vertical = 10.dp),
      shape = RoundedCornerShape(10.dp),
      colors = CardDefaults.cardColors(containerColor = PureWhite)
    ) {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .padding(14.dp)
          .verticalScroll(rememberScrollState())
      ) {
        // Modal Header
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically
        ) {
          Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.Medication, contentDescription = null, tint = MedicalGreen, modifier = Modifier.size(20.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Column {
              Text("ဆေးညွှန်း ထည့်သွင်းခြင်း (Add Medication)", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = DarkGrayText)
              Text("In-Clinic Stock & Non-Store External Rx", fontSize = 9.5.sp, color = SlateMuted)
            }
          }
          IconButton(onClick = onDismiss, modifier = Modifier.size(26.dp)) {
            Icon(Icons.Default.Close, contentDescription = "Close", tint = SlateMuted)
          }
        }

        Spacer(modifier = Modifier.height(8.dp))

        // Tabs
        TabRow(
          selectedTabIndex = activeTab,
          containerColor = Color(0xFFF8FAFC),
          contentColor = MedicalGreen
        ) {
          Tab(
            selected = activeTab == 0,
            onClick = { activeTab = 0 },
            text = { Text("၁။ ဆေးခန်းစတိုး (FEFO Stock)", fontSize = 11.sp, fontWeight = FontWeight.SemiBold) }
          )
          Tab(
            selected = activeTab == 1,
            onClick = { activeTab = 1 },
            text = { Text("၂။ စတိုးပြင်ပဆေး (External Rx)", fontSize = 11.sp, fontWeight = FontWeight.SemiBold) }
          )
        }

        Spacer(modifier = Modifier.height(10.dp))

        if (activeTab == 0) {
          // TAB 0: IN-CLINIC STOCK MEDICINES
          ClinicOutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            placeholder = { Text("Search brand name or generic in store...", fontSize = 11.sp) },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(16.dp)) },
            trailingIcon = {
              if (searchQuery.isNotBlank()) {
                IconButton(onClick = { searchQuery = "" }) {
                  Icon(Icons.Default.Clear, contentDescription = "Clear", modifier = Modifier.size(14.dp))
                }
              }
            },
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(6.dp),
            singleLine = true,
            colors = clinicSearchBarColors(),
            textStyle = LocalTextStyle.current.copy(fontSize = 12.sp, color = DarkGrayText)
          )

          Spacer(modifier = Modifier.height(6.dp))

          // Stock Medicine Cards List
          if (filteredMedicines.isEmpty()) {
            Surface(
              color = Color(0xFFFEF3C7),
              shape = RoundedCornerShape(6.dp),
              modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)
            ) {
              Column(modifier = Modifier.padding(10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                  "\"$searchQuery\" သည် ဆေးခန်းစတိုးတွင် မရှိပါ",
                  fontSize = 11.sp,
                  fontWeight = FontWeight.Bold,
                  color = Color(0xFF92400E)
                )
                Spacer(modifier = Modifier.height(4.dp))
                Button(
                  onClick = {
                    extDrugName = searchQuery
                    activeTab = 1
                  },
                  colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFD97706)),
                  modifier = Modifier.height(32.dp),
                  shape = RoundedCornerShape(4.dp)
                ) {
                  Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(14.dp))
                  Spacer(modifier = Modifier.width(4.dp))
                  Text("စတိုးပြင်ပဆေးအဖြစ် ရေးပေးမည် (External Rx)", fontSize = 10.sp, fontWeight = FontWeight.Bold)
                }
              }
            }
          } else {
            Column(
              modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 160.dp)
                .verticalScroll(rememberScrollState()),
              verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
              val selMedId = selectedMedicine?.id
              filteredMedicines.forEach { med ->
                val isSelected = selMedId != null && selMedId == med.id
                val isAllergyConflict = patient.allergies.any {
                  med.name.contains(it, ignoreCase = true) || med.genericName.contains(it, ignoreCase = true)
                }
                val earliestBatch = med.sortedBatches.firstOrNull()

                Card(
                  modifier = Modifier
                    .fillMaxWidth()
                    .clickable {
                      selectedMedicine = med
                      dosage = med.standardDosage
                      val isInj = med.effectiveMedicineType.equals("Injection", ignoreCase = true) ||
                                  med.dosageForm.contains("Inj", ignoreCase = true) ||
                                  med.name.startsWith("Inj", ignoreCase = true) ||
                                  med.name.contains("IV", ignoreCase = true) ||
                                  med.name.contains("IM", ignoreCase = true)
                      val isTopical = isTopicalMedicine(med)
                      val isLiquid = isLiquidOrNonUnit(med)
                      if (isInj) {
                        frequency = "Stat"
                        durationNum = 1
                        durationUnit = "Days"
                        duration = "1 Day"
                        quantityText = "1"
                      } else if (isTopical) {
                        val lower = "${med.name} ${med.dosageForm}".lowercase()
                        dosePerTime = when {
                          lower.contains("drop") -> "1-2 Drops"
                          lower.contains("inhaler") || lower.contains("puff") || lower.contains("spray") -> "1-2 Puffs"
                          lower.contains("gargle") || lower.contains("mouth") -> "Gargle"
                          else -> "ပါးပါးလိမ်း"
                        }
                        frequency = "BD (မနက်/ည)"
                        durationNum = 7
                        durationUnit = "Days"
                        duration = "7 Days"
                        quantityText = "1"
                        instructions = when {
                          lower.contains("eye") -> "မျက်စိထဲ ခတ်ရန် (Eye drops)"
                          lower.contains("ear") -> "နားထဲ ခတ်ရန် (Ear drops)"
                          lower.contains("nasal") || lower.contains("spray") -> "နှာခေါင်းဖျန်းရန် (Nasal spray)"
                          lower.contains("inhaler") -> "အသက်ရှူလမ်းကြောင်း ရှူရန်"
                          else -> "ရောဂါဖြစ်သောနေရာတွင် ပါးပါးလိမ်းရန်"
                        }
                      } else if (isLiquid) {
                        dosePerTime = "5 ml"
                        frequency = "5 ml (1-1-1)"
                        quantityText = "1"
                      } else {
                        dosePerTime = "1"
                        frequency = "1-0-1"
                        quantityText = calculateAutoQty(frequency, durationNum, durationUnit, isLiquid = false).toString()
                      }
                    },
                  shape = RoundedCornerShape(6.dp),
                  colors = CardDefaults.cardColors(
                    containerColor = if (isSelected) SoftGreenContainer else if (isAllergyConflict) StatusCriticalContainer.copy(alpha = 0.5f) else BackgroundSurface
                  ),
                  border = if (isSelected) BorderStroke(1.dp, MedicalGreen) else null
                ) {
                  Row(
                    modifier = Modifier
                      .fillMaxWidth()
                      .padding(8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                  ) {
                    Column(modifier = Modifier.weight(1f)) {
                      Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(med.name, fontWeight = FontWeight.Bold, fontSize = 11.sp, color = DarkGrayText)
                        if (isAllergyConflict) {
                          Spacer(modifier = Modifier.width(4.dp))
                          Text("⚠️ ALLERGY", fontSize = 8.sp, color = StatusCritical, fontWeight = FontWeight.Bold)
                        }
                      }
                      Text("${med.genericName} • ${med.dosageForm} • ${med.standardDosage}", fontSize = 9.sp, color = SlateMuted)
                    }
                    Column(horizontalAlignment = Alignment.End) {
                      Text(
                        "${currencyFmt.format(med.calculatedSellingPrice.toInt())} Ks",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = SkyBluePrimary
                      )
                      Text(
                        if (med.totalStock <= 0) "Stock: 0 (ပြတ်လပ်)" else "Stock: ${med.totalStock}",
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Medium,
                        color = if (med.totalStock <= 0) StatusCritical else if (med.totalStock < med.minStockThreshold) Color(0xFFD97706) else MedicalGreenDark
                      )
                      Text("Exp: ${earliestBatch?.expiryDate ?: "N/A"}", fontSize = 8.sp, color = SlateLight)
                    }
                  }
                }
              }
            }
          }

          Spacer(modifier = Modifier.height(8.dp))

          if (selectedMedicine == null && filteredMedicines.isNotEmpty()) {
            Surface(
              color = Color(0xFFF0F9FF),
              shape = RoundedCornerShape(6.dp),
              border = BorderStroke(1.dp, Color(0xFFBAE6FD)),
              modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp)
            ) {
              Text(
                "ℹ️ အထက်ပါ Store စာရင်းမှ ထည့်လိုသည့် ဆေးကို နှိပ်၍ ရွေးချယ်ပါ (Tap a medicine above)",
                fontSize = 10.sp,
                color = Color(0xFF0369A1),
                fontWeight = FontWeight.Medium,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
              )
            }
          }

          selectedMedicine?.let { med ->
            val isAllergyConflict = patient.allergies.any {
              med.name.contains(it, ignoreCase = true) || med.genericName.contains(it, ignoreCase = true)
            }
            if (isAllergyConflict) {
              Box(
                modifier = Modifier
                  .fillMaxWidth()
                  .clip(RoundedCornerShape(6.dp))
                  .background(StatusCriticalContainer)
                  .border(1.dp, StatusCritical.copy(alpha = 0.5f), RoundedCornerShape(6.dp))
                  .padding(8.dp)
              ) {
                Text(
                  "⚠️ ALLERGY WARNING: Patient is allergic to: ${patient.allergies.joinToString(", ")}",
                  color = StatusCritical,
                  fontSize = 11.sp,
                  fontWeight = FontWeight.Bold,
                  softWrap = true
                )
              }
              Spacer(modifier = Modifier.height(8.dp))
            }

            if (med.totalStock <= 0) {
              Box(
                modifier = Modifier
                  .fillMaxWidth()
                  .clip(RoundedCornerShape(6.dp))
                  .background(Color(0xFFFEF2F2))
                  .border(1.dp, StatusCritical.copy(alpha = 0.5f), RoundedCornerShape(6.dp))
                  .padding(8.dp)
              ) {
                Text(
                  "⚠️ စတော့ပြတ်လပ်နေပါသည် (Out of Stock): လက်ရှိ ဆေးခန်းတွင် ဤဆေးဝါးလက်ကျန် (၀) ဖြစ်နေပါသည်။ အပြင်ဆေးဆိုင်မှ ဝယ်ယူရန် ဆေးညွှန်းထုတ်ပေးလိုပါက အပေါ်ရှိ 'Non-Store External Rx' tab ကို အသုံးပြုပါ သို့မဟုတ် စတော့အသစ် ထည့်သွင်းပါ။",
                  color = StatusCritical,
                  fontSize = 10.sp,
                  fontWeight = FontWeight.Bold,
                  softWrap = true
                )
              }
              Spacer(modifier = Modifier.height(8.dp))
            }

            // Price & Total Estimation Banner
            Surface(
              shape = RoundedCornerShape(6.dp),
              color = Color(0xFFF0FDF4),
              border = BorderStroke(0.8.dp, MedicalGreen.copy(alpha = 0.5f)),
              modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp)
            ) {
              Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
              ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                  Icon(Icons.Default.Sell, contentDescription = null, tint = MedicalGreenDark, modifier = Modifier.size(13.dp))
                  Spacer(modifier = Modifier.width(4.dp))
                  Text(
                    "ဈေးနှုန်း: ${currencyFmt.format(med.calculatedSellingPrice.toInt())} Ks / unit",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = MedicalGreenDark
                  )
                }
                val curQty = quantityText.toIntOrNull() ?: 1
                Text(
                  "ကျသင့်ငွေ: ${currencyFmt.format((med.calculatedSellingPrice * curQty).toInt())} Ks",
                  fontSize = 11.sp,
                  fontWeight = FontWeight.Bold,
                  color = SkyBluePrimary
                )
              }
            }

            val isTopical = isTopicalMedicine(med)
            val isLiquid = isLiquidOrNonUnit(med)
            val currentDosePresets = when {
              isTopical -> topicalDosePresets
              isLiquid -> liquidDosePresets
              else -> tabletDosePresets
            }

            // Dose per time
            Column(modifier = Modifier.fillMaxWidth()) {
              Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                  if (isTopical) "အသုံးပြုပုံ (Topical):" else "တစ်ကြိမ်သောက် (Dose):",
                  fontSize = 10.sp,
                  fontWeight = FontWeight.Bold,
                  color = DarkGrayText
                )
                Spacer(modifier = Modifier.width(6.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                  currentDosePresets.forEach { (dVal, dLabel) ->
                    val isSel = !isCustomDose && dosePerTime == dVal
                    FilterChip(
                      selected = isSel,
                      onClick = {
                        isCustomDose = false
                        dosePerTime = dVal
                        isCustomFreq = false
                        val base = when {
                          frequency.contains("-0-") && frequency.endsWith("-0") -> "1-0-0"
                          frequency.startsWith("0-0-") -> "0-0-1"
                          frequency.split("-").size == 4 -> "1-1-1-1"
                          frequency.split("-").size == 3 && !frequency.contains("0") -> "1-1-1"
                          else -> "1-0-1"
                        }
                        frequency = applyDoseToFreq(dVal, base)
                        quantityText = calculateAutoQty(frequency, durationNum, durationUnit, isLiquid = isLiquid).toString()
                      },
                      label = { Text(dLabel, fontSize = 9.sp, fontWeight = if (isSel) FontWeight.Bold else FontWeight.Normal) },
                      shape = RoundedCornerShape(4.dp),
                      modifier = Modifier.height(24.dp),
                      colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = if (dVal == "½") Color(0xFFFEF3C7) else SoftGreenContainer,
                        selectedLabelColor = if (dVal == "½") Color(0xFFB45309) else MedicalGreenDark
                      )
                    )
                  }

                  // Custom Dose Chip
                  FilterChip(
                    selected = isCustomDose,
                    onClick = {
                      isCustomDose = !isCustomDose
                      if (isCustomDose && customDoseText.isNotBlank()) {
                        isTaperingMode = false
                        dosePerTime = customDoseText
                        val base = extractBasePattern(frequency)
                        frequency = applyDoseToFreq(customDoseText, base)
                        quantityText = calculateAutoQty(frequency, durationNum, durationUnit, isLiquid = isLiquid).toString()
                      }
                    },
                    label = { Text("+ စိတ်ကြိုက် (Custom)", fontSize = 9.sp, fontWeight = if (isCustomDose) FontWeight.Bold else FontWeight.Normal) },
                    shape = RoundedCornerShape(4.dp),
                    modifier = Modifier.height(24.dp)
                  )
                }
              }

              if (isCustomDose) {
                Spacer(modifier = Modifier.height(4.dp))
                ClinicOutlinedTextField(
                  value = customDoseText,
                  onValueChange = {
                    customDoseText = it
                    dosePerTime = it
                    if (it.isNotBlank()) {
                      isTaperingMode = false
                      val base = extractBasePattern(frequency)
                      frequency = applyDoseToFreq(it, base)
                      quantityText = calculateAutoQty(frequency, durationNum, durationUnit, isLiquid = isLiquid).toString()
                    }
                  },
                  label = { Text("စိတ်ကြိုက် Dose ရိုက်ထည့်ပါ (e.g. 1/4 tab, 1½ tab, 7.5 ml, 1 drop, 1 puff)", fontSize = 9.5.sp) },
                  singleLine = true,
                  modifier = Modifier.fillMaxWidth(),
                  shape = RoundedCornerShape(6.dp),
                  colors = clinicTextFieldColors(),
                  textStyle = LocalTextStyle.current.copy(fontSize = 11.sp, color = DarkGrayText)
                )
              }
            }

            Spacer(modifier = Modifier.height(6.dp))

            Text(
              if (isTopical) "Frequency (လိမ်း/ခတ်/ရှူ အကြိမ်ရေ):" else "Frequency (ကြိမ်ရေ):",
              fontSize = 10.5.sp,
              fontWeight = FontWeight.Bold,
              color = DarkGrayText
            )
            Spacer(modifier = Modifier.height(4.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
              if (isTopical) {
                topicalFreqPresets.forEach { tFreq ->
                  val isSel = !isCustomFreq && frequency == tFreq
                  FilterChip(
                    selected = isSel,
                    onClick = {
                      isCustomFreq = false
                      frequency = tFreq
                      quantityText = "1"
                    },
                    label = { Text(tFreq, fontSize = 9.5.sp, fontWeight = if (isSel) FontWeight.Bold else FontWeight.Normal) },
                    shape = RoundedCornerShape(4.dp),
                    modifier = Modifier.height(26.dp)
                  )
                }
              } else {
                baseFreqPatterns.forEach { basePattern ->
                  val calculatedFreq = if (basePattern == "လိုအပ်ပါက") "လိုအပ်ပါက" else applyDoseToFreq(dosePerTime, basePattern)
                  val isSel = !isCustomFreq && frequency == calculatedFreq
                  FilterChip(
                    selected = isSel,
                    onClick = {
                      isCustomFreq = false
                      frequency = calculatedFreq
                      quantityText = calculateAutoQty(frequency, durationNum, durationUnit, isLiquid = isLiquid).toString()
                    },
                    label = { Text(calculatedFreq, fontSize = 9.5.sp, fontWeight = if (isSel) FontWeight.Bold else FontWeight.Normal) },
                    shape = RoundedCornerShape(4.dp),
                    modifier = Modifier.height(26.dp)
                  )
                }
              }

              // Custom Frequency Chip
              FilterChip(
                selected = isCustomFreq && !isTaperingMode,
                onClick = {
                  isTaperingMode = false
                  isCustomFreq = !isCustomFreq
                  if (isCustomFreq && customFrequencyText.isNotBlank()) {
                    frequency = customFrequencyText
                    quantityText = calculateAutoQty(customFrequencyText, durationNum, durationUnit, isLiquid = isLiquid).toString()
                  }
                },
                label = { Text("+ စိတ်ကြိုက် (Custom)", fontSize = 9.sp, fontWeight = if (isCustomFreq && !isTaperingMode) FontWeight.Bold else FontWeight.Normal) },
                shape = RoundedCornerShape(4.dp),
                modifier = Modifier.height(26.dp)
              )

              if (!isTopical && !isLiquid) {
                FilterChip(
                  selected = isTaperingMode,
                  onClick = {
                    isTaperingMode = !isTaperingMode
                    if (isTaperingMode) {
                      isCustomFreq = false
                      val (tFreq, tDur, tQty) = computeTaperSummary(taperSteps)
                      frequency = tFreq
                      duration = tDur
                      quantityText = tQty.toString()
                    } else {
                      val base = extractBasePattern(frequency)
                      frequency = applyDoseToFreq(dosePerTime, base)
                      duration = "$durationNum $durationUnit"
                      quantityText = calculateAutoQty(frequency, durationNum, durationUnit, isLiquid = isLiquid).toString()
                    }
                  },
                  label = { Text("↘ Tapering (ဆေးလျှော့သောက်)", fontSize = 9.sp, fontWeight = FontWeight.Bold) },
                  shape = RoundedCornerShape(4.dp),
                  modifier = Modifier.height(26.dp),
                  colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = Color(0xFFEDE9FE),
                    selectedLabelColor = Color(0xFF6D28D9)
                  )
                )
              }
            }

            if (isCustomFreq && !isTaperingMode) {
              Spacer(modifier = Modifier.height(4.dp))
              ClinicOutlinedTextField(
                value = customFrequencyText,
                onValueChange = {
                  customFrequencyText = it
                  frequency = it
                  if (it.isNotBlank()) {
                    quantityText = calculateAutoQty(it, durationNum, durationUnit, isLiquid = isLiquid).toString()
                  }
                },
                label = { Text("စိတ်ကြိုက် ကြိမ်နှုန်းရိုက်ထည့်ပါ (e.g. 4-4-4, 1/2 tab bd, 2 tabs stat)", fontSize = 9.5.sp) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(6.dp),
                colors = clinicTextFieldColors(),
                textStyle = LocalTextStyle.current.copy(fontSize = 11.sp, color = DarkGrayText)
              )
            }

            if (isTaperingMode && !isTopical && !isLiquid) {
              Spacer(modifier = Modifier.height(6.dp))
              Surface(
                shape = RoundedCornerShape(8.dp),
                color = Color(0xFFF5F3FF),
                border = BorderStroke(1.dp, Color(0xFFDDD6FE)),
                modifier = Modifier.fillMaxWidth()
              ) {
                Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                  Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                  ) {
                    Text(
                      "Tapering Schedule (အဆင့်လိုက် ဆေးလျှော့သောက်စနစ်)",
                      fontSize = 10.sp,
                      fontWeight = FontWeight.Bold,
                      color = Color(0xFF6D28D9)
                    )
                    Text(
                      "Total: $quantityText tabs • $duration",
                      fontSize = 9.5.sp,
                      fontWeight = FontWeight.Bold,
                      color = MedicalGreenDark
                    )
                  }
                  FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    listOf(
                      "2-2-2 (3d) → 1-1-1 (3d)" to listOf("2-2-2" to 3, "1-1-1" to 3),
                      "2-2-2 → 1-1-1 → 1-0-0 (3d each)" to listOf("2-2-2" to 3, "1-1-1" to 3, "1-0-0" to 3),
                      "2-2-2 → 1-1-1 → ½-½-½ (3d each)" to listOf("2-2-2" to 3, "1-1-1" to 3, "½-½-½" to 3)
                    ).forEach { (presetLabel, presetSteps) ->
                      Surface(
                        shape = RoundedCornerShape(4.dp),
                        color = PureWhite,
                        border = BorderStroke(0.6.dp, Color(0xFFC4B5FD)),
                        modifier = Modifier.clickable {
                          taperSteps.clear()
                          taperSteps.addAll(presetSteps)
                          val (tFreq, tDur, tQty) = computeTaperSummary(taperSteps)
                          frequency = tFreq; duration = tDur; quantityText = tQty.toString()
                        }
                      ) {
                        Text(presetLabel, fontSize = 8.5.sp, color = Color(0xFF5B21B6), modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp))
                      }
                    }
                  }
                  taperSteps.forEachIndexed { sIdx, (pat, dCount) ->
                    Row(
                      modifier = Modifier.fillMaxWidth(),
                      verticalAlignment = Alignment.CenterVertically,
                      horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                      Text("Step ${sIdx + 1}:", fontSize = 9.5.sp, fontWeight = FontWeight.Bold, color = SlateDark)
                      ClinicOutlinedTextField(
                        value = pat,
                        onValueChange = { newPat ->
                          taperSteps[sIdx] = newPat to dCount
                          val (tFreq, tDur, tQty) = computeTaperSummary(taperSteps)
                          frequency = tFreq; duration = tDur; quantityText = tQty.toString()
                        },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(5.dp),
                        textStyle = LocalTextStyle.current.copy(fontSize = 10.5.sp, color = DarkGrayText)
                      )
                      Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                        Surface(
                          shape = RoundedCornerShape(4.dp),
                          color = PureWhite,
                          border = BorderStroke(0.6.dp, BorderGray),
                          modifier = Modifier.clickable {
                            if (dCount > 1) {
                              taperSteps[sIdx] = pat to (dCount - 1)
                              val (tFreq, tDur, tQty) = computeTaperSummary(taperSteps)
                              frequency = tFreq; duration = tDur; quantityText = tQty.toString()
                            }
                          }
                        ) { Text("-", fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)) }
                        Text("${dCount}d", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = DarkGrayText)
                        Surface(
                          shape = RoundedCornerShape(4.dp),
                          color = PureWhite,
                          border = BorderStroke(0.6.dp, BorderGray),
                          modifier = Modifier.clickable {
                            taperSteps[sIdx] = pat to (dCount + 1)
                            val (tFreq, tDur, tQty) = computeTaperSummary(taperSteps)
                            frequency = tFreq; duration = tDur; quantityText = tQty.toString()
                          }
                        ) { Text("+", fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)) }
                      }
                      val stepQty = calculateAutoQty(pat, dCount, "Days", isLiquid = false)
                      Text("=${stepQty}", fontSize = 9.5.sp, fontWeight = FontWeight.Bold, color = SkyBluePrimary)
                      if (taperSteps.size > 1) {
                        IconButton(
                          onClick = {
                            taperSteps.removeAt(sIdx)
                            val (tFreq, tDur, tQty) = computeTaperSummary(taperSteps)
                            frequency = tFreq; duration = tDur; quantityText = tQty.toString()
                          },
                          modifier = Modifier.size(20.dp)
                        ) {
                          Icon(Icons.Default.Close, contentDescription = "Remove step", tint = StatusCritical, modifier = Modifier.size(13.dp))
                        }
                      }
                    }
                  }
                  Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text(frequency, fontSize = 9.sp, fontWeight = FontWeight.SemiBold, color = Color(0xFF5B21B6), modifier = Modifier.weight(1f))
                    TextButton(
                      onClick = {
                        val lastPat = taperSteps.lastOrNull()?.first ?: "1-1-1"
                        val nextPat = when {
                          lastPat.contains("2-2-2") -> "1-1-1"
                          lastPat.contains("1-1-1") -> "½-½-½"
                          else -> "1-0-0"
                        }
                        taperSteps.add(nextPat to 3)
                        val (tFreq, tDur, tQty) = computeTaperSummary(taperSteps)
                        frequency = tFreq; duration = tDur; quantityText = tQty.toString()
                      },
                      contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp),
                      modifier = Modifier.height(24.dp)
                    ) {
                      Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(12.dp), tint = Color(0xFF6D28D9))
                      Spacer(modifier = Modifier.width(2.dp))
                      Text("Add Next Step", fontSize = 9.5.sp, fontWeight = FontWeight.Bold, color = Color(0xFF6D28D9))
                    }
                  }
                }
              }
            }

            Spacer(modifier = Modifier.height(6.dp))

            val activeInstPairs = if (isTopical) topicalInstructionPresetPairs else instructionPresetPairs
            Text(
              if (isTopical) "Topical Direction (လိမ်း/အသုံးပြုရန်):" else "Meal Direction (သောက်သုံးရန်):",
              fontSize = 10.5.sp,
              fontWeight = FontWeight.Bold,
              color = DarkGrayText
            )
            Spacer(modifier = Modifier.height(4.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
              activeInstPairs.forEach { (chipLabel, instText) ->
                val isSelected = if (chipLabel == "CST") {
                  instructions.contains("သောက်လက်စသောက်ဆေးများ") || instructions.contains("CST", ignoreCase = true)
                } else {
                  instructions.contains(instText)
                }
                FilterChip(
                  selected = isSelected,
                  onClick = {
                    instructions = if (isSelected) {
                      instructions.replace(instText, "").replace("•", "").trim().trim(',', ' ')
                    } else {
                      if (instructions.isBlank()) instText else "$instructions • $instText"
                    }
                  },
                  label = {
                    Text(
                      if (chipLabel == "CST") "CST (ဆက်သောက်ရန်)" else chipLabel,
                      fontSize = 9.5.sp,
                      fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                    )
                  },
                  shape = RoundedCornerShape(4.dp),
                  modifier = Modifier.height(26.dp),
                  colors = if (chipLabel == "CST") FilterChipDefaults.filterChipColors(
                    selectedContainerColor = Color(0xFFDBEAFE),
                    selectedLabelColor = Color(0xFF1E40AF),
                    containerColor = Color(0xFFEFF6FF),
                    labelColor = Color(0xFF2563EB)
                  ) else FilterChipDefaults.filterChipColors()
                )
              }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Duration Quick Picker Section (Chips for Numbers & Units)
            Text("သောက်သုံးမည့်ကာလ (Duration):", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = DarkGrayText)
            Spacer(modifier = Modifier.height(4.dp))
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
              // Quick Number Chips
              durationQuickNums.forEach { n ->
                val isSel = durationNum == n && durationUnit != "ပုံမှန်သောက်ရန်"
                Surface(
                  modifier = Modifier
                    .padding(end = 4.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .clickable {
                      durationNum = n
                      duration = "$n $durationUnit"
                      quantityText = calculateAutoQty(frequency, n, durationUnit, isLiquid = isLiquid).toString()
                    },
                  color = if (isSel) MedicalGreen else BackgroundSurface,
                  shape = RoundedCornerShape(4.dp),
                  border = BorderStroke(0.6.dp, if (isSel) MedicalGreenDark else BorderGrey)
                ) {
                  Text(
                    "$n",
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (isSel) PureWhite else DarkGrayText,
                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                  )
                }
              }

              Spacer(modifier = Modifier.width(4.dp))

              // Increment/Decrement controls
              Surface(
                modifier = Modifier
                  .clip(RoundedCornerShape(4.dp))
                  .clickable {
                    if (durationNum > 1) {
                      durationNum -= 1
                      duration = "$durationNum $durationUnit"
                      quantityText = calculateAutoQty(frequency, durationNum, durationUnit, isLiquid = isLiquid).toString()
                    }
                  },
                color = BackgroundSurface,
                shape = RoundedCornerShape(4.dp),
                border = BorderStroke(0.6.dp, BorderGrey)
              ) {
                Text("-", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = DarkGrayText, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
              }

              Spacer(modifier = Modifier.width(3.dp))

              Surface(
                modifier = Modifier
                  .clip(RoundedCornerShape(4.dp))
                  .clickable {
                    durationNum += 1
                    duration = "$durationNum $durationUnit"
                    quantityText = calculateAutoQty(frequency, durationNum, durationUnit, isLiquid = isLiquid).toString()
                  },
                color = BackgroundSurface,
                shape = RoundedCornerShape(4.dp),
                border = BorderStroke(0.6.dp, BorderGrey)
              ) {
                Text("+", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = DarkGrayText, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
              }
            }

            Spacer(modifier = Modifier.height(4.dp))

            // Duration Units
            FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
              durationUnits.forEach { (uKey, uLabel) ->
                val isSel = durationUnit == uKey
                FilterChip(
                  selected = isSel,
                  onClick = {
                    durationUnit = uKey
                    duration = if (uKey == "ပုံမှန်သောက်ရန်") "ပုံမှန်သောက်ရန်" else "$durationNum $uKey"
                    quantityText = calculateAutoQty(frequency, durationNum, uKey, isLiquid = isLiquid).toString()
                  },
                  label = { Text(uLabel, fontSize = 9.sp, fontWeight = if (isSel) FontWeight.Bold else FontWeight.Normal) },
                  shape = RoundedCornerShape(4.dp),
                  modifier = Modifier.height(24.dp)
                )
              }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Quantity Quick Picker Section (Chips for Qty)
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
              Text(
                if (isTopical) "ထုတ်ပေးမည့် ဘူး/ဗူးအရေအတွက် (Qty):" else "ထုတ်ပေးမည့် အရေအတွက် (Qty):",
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                color = DarkGrayText
              )
              Spacer(modifier = Modifier.width(6.dp))
              val activeQtyNums = if (isTopical || isLiquid) topicalQuantityQuickNums else quantityQuickNums
              activeQtyNums.forEach { q ->
                val isSel = quantityText == q.toString()
                Surface(
                  modifier = Modifier
                    .padding(end = 4.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .clickable { quantityText = q.toString() },
                  color = if (isSel) Color(0xFF1565C0) else BackgroundSurface,
                  shape = RoundedCornerShape(4.dp),
                  border = BorderStroke(0.6.dp, if (isSel) Color(0xFF0D47A1) else BorderGrey)
                ) {
                  Text(
                    "$q",
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (isSel) PureWhite else DarkGrayText,
                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                  )
                }
              }

              // Qty +/- buttons
              Surface(
                modifier = Modifier
                  .clip(RoundedCornerShape(4.dp))
                  .clickable {
                    val cur = quantityText.toIntOrNull() ?: 10
                    if (cur > 1) quantityText = (cur - 1).toString()
                  },
                color = BackgroundSurface,
                shape = RoundedCornerShape(4.dp),
                border = BorderStroke(0.6.dp, BorderGrey)
              ) {
                Text("-", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = DarkGrayText, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
              }

              Spacer(modifier = Modifier.width(3.dp))

              Surface(
                modifier = Modifier
                  .clip(RoundedCornerShape(4.dp))
                  .clickable {
                    val cur = quantityText.toIntOrNull() ?: 10
                    quantityText = (cur + 1).toString()
                  },
                color = BackgroundSurface,
                shape = RoundedCornerShape(4.dp),
                border = BorderStroke(0.6.dp, BorderGrey)
              ) {
                Text("+", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = DarkGrayText, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
              }
            }

            Spacer(modifier = Modifier.height(8.dp))

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
              ClinicOutlinedTextField(
                value = dosage,
                onValueChange = { dosage = it },
                label = { Text("Strength / Dose", fontSize = 10.sp) },
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(6.dp),
                singleLine = true,
                colors = clinicTextFieldColors(),
                textStyle = LocalTextStyle.current.copy(fontSize = 11.sp, color = DarkGrayText)
              )
              ClinicOutlinedTextField(
                value = duration,
                onValueChange = { newDur ->
                  duration = newDur
                  if (!isTaperingMode && newDur.isNotBlank()) {
                    val (parsedNum, parsedUnit) = parseDurationString(newDur, durationNum, durationUnit)
                    durationNum = parsedNum
                    durationUnit = parsedUnit
                    quantityText = calculateAutoQty(frequency, parsedNum, parsedUnit, isLiquid = isLiquid).toString()
                  }
                },
                label = { Text("Duration (ရက်)", fontSize = 10.sp) },
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(6.dp),
                singleLine = true,
                colors = clinicTextFieldColors(),
                textStyle = LocalTextStyle.current.copy(fontSize = 11.sp, color = DarkGrayText)
              )
              ClinicOutlinedTextField(
                value = quantityText,
                onValueChange = { quantityText = it },
                label = { Text("Total Qty (လုံးရေ)", fontSize = 10.sp) },
                modifier = Modifier.weight(0.9f),
                shape = RoundedCornerShape(6.dp),
                singleLine = true,
                colors = clinicTextFieldColors(),
                textStyle = LocalTextStyle.current.copy(fontSize = 11.sp, color = DarkGrayText)
              )
            }

            Spacer(modifier = Modifier.height(6.dp))

            ClinicOutlinedTextField(
              value = instructions,
              onValueChange = { instructions = it },
              label = { Text("Clinical Instructions (e.g. စားပြီး)", fontSize = 10.sp) },
              modifier = Modifier.fillMaxWidth(),
              shape = RoundedCornerShape(6.dp),
              singleLine = true,
              colors = clinicTextFieldColors(),
              textStyle = LocalTextStyle.current.copy(fontSize = 11.sp, color = DarkGrayText)
            )
          }

          Spacer(modifier = Modifier.height(12.dp))

          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
          ) {
            OutlinedButton(
              onClick = onDismiss,
              modifier = Modifier
                .weight(1f)
                .height(36.dp),
              shape = RoundedCornerShape(6.dp)
            ) {
              Text("Cancel", fontSize = 11.sp, maxLines = 1)
            }
            Button(
              onClick = {
                selectedMedicine?.let { med ->
                  val isStop = instructions.contains("STOP", ignoreCase = true) || instructions.contains("ဆေးရပ်")
                  val isCst = !isStop && (instructions.contains("သောက်လက်စ") || instructions.contains("CST", ignoreCase = true))
                  val qty = if (isCst || isStop) 0 else (quantityText.toIntOrNull() ?: 10)
                  
                  // Check stock out
                  if (!isCst && !isStop && med.isOutOfStock) {
                    showOutOfStockDialog = true
                    return@Button
                  }
                  
                  // Check stock insufficient
                  if (!isCst && !isStop && qty > med.totalStock) {
                    showQuantityExceedsStockWarning = "$qty"
                    return@Button
                  }

                  val finalUnitPrice = if (isCst || isStop) 0.0 else med.calculatedSellingPrice
                  onDrugAdded(
                    PrescribedDrug(
                      medicineId = when {
                        isStop -> "STOP-${med.id}"
                        isCst -> "CST-${med.id}"
                        else -> med.id
                      },
                      medicineName = med.name,
                      name = med.name,
                      genericName = med.genericName,
                      dosage = dosage,
                      frequency = if (isStop) "ဆေးရပ်ရန် (Discontinue)" else frequency,
                      duration = if (isStop) "STOP" else duration,
                      quantity = qty,
                      unitPrice = finalUnitPrice,
                      instructions = instructions,
                      isExternal = isCst || isStop,
                      isCst = isCst,
                      isStopped = isStop
                    )
                  )
                }
              },
              enabled = selectedMedicine != null,
              modifier = Modifier
                .weight(1.3f)
                .height(36.dp),
              colors = ButtonDefaults.buttonColors(containerColor = MedicalGreen),
              shape = RoundedCornerShape(6.dp)
            ) {
              Text(
                selectedMedicine?.let { "Add: ${it.name.take(18)}" } ?: "Select Medicine First",
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1
              )
            }
          }
        } else {
          // TAB 1: NON-STORE EXTERNAL RX
          Surface(
            color = Color(0xFFFEF3C7),
            shape = RoundedCornerShape(6.dp),
            border = BorderStroke(1.dp, Color(0xFFFDE68A)),
            modifier = Modifier.fillMaxWidth()
          ) {
            Row(modifier = Modifier.padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
              Icon(Icons.Default.Info, contentDescription = null, tint = Color(0xFFB45309), modifier = Modifier.size(16.dp))
              Spacer(modifier = Modifier.width(6.dp))
              Text(
                "ဤဆေးသည် ဆေးခန်းစတိုးတွင် မရှိသောကြောင့် လူနာအား ပြင်ပဆေးဆိုင်တွင် ဝယ်ယူရန် A4 ဆေးမှတ်တမ်းတွင် သီးသန့်ဖော်ပြပေးမည်ဖြစ်ပြီး ဆေးခန်းဘောက်ချာတွင် စတော့မနှုတ်/ငွေမကောက်ပါခင်ဗျာ။",
                fontSize = 9.5.sp,
                color = Color(0xFF78350F)
              )
            }
          }

          Spacer(modifier = Modifier.height(8.dp))

          Text("အသုံးများသော ပြင်ပဆေး အကြံပြုချက်များ (Quick Presets):", fontSize = 10.sp, fontWeight = FontWeight.SemiBold, color = SlateDark)
          Spacer(modifier = Modifier.height(4.dp))
          FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            commonExternalPresets.forEach { p ->
              val isCstPreset = p.startsWith("CST")
              val isStopPreset = p.startsWith("STOP")
              Surface(
                shape = RoundedCornerShape(4.dp),
                color = when {
                  isStopPreset -> Color(0xFFFEF2F2)
                  isCstPreset -> Color(0xFFEFF6FF)
                  else -> PureWhite
                },
                border = BorderStroke(
                  0.8.dp,
                  when {
                    isStopPreset -> Color(0xFFFCA5A5)
                    isCstPreset -> Color(0xFF93C5FD)
                    else -> BorderGray
                  }
                ),
                modifier = Modifier.clickable {
                  if (isStopPreset) {
                    extDrugName = "(သောက်လက်စသောက်ဆေးများ ရပ်နားရန်)"
                    extDosage = "-"
                    extFrequency = "ဆေးရပ်ရန် (STOP)"
                    extDuration = "STOP"
                    extInstructions = "ဆေးရပ်နားရန် (STOP / Off)"
                    extQuantityText = "0"
                  } else if (isCstPreset) {
                    extDrugName = "CST (Continue Same Treatment)"
                    extDosage = "-"
                    extFrequency = "ပုံမှန်အတိုင်း"
                    extDuration = "ပုံမှန်သောက်ရန်"
                    extInstructions = "သောက်လက်စသောက်ဆေးများ ပုံမှန်အတိုင်းဆက်သောက်ရန်"
                    extQuantityText = "1"
                  } else {
                    extDrugName = p
                    val pattern = Regex("\\b\\d+(\\.\\d+)?\\s*(mg|g|mcg|ml|iu|IU|%)\\b", RegexOption.IGNORE_CASE)
                    val match = pattern.find(p)?.value
                    if (match != null) extDosage = match
                  }
                }
              ) {
                Text(
                  when {
                    isStopPreset -> "⛔ $p"
                    isCstPreset -> "✓ $p"
                    else -> "+ $p"
                  },
                  fontSize = 8.5.sp,
                  fontWeight = if (isCstPreset || isStopPreset) FontWeight.Bold else FontWeight.Normal,
                  color = when {
                    isStopPreset -> Color(0xFFB91C1C)
                    isCstPreset -> Color(0xFF1D4ED8)
                    else -> SlateDark
                  },
                  modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                )
              }
            }
          }

          Spacer(modifier = Modifier.height(8.dp))

          ClinicOutlinedTextField(
            value = extDrugName,
            onValueChange = { extDrugName = it },
            label = { Text("ပြင်ပဆေး အမည်ရင်း (Drug Name & Brand) *", fontSize = 10.sp) },
            placeholder = { Text("e.g. Tab. Telmisartan, Inj. Ceftriaxone 1g, Syr. Augmentin", fontSize = 10.sp) },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            shape = RoundedCornerShape(6.dp),
            colors = clinicTextFieldColors(),
            textStyle = LocalTextStyle.current.copy(fontSize = 11.5.sp, color = DarkGrayText, fontWeight = FontWeight.Bold)
          )

          Spacer(modifier = Modifier.height(6.dp))

          // Dose per time for External Rx (Auto-detects Liquid / Topical, plus manual Topical toggle)
          var manualExtTopical by remember { mutableStateOf(false) }
          val isExtTopical = manualExtTopical || isTopicalMedicine(null, extDrugName)
          val isExtLiquid = !isExtTopical && isLiquidOrNonUnit(null, extDrugName)
          val activeExtDosePresets = when {
            isExtTopical -> topicalDosePresets
            isExtLiquid -> liquidDosePresets
            else -> tabletDosePresets
          }

          Column(modifier = Modifier.fillMaxWidth()) {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
              Text(
                when {
                  isExtTopical -> "အသုံးပြုပုံ (Topical):"
                  isExtLiquid -> "တစ်ကြိမ်သောက် (Liquid Dose):"
                  else -> "တစ်ကြိမ်သောက် (Dose):"
                },
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                color = DarkGrayText
              )
              FilterChip(
                selected = isExtTopical,
                onClick = {
                  manualExtTopical = !isExtTopical
                  if (!isExtTopical) {
                    extDosePerTime = "ပါးပါးလိမ်း"
                    extFrequency = "BD (မနက်/ည)"
                    extQuantityText = "1"
                    if (extInstructions.isBlank()) extInstructions = "ရောဂါဖြစ်သောနေရာတွင် ပါးပါးလိမ်းရန်"
                  }
                },
                label = { Text("Topical / လိမ်းဆေး Mode", fontSize = 8.5.sp, fontWeight = FontWeight.Bold) },
                shape = RoundedCornerShape(4.dp),
                modifier = Modifier.height(22.dp)
              )
            }
            Spacer(modifier = Modifier.height(4.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
              activeExtDosePresets.forEach { (dVal, dLabel) ->
                val isSel = !isExtCustomDose && extDosePerTime == dVal
                FilterChip(
                  selected = isSel,
                  onClick = {
                    isExtCustomDose = false
                    extDosePerTime = dVal
                    if (isExtTopical) {
                      if (!extFrequency.contains("(") || extFrequency.contains("-")) {
                        extFrequency = "BD (မနက်/ည)"
                      }
                      extQuantityText = "1"
                    } else {
                      isExtCustomFreq = false
                      val base = when {
                        extFrequency.contains("-0-") && extFrequency.endsWith("-0") -> "1-0-0"
                        extFrequency.startsWith("0-0-") -> "0-0-1"
                        extFrequency.split("-").size == 4 -> "1-1-1-1"
                        extFrequency.split("-").size == 3 && !extFrequency.contains("0") -> "1-1-1"
                        else -> "1-0-1"
                      }
                      extFrequency = applyDoseToFreq(dVal, base)
                      extQuantityText = calculateAutoQty(extFrequency, extDurationNum, extDurationUnit, isLiquid = isExtLiquid).toString()
                    }
                  },
                  label = { Text(dLabel, fontSize = 9.sp, fontWeight = if (isSel) FontWeight.Bold else FontWeight.Normal) },
                  shape = RoundedCornerShape(4.dp),
                  modifier = Modifier.height(24.dp),
                  colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = if (dVal == "½") Color(0xFFFEF3C7) else SoftGreenContainer,
                    selectedLabelColor = if (dVal == "½") Color(0xFFB45309) else MedicalGreenDark
                  )
                )
              }

              // Custom Dose Chip
              FilterChip(
                selected = isExtCustomDose,
                onClick = {
                  isExtCustomDose = !isExtCustomDose
                      if (isExtCustomDose && extCustomDoseText.isNotBlank()) {
                        isExtTaperingMode = false
                        extDosePerTime = extCustomDoseText
                        val base = extractBasePattern(extFrequency)
                        extFrequency = applyDoseToFreq(extCustomDoseText, base)
                        extQuantityText = calculateAutoQty(extFrequency, extDurationNum, extDurationUnit, isLiquid = isExtLiquid || isExtTopical).toString()
                      }
                    },
                    label = { Text("+ စိတ်ကြိုက်", fontSize = 9.sp, fontWeight = if (isExtCustomDose) FontWeight.Bold else FontWeight.Normal) },
                    shape = RoundedCornerShape(4.dp),
                    modifier = Modifier.height(24.dp)
                  )
                }

                if (isExtCustomDose) {
                  Spacer(modifier = Modifier.height(4.dp))
                  ClinicOutlinedTextField(
                    value = extCustomDoseText,
                    onValueChange = {
                      extCustomDoseText = it
                      extDosePerTime = it
                      if (it.isNotBlank()) {
                        isExtTaperingMode = false
                        val base = extractBasePattern(extFrequency)
                        extFrequency = applyDoseToFreq(it, base)
                        extQuantityText = calculateAutoQty(extFrequency, extDurationNum, extDurationUnit, isLiquid = isExtLiquid || isExtTopical).toString()
                      }
                    },
                label = { Text("စိတ်ကြိုက် Dose ရိုက်ထည့်ပါ (e.g. 1/4 tab, 1½ tab, 7.5 ml, 1 drop, 1 puff)", fontSize = 9.5.sp) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(6.dp),
                colors = clinicTextFieldColors(),
                textStyle = LocalTextStyle.current.copy(fontSize = 11.sp, color = DarkGrayText)
              )
            }
          }

          Spacer(modifier = Modifier.height(6.dp))

          Text(
            if (isExtTopical) "Frequency (လိမ်း/ခတ်/ရှူ အကြိမ်ရေ):" else "Frequency (ကြိမ်ရေ):",
            fontSize = 10.5.sp,
            fontWeight = FontWeight.Bold,
            color = DarkGrayText
          )
          Spacer(modifier = Modifier.height(4.dp))
          FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            if (isExtTopical) {
              topicalFreqPresets.forEach { tFreq ->
                val isSel = !isExtCustomFreq && extFrequency == tFreq
                FilterChip(
                  selected = isSel,
                  onClick = {
                    isExtCustomFreq = false
                    extFrequency = tFreq
                    extQuantityText = "1"
                  },
                  label = { Text(tFreq, fontSize = 9.5.sp, fontWeight = if (isSel) FontWeight.Bold else FontWeight.Normal) },
                  shape = RoundedCornerShape(4.dp),
                  modifier = Modifier.height(26.dp)
                )
              }
            } else {
              baseFreqPatterns.forEach { basePattern ->
                val calculatedFreq = if (basePattern == "လိုအပ်ပါက") "လိုအပ်ပါက" else applyDoseToFreq(extDosePerTime, basePattern)
                val isSel = !isExtCustomFreq && extFrequency == calculatedFreq
                FilterChip(
                  selected = isSel,
                  onClick = {
                    isExtCustomFreq = false
                    extFrequency = calculatedFreq
                    extQuantityText = calculateAutoQty(extFrequency, extDurationNum, extDurationUnit, isLiquid = isExtLiquid).toString()
                  },
                  label = { Text(calculatedFreq, fontSize = 9.5.sp, fontWeight = if (isSel) FontWeight.Bold else FontWeight.Normal) },
                  shape = RoundedCornerShape(4.dp),
                  modifier = Modifier.height(26.dp)
                )
              }
            }

            // Custom Frequency Chip
            FilterChip(
              selected = isExtCustomFreq && !isExtTaperingMode,
              onClick = {
                isExtTaperingMode = false
                isExtCustomFreq = !isExtCustomFreq
                if (isExtCustomFreq && extCustomFrequencyText.isNotBlank()) {
                  extFrequency = extCustomFrequencyText
                  extQuantityText = calculateAutoQty(extCustomFrequencyText, extDurationNum, extDurationUnit, isLiquid = isExtLiquid || isExtTopical).toString()
                }
              },
              label = { Text("+ စိတ်ကြိုက် (Custom)", fontSize = 9.sp, fontWeight = if (isExtCustomFreq && !isExtTaperingMode) FontWeight.Bold else FontWeight.Normal) },
              shape = RoundedCornerShape(4.dp),
              modifier = Modifier.height(26.dp)
            )

            if (!isExtTopical && !isExtLiquid) {
              FilterChip(
                selected = isExtTaperingMode,
                onClick = {
                  isExtTaperingMode = !isExtTaperingMode
                  if (isExtTaperingMode) {
                    isExtCustomFreq = false
                    val (tFreq, tDur, tQty) = computeTaperSummary(extTaperSteps)
                    extFrequency = tFreq; extDuration = tDur; extQuantityText = tQty.toString()
                  } else {
                    val base = extractBasePattern(extFrequency)
                    extFrequency = applyDoseToFreq(extDosePerTime, base)
                    extDuration = "$extDurationNum $extDurationUnit"
                    extQuantityText = calculateAutoQty(extFrequency, extDurationNum, extDurationUnit, isLiquid = isExtLiquid).toString()
                  }
                },
                label = { Text("↘ Tapering", fontSize = 9.sp, fontWeight = FontWeight.Bold) },
                shape = RoundedCornerShape(4.dp),
                modifier = Modifier.height(26.dp),
                colors = FilterChipDefaults.filterChipColors(
                  selectedContainerColor = Color(0xFFEDE9FE),
                  selectedLabelColor = Color(0xFF6D28D9)
                )
              )
            }
          }

          if (isExtCustomFreq && !isExtTaperingMode) {
            Spacer(modifier = Modifier.height(4.dp))
            ClinicOutlinedTextField(
              value = extCustomFrequencyText,
              onValueChange = {
                extCustomFrequencyText = it
                extFrequency = it
                if (it.isNotBlank()) {
                  extQuantityText = calculateAutoQty(it, extDurationNum, extDurationUnit, isLiquid = isExtLiquid || isExtTopical).toString()
                }
              },
              label = { Text("စိတ်ကြိုက် ကြိမ်နှုန်းရိုက်ထည့်ပါ (e.g. 4-4-4, 1/2 tab bd, 2 tabs stat)", fontSize = 9.5.sp) },
              singleLine = true,
              modifier = Modifier.fillMaxWidth(),
              shape = RoundedCornerShape(6.dp),
              colors = clinicTextFieldColors(),
              textStyle = LocalTextStyle.current.copy(fontSize = 11.sp, color = DarkGrayText)
            )
          }

          if (isExtTaperingMode && !isExtTopical && !isExtLiquid) {
            Spacer(modifier = Modifier.height(6.dp))
            Surface(
              shape = RoundedCornerShape(8.dp),
              color = Color(0xFFF5F3FF),
              border = BorderStroke(1.dp, Color(0xFFDDD6FE)),
              modifier = Modifier.fillMaxWidth()
            ) {
              Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                  Text("Tapering Schedule (အဆင့်လိုက် ဆေးလျှော့သောက်စနစ်)", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color(0xFF6D28D9))
                  Text("Total: $extQuantityText tabs • $extDuration", fontSize = 9.5.sp, fontWeight = FontWeight.Bold, color = MedicalGreenDark)
                }
                extTaperSteps.forEachIndexed { sIdx, (pat, dCount) ->
                  Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    Text("Step ${sIdx + 1}:", fontSize = 9.5.sp, fontWeight = FontWeight.Bold, color = SlateDark)
                    ClinicOutlinedTextField(
                      value = pat,
                      onValueChange = { newPat ->
                        extTaperSteps[sIdx] = newPat to dCount
                        val (tFreq, tDur, tQty) = computeTaperSummary(extTaperSteps)
                        extFrequency = tFreq; extDuration = tDur; extQuantityText = tQty.toString()
                      },
                      singleLine = true,
                      modifier = Modifier.weight(1f),
                      shape = RoundedCornerShape(5.dp),
                      textStyle = LocalTextStyle.current.copy(fontSize = 10.5.sp, color = DarkGrayText)
                    )
                    Surface(
                      shape = RoundedCornerShape(4.dp), color = PureWhite, border = BorderStroke(0.6.dp, BorderGray),
                      modifier = Modifier.clickable {
                        if (dCount > 1) {
                          extTaperSteps[sIdx] = pat to (dCount - 1)
                          val (tFreq, tDur, tQty) = computeTaperSummary(extTaperSteps)
                          extFrequency = tFreq; extDuration = tDur; extQuantityText = tQty.toString()
                        }
                      }
                    ) { Text("-", fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)) }
                    Text("${dCount}d", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = DarkGrayText)
                    Surface(
                      shape = RoundedCornerShape(4.dp), color = PureWhite, border = BorderStroke(0.6.dp, BorderGray),
                      modifier = Modifier.clickable {
                        extTaperSteps[sIdx] = pat to (dCount + 1)
                        val (tFreq, tDur, tQty) = computeTaperSummary(extTaperSteps)
                        extFrequency = tFreq; extDuration = tDur; extQuantityText = tQty.toString()
                      }
                    ) { Text("+", fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)) }
                    Text("=${calculateAutoQty(pat, dCount, "Days", false)}", fontSize = 9.5.sp, fontWeight = FontWeight.Bold, color = SkyBluePrimary)
                    if (extTaperSteps.size > 1) {
                      IconButton(
                        onClick = {
                          extTaperSteps.removeAt(sIdx)
                          val (tFreq, tDur, tQty) = computeTaperSummary(extTaperSteps)
                          extFrequency = tFreq; extDuration = tDur; extQuantityText = tQty.toString()
                        },
                        modifier = Modifier.size(20.dp)
                      ) { Icon(Icons.Default.Close, contentDescription = "Remove step", tint = StatusCritical, modifier = Modifier.size(13.dp)) }
                    }
                  }
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                  Text(extFrequency, fontSize = 9.sp, fontWeight = FontWeight.SemiBold, color = Color(0xFF5B21B6), modifier = Modifier.weight(1f))
                  TextButton(
                    onClick = {
                      val lastPat = extTaperSteps.lastOrNull()?.first ?: "1-1-1"
                      val nextPat = when {
                        lastPat.contains("2-2-2") -> "1-1-1"
                        lastPat.contains("1-1-1") -> "½-½-½"
                        else -> "1-0-0"
                      }
                      extTaperSteps.add(nextPat to 3)
                      val (tFreq, tDur, tQty) = computeTaperSummary(extTaperSteps)
                      extFrequency = tFreq; extDuration = tDur; extQuantityText = tQty.toString()
                    },
                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp),
                    modifier = Modifier.height(24.dp)
                  ) { Text("+ Add Next Step", fontSize = 9.5.sp, fontWeight = FontWeight.Bold, color = Color(0xFF6D28D9)) }
                }
              }
            }
          }

          Spacer(modifier = Modifier.height(6.dp))

          val activeExtInstPairs = if (isExtTopical) topicalInstructionPresetPairs else instructionPresetPairs
          Text(
            if (isExtTopical) "Topical Direction (လိမ်း/အသုံးပြုရန်):" else "Meal Direction (သောက်သုံးရန်):",
            fontSize = 10.5.sp,
            fontWeight = FontWeight.Bold,
            color = DarkGrayText
          )
          Spacer(modifier = Modifier.height(4.dp))
          FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            activeExtInstPairs.forEach { (chipLabel, instText) ->
              val isSelected = if (chipLabel == "CST") {
                extInstructions.contains("သောက်လက်စသောက်ဆေးများ") || extInstructions.contains("CST", ignoreCase = true)
              } else {
                extInstructions.contains(instText)
              }
              FilterChip(
                selected = isSelected,
                onClick = {
                  extInstructions = if (isSelected) {
                    extInstructions.replace(instText, "").replace("•", "").trim().trim(',', ' ')
                  } else {
                    if (extInstructions.isBlank()) instText else "$extInstructions • $instText"
                  }
                },
                label = {
                  Text(
                    if (chipLabel == "CST") "CST (ဆက်သောက်ရန်)" else chipLabel,
                    fontSize = 9.5.sp,
                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                  )
                },
                shape = RoundedCornerShape(4.dp),
                modifier = Modifier.height(26.dp),
                colors = if (chipLabel == "CST") FilterChipDefaults.filterChipColors(
                  selectedContainerColor = Color(0xFFDBEAFE),
                  selectedLabelColor = Color(0xFF1E40AF),
                  containerColor = Color(0xFFEFF6FF),
                  labelColor = Color(0xFF2563EB)
                ) else FilterChipDefaults.filterChipColors()
              )
            }
          }

          Spacer(modifier = Modifier.height(8.dp))

          // Duration Quick Picker Section (Chips for Numbers & Units) for External Rx
          Text("သောက်သုံးမည့်ကာလ (Duration):", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = DarkGrayText)
          Spacer(modifier = Modifier.height(4.dp))
          Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            durationQuickNums.forEach { n ->
              val isSel = extDurationNum == n && extDurationUnit != "ပုံမှန်သောက်ရန်"
              Surface(
                modifier = Modifier
                  .padding(end = 4.dp)
                  .clip(RoundedCornerShape(4.dp))
                  .clickable {
                    extDurationNum = n
                    extDuration = "$n $extDurationUnit"
                    extQuantityText = calculateAutoQty(extFrequency, n, extDurationUnit, isLiquid = isExtLiquid).toString()
                  },
                color = if (isSel) MedicalGreen else BackgroundSurface,
                shape = RoundedCornerShape(4.dp),
                border = BorderStroke(0.6.dp, if (isSel) MedicalGreenDark else BorderGrey)
              ) {
                Text(
                  "$n",
                  fontSize = 10.sp,
                  fontWeight = FontWeight.Bold,
                  color = if (isSel) PureWhite else DarkGrayText,
                  modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                )
              }
            }

            Spacer(modifier = Modifier.width(4.dp))

            Surface(
              modifier = Modifier
                .clip(RoundedCornerShape(4.dp))
                .clickable {
                  if (extDurationNum > 1) {
                    extDurationNum -= 1
                    extDuration = "$extDurationNum $extDurationUnit"
                    extQuantityText = calculateAutoQty(extFrequency, extDurationNum, extDurationUnit, isLiquid = isExtLiquid).toString()
                  }
                },
              color = BackgroundSurface,
              shape = RoundedCornerShape(4.dp),
              border = BorderStroke(0.6.dp, BorderGrey)
            ) {
              Text("-", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = DarkGrayText, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
            }

            Spacer(modifier = Modifier.width(3.dp))

            Surface(
              modifier = Modifier
                .clip(RoundedCornerShape(4.dp))
                .clickable {
                  extDurationNum += 1
                  extDuration = "$extDurationNum $extDurationUnit"
                  extQuantityText = calculateAutoQty(extFrequency, extDurationNum, extDurationUnit, isLiquid = isExtLiquid).toString()
                },
              color = BackgroundSurface,
              shape = RoundedCornerShape(4.dp),
              border = BorderStroke(0.6.dp, BorderGrey)
            ) {
              Text("+", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = DarkGrayText, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
            }
          }

          Spacer(modifier = Modifier.height(4.dp))

          FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            durationUnits.forEach { (uKey, uLabel) ->
              val isSel = extDurationUnit == uKey
              FilterChip(
                selected = isSel,
                onClick = {
                  extDurationUnit = uKey
                  extDuration = if (uKey == "ပုံမှန်သောက်ရန်") "ပုံမှန်သောက်ရန်" else "$extDurationNum $uKey"
                  extQuantityText = calculateAutoQty(extFrequency, extDurationNum, uKey, isLiquid = isExtLiquid).toString()
                },
                label = { Text(uLabel, fontSize = 9.sp, fontWeight = if (isSel) FontWeight.Bold else FontWeight.Normal) },
                shape = RoundedCornerShape(4.dp),
                modifier = Modifier.height(24.dp)
              )
            }
          }

          Spacer(modifier = Modifier.height(8.dp))

          // Quantity Quick Picker Section (Chips for Qty) for External Rx
          Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("ထုတ်ပေးမည့် အရေအတွက် (Qty):", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = DarkGrayText)
            Spacer(modifier = Modifier.width(6.dp))
            quantityQuickNums.forEach { q ->
              val isSel = extQuantityText == q.toString()
              Surface(
                modifier = Modifier
                  .padding(end = 4.dp)
                  .clip(RoundedCornerShape(4.dp))
                  .clickable { extQuantityText = q.toString() },
                color = if (isSel) Color(0xFF1565C0) else BackgroundSurface,
                shape = RoundedCornerShape(4.dp),
                border = BorderStroke(0.6.dp, if (isSel) Color(0xFF0D47A1) else BorderGrey)
              ) {
                Text(
                  "$q",
                  fontSize = 10.sp,
                  fontWeight = FontWeight.Bold,
                  color = if (isSel) PureWhite else DarkGrayText,
                  modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                )
              }
            }

            Surface(
              modifier = Modifier
                .clip(RoundedCornerShape(4.dp))
                .clickable {
                  val cur = extQuantityText.toIntOrNull() ?: 10
                  if (cur > 1) extQuantityText = (cur - 1).toString()
                },
              color = BackgroundSurface,
              shape = RoundedCornerShape(4.dp),
              border = BorderStroke(0.6.dp, BorderGrey)
            ) {
              Text("-", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = DarkGrayText, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
            }

            Spacer(modifier = Modifier.width(3.dp))

            Surface(
              modifier = Modifier
                .clip(RoundedCornerShape(4.dp))
                .clickable {
                  val cur = extQuantityText.toIntOrNull() ?: 10
                  extQuantityText = (cur + 1).toString()
                },
              color = BackgroundSurface,
              shape = RoundedCornerShape(4.dp),
              border = BorderStroke(0.6.dp, BorderGrey)
            ) {
              Text("+", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = DarkGrayText, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
            }
          }

          Spacer(modifier = Modifier.height(8.dp))

          Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            ClinicOutlinedTextField(
              value = extDosage,
              onValueChange = { extDosage = it },
              label = { Text("Strength / Dose", fontSize = 10.sp) },
              placeholder = { Text("e.g. 40 mg, 1 Tab", fontSize = 10.sp) },
              modifier = Modifier.weight(1f),
              shape = RoundedCornerShape(6.dp),
              singleLine = true,
              colors = clinicTextFieldColors(),
              textStyle = LocalTextStyle.current.copy(fontSize = 11.sp, color = DarkGrayText)
            )
            ClinicOutlinedTextField(
              value = extDuration,
              onValueChange = { newDur ->
                extDuration = newDur
                if (!isExtTaperingMode && newDur.isNotBlank()) {
                  val (parsedNum, parsedUnit) = parseDurationString(newDur, extDurationNum, extDurationUnit)
                  extDurationNum = parsedNum
                  extDurationUnit = parsedUnit
                  extQuantityText = calculateAutoQty(extFrequency, parsedNum, parsedUnit, isLiquid = isExtLiquid || isExtTopical).toString()
                }
              },
              label = { Text("Duration (ရက်)", fontSize = 10.sp) },
              placeholder = { Text("e.g. 7 Days, 1 Month", fontSize = 10.sp) },
              modifier = Modifier.weight(1f),
              shape = RoundedCornerShape(6.dp),
              singleLine = true,
              colors = clinicTextFieldColors(),
              textStyle = LocalTextStyle.current.copy(fontSize = 11.sp, color = DarkGrayText)
            )
            ClinicOutlinedTextField(
              value = extQuantityText,
              onValueChange = { extQuantityText = it },
              label = { Text("Total Qty (လုံးရေ)", fontSize = 10.sp) },
              placeholder = { Text("14", fontSize = 10.sp) },
              modifier = Modifier.weight(0.9f),
              shape = RoundedCornerShape(6.dp),
              singleLine = true,
              colors = clinicTextFieldColors(),
              textStyle = LocalTextStyle.current.copy(fontSize = 11.sp, color = DarkGrayText)
            )
          }

          Spacer(modifier = Modifier.height(6.dp))

          ClinicOutlinedTextField(
            value = extInstructions,
            onValueChange = { extInstructions = it },
            label = { Text("ညွှန်ကြားချက် (Directions e.g. စားပြီး၊ ရေနွေးဖြင့်သောက်ရန်)", fontSize = 10.sp) },
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(6.dp),
            singleLine = true,
            colors = clinicTextFieldColors(),
            textStyle = LocalTextStyle.current.copy(fontSize = 11.sp, color = DarkGrayText)
          )

          Spacer(modifier = Modifier.height(6.dp))

          ClinicOutlinedTextField(
            value = extNotes,
            onValueChange = { extNotes = it },
            label = { Text("ဆေးညွှန်းမှတ်ချက် (Special Prescription Remarks)", fontSize = 10.sp) },
            placeholder = { Text("e.g. ပြင်ပဆေးဆိုင်တွင် ဝယ်ယူရန်", fontSize = 10.sp) },
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(6.dp),
            singleLine = true,
            colors = clinicTextFieldColors(),
            textStyle = LocalTextStyle.current.copy(fontSize = 11.sp, color = DarkGrayText)
          )

          Spacer(modifier = Modifier.height(12.dp))

          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
          ) {
            OutlinedButton(
              onClick = onDismiss,
              modifier = Modifier
                .weight(1f)
                .height(36.dp),
              shape = RoundedCornerShape(6.dp)
            ) {
              Text("Cancel", fontSize = 11.sp, maxLines = 1)
            }
            Button(
              onClick = {
                if (extDrugName.isNotBlank()) {
                  val qty = extQuantityText.toIntOrNull() ?: 10
                  val fullInstructions = if (extNotes.isNotBlank() && !extInstructions.contains(extNotes)) {
                    "$extInstructions ($extNotes)"
                  } else {
                    extInstructions
                  }
                  val isStop = extDuration.equals("STOP", ignoreCase = true) ||
                    extDrugName.contains("STOP", ignoreCase = true) ||
                    extDrugName.contains("ရပ်နားရန်") ||
                    fullInstructions.contains("STOP", ignoreCase = true) ||
                    fullInstructions.contains("ဆေးရပ်")
                  val isCst = !isStop && (extDrugName.contains("သောက်လက်စ") || extDrugName.contains("CST", ignoreCase = true) || fullInstructions.contains("သောက်လက်စ") || fullInstructions.contains("CST", ignoreCase = true))
                  onDrugAdded(
                    PrescribedDrug(
                      medicineId = when {
                        isStop -> "STOP-" + UUID.randomUUID().toString()
                        isCst -> "CST-" + UUID.randomUUID().toString()
                        else -> "EXT-" + UUID.randomUUID().toString()
                      },
                      name = extDrugName.trim(),
                      dosage = extDosage.trim(),
                      frequency = extFrequency,
                      duration = if (isStop) "STOP" else extDuration.trim(),
                      quantity = if (isCst || isStop) 0 else qty,
                      unitPrice = 0.0,
                      instructions = fullInstructions,
                      isExternal = true,
                      isCst = isCst,
                      isStopped = isStop
                    )
                  )
                }
              },
              enabled = extDrugName.isNotBlank(),
              modifier = Modifier
                .weight(1.3f)
                .height(36.dp),
              colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFD97706)),
              shape = RoundedCornerShape(6.dp)
            ) {
              Icon(Icons.Default.PostAdd, contentDescription = null, modifier = Modifier.size(15.dp))
              Spacer(modifier = Modifier.width(4.dp))
              Text("ပြင်ပဆေးညွှန်း ထည့်မည် (Add External Rx)", fontSize = 10.5.sp, fontWeight = FontWeight.Bold, maxLines = 1)
            }
          }
        }
      }
    }

    // Out of Stock Dialog
    if (showOutOfStockDialog && selectedMedicine != null) {
      val med = selectedMedicine!!
      AlertDialog(
        onDismissRequest = { showOutOfStockDialog = false },
        icon = { Icon(Icons.Default.Warning, contentDescription = null, tint = Color(0xFFDC2626), modifier = Modifier.size(28.dp)) },
        title = { Text("လက်ကျန်စတော့ မရှိပါ (Stock Out)", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = DarkGrayText) },
        text = {
          Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("ဤဆေး (${med.name}) သည် ဆေးခန်းစတိုးတွင် လက်ကျန် (0) ဖြစ်နေပါသည်။ ဆေးခန်းဘောက်ချာတွင် စတော့နှုတ်ပြီး ထည့်သွင်း၍ မရနိုင်ပါ။", fontSize = 11.5.sp, color = SlateDark)
            Text("လူနာအား ဆေးခန်းပြင်ပ ဆေးဆိုင်တွင် ဝယ်ယူရန် 'ပြင်ပဆေးညွှန်း (External Rx)' အဖြစ် ပြောင်းလဲထည့်သွင်းလိုပါသလား?", fontSize = 11.sp, color = Color(0xFFB45309), fontWeight = FontWeight.SemiBold)
          }
        },
        confirmButton = {
          Button(
            onClick = {
              showOutOfStockDialog = false
              activeTab = 1
              extDrugName = med.name
              extDosage = dosage
              extFrequency = frequency
              extDuration = duration
              extQuantityText = quantityText
              extInstructions = instructions
            },
            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFD97706)),
            shape = RoundedCornerShape(6.dp)
          ) {
            Text("ပြင်ပဆေးညွှန်းသို့ ပြောင်းမည် (Switch to External)", fontSize = 11.sp, fontWeight = FontWeight.Bold)
          }
        },
        dismissButton = {
          OutlinedButton(
            onClick = { showOutOfStockDialog = false },
            shape = RoundedCornerShape(6.dp)
          ) {
            Text("Cancel", fontSize = 11.sp)
          }
        }
      )
    }

    // Quantity Exceeds Stock Warning Dialog
    if (showQuantityExceedsStockWarning != null && selectedMedicine != null) {
      val med = selectedMedicine!!
      val qty = quantityText.toIntOrNull() ?: 10
      AlertDialog(
        onDismissRequest = { showQuantityExceedsStockWarning = null },
        icon = { Icon(Icons.Default.Info, contentDescription = null, tint = Color(0xFFD97706), modifier = Modifier.size(28.dp)) },
        title = { Text("စတော့လက်ကျန် မလုံလောက်ပါ", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = DarkGrayText) },
        text = {
          Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("ရွေးချယ်ထားသော အရေအတွက် ($qty) သည် လက်ရှိစတော့ (${med.totalStockDisplay}) ထက် ကျော်လွန်နေပါသည်။", fontSize = 11.5.sp, color = SlateDark)
            Text("ဆေးညွှန်းထဲသို့ ဆက်လက်ထည့်သွင်းမည်လား?", fontSize = 11.sp, color = DarkGrayText)
          }
        },
        confirmButton = {
          Button(
            onClick = {
              showQuantityExceedsStockWarning = null
              val isCst = instructions.contains("သောက်လက်စ") || instructions.contains("CST", ignoreCase = true)
              val finalUnitPrice = if (isCst) 0.0 else med.calculatedSellingPrice
              onDrugAdded(
                PrescribedDrug(
                  medicineId = if (isCst) "CST-${med.id}" else med.id,
                  medicineName = med.name,
                  name = med.name,
                  genericName = med.genericName,
                  dosage = dosage,
                  frequency = frequency,
                  duration = duration,
                  quantity = qty,
                  unitPrice = finalUnitPrice,
                  instructions = instructions,
                  isExternal = isCst,
                  isCst = isCst
                )
              )
            },
            colors = ButtonDefaults.buttonColors(containerColor = MedicalGreen),
            shape = RoundedCornerShape(6.dp)
          ) {
            Text("ဆက်ထည့်မည် (Proceed)", fontSize = 11.sp, fontWeight = FontWeight.Bold)
          }
        },
        dismissButton = {
          OutlinedButton(
            onClick = { showQuantityExceedsStockWarning = null },
            shape = RoundedCornerShape(6.dp)
          ) {
            Text("Cancel", fontSize = 11.sp)
          }
        }
      )
    }
  }
}
