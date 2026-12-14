package com.example.ui.components

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.model.ConsultationRecord
import com.example.model.Invoice
import com.example.model.Patient
import com.example.model.VaccineRecord
import com.example.ui.screens.treatment.TreatmentCard
import com.example.ui.screens.treatment.TreatmentStatus
import com.example.ui.theme.*
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val ISO_PREFIX_REGEX = Regex("""\b(\d{4}-\d{2}-\d{2})\b""")
private val DMY_DATE_REGEX = Regex("""\b(\d{1,2})[/.\-](\d{1,2})[/.\-](\d{2,4})\b""")
private val FIRST_INT_REGEX = Regex("""(\d+)""")
private val SHORT_YEAR_REGEX = Regex("""\b\d+\s*y\b""", RegexOption.IGNORE_CASE)
private val SHORT_MONTH_REGEX = Regex("""\b\d+\s*m\b""", RegexOption.IGNORE_CASE)
private val SHORT_WEEK_REGEX = Regex("""\b\d+\s*w\b""", RegexOption.IGNORE_CASE)
private val SHORT_DAY_REGEX = Regex("""\b\d+\s*d\b""", RegexOption.IGNORE_CASE)
private val VACCINE_DOSE_REGEX = Regex("""\bDose\s*\d""", RegexOption.IGNORE_CASE)

private val SDF_ISO_THREAD_LOCAL = object : ThreadLocal<SimpleDateFormat>() {
  override fun initialValue(): SimpleDateFormat = SimpleDateFormat("yyyy-MM-dd", Locale.US)
}
private val SDF_DMY_THREAD_LOCAL = object : ThreadLocal<SimpleDateFormat>() {
  override fun initialValue(): SimpleDateFormat = SimpleDateFormat("dd/MM/yyyy", Locale.US)
}

private fun normalizeBurmeseDigits(input: String): String {
  for (i in input.indices) {
    if (input[i] in '၀'..'၉') {
      return input
        .replace('၀', '0').replace('၁', '1').replace('၂', '2').replace('၃', '3').replace('၄', '4')
        .replace('၅', '5').replace('၆', '6').replace('၇', '7').replace('၈', '8').replace('၉', '9')
    }
  }
  return input
}

private fun isFastIsoDate(s: String, start: Int = 0): Boolean {
  if (s.length < start + 10) return false
  return s[start].isDigit() && s[start + 1].isDigit() && s[start + 2].isDigit() && s[start + 3].isDigit() &&
    s[start + 4] == '-' &&
    s[start + 5].isDigit() && s[start + 6].isDigit() &&
    s[start + 7] == '-' &&
    s[start + 8].isDigit() && s[start + 9].isDigit()
}

internal fun parseFollowUpDueIso(raw: String?, baseDateStr: String? = null): String? {
  val trimmed = raw?.trim().orEmpty()
  if (trimmed.isBlank()) return null
  // Ultra-fast path for exact ISO dates without Burmese digits or text
  if (trimmed.length == 10 && isFastIsoDate(trimmed)) return trimmed
  if (trimmed.contains("Completed", ignoreCase = true) || trimmed.contains("အကြိမ်ပြည့်ပြီး")) return null

  val norm = normalizeBurmeseDigits(trimmed)
  if (isFastIsoDate(norm) && (norm.length == 10 || !norm[10].isLetterOrDigit())) {
    return norm.substring(0, 10)
  }
  ISO_PREFIX_REGEX.find(norm)?.groupValues?.getOrNull(1)?.let { return it }
  val dmy = DMY_DATE_REGEX.find(norm)
  if (dmy != null) {
    val d = dmy.groupValues[1].toIntOrNull()?.coerceIn(1, 31) ?: return null
    val m = dmy.groupValues[2].toIntOrNull()?.coerceIn(1, 12) ?: return null
    val rawY = dmy.groupValues[3].toIntOrNull() ?: return null
    val y = if (rawY < 100) 2000 + rawY else rawY
    return String.format(Locale.US, "%04d-%02d-%02d", y, m, d)
  }
  val numMatch = FIRST_INT_REGEX.find(norm)?.groupValues?.getOrNull(1)?.toIntOrNull()
  val lower = norm.lowercase(Locale.US)
  val daysToAdd = when {
    lower.contains("year") || norm.contains("နှစ်") || SHORT_YEAR_REGEX.containsMatchIn(norm) -> (numMatch ?: 1) * 365
    lower.contains("month") || norm.contains("လ") || SHORT_MONTH_REGEX.containsMatchIn(norm) -> (numMatch ?: 1) * 30
    lower.contains("week") || norm.contains("ပတ်") || SHORT_WEEK_REGEX.containsMatchIn(norm) -> (numMatch ?: 1) * 7
    lower.contains("day") || norm.contains("ရက်") || SHORT_DAY_REGEX.containsMatchIn(norm) -> numMatch ?: 0
    else -> 0
  }
  if (daysToAdd > 0) {
    val cal = java.util.Calendar.getInstance()
    val baseNorm = normalizeBurmeseDigits(baseDateStr?.trim().orEmpty())
    if (baseNorm.isNotBlank()) {
      val basePrefix = baseNorm.take(10)
      try {
        val parsed = if (isFastIsoDate(basePrefix)) {
          SDF_ISO_THREAD_LOCAL.get()?.parse(basePrefix)
        } else {
          SDF_DMY_THREAD_LOCAL.get()?.parse(basePrefix) ?: SDF_ISO_THREAD_LOCAL.get()?.parse(basePrefix)
        }
        if (parsed != null) cal.time = parsed
      } catch (_: Exception) {}
    }
    cal.add(java.util.Calendar.DAY_OF_YEAR, daysToAdd)
    return SDF_ISO_THREAD_LOCAL.get()?.format(cal.time)
  }
  return null
}

