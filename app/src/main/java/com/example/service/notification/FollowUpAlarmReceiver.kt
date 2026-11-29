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

      val dateRegex = Regex("""\b(\d{4}-\d{2}-\d{2})\b""")
      val duePatients = patients.filter { p ->
        val rawDue = p.followUpDueDate?.trim().orEmpty()
        val isoDue = if (rawDue.contains("Completed", ignoreCase = true) || rawDue.contains("အကြိမ်ပြည့်ပြီး")) null
                     else dateRegex.find(rawDue)?.groupValues?.getOrNull(1)
        isoDue == todayStr && !p.isReminderSent
      }
      val dueVaccines = vaccines.filter { v ->
        val rawNext = v.nextDueDate?.trim().orEmpty()
        val isoNext = if (rawNext.contains("Completed", ignoreCase = true) || rawNext.contains("အကြိမ်ပြည့်ပြီး")) null
                      else dateRegex.find(rawNext)?.groupValues?.getOrNull(1)
        isoNext == todayStr && duePatients.none { p -> p.id == v.patientId }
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
