package com.example.service.notification

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.data.ClinicDataPersistence
import com.example.model.Patient
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class FollowUpAlarmReceiver : BroadcastReceiver() {
  override fun onReceive(context: Context, intent: Intent?) {
    // 1. Reschedule for next day 8:30 AM
    ClinicNotificationHelper.scheduleDailyFollowUpAlarm(context)

    // 2. Check for patients due today who haven't been reminded yet
    try {
      val patients = ClinicDataPersistence.loadPatients(context) ?: emptyList()
      val vaccines = ClinicDataPersistence.loadVaccines(context) ?: emptyList()
      val todayStr = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date())

      fun parseDueIso(raw: String?, baseDateStr: String? = null): String? {
        val trimmed = raw?.trim().orEmpty()
        if (trimmed.isBlank() || trimmed.contains("Completed", ignoreCase = true) || trimmed.contains("အကြိမ်ပြည့်ပြီး")) return null
        val norm = trimmed
          .replace('၀', '0').replace('၁', '1').replace('၂', '2').replace('၃', '3').replace('၄', '4')
          .replace('၅', '5').replace('၆', '6').replace('၇', '7').replace('၈', '8').replace('၉', '9')
        Regex("""\b(\d{4}-\d{2}-\d{2})\b""").find(norm)?.groupValues?.getOrNull(1)?.let { return it }
        val dmy = Regex("""\b(\d{1,2})[/.\-](\d{1,2})[/.\-](\d{2,4})\b""").find(norm)
        if (dmy != null) {
          val d = dmy.groupValues[1].toIntOrNull()?.coerceIn(1, 31) ?: return null
          val m = dmy.groupValues[2].toIntOrNull()?.coerceIn(1, 12) ?: return null
          val rawY = dmy.groupValues[3].toIntOrNull() ?: return null
          val y = if (rawY < 100) 2000 + rawY else rawY
          return String.format(Locale.US, "%04d-%02d-%02d", y, m, d)
        }
        val numMatch = Regex("""(\d+)""").find(norm)?.groupValues?.getOrNull(1)?.toIntOrNull()
        val lower = norm.lowercase(Locale.US)
        val daysToAdd = when {
          lower.contains("year") || norm.contains("နှစ်") -> (numMatch ?: 1) * 365
          lower.contains("month") || norm.contains("လ") -> (numMatch ?: 1) * 30
          lower.contains("week") || norm.contains("ပတ်") -> (numMatch ?: 1) * 7
          lower.contains("day") || norm.contains("ရက်") -> numMatch ?: 0
          else -> 0
        }
        if (daysToAdd > 0) {
          val cal = java.util.Calendar.getInstance()
          val baseNorm = baseDateStr?.trim().orEmpty()
            .replace('၀', '0').replace('၁', '1').replace('၂', '2').replace('၃', '3').replace('၄', '4')
            .replace('၅', '5').replace('၆', '6').replace('၇', '7').replace('၈', '8').replace('၉', '9')
          if (baseNorm.isNotBlank()) {
            listOf("dd/MM/yyyy", "yyyy-MM-dd").forEach { fmt ->
              try {
                val parsed = SimpleDateFormat(fmt, Locale.US).parse(baseNorm.take(10))
                if (parsed != null) cal.time = parsed
              } catch (_: Exception) {}
            }
          }
          cal.add(java.util.Calendar.DAY_OF_YEAR, daysToAdd)
          return SimpleDateFormat("yyyy-MM-dd", Locale.US).format(cal.time)
        }
        return null
      }

      val todayCheckedInHns = patients
        .filter { it.registrationDate == todayStr && it.hn.isNotBlank() }
        .map { it.hn.trim().lowercase(Locale.US) }
        .toSet()

      val duePatients = patients.filter { p ->
        val isoDue = parseDueIso(p.followUpDueDate)
        val alreadyCheckedIn = p.hn.isNotBlank() && p.hn.trim().lowercase(Locale.US) in todayCheckedInHns && p.registrationDate != todayStr
        isoDue == todayStr && !p.isReminderSent && !alreadyCheckedIn
      }
      val patientById = patients.associateBy { it.id }
      val latestVaccines = vaccines
        .mapIndexed { idx, v ->
          val linked = patientById[v.patientId]
            ?: patients.filter { it.name.equals(v.patientName, ignoreCase = true) }.maxByOrNull { it.registrationDate }
          val hnKey = linked?.hn?.trim()?.lowercase(Locale.US).orEmpty()
          val patKey = if (hnKey.isNotBlank() && hnKey != "walk-in") "hn:$hnKey" else "id:${v.patientId}"
          val vacNameKey = v.vaccineName.trim().lowercase(Locale.US).substringBefore("(").trim()
          val givenIso = parseDueIso(v.dateAdministered.ifBlank { v.givenDate }) ?: (linked?.registrationDate ?: "")
          val doseOrd = Regex("""(\d+)""").find(v.doseNumber)?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 0
          Triple(patKey to vacNameKey, v, Triple(givenIso, doseOrd, idx))
        }
        .groupBy { it.first }
        .values
        .mapNotNull { grp ->
          grp.maxWithOrNull(compareBy({ it.third.first }, { it.third.second }, { it.third.third }))?.second
        }

      val dueVaccines = latestVaccines.filter { v ->
        if (v.isReminderSent) return@filter false
        val effectiveGiven = v.dateAdministered.ifBlank { v.givenDate }
        val isoNext = parseDueIso(v.nextDueDate, effectiveGiven)
        val vacGivenIso = parseDueIso(effectiveGiven) ?: ""
        val linkedPat = patients.find { it.id == v.patientId }
        val alreadyCheckedIn = linkedPat != null && linkedPat.hn.isNotBlank() &&
          linkedPat.hn.trim().lowercase(Locale.US) in todayCheckedInHns &&
          vacGivenIso != todayStr
        isoNext == todayStr && !alreadyCheckedIn && duePatients.none { p -> p.id == v.patientId }
      }

      val totalDue = duePatients.size + dueVaccines.size
      if (totalDue > 0) {
        val patLines = duePatients.map { "• ${it.name} (${it.hn}) - ${it.phone}" }
        val vacLines = dueVaccines.map { "• [ကာကွယ်ဆေး] ${it.patientName} (${it.vaccineName} ${it.doseNumber})" }
        val combined = patLines + vacLines
        val preview = combined.take(4).joinToString("\n")
        val more = if (combined.size > 4) "\n... နှင့် အခြား ${combined.size - 4} ဦး" else ""
        ClinicNotificationHelper.showFollowUpNotification(context, totalDue, "$preview$more")
      }
    } catch (e: Exception) {
      e.printStackTrace()
    }
  }
}