private fun extractDoseOrder(doseNumber: String): Int {
  val norm = normalizeBurmeseDigits(doseNumber)
  val num = FIRST_INT_REGEX.find(norm)?.groupValues?.getOrNull(1)?.toIntOrNull()
  if (num != null) return num
  val lower = norm.lowercase(Locale.US)
  return when {
    lower.contains("booster") || lower.contains("annual") -> 99
    else -> 0
  }
}

private fun isVaccineFollowUpReason(reason: String): Boolean {
  return reason.contains("ကာကွယ်ဆေး") ||
    reason.contains("Vaccine", ignoreCase = true) ||
    VACCINE_DOSE_REGEX.containsMatchIn(reason)
}

private data class TopTwoRegDates(
  var firstDate: String = "",
  var firstId: String = "",
  var secondDate: String = ""
) {
  fun record(date: String, patientId: String) {
    if (date.isBlank()) return
    if (date > firstDate) {
      if (patientId != firstId) {
        secondDate = firstDate
      }
      firstDate = date
      firstId = patientId
    } else if (patientId != firstId && date > secondDate) {
      secondDate = date
    }
  }

  fun latestExcluding(patientId: String): String =
    if (patientId == firstId) secondDate else firstDate
}

/**
 * Merges Patient follow-up due dates and the LATEST VaccineRecord schedule per patient+vaccine,
 * preserving Reminded state and automatically excluding patients who already returned/completed visits.
 * Indexed in O(N + C + T + I) so queue rendering and background count stay instant.
 */
fun buildActiveFollowUpPatientsList(
  patients: List<Patient>,
  vaccines: List<VaccineRecord>,
  todayStr: String,
  consultations: List<ConsultationRecord> = emptyList(),
  treatmentCards: List<TreatmentCard> = emptyList(),
  invoices: List<Invoice> = emptyList()
): List<Patient> {
  fun sameIdentity(a: Patient, b: Patient): Boolean {
    if (a.id == b.id) return true
    val hnA = a.hn.trim().lowercase(Locale.US)
    val hnB = b.hn.trim().lowercase(Locale.US)
    if (hnA.isNotBlank() && hnA != "walk-in" && hnA == hnB) return true
    if (a.phone.isNotBlank() && b.phone.isNotBlank() && a.phone.trim() == b.phone.trim() && a.name.equals(b.name, true)) return true
    return false
  }

  fun normalizeDateIso(raw: String?): String {
    val s = raw?.trim().orEmpty()
    if (s.isBlank()) return ""
    if (isFastIsoDate(s)) return s.substring(0, 10)
    return parseFollowUpDueIso(s.take(10)) ?: parseFollowUpDueIso(s) ?: ""
  }

  val hnByPatientId = HashMap<String, String>(patients.size)
  val patientById = HashMap<String, Patient>(patients.size)
  val latestPatientByNameLower = HashMap<String, Patient>(patients.size)
  val arrivedTodayHns = HashSet<String>()
  val regDatesByHn = HashMap<String, TopTwoRegDates>(patients.size)
  val regDatesByPhoneName = HashMap<String, TopTwoRegDates>(patients.size)
  val normalizedRegByPatientId = HashMap<String, String>(patients.size)

  patients.forEach { p ->
    patientById[p.id] = p
    val hnKey = p.hn.trim().lowercase(Locale.US)
    hnByPatientId[p.id] = hnKey
    val nameKey = p.name.trim().lowercase(Locale.US)
    if (nameKey.isNotBlank()) {
      val prev = latestPatientByNameLower[nameKey]
      if (prev == null || p.registrationDate > prev.registrationDate) {
        latestPatientByNameLower[nameKey] = p
      }
    }
    val regIso = normalizeDateIso(p.registrationDate).ifBlank { p.registrationDate }
    normalizedRegByPatientId[p.id] = regIso
    if (hnKey.isNotBlank() && hnKey != "walk-in") {
      if (regIso >= todayStr && p.followUpDueDate.isNullOrBlank()) {
        arrivedTodayHns.add(hnKey)
      }
      regDatesByHn.getOrPut(hnKey) { TopTwoRegDates() }.record(regIso, p.id)
    }
    val phoneKey = p.phone.trim()
    if (phoneKey.isNotBlank() && nameKey.isNotBlank()) {
      regDatesByPhoneName.getOrPut("$phoneKey|$nameKey") { TopTwoRegDates() }.record(regIso, p.id)
    }
  }

  val activityByPatientId = HashMap<String, String>(consultations.size + invoices.size)
  val activityByHn = HashMap<String, String>(consultations.size + invoices.size)
  val activityByName = HashMap<String, String>(consultations.size + invoices.size)

  fun recordActivity(recPatientId: String, recHn: String, recName: String, dateIso: String) {
    if (dateIso.length != 10) return
    if (recPatientId.isNotBlank()) {
      val prev = activityByPatientId[recPatientId]
      if (prev == null || dateIso > prev) activityByPatientId[recPatientId] = dateIso
    }
    val rHn = recHn.ifBlank { hnByPatientId[recPatientId] ?: "" }.trim().lowercase(Locale.US)
    if (rHn.isNotBlank() && rHn != "walk-in") {
      val prev = activityByHn[rHn]
      if (prev == null || dateIso > prev) activityByHn[rHn] = dateIso
    }
    val cleanRecName = recName.substringBefore("(").trim().lowercase(Locale.US)
    if (cleanRecName.isNotBlank()) {
      val prev = activityByName[cleanRecName]
      if (prev == null || dateIso > prev) activityByName[cleanRecName] = dateIso
    }
  }

  consultations.forEach { c ->
    val cDate = normalizeDateIso(c.timestamp.take(10))
    recordActivity(c.patientId, c.patientHn, c.patientName, cDate)
  }

  treatmentCards.forEach { card ->
    card.sessions.forEach { s ->
      if (s.status == TreatmentStatus.COMPLETED) {
        val sDate = normalizeDateIso(s.administeredAt?.take(10))
        recordActivity(card.patientId, card.patientHn, card.patientName, sDate)
      }
    }
  }

  invoices.forEach { inv ->
    val invDate = normalizeDateIso(inv.dateString)
    recordActivity(inv.patientId, "", inv.patientName, invDate)
  }

  fun hasAlreadyArrived(
    p: Patient,
    dueIso: String,
    anchorDate: String = p.registrationDate,
    isVaccineSchedule: Boolean = false
  ): Boolean {
    val hnKey = p.hn.trim().lowercase(Locale.US)
    val anchorIso = normalizeDateIso(anchorDate).ifBlank { anchorDate }
    val visitCutoffIso = if (isVaccineSchedule) dueIso else anchorIso

    // 1. Any newer patient registration row after the schedule cutoff
    val regCutoff = if (isVaccineSchedule) dueIso else anchorIso
    if (hnKey.isNotBlank() && hnKey != "walk-in") {
      val latestOther = regDatesByHn[hnKey]?.latestExcluding(p.id).orEmpty()
      if (latestOther.isNotBlank() && (if (isVaccineSchedule) latestOther >= regCutoff else latestOther > regCutoff)) {
        return true
      }
    }
    val phoneKey = p.phone.trim()
    val nameKey = p.name.trim().lowercase(Locale.US)
    if (phoneKey.isNotBlank() && nameKey.isNotBlank()) {
      val latestOther = regDatesByPhoneName["$phoneKey|$nameKey"]?.latestExcluding(p.id).orEmpty()
      if (latestOther.isNotBlank() && (if (isVaccineSchedule) latestOther >= regCutoff else latestOther > regCutoff)) {
        return true
      }
    }

    // 2. Checked in today for an active/non-follow-up visit
    if (dueIso <= todayStr && hnKey.isNotBlank() && hnKey in arrivedTodayHns && anchorIso < todayStr) return true

    // 3. Consultation / Treatment / Invoice on or after cutoff
    val actId = activityByPatientId[p.id]
    if (actId != null && (if (isVaccineSchedule) actId >= visitCutoffIso else actId > visitCutoffIso)) return true

    if (hnKey.isNotBlank() && hnKey != "walk-in") {
      val actHn = activityByHn[hnKey]
      if (actHn != null && (if (isVaccineSchedule) actHn >= visitCutoffIso else actHn > visitCutoffIso)) return true
    }

    if (nameKey.isNotBlank()) {
      val actName = activityByName[nameKey]
      if (actName != null && (if (isVaccineSchedule) actName >= visitCutoffIso else actName > visitCutoffIso)) return true
    }

    return false
  }

  val baseList = patients.mapNotNull { p ->
    val isoDue = parseFollowUpDueIso(p.followUpDueDate, p.registrationDate) ?: return@mapNotNull null
    if (hasAlreadyArrived(p, isoDue, p.registrationDate)) return@mapNotNull null
    if (p.followUpDueDate != isoDue) p.copy(followUpDueDate = isoDue) else p
  }.toMutableList()

  // Group vaccines by Patient/HN + Vaccine Name and keep ONLY the latest administered dose per course!
  val groupedVaccines = vaccines.mapIndexed { idx, vac ->
    val linked = patientById[vac.patientId]
      ?: latestPatientByNameLower[vac.patientName.trim().lowercase(Locale.US)]
      ?: Patient(
        id = vac.patientId.ifBlank { "VAC-${vac.id}" },
        hn = "",
        name = vac.patientName,
        age = 0
      )
    val linkedHn = linked.hn.trim().lowercase(Locale.US)
    val patKey = if (linkedHn.isNotBlank() && linkedHn != "walk-in") "hn:$linkedHn" else "id:${linked.id}"
    val vacNameKey = vac.vaccineName.trim().lowercase(Locale.US).substringBefore("(").trim().ifBlank { "vaccine" }
    val givenIso = parseFollowUpDueIso(vac.dateAdministered.ifBlank { vac.givenDate }) ?: linked.registrationDate
    Triple(patKey to vacNameKey, Triple(vac, linked, givenIso), extractDoseOrder(vac.doseNumber) to idx)
  }.groupBy { it.first }

  groupedVaccines.forEach { (_, entries) ->
    val latestEntry = entries.maxWithOrNull(
      compareBy<Triple<Pair<String, String>, Triple<VaccineRecord, Patient, String>, Pair<Int, Int>>>(
        { it.second.third },       // givenIso
        { it.third.first },        // dose order (e.g. Dose 3 > Dose 2 > Dose 1)
        { it.third.second }        // original insertion index
      )
    ) ?: return@forEach

    val latestVac = latestEntry.second.first
    val linkedPatient = latestEntry.second.second
    val vacGivenIso = latestEntry.second.third
    val vacDueIso = parseFollowUpDueIso(latestVac.nextDueDate, latestVac.dateAdministered.ifBlank { latestVac.givenDate })

    // Check if user already clicked Reminded on the matching Patient row for this exact due date
    val matchingRowRemindedSameDue = baseList.any {
      sameIdentity(it, linkedPatient) && it.followUpDueDate == vacDueIso && it.isReminderSent
    }

    // Remove any stale Dose 1/Dose 2 vaccine rows from baseList for this patient so only latest dose counts
    val shortVacName = latestVac.vaccineName.trim().substringBefore("(").trim()
    baseList.removeAll { row ->
      sameIdentity(row, linkedPatient) &&
        isVaccineFollowUpReason(row.followUpReason) &&
        (shortVacName.isBlank() || row.followUpReason.contains(shortVacName, ignoreCase = true) || !row.followUpReason.contains("ကာကွယ်ဆေး"))
    }

    // If latest dose completed the course (vacDueIso == null), do NOT emit any older dose alert!
    if (vacDueIso == null) return@forEach

    if (!hasAlreadyArrived(linkedPatient, vacDueIso, vacGivenIso, isVaccineSchedule = true)) {
      if (vacDueIso >= vacGivenIso || vacDueIso <= todayStr) {
        val isReminded = latestVac.isReminderSent || matchingRowRemindedSameDue
        baseList.add(
          linkedPatient.copy(
            followUpDueDate = vacDueIso,
            followUpReason = "💉 ကာကွယ်ဆေး (${latestVac.vaccineName} - ${latestVac.doseNumber} အပြီး နောက်အကြိမ်)",
            isReminderSent = isReminded
          )
        )
      }
    }
  }

  return baseList.sortedBy { it.followUpDueDate }
}

/**
 * Follow-up Phone Reminder & Patient Alert Dialog.
 * Allows clinic receptionist and doctors to review patients with upcoming/overdue
 * follow-up dates, initiate direct phone calls, send automated SMS reminders,
 * and track notification status.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FollowUpAlertsDialog(
  patients: List<Patient>,
  vaccines: List<VaccineRecord> = emptyList(),
  consultations: List<ConsultationRecord> = emptyList(),
  treatmentCards: List<TreatmentCard> = emptyList(),
  invoices: List<Invoice> = emptyList(),
  onDismiss: () -> Unit,
  onMarkReminded: (patientId: String) -> Unit,
  onQueuePatient: (patient: Patient) -> Unit
) {
  val context = LocalContext.current
  val isMobile = LocalConfiguration.current.screenWidthDp < 600
  val todayStr = remember { SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date()) }

  // Patients with follow-up due dates + latest Vaccination schedules (excluding arrived patients)
  val followUpPatients = remember(patients, vaccines, consultations, treatmentCards, invoices, todayStr) {
    buildActiveFollowUpPatientsList(patients, vaccines, todayStr, consultations, treatmentCards, invoices)
  }

  val activeFollowUps = remember(followUpPatients) {
    followUpPatients.count { !it.isReminderSent }
  }

  val dueTodayCount = remember(followUpPatients, todayStr) {
    followUpPatients.count { (it.followUpDueDate ?: "") <= todayStr && !it.isReminderSent }
  }
  val upcomingCount = remember(followUpPatients, todayStr) {
    followUpPatients.count { (it.followUpDueDate ?: "") > todayStr && !it.isReminderSent }
  }
  val remindedCount = remember(followUpPatients) {
    followUpPatients.count { it.isReminderSent }
  }

  var selectedFilter by remember {
    mutableStateOf("All Active")
  } // "Due Today / Overdue", "Upcoming", "All Active", "Reminded"
  var searchQuery by remember { mutableStateOf("") }

  val filteredList = remember(followUpPatients, selectedFilter, searchQuery) {
    followUpPatients.filter { patient ->
      val matchesSearch = searchQuery.isBlank() ||
          patient.name.contains(searchQuery, ignoreCase = true) ||
          patient.hn.contains(searchQuery, ignoreCase = true) ||
          patient.phone.contains(searchQuery)

      val dueDate = patient.followUpDueDate ?: ""
      val matchesCategory = when (selectedFilter) {
        "Due Today / Overdue" -> dueDate <= todayStr && !patient.isReminderSent
        "Upcoming" -> dueDate > todayStr && !patient.isReminderSent
        "Reminded" -> patient.isReminderSent
        "All Active" -> !patient.isReminderSent
        else -> !patient.isReminderSent
      }
      matchesSearch && matchesCategory
    }
  }

  Dialog(
    onDismissRequest = onDismiss,
    properties = DialogProperties(usePlatformDefaultWidth = false)
  ) {
    Card(
      modifier = Modifier
        .fillMaxWidth(if (isMobile) 0.96f else 0.88f)
        .widthIn(max = 680.dp)
        .fillMaxHeight(if (isMobile) 0.92f else 0.88f)
        .padding(vertical = if (isMobile) 6.dp else 12.dp),
      shape = RoundedCornerShape(12.dp),
      colors = CardDefaults.cardColors(containerColor = PureWhite)
    ) {
      Column(
        modifier = Modifier
          .fillMaxSize()
          .padding(if (isMobile) 12.dp else 16.dp)
      ) {
        // Header
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically
        ) {
          Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
              modifier = Modifier
                .size(36.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(Color(0xFFFFF3E0)),
              contentAlignment = Alignment.Center
            ) {
              Icon(
                Icons.Default.NotificationsActive,
                contentDescription = null,
                tint = Color(0xFFE65100),
                modifier = Modifier.size(20.dp)
              )
            }
            Spacer(modifier = Modifier.width(10.dp))
            Column {
              Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                  "Follow-up Patient Alerts",
                  fontWeight = FontWeight.Bold,
                  fontSize = 14.5.sp,
                  color = SlateDark
                )
                Spacer(modifier = Modifier.width(6.dp))
                Surface(
                  shape = RoundedCornerShape(10.dp),
                  color = Color(0xFFFFE0B2)
                ) {
                  Text(
                    "${activeFollowUps} Due",
                    fontWeight = FontWeight.Bold,
                    fontSize = 10.sp,
                    color = Color(0xFFBF360C),
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                  )
                }
              }
              Text(
                "Phone call & SMS reminders before due date (ရက်ချိန်းဖုန်းဆက်ရန်)",
                fontSize = 11.sp,
                color = SlateMuted
              )
            }
          }

          IconButton(onClick = onDismiss, modifier = Modifier.size(28.dp)) {
            Icon(Icons.Default.Close, contentDescription = "Close", tint = SlateMuted, modifier = Modifier.size(18.dp))
          }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Search
        ClinicOutlinedTextField(
          value = searchQuery,
          onValueChange = { searchQuery = it },
          placeholder = { Text("Search patient name, phone, HN...", fontSize = 11.5.sp, color = SlateMuted) },
          leadingIcon = {
            Icon(Icons.Default.Search, contentDescription = null, tint = MedicalGreen, modifier = Modifier.size(16.dp))
          },
          trailingIcon = {
            if (searchQuery.isNotBlank()) {
              IconButton(onClick = { searchQuery = "" }, modifier = Modifier.size(20.dp)) {
                Icon(Icons.Default.Clear, contentDescription = null, tint = SlateMuted, modifier = Modifier.size(14.dp))
              }
            }
          },
          modifier = Modifier.fillMaxWidth(),
          shape = RoundedCornerShape(6.dp),
          singleLine = true,
          colors = clinicSearchBarColors(),
          textStyle = LocalTextStyle.current.copy(fontSize = 11.5.sp, color = DarkGrayText)
        )

        Spacer(modifier = Modifier.height(8.dp))

        // Filter Chips (horizontally scrollable for mobile consistency with live count badges)
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
          horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
          val filterOptions = listOf(
            "Due Today / Overdue" to "Due Today ($dueTodayCount)",
            "Upcoming" to "Upcoming ($upcomingCount)",
            "All Active" to "All Active ($activeFollowUps)",
            "Reminded" to "Reminded ($remindedCount)"
          )
          filterOptions.forEach { (filterKey, filterLabel) ->
            FilterChip(
              selected = selectedFilter == filterKey,
              onClick = { selectedFilter = filterKey },
              label = {
                Text(filterLabel, fontSize = if (isMobile) 10.sp else 10.5.sp, maxLines = 1)
              },
              modifier = Modifier.height(30.dp),
              shape = RoundedCornerShape(6.dp)
            )
          }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Patient List
        if (filteredList.isEmpty()) {
          Box(
            modifier = Modifier
              .weight(1f)
              .fillMaxWidth(),
            contentAlignment = Alignment.Center
          ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
              Icon(Icons.Default.CheckCircle, contentDescription = null, tint = MedicalGreen, modifier = Modifier.size(42.dp))
              Spacer(modifier = Modifier.height(8.dp))
              Text("No pending follow-up alerts in this filter.", fontSize = 12.sp, color = SlateMedium, fontWeight = FontWeight.Medium)
              Text("All scheduled patients are up to date.", fontSize = 10.5.sp, color = SlateLight)
            }
          }
        } else {
          LazyColumn(
            modifier = Modifier
              .weight(1f)
              .fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp)
          ) {
            items(filteredList, key = { "${it.id}_${it.followUpDueDate}_${it.followUpReason.hashCode()}" }) { patient ->
              FollowUpReminderCard(
                patient = patient,
                todayStr = todayStr,
                onCall = {
                  launchPhoneCall(context, patient.phone)
                },
                onSms = {
                  launchSmsReminder(context, patient)
                },
                onMarkReminded = {
                  onMarkReminded(patient.id)
                  Toast.makeText(context, "Marked as contacted: ${patient.name}", Toast.LENGTH_SHORT).show()
                },
                onQueue = {
                  onQueuePatient(patient)
                  onDismiss()
                }
              )
            }
          }
        }

        Spacer(modifier = Modifier.height(8.dp))

        // Footer note
        Surface(
          shape = RoundedCornerShape(6.dp),
          color = BgLightGray,
          modifier = Modifier.fillMaxWidth()
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
          ) {
            Icon(Icons.Default.Info, contentDescription = null, tint = MedicalGreen, modifier = Modifier.size(14.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text(
              "Shwe Khit Clinic Reminders • Call or SMS to confirm attendance before due date.",
              fontSize = 9.5.sp,
              color = SlateMedium
            )
          }
        }
      }
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FollowUpReminderCard(
  patient: Patient,
  todayStr: String,
  onCall: () -> Unit,
  onSms: () -> Unit,
  onMarkReminded: () -> Unit,
  onQueue: () -> Unit
) {
  val isMobile = LocalConfiguration.current.screenWidthDp < 600
  val dueDate = patient.followUpDueDate ?: ""
  val isOverdue = dueDate < todayStr
  val isDueToday = dueDate == todayStr

  Card(
    modifier = Modifier.fillMaxWidth(),
    shape = RoundedCornerShape(8.dp),
    colors = CardDefaults.cardColors(containerColor = PureWhite),
    border = BorderStroke(1.dp, if (isDueToday) Color(0xFFFF9800) else if (isOverdue) Color(0xFFEF5350) else BorderGrey)
  ) {
    Column(modifier = Modifier.padding(10.dp)) {
      val dueBadge: @Composable () -> Unit = {
        Surface(
          shape = RoundedCornerShape(4.dp),
          color = when {
            patient.isReminderSent -> Color(0xFFE8F5E9)
            isDueToday -> Color(0xFFFFF3E0)
            isOverdue -> Color(0xFFFFEBEE)
            else -> Color(0xFFEDE7F6)
          }
        ) {
          Text(
            text = when {
              patient.isReminderSent -> "Contacted / Reminded"
              isDueToday -> "Due Today ($dueDate)"
              isOverdue -> "Overdue ($dueDate)"
              else -> "Due: $dueDate"
            },
            fontWeight = FontWeight.Bold,
            fontSize = 9.5.sp,
            color = when {
              patient.isReminderSent -> MedicalGreenDark
              isDueToday -> Color(0xFFE65100)
              isOverdue -> Color(0xFFC62828)
              else -> Color(0xFF5E35B1)
            },
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.5.dp)
          )
        }
      }

      // Row 1: Patient Name, HN & Due Badge (Stacks cleanly on narrow mobile)
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
      ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
          Box(
            modifier = Modifier
              .size(30.dp)
              .clip(CircleShape)
              .background(if (patient.isReminderSent) Color(0xFFE8F5E9) else Color(0xFFFFF3E0)),
            contentAlignment = Alignment.Center
          ) {
            Icon(
              if (patient.isReminderSent) Icons.Default.DoneAll else Icons.Default.PhoneCallback,
              contentDescription = null,
              tint = if (patient.isReminderSent) MedicalGreen else Color(0xFFE65100),
              modifier = Modifier.size(16.dp)
            )
          }
          Spacer(modifier = Modifier.width(8.dp))
          Column {
            Text(
              patient.name,
              fontWeight = FontWeight.Bold,
              fontSize = 12.5.sp,
              color = DarkGrayText,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis
            )
            Text(
              "${patient.hn} • ${patient.formattedAgeShort} • ${patient.gender.name} • ${patient.phone}",
              fontSize = 10.sp,
              color = SlateMuted,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis
            )
          }
        }

        if (!isMobile) {
          Spacer(modifier = Modifier.width(6.dp))
          dueBadge()
        }
      }

      if (isMobile) {
        Spacer(modifier = Modifier.height(4.dp))
        dueBadge()
      }

      Spacer(modifier = Modifier.height(4.dp))

      // Patient Address & Reason
      if (patient.address.isNotBlank()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
          Icon(Icons.Default.Home, contentDescription = null, tint = SlateLight, modifier = Modifier.size(12.dp))
          Spacer(modifier = Modifier.width(4.dp))
          Text(
            patient.address,
            fontSize = 10.sp,
            color = SlateMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
          )
        }
        Spacer(modifier = Modifier.height(2.dp))
      }

      if (patient.followUpReason.isNotBlank()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
          Icon(Icons.Default.MedicalInformation, contentDescription = null, tint = Color(0xFF7B1FA2), modifier = Modifier.size(12.dp))
          Spacer(modifier = Modifier.width(4.dp))
          Text(
            "Reason: ${patient.followUpReason}",
            fontSize = 10.sp,
            fontWeight = FontWeight.SemiBold,
            color = Color(0xFF4A148C),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
          )
        }
      }

      Spacer(modifier = Modifier.height(6.dp))

      // Action Buttons: Responsive FlowRow on mobile, clean Row on tablet
      if (isMobile) {
        Column(verticalArrangement = Arrangement.spacedBy(5.dp), modifier = Modifier.fillMaxWidth()) {
          FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
          ) {
            Button(
              onClick = onCall,
              colors = ButtonDefaults.buttonColors(containerColor = MedicalGreen),
              shape = RoundedCornerShape(4.dp),
              contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
              modifier = Modifier.height(30.dp)
            ) {
              Icon(Icons.Default.Call, contentDescription = null, modifier = Modifier.size(12.dp))
              Spacer(modifier = Modifier.width(3.dp))
              Text("Call", fontSize = 10.sp, fontWeight = FontWeight.Bold)
            }

            OutlinedButton(
              onClick = onSms,
              shape = RoundedCornerShape(4.dp),
              contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
              modifier = Modifier.height(30.dp)
            ) {
              Icon(Icons.Default.Chat, contentDescription = null, tint = SlateDark, modifier = Modifier.size(12.dp))
              Spacer(modifier = Modifier.width(3.dp))
              Text("SMS", fontSize = 10.sp, color = SlateDark)
            }

            if (!patient.isReminderSent) {
              OutlinedButton(
                onClick = onMarkReminded,
                shape = RoundedCornerShape(4.dp),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                modifier = Modifier.height(30.dp)
              ) {
                Icon(Icons.Default.Check, contentDescription = null, tint = MedicalGreenDark, modifier = Modifier.size(12.dp))
                Spacer(modifier = Modifier.width(2.dp))
                Text("Reminded", fontSize = 9.5.sp, color = MedicalGreenDark)
              }
            }
          }

          Button(
            onClick = onQueue,
            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF5E35B1)),
            shape = RoundedCornerShape(4.dp),
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
            modifier = Modifier.fillMaxWidth().height(32.dp)
          ) {
            Icon(Icons.Default.Queue, contentDescription = null, modifier = Modifier.size(13.dp))
            Spacer(modifier = Modifier.width(4.dp))
            Text("Queue Today", fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
          }
        }
      } else {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically
        ) {
          Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Button(
              onClick = onCall,
              colors = ButtonDefaults.buttonColors(containerColor = MedicalGreen),
              shape = RoundedCornerShape(4.dp),
              contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
              modifier = Modifier.height(28.dp)
            ) {
              Icon(Icons.Default.Call, contentDescription = null, modifier = Modifier.size(12.dp))
              Spacer(modifier = Modifier.width(3.dp))
              Text("Call", fontSize = 10.sp, fontWeight = FontWeight.Bold)
            }

            OutlinedButton(
              onClick = onSms,
              shape = RoundedCornerShape(4.dp),
              contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
              modifier = Modifier.height(28.dp)
            ) {
              Icon(Icons.Default.Chat, contentDescription = null, tint = SlateDark, modifier = Modifier.size(12.dp))
              Spacer(modifier = Modifier.width(3.dp))
              Text("SMS", fontSize = 10.sp, color = SlateDark)
            }

            if (!patient.isReminderSent) {
              OutlinedButton(
                onClick = onMarkReminded,
                shape = RoundedCornerShape(4.dp),
                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp),
                modifier = Modifier.height(28.dp)
              ) {
                Icon(Icons.Default.Check, contentDescription = null, tint = MedicalGreenDark, modifier = Modifier.size(12.dp))
                Spacer(modifier = Modifier.width(2.dp))
                Text("Reminded", fontSize = 9.5.sp, color = MedicalGreenDark)
              }
            }
          }

          Button(
            onClick = onQueue,
            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF5E35B1)),
            shape = RoundedCornerShape(4.dp),
            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
            modifier = Modifier.height(28.dp)
          ) {
            Icon(Icons.Default.Queue, contentDescription = null, modifier = Modifier.size(12.dp))
            Spacer(modifier = Modifier.width(3.dp))
            Text("Queue Today", fontSize = 10.sp, fontWeight = FontWeight.Bold)
          }
        }
      }
    }
  }
}

private fun launchPhoneCall(context: Context, phone: String) {
  try {
    val cleanPhone = phone.replace(Regex("[^0-9+]"), "")
    val intent = Intent(Intent.ACTION_DIAL).apply {
      data = Uri.parse("tel:$cleanPhone")
    }
    context.startActivity(intent)
  } catch (e: Exception) {
    Toast.makeText(context, "Could not open phone dialer: ${e.message}", Toast.LENGTH_SHORT).show()
  }
}

private fun launchSmsReminder(context: Context, patient: Patient) {
  try {
    val cleanPhone = patient.phone.replace(Regex("[^0-9+]"), "")
    val reason = if (patient.followUpReason.isNotBlank()) patient.followUpReason else "ရက်ချိန်း ပြန်လည်ပြသခြင်း"
    val dueDate = patient.followUpDueDate ?: "မကြာမီ"
    val message = "မင်္ဂလာပါ ${patient.name}၊ “ရွှေခေတ်” (Shwe Khit Clinic) မှ ရက်ချိန်းပြန်ပြသရန် အသိပေးအပ်ပါသည်။ ရက်စွဲ: $dueDate ($reason)။ အမှတ်(၁၂)၊ လမ်းမတော်လမ်း၊ မန္တလေးမြို့။ ဖုန်း: 09-421001122"

    val intent = Intent(Intent.ACTION_SENDTO).apply {
      data = Uri.parse("smsto:$cleanPhone")
      putExtra("sms_body", message)
    }
    context.startActivity(intent)
  } catch (e: Exception) {
    Toast.makeText(context, "Could not open SMS: ${e.message}", Toast.LENGTH_SHORT).show()
  }
}
