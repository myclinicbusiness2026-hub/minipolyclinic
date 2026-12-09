package com.example.ui.screens
import com.example.ui.components.ClinicOutlinedTextField

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.*
import com.example.ui.screens.treatment.TreatmentCard
import com.example.ui.screens.treatment.TreatmentRoute
import com.example.ui.screens.treatment.TreatmentStatus
import com.example.ui.theme.*
import com.example.viewmodel.ClinicViewModel
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.*

enum class LogDateFilter(val label: String, val myanmarLabel: String) {
  ALL("All Time", "အားလုံး"),
  TODAY("Today", "ယနေ့"),
  THIS_WEEK("This Week", "ယခုအပတ်"),
  THIS_MONTH("This Month", "ယခုလ")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AuditLogsScreen(
  viewModel: ClinicViewModel
) {
  val auditLogs by viewModel.auditLogs.collectAsState()
  val patients by viewModel.patients.collectAsState()
  val consultations by viewModel.consultations.collectAsState()
  val invoices by viewModel.invoices.collectAsState()
  val treatmentCards by viewModel.treatmentCards.collectAsState()
  val medicines by viewModel.medicines.collectAsState()

  var activeMainTab by remember { mutableIntStateOf(0) } // 0 = Audit & Edits, 1 = Per-Patient Usage Details
  var searchQuery by remember { mutableStateOf("") }
  var selectedModuleFilter by remember { mutableStateOf("ALL") }
  var selectedUsageCategoryFilter by remember { mutableStateOf("ALL") } // ALL, CONSUMABLE, INJECTION, ORAL, TOPICAL, PROCEDURE
  var selectedDateFilter by remember { mutableStateOf(LogDateFilter.ALL) }

  val currencyFmt = remember { NumberFormat.getNumberInstance(Locale.US) }
  val calendar = remember { Calendar.getInstance() }

  // Date boundaries
  val now = System.currentTimeMillis()
  val startOfToday = remember(now) {
    calendar.timeInMillis = now
    calendar.set(Calendar.HOUR_OF_DAY, 0)
    calendar.set(Calendar.MINUTE, 0)
    calendar.set(Calendar.SECOND, 0)
    calendar.set(Calendar.MILLISECOND, 0)
    calendar.timeInMillis
  }
  val startOfWeek = remember(startOfToday) {
    calendar.timeInMillis = startOfToday
    calendar.set(Calendar.DAY_OF_WEEK, calendar.firstDayOfWeek)
    calendar.timeInMillis
  }
  val startOfMonth = remember(startOfToday) {
    calendar.timeInMillis = startOfToday
    calendar.set(Calendar.DAY_OF_MONTH, 1)
    calendar.timeInMillis
  }

  // Filtered Logs (Exclude routine Cashier payment checkouts; show only edits, returns, stock changes & deletions)
  val filteredLogs = remember(auditLogs, searchQuery, selectedModuleFilter, selectedDateFilter) {
    auditLogs.filter { log ->
      val isRoutineInvoicePayment = log.module == AuditModule.BILLING.displayName &&
        (log.reason.contains("ငွေကောက်ခံပြီးစီး") || log.details.startsWith("ငွေရှင်းပြီးစီးမှု"))
      if (isRoutineInvoicePayment) return@filter false

      // Module filter
      val matchesModule = when (selectedModuleFilter) {
        "ALL" -> true
        "WASTAGE" -> log.actionType == AuditActionType.WASTAGE_WRITE_OFF.displayName
        "INVENTORY" -> log.module == AuditModule.INVENTORY.displayName
        "BILLING" -> log.module == AuditModule.BILLING.displayName
        "PATIENT" -> log.module == AuditModule.PATIENT.displayName
        else -> true
      }

      // Date filter
      val matchesDate = when (selectedDateFilter) {
        LogDateFilter.ALL -> true
        LogDateFilter.TODAY -> log.timestamp >= startOfToday
        LogDateFilter.THIS_WEEK -> log.timestamp >= startOfWeek
        LogDateFilter.THIS_MONTH -> log.timestamp >= startOfMonth
      }

      // Search query
      val matchesSearch = if (searchQuery.isBlank()) true else {
        log.targetName.contains(searchQuery, ignoreCase = true) ||
          log.operatorName.contains(searchQuery, ignoreCase = true) ||
          log.reason.contains(searchQuery, ignoreCase = true) ||
          log.details.contains(searchQuery, ignoreCase = true)
      }

      matchesModule && matchesDate && matchesSearch
    }
  }

  // Aggregate stats
  val totalWastageCount = auditLogs.count { it.actionType == AuditActionType.WASTAGE_WRITE_OFF.displayName }
  val totalWastageCost = auditLogs
    .filter { it.actionType == AuditActionType.WASTAGE_WRITE_OFF.displayName }
    .sumOf { it.costAmount }

  val todayIso = remember(startOfToday) { SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(startOfToday)) }
  val weekIso = remember(startOfWeek) { SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(startOfWeek)) }
  val monthIso = remember(startOfMonth) { SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(startOfMonth)) }

  fun dateMatchesIso(dateStr: String): Boolean {
    val d = dateStr.take(10)
    if (d.isBlank()) return selectedDateFilter == LogDateFilter.ALL
    return when (selectedDateFilter) {
      LogDateFilter.ALL -> true
      LogDateFilter.TODAY -> d == todayIso
      LogDateFilter.THIS_WEEK -> d >= weekIso
      LogDateFilter.THIS_MONTH -> d >= monthIso
    }
  }

  val patientUsageGroups = remember(
    patients, consultations, invoices, treatmentCards, medicines,
    selectedDateFilter, selectedUsageCategoryFilter, searchQuery
  ) {
    buildPatientAuditUsageGroups(
      patients = patients,
      consultations = consultations,
      invoices = invoices,
      treatmentCards = treatmentCards,
      medicines = medicines,
      dateFilter = { dateMatchesIso(it) },
      categoryFilter = selectedUsageCategoryFilter,
      searchQuery = searchQuery
    )
  }

  Column(
    modifier = Modifier
      .fillMaxSize()
      .background(BackgroundSurface)
      .padding(if (android.content.res.Resources.getSystem().displayMetrics.widthPixels < 1100) 10.dp else 16.dp),
    verticalArrangement = Arrangement.spacedBy(10.dp)
  ) {
    // 1. Top Header Banner (Responsive Mobile & Tablet)
    Card(
      shape = RoundedCornerShape(10.dp),
      colors = CardDefaults.cardColors(containerColor = PureWhite),
      elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
      BoxWithConstraints(
        modifier = Modifier
          .fillMaxWidth()
          .padding(14.dp)
      ) {
        val isCompact = maxWidth < 600.dp

        @Composable
        fun HeaderTitleBlock(modifier: Modifier = Modifier) {
          Row(modifier = modifier, verticalAlignment = Alignment.CenterVertically) {
            Box(
              modifier = Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(MedicalGreenDark),
              contentAlignment = Alignment.Center
            ) {
              Icon(Icons.Default.HistoryEdu, contentDescription = null, tint = PureWhite, modifier = Modifier.size(22.dp))
            }
            Spacer(modifier = Modifier.width(10.dp))
            Column {
              Text(
                "Audit & Activity Logs (လုပ်ငန်းမှတ်တမ်းချုပ်)",
                fontWeight = FontWeight.Bold,
                fontSize = if (isCompact) 14.sp else 16.sp,
                color = DarkGrayText
              )
              Text(
                "ဆေးခန်းအတွင်း အပြောင်းအလဲများနှင့် ဆေးဝါးအသုံး/အလေအလွင့် မှတ်တမ်းများ",
                fontSize = if (isCompact) 10.sp else 11.sp,
                color = SlateMuted
              )
            }
          }
        }

        @Composable
        fun SummaryBadgesRow(modifier: Modifier = Modifier) {
          Row(modifier = modifier, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Surface(
              modifier = if (isCompact) Modifier.weight(1f) else Modifier,
              shape = RoundedCornerShape(6.dp),
              color = SoftGreenContainer,
              border = BorderStroke(0.8.dp, MedicalGreen.copy(alpha = 0.4f))
            ) {
              Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)) {
                Text("မှတ်တမ်းစုစုပေါင်း", fontSize = 9.sp, color = MedicalGreenDark)
                Text("${auditLogs.size} ခု", fontWeight = FontWeight.Bold, fontSize = 12.sp, color = MedicalGreenDark)
              }
            }
            Surface(
              modifier = if (isCompact) Modifier.weight(1.3f) else Modifier,
              shape = RoundedCornerShape(6.dp),
              color = Color(0xFFFFFBEB),
              border = BorderStroke(0.8.dp, Color(0xFFFDE68A))
            ) {
              Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)) {
                Text("ဆေးဝါးလေလွင့်/အသုံး", fontSize = 9.sp, color = Color(0xFF92400E))
                Text(
                  "${currencyFmt.format(totalWastageCost.toInt())} Ks ($totalWastageCount ကြိမ်)",
                  fontWeight = FontWeight.Bold,
                  fontSize = 11.5.sp,
                  color = Color(0xFF92400E)
                )
              }
            }
          }
        }

        if (isCompact) {
          Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(10.dp)
          ) {
            HeaderTitleBlock(Modifier.fillMaxWidth())
            SummaryBadgesRow(Modifier.fillMaxWidth())
          }
        } else {
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
          ) {
            HeaderTitleBlock(Modifier.weight(1f))
            Spacer(modifier = Modifier.width(12.dp))
            SummaryBadgesRow()
          }
        }
      }
    }

    // 1.5 Top Mode Switch: Audit & Stock Edits vs Per-Patient Itemized Usage Details
    Surface(
      shape = RoundedCornerShape(8.dp),
      color = Color(0xFFE2E8F0),
      modifier = Modifier.fillMaxWidth()
    ) {
      Row(modifier = Modifier.padding(3.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        listOf(
          0 to "စာရင်းအပြောင်းအလဲ Logs (${filteredLogs.size})",
          1 to "လူနာတစ်ဦးချင်း အသုံးစာရင်း (${patientUsageGroups.size})"
        ).forEach { (idx, label) ->
          val sel = activeMainTab == idx
          Surface(
            modifier = Modifier
              .weight(1f)
              .clip(RoundedCornerShape(6.dp))
              .clickable { activeMainTab = idx },
            color = if (sel) PureWhite else Color.Transparent,
            shadowElevation = if (sel) 1.dp else 0.dp
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 8.dp, vertical = 7.dp),
              horizontalArrangement = Arrangement.Center,
              verticalAlignment = Alignment.CenterVertically
            ) {
              Icon(
                if (idx == 0) Icons.Default.FactCheck else Icons.Default.Inventory,
                contentDescription = null,
                tint = if (sel) MedicalGreenDark else SlateMedium,
                modifier = Modifier.size(14.dp)
              )
              Spacer(modifier = Modifier.width(5.dp))
              Text(
                label,
                fontSize = 10.5.sp,
                fontWeight = if (sel) FontWeight.Bold else FontWeight.Medium,
                color = if (sel) MedicalGreenDark else SlateDark,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
              )
            }
          }
        }
      }
    }

    // 2. Search & Filter Bar
    Card(
      shape = RoundedCornerShape(10.dp),
      colors = CardDefaults.cardColors(containerColor = PureWhite),
      elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
      ) {
        // Search Input
        ClinicOutlinedTextField(
          value = searchQuery,
          onValueChange = { searchQuery = it },
          placeholder = {
            Text(
              if (activeMainTab == 1) "လူနာအမည်၊ HN၊ 3cc Syringe, Scalp Vein, Tramadol စသည် ရှာရန်..."
              else "ဆေးအမည်၊ ပြုလုပ်သူ၊ အကြောင်းပြချက်မှတ်ချက် ရှာဖွေရန်...",
              fontSize = 11.5.sp
            )
          },
          leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(18.dp), tint = SlateMedium) },
          trailingIcon = {
            if (searchQuery.isNotEmpty()) {
              IconButton(onClick = { searchQuery = "" }) {
                Icon(Icons.Default.Close, contentDescription = "Clear", modifier = Modifier.size(16.dp))
              }
            }
          },
          modifier = Modifier.fillMaxWidth(),
          shape = RoundedCornerShape(8.dp),
          singleLine = true
        )

        // Category / Module Filter Chips + Date Filter Chips
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
          horizontalArrangement = Arrangement.spacedBy(6.dp),
          verticalAlignment = Alignment.CenterVertically
        ) {
          if (activeMainTab == 0) {
            Text("ကဏ္ဍ:", fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = SlateDark)

            val moduleOptions = listOf(
              "ALL" to "အားလုံး (All)",
              "WASTAGE" to "ဆေးဝါးအသုံး/အလေအလွင့် (Wastage)",
              "INVENTORY" to "စတော့ (Inventory)",
              "BILLING" to "ပြေစာပြင်ဆင်မှု (Invoice Edits)",
              "PATIENT" to "လူနာမှတ်တမ်း (Patient)"
            )

            moduleOptions.forEach { (key, label) ->
              val isSelected = selectedModuleFilter == key
              FilterChip(
                selected = isSelected,
                onClick = { selectedModuleFilter = key },
                label = { Text(label, fontSize = 10.sp) },
                colors = FilterChipDefaults.filterChipColors(
                  selectedContainerColor = if (key == "WASTAGE") Color(0xFFD97706) else MedicalGreenDark,
                  selectedLabelColor = PureWhite
                )
              )
            }
          } else {
            Text("အမျိုးအစား:", fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = SlateDark)

            val usageCatOptions = listOf(
              "ALL" to "အားလုံး (All)",
              "CONSUMABLE" to "Consumables (3cc/Scalp Vein)",
              "INJECTION" to "ထိုးဆေး/IV (Injections)",
              "ORAL" to "သောက်ဆေး (Oral Rx)",
              "TOPICAL" to "လိမ်း/ခတ်ဆေး (Topical)",
              "PROCEDURE" to "ကုသမှု (Procedure)"
            )

            usageCatOptions.forEach { (key, label) ->
              val isSelected = selectedUsageCategoryFilter == key
              FilterChip(
                selected = isSelected,
                onClick = { selectedUsageCategoryFilter = key },
                label = { Text(label, fontSize = 10.sp) },
                colors = FilterChipDefaults.filterChipColors(
                  selectedContainerColor = MedicalGreenDark,
                  selectedLabelColor = PureWhite
                )
              )
            }
          }

          Spacer(modifier = Modifier.width(8.dp))
          Text("ရက်စွဲ:", fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = SlateDark)

          LogDateFilter.entries.forEach { dateFilter ->
            val isSelected = selectedDateFilter == dateFilter
            FilterChip(
              selected = isSelected,
              onClick = { selectedDateFilter = dateFilter },
              label = { Text(dateFilter.myanmarLabel, fontSize = 10.sp) },
              colors = FilterChipDefaults.filterChipColors(
                selectedContainerColor = SkyBlueDark,
                selectedLabelColor = PureWhite
              )
            )
          }
        }
      }
    }

    // 3. Content List (Tab 0 = Audit Edits & Wastage Logs | Tab 1 = Per-Patient Itemized Usage)
    if (activeMainTab == 1) {
      if (patientUsageGroups.isEmpty()) {
        Box(
          modifier = Modifier
            .fillMaxWidth()
            .weight(1f)
            .clip(RoundedCornerShape(10.dp))
            .background(PureWhite),
          contentAlignment = Alignment.Center
        ) {
          Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
          ) {
            Icon(Icons.Default.Inventory, contentDescription = null, modifier = Modifier.size(48.dp), tint = SlateLight)
            Text(
              "ရွေးချယ်ထားသော ကာလအတွင်း လူနာအသုံးစာရင်း မတွေ့ရှိပါ",
              color = SlateMuted,
              fontSize = 12.sp,
              fontWeight = FontWeight.Medium
            )
          }
        }
      } else {
        val totalPeriodMeds = patientUsageGroups.sumOf { it.medicineTotal }
        val totalPeriodCons = patientUsageGroups.sumOf { it.consumableTotal }
        val totalPeriodBilled = patientUsageGroups.sumOf { it.netBilledTotal }
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
          Surface(modifier = Modifier.weight(1f), shape = RoundedCornerShape(6.dp), color = SoftGreenContainer) {
            Column(modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)) {
              Text("ဆေးဝါးစုစုပေါင်း", fontSize = 8.5.sp, color = MedicalGreenDark)
              Text("${currencyFmt.format(totalPeriodMeds.toInt())} Ks", fontWeight = FontWeight.Bold, fontSize = 11.5.sp, color = MedicalGreenDark)
            }
          }
          Surface(modifier = Modifier.weight(1f), shape = RoundedCornerShape(6.dp), color = Color(0xFFDBEAFE)) {
            Column(modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)) {
              Text("Consumables စုစုပေါင်း", fontSize = 8.5.sp, color = Color(0xFF1E40AF))
              Text("${currencyFmt.format(totalPeriodCons.toInt())} Ks", fontWeight = FontWeight.Bold, fontSize = 11.5.sp, color = Color(0xFF1E40AF))
            }
          }
          Surface(modifier = Modifier.weight(1f), shape = RoundedCornerShape(6.dp), color = Color(0xFFFEF3C7)) {
            Column(modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)) {
              Text("စုစုပေါင်း ကျသင့်ငွေ", fontSize = 8.5.sp, color = Color(0xFF92400E))
              Text("${currencyFmt.format(totalPeriodBilled.toInt())} Ks", fontWeight = FontWeight.Bold, fontSize = 11.5.sp, color = Color(0xFF92400E))
            }
          }
        }

        LazyColumn(
          modifier = Modifier
            .fillMaxWidth()
            .weight(1f),
          verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
          items(patientUsageGroups, key = { it.groupKey }) { group ->
            PatientAuditUsageCard(
              group = group,
              currencyFmt = currencyFmt,
              initiallyExpanded = searchQuery.isNotBlank() || patientUsageGroups.size <= 3
            )
          }
        }
      }
    } else if (filteredLogs.isEmpty()) {
      Box(
        modifier = Modifier
          .fillMaxWidth()
          .weight(1f)
          .clip(RoundedCornerShape(10.dp))
          .background(PureWhite),
        contentAlignment = Alignment.Center
      ) {
        Column(
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
          Icon(Icons.Default.FactCheck, contentDescription = null, modifier = Modifier.size(48.dp), tint = SlateLight)
          Text(
            if (auditLogs.isEmpty()) "မှတ်တမ်းတင်ထားသော စာရင်းအပြောင်းအလဲများ မရှိသေးပါ"
            else "ရှာဖွေမှုနှင့် ကိုက်ညီသော မှတ်တမ်း မတွေ့ရှိပါ",
            color = SlateMuted,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium
          )
        }
      }
    } else {
      LazyColumn(
        modifier = Modifier
          .fillMaxWidth()
          .weight(1f),
        verticalArrangement = Arrangement.spacedBy(8.dp)
      ) {
        items(filteredLogs, key = { it.id }) { log ->
          AuditLogItemCard(log = log, currencyFmt = currencyFmt)
        }
      }
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AuditLogItemCard(
  log: AuditLogEntry,
  currencyFmt: NumberFormat
) {
  val isWastage = log.actionType == AuditActionType.WASTAGE_WRITE_OFF.displayName
  val borderColor = if (isWastage) Color(0xFFFDE68A) else BorderGrey
  val badgeBg = if (isWastage) Color(0xFFFEF3C7) else SoftGreenContainer
  val badgeColor = if (isWastage) Color(0xFF92400E) else MedicalGreenDark

  Card(
    shape = RoundedCornerShape(8.dp),
    colors = CardDefaults.cardColors(containerColor = PureWhite),
    border = BorderStroke(0.8.dp, borderColor),
    elevation = CardDefaults.cardElevation(defaultElevation = 0.5.dp),
    modifier = Modifier.fillMaxWidth()
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(12.dp),
      verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
      // 1. Header Row (Module badge, Action badge, Date/Time, Operator - wraps cleanly on mobile)
      FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalArrangement = Arrangement.spacedBy(4.dp)
      ) {
        Row(
          horizontalArrangement = Arrangement.spacedBy(6.dp),
          verticalAlignment = Alignment.CenterVertically
        ) {
          Surface(
            shape = RoundedCornerShape(4.dp),
            color = badgeBg
          ) {
            Text(
              log.actionType,
              color = badgeColor,
              fontWeight = FontWeight.Bold,
              fontSize = 9.5.sp,
              modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
            )
          }

          Surface(
            shape = RoundedCornerShape(4.dp),
            color = BgLightGray
          ) {
            Text(
              log.module,
              color = SlateDark,
              fontSize = 9.sp,
              modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
            )
          }
        }

        // Timestamp & Operator
        Row(verticalAlignment = Alignment.CenterVertically) {
          Icon(Icons.Default.Schedule, contentDescription = null, modifier = Modifier.size(12.dp), tint = SlateMuted)
          Spacer(modifier = Modifier.width(3.dp))
          Text(log.formattedDate, fontSize = 9.5.sp, color = SlateMuted)
          Spacer(modifier = Modifier.width(8.dp))
          Icon(Icons.Default.Person, contentDescription = null, modifier = Modifier.size(12.dp), tint = SlateMuted)
          Spacer(modifier = Modifier.width(3.dp))
          Text("${log.operatorName} (${log.operatorRole})", fontSize = 9.5.sp, fontWeight = FontWeight.Bold, color = SlateDark)
        }
      }

      // 2. Target Item & Details
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text(
            log.targetName,
            fontWeight = FontWeight.Bold,
            fontSize = 12.5.sp,
            color = DarkGrayText
          )
          if (log.details.isNotBlank()) {
            Text(
              log.details,
              fontSize = 10.5.sp,
              color = SlateMedium
            )
          }
        }

        if (log.costAmount > 0.0) {
          Surface(
            shape = RoundedCornerShape(4.dp),
            color = Color(0xFFFFFBEB),
            border = BorderStroke(0.6.dp, Color(0xFFFDE68A))
          ) {
            Text(
              "ကျသင့်တန်ဖိုး: ${currencyFmt.format(log.costAmount.toInt())} Ks",
              fontSize = 10.sp,
              fontWeight = FontWeight.Bold,
              color = Color(0xFFB45309),
              modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
            )
          }
        }
      }

      // 3. Highlighted Mandatory Reason Box
      Surface(
        shape = RoundedCornerShape(6.dp),
        color = Color(0xFFF8FAFC),
        border = BorderStroke(0.6.dp, Color(0xFFE2E8F0)),
        modifier = Modifier.fillMaxWidth()
      ) {
        Row(
          modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
          verticalAlignment = Alignment.Top
        ) {
          Icon(
            Icons.Default.Comment,
            contentDescription = null,
            tint = if (isWastage) Color(0xFFD97706) else SkyBlueDark,
            modifier = Modifier.size(14.dp).padding(top = 1.dp)
          )
          Spacer(modifier = Modifier.width(6.dp))
          Column {
            Text(
              "အကြောင်းပြချက် / မှတ်ချက် (Remark):",
              fontSize = 9.sp,
              fontWeight = FontWeight.Bold,
              color = SlateDark
            )
            Text(
              log.reason.ifBlank { "မှတ်ချက်မရှိ" },
              fontSize = 10.5.sp,
              fontWeight = FontWeight.Medium,
              color = if (log.reason.isNotBlank()) DarkGrayText else SlateMuted
            )
          }
        }
      }
    }
  }
}

private data class PatientUsageAuditLine(
  val date: String,
  val itemName: String,
  val categoryKey: String, // "CONSUMABLE", "INJECTION", "ORAL", "TOPICAL", "PROCEDURE"
  val categoryLabel: String,
  val detailText: String,
  val qtyDisplay: String,
  val unitPrice: Double,
  val totalCost: Double,
  val isExternal: Boolean = false
)

private data class PatientAuditUsageGroup(
  val groupKey: String,
  val patientName: String,
  val patientHn: String,
  val patientPhone: String,
  val latestDate: String,
  val items: List<PatientUsageAuditLine>,
  val medicineTotal: Double,
  val consumableTotal: Double,
  val netBilledTotal: Double,
  val totalPaid: Double
)

private fun buildPatientAuditUsageGroups(
  patients: List<Patient>,
  consultations: List<ConsultationRecord>,
  invoices: List<Invoice>,
  treatmentCards: List<TreatmentCard>,
  medicines: List<Medicine>,
  dateFilter: (String) -> Boolean,
  categoryFilter: String,
  searchQuery: String
): List<PatientAuditUsageGroup> {
  val medById = medicines.associateBy { it.id }
  val medByNameLower = medicines.associateBy { it.name.trim().lowercase(Locale.US) }
  val patientById = patients.associateBy { it.id }

  fun isTopicalForm(name: String, medId: String): Boolean {
    val med = medById[medId] ?: medByNameLower[name.trim().lowercase(Locale.US)]
    if (med?.effectiveMedicineType.equals("Topical", true)) return true
    val lower = "${name} ${med?.dosageForm ?: ""}".lowercase(Locale.US)
    return listOf("cream", "ointment", "oint", "gel", "lotion", "drop", "spray", "inhaler", "balm", "topical", "shampoo", "liniment", "gargle", "paste")
      .any { lower.contains(it) }
  }

  fun classifyInvoiceItem(name: String, category: String, isProcedure: Boolean, medId: String): Pair<String, String> {
    val med = medById[medId] ?: medByNameLower[name.trim().lowercase(Locale.US)]
    val lower = name.lowercase(Locale.US)
    val looksConsumable = category.contains("Consumable", true) ||
      med?.effectiveMedicineType.equals("Consumables", true) ||
      listOf("syringe", "3cc", "5cc", "10cc", "scalp vein", "cannula", "needle", "glove", "gauze", "cotton", "plaster", "micropore", "betadine", "povidone", "wfi", "infusion set", "butterfly", "swab", "dressing pack")
        .any { lower.contains(it) }
    if (looksConsumable) return "CONSUMABLE" to "Consumable"
    if (isProcedure || category.equals("Procedure", true)) return "PROCEDURE" to "Procedure"
    if (med?.effectiveMedicineType.equals("Injection", true) || lower.startsWith("inj") || lower.contains("amp") || lower.contains("vial") || lower.contains("iv ") || lower.contains("im ")) {
      return "INJECTION" to "Injection / IV"
    }
    if (isTopicalForm(name, medId)) return "TOPICAL" to "Topical"
    return "ORAL" to "Oral Rx"
  }

  fun resolveGroupKey(patientId: String, patientHn: String, patientName: String): String {
    val pat = patientById[patientId]
    val hn = (patientHn.ifBlank { pat?.hn ?: "" }).trim()
    return if (hn.isNotBlank() && !hn.equals("WALK-IN", true)) {
      "HN:${hn.uppercase(Locale.US)}"
    } else if (patientId.isNotBlank() && patientId != "WALK-IN") {
      "ID:$patientId"
    } else {
      "NAME:${patientName.ifBlank { "Walk-in" }.trim().lowercase(Locale.US)}"
    }
  }

  val linesByGroup = linkedMapOf<String, MutableList<PatientUsageAuditLine>>()
  val metaByGroup = linkedMapOf<String, Triple<String, String, String>>() // name, hn, phone
  val rxDedupeKeys = mutableSetOf<String>()
  val cardCoveredDatesAndNames = mutableSetOf<String>()

  fun ensureGroupMeta(key: String, patId: String, fallbackName: String, fallbackHn: String) {
    val pat = patientById[patId]
    val cur = metaByGroup[key]
    val bestName = (pat?.name ?: fallbackName).ifBlank { cur?.first ?: "Patient" }
    val bestHn = (pat?.hn ?: fallbackHn).ifBlank { cur?.second ?: "" }
    val bestPhone = (pat?.phone ?: "").ifBlank { cur?.third ?: "" }
    metaByGroup[key] = Triple(bestName, bestHn, bestPhone)
  }

  // 1. Consultations -> Oral & Topical Prescriptions
  consultations.forEach { consult ->
    val d = consult.timestamp.take(10)
    if (!dateFilter(d)) return@forEach
    val key = resolveGroupKey(consult.patientId, consult.patientHn, consult.patientName)
    ensureGroupMeta(key, consult.patientId, consult.patientName, consult.patientHn)
    consult.prescriptions.forEach { drug ->
      val itemName = drug.name.ifBlank { drug.medicineName }.trim()
      if (itemName.isNotBlank()) {
        rxDedupeKeys.add("${key}|${d}|${itemName.lowercase(Locale.US)}")
        val isTopical = isTopicalForm(itemName, drug.medicineId)
        val catKey = if (isTopical) "TOPICAL" else "ORAL"
        val catLabel = when {
          drug.isStopped -> "STOP Rx"
          drug.isExternal || drug.isCst -> if (isTopical) "External Topical" else "External Rx"
          isTopical -> "Topical"
          else -> "Oral Rx"
        }
        val meta = listOfNotNull(
          drug.dosage.takeIf { it.isNotBlank() },
          drug.frequency.takeIf { it.isNotBlank() },
          drug.duration.takeIf { it.isNotBlank() }
        ).joinToString(" • ")
        linesByGroup.getOrPut(key) { mutableListOf() }.add(
          PatientUsageAuditLine(
            date = d,
            itemName = itemName,
            categoryKey = catKey,
            categoryLabel = catLabel,
            detailText = meta,
            qtyDisplay = drug.quantity.toString(),
            unitPrice = if (drug.isExternal || drug.isCst || drug.isStopped) 0.0 else drug.unitPrice,
            totalCost = if (drug.isExternal || drug.isCst || drug.isStopped) 0.0 else drug.unitPrice * drug.quantity,
            isExternal = drug.isExternal || drug.isCst || drug.isStopped
          )
        )
      }
    }
  }

  // 2. Treatment Cards -> Injections, Cocktails & Consumables (3cc Syringe, Scalp Vein, Cannula, Gauze, etc.)
  treatmentCards.forEach { tc ->
    val key = resolveGroupKey(tc.patientId, tc.patientHn, tc.patientName)
    ensureGroupMeta(key, tc.patientId, tc.patientName, tc.patientHn)
    val completedSessions = tc.sessions.filter { it.status == TreatmentStatus.COMPLETED }
    val seenHalfDates = mutableSetOf<String>()
    if (completedSessions.isNotEmpty()) {
      completedSessions.forEach { sess ->
        val sessDate = (sess.administeredAt?.take(10) ?: sess.scheduledDate).ifBlank { tc.prescribedDate }
        if (!dateFilter(sessDate)) return@forEach
        val isSessPrepaid = sess.isPrepaid || tc.isPrepaidFullCourse
        if (tc.isCocktail && tc.cocktailItems.isNotEmpty()) {
          val isTrulyExternal = tc.isPatientSupplied || (!sess.isClinicMed && !isSessPrepaid)
          tc.cocktailItems.forEach { cItem ->
            cardCoveredDatesAndNames.add("${key}|${sessDate}|${cItem.name.lowercase(Locale.US)}")
            val isHalf = cItem.dosage.contains("0.5") || cItem.dosage.contains("½") || cItem.dosage.contains("1/2")
            linesByGroup.getOrPut(key) { mutableListOf() }.add(
              PatientUsageAuditLine(
                date = sessDate,
                itemName = cItem.name,
                categoryKey = "INJECTION",
                categoryLabel = "${tc.routeDisplay} #${sess.sessionNumber}",
                detailText = listOfNotNull(
                  cItem.dosage.takeIf { it.isNotBlank() },
                  "Cocktail",
                  if (!isTrulyExternal && isSessPrepaid) "Prepaid in Inv" else null
                ).joinToString(" • "),
                qtyDisplay = if (isHalf) "0.5" else cItem.quantity.toString(),
                unitPrice = if (isTrulyExternal) 0.0 else cItem.unitPrice,
                totalCost = if (isTrulyExternal) 0.0 else cItem.totalPrice,
                isExternal = isTrulyExternal
              )
            )
          }
        } else if (tc.medicationName.isNotBlank() && tc.route != TreatmentRoute.DRESSING) {
          cardCoveredDatesAndNames.add("${key}|${sessDate}|${tc.medicationName.lowercase(Locale.US)}")
          val isHalf = tc.dosage.contains("0.5") || tc.dosage.contains("½") || tc.dosage.contains("1/2")
          val isSameDaySplitSecond = isHalf && !seenHalfDates.add(sessDate) && sess.medicationFee <= 0.0
          val isTrulyExternal = tc.isPatientSupplied || (!sess.isClinicMed && !isSessPrepaid && !isSameDaySplitSecond)
          val resolvedMedFee = when {
            isTrulyExternal || isSameDaySplitSecond -> 0.0
            sess.medicationFee > 0.0 -> sess.medicationFee
            else -> tc.medicationFee
          }
          linesByGroup.getOrPut(key) { mutableListOf() }.add(
            PatientUsageAuditLine(
              date = sessDate,
              itemName = tc.medicationName,
              categoryKey = "INJECTION",
              categoryLabel = "${tc.routeDisplay} #${sess.sessionNumber}",
              detailText = listOfNotNull(
                tc.dosage.takeIf { it.isNotBlank() },
                sess.administeredBy.takeIf { it.isNotBlank() }?.let { "By $it" },
                when {
                  !isTrulyExternal && isSameDaySplitSecond -> "Shared Vial"
                  !isTrulyExternal && isSessPrepaid -> "Prepaid in Inv"
                  else -> null
                }
              ).joinToString(" • "),
              qtyDisplay = if (isHalf) "0.5" else "1",
              unitPrice = resolvedMedFee,
              totalCost = resolvedMedFee,
              isExternal = isTrulyExternal
            )
          )
        }
        sess.consumables.forEach { cons ->
          cardCoveredDatesAndNames.add("${key}|${sessDate}|${cons.name.lowercase(Locale.US)}")
          linesByGroup.getOrPut(key) { mutableListOf() }.add(
            PatientUsageAuditLine(
              date = sessDate,
              itemName = cons.name,
              categoryKey = "CONSUMABLE",
              categoryLabel = "Consumable",
              detailText = "${tc.routeDisplay} #${sess.sessionNumber} (${tc.medicationName})",
              qtyDisplay = cons.quantity.toString(),
              unitPrice = cons.unitPrice,
              totalCost = cons.totalPrice
            )
          )
        }
      }
    } else if (!tc.isDiscontinued && dateFilter(tc.prescribedDate)) {
      if (tc.isCocktail && tc.cocktailItems.isNotEmpty()) {
        tc.cocktailItems.forEach { cItem ->
          val isHalf = cItem.dosage.contains("0.5") || cItem.dosage.contains("½") || cItem.dosage.contains("1/2")
          linesByGroup.getOrPut(key) { mutableListOf() }.add(
            PatientUsageAuditLine(
              date = tc.prescribedDate,
              itemName = cItem.name,
              categoryKey = "INJECTION",
              categoryLabel = "${tc.routeDisplay} (Ordered)",
              detailText = listOfNotNull(cItem.dosage.takeIf { it.isNotBlank() }, "Cocktail").joinToString(" • "),
              qtyDisplay = if (isHalf) "0.5" else cItem.quantity.toString(),
              unitPrice = if (tc.isPatientSupplied) 0.0 else cItem.unitPrice,
              totalCost = if (tc.isPatientSupplied) 0.0 else cItem.totalPrice,
              isExternal = tc.isPatientSupplied
            )
          )
        }
      } else if (tc.medicationName.isNotBlank() && tc.route != TreatmentRoute.DRESSING) {
        val isHalf = tc.dosage.contains("0.5") || tc.dosage.contains("½") || tc.dosage.contains("1/2")
        linesByGroup.getOrPut(key) { mutableListOf() }.add(
          PatientUsageAuditLine(
            date = tc.prescribedDate,
            itemName = tc.medicationName,
            categoryKey = "INJECTION",
            categoryLabel = "${tc.routeDisplay} (Ordered)",
            detailText = tc.dosage,
            qtyDisplay = if (isHalf) "0.5" else "1",
            unitPrice = if (tc.isPatientSupplied) 0.0 else tc.medicationFee,
            totalCost = if (tc.isPatientSupplied) 0.0 else tc.medicationFee,
            isExternal = tc.isPatientSupplied
          )
        )
      }
      tc.consumables.forEach { cons ->
        linesByGroup.getOrPut(key) { mutableListOf() }.add(
          PatientUsageAuditLine(
            date = tc.prescribedDate,
            itemName = cons.name,
            categoryKey = "CONSUMABLE",
            categoryLabel = "Consumable (Ordered)",
            detailText = "${tc.routeDisplay} • ${tc.medicationName}",
            qtyDisplay = cons.quantity.toString(),
            unitPrice = cons.unitPrice,
            totalCost = cons.totalPrice
          )
        )
      }
    }
  }

  // 3. Invoices -> Direct / Add-on Pharmacy, Consumables, Procedures, Walk-In Items + Totals
  val billedByGroup = mutableMapOf<String, Double>()
  val paidByGroup = mutableMapOf<String, Double>()
  invoices.forEach { inv ->
    val d = inv.createdAt.take(10)
    if (!dateFilter(d)) return@forEach
    val patHn = patientById[inv.patientId]?.hn ?: ""
    val key = resolveGroupKey(inv.patientId, patHn, inv.patientName)
    ensureGroupMeta(key, inv.patientId, inv.patientName, patHn)
    billedByGroup[key] = (billedByGroup[key] ?: 0.0) + inv.totalAmount
    if (inv.isPaid) {
      val collected = if (inv.paidAmount > 0.0) minOf(inv.paidAmount, inv.totalAmount) else inv.totalAmount
      paidByGroup[key] = (paidByGroup[key] ?: 0.0) + collected
    }
    inv.items.forEach { item ->
      val isDocFee = item.name.contains("Documentation Fee", ignoreCase = true) ||
        item.name.contains("Document Fee", ignoreCase = true)
      if (!isDocFee) {
        val dedupe = "${key}|${d}|${item.name.lowercase(Locale.US)}"
        if (!rxDedupeKeys.contains(dedupe) && !cardCoveredDatesAndNames.contains(dedupe)) {
          val (catKey, catLabel) = classifyInvoiceItem(item.name, item.category, item.isProcedure, item.medicineId)
          linesByGroup.getOrPut(key) { mutableListOf() }.add(
            PatientUsageAuditLine(
              date = d,
              itemName = item.name,
              categoryKey = catKey,
              categoryLabel = catLabel,
              detailText = "Invoice ${inv.invoiceNumber}",
              qtyDisplay = item.quantity.toString(),
              unitPrice = item.unitPrice,
              totalCost = item.totalPrice
            )
          )
        }
      }
    }
  }

  val q = searchQuery.trim()
  return linesByGroup.mapNotNull { (key, rawLines) ->
    val meta = metaByGroup[key] ?: Triple("Patient", "", "")
    val filteredByCategory = if (categoryFilter == "ALL") rawLines else rawLines.filter { it.categoryKey == categoryFilter }
    if (filteredByCategory.isEmpty()) return@mapNotNull null

    val patMatches = q.isBlank() ||
      meta.first.contains(q, ignoreCase = true) ||
      meta.second.contains(q, ignoreCase = true) ||
      meta.third.contains(q, ignoreCase = true)
    val itemMatches = if (q.isBlank() || patMatches) filteredByCategory else {
      filteredByCategory.filter {
        it.itemName.contains(q, ignoreCase = true) ||
          it.categoryLabel.contains(q, ignoreCase = true) ||
          it.detailText.contains(q, ignoreCase = true)
      }
    }
    if (itemMatches.isEmpty()) return@mapNotNull null

    val sortedLines = itemMatches.sortedByDescending { it.date }
    val medTotal = sortedLines.filter { it.categoryKey in listOf("INJECTION", "ORAL", "TOPICAL") }.sumOf { it.totalCost }
    val consTotal = sortedLines.filter { it.categoryKey == "CONSUMABLE" }.sumOf { it.totalCost }
    val lineSum = sortedLines.sumOf { it.totalCost }
    PatientAuditUsageGroup(
      groupKey = key,
      patientName = meta.first,
      patientHn = meta.second,
      patientPhone = meta.third,
      latestDate = sortedLines.maxOfOrNull { it.date } ?: "",
      items = sortedLines,
      medicineTotal = medTotal,
      consumableTotal = consTotal,
      netBilledTotal = billedByGroup[key] ?: lineSum,
      totalPaid = paidByGroup[key] ?: 0.0
    )
  }.sortedByDescending { it.latestDate }
}

@Composable
private fun PatientAuditUsageCard(
  group: PatientAuditUsageGroup,
  currencyFmt: NumberFormat,
  initiallyExpanded: Boolean
) {
  var expanded by remember(group.groupKey) { mutableStateOf(initiallyExpanded) }
  Card(
    shape = RoundedCornerShape(8.dp),
    colors = CardDefaults.cardColors(containerColor = PureWhite),
    border = BorderStroke(0.9.dp, BorderGrey),
    modifier = Modifier.fillMaxWidth()
  ) {
    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .clip(RoundedCornerShape(6.dp))
          .clickable { expanded = !expanded },
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(group.patientName, fontWeight = FontWeight.Bold, fontSize = 12.5.sp, color = DarkGrayText, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (group.patientHn.isNotBlank()) {
              Surface(shape = RoundedCornerShape(4.dp), color = BgLightGray) {
                Text(group.patientHn, fontSize = 9.sp, fontWeight = FontWeight.Bold, color = SlateDark, modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp))
              }
            }
          }
          Text(
            "${group.items.size} items • Latest: ${group.latestDate} • Med: ${currencyFmt.format(group.medicineTotal.toInt())} Ks • Cons: ${currencyFmt.format(group.consumableTotal.toInt())} Ks",
            fontSize = 9.5.sp,
            color = SlateMedium
          )
        }
        Column(horizontalAlignment = Alignment.End) {
          Text(
            "${currencyFmt.format(group.netBilledTotal.toInt())} Ks",
            fontSize = 12.sp,
            fontWeight = FontWeight.ExtraBold,
            color = MedicalGreenDark
          )
          Icon(
            if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
            contentDescription = null,
            tint = SlateMedium,
            modifier = Modifier.size(18.dp)
          )
        }
      }

      if (expanded) {
        HorizontalDivider(color = BorderGray.copy(alpha = 0.5f), thickness = 0.6.dp)
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
          group.items.forEach { item ->
            val (badgeBg, badgeFg) = when (item.categoryKey) {
              "CONSUMABLE" -> Color(0xFFDBEAFE) to Color(0xFF1E40AF)
              "INJECTION" -> Color(0xFFF3E8FF) to Color(0xFF6B21A8)
              "TOPICAL" -> Color(0xFFFEF3C7) to Color(0xFF92400E)
              "PROCEDURE" -> Color(0xFFE0F2FE) to Color(0xFF0369A1)
              else -> SoftGreenContainer to MedicalGreenDark
            }
            Surface(
              modifier = Modifier.fillMaxWidth(),
              shape = RoundedCornerShape(6.dp),
              color = if (item.categoryKey == "CONSUMABLE") Color(0xFFF8FAFF) else Color(0xFFFAFAFA),
              border = BorderStroke(0.5.dp, BorderGray.copy(alpha = 0.5f))
            ) {
              Row(
                modifier = Modifier
                  .fillMaxWidth()
                  .padding(horizontal = 8.dp, vertical = 5.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
              ) {
                Column(modifier = Modifier.weight(1f)) {
                  Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Surface(shape = RoundedCornerShape(3.dp), color = badgeBg) {
                      Text(
                        item.categoryLabel,
                        fontSize = 8.sp,
                        fontWeight = FontWeight.Bold,
                        color = badgeFg,
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                      )
                    }
                    Text(item.itemName, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = DarkGrayText)
                  }
                  val sub = listOfNotNull(item.date.takeIf { it.isNotBlank() }, item.detailText.takeIf { it.isNotBlank() }).joinToString(" • ")
                  if (sub.isNotBlank()) {
                    Text(sub, fontSize = 9.sp, color = SlateMedium)
                  }
                }
                Spacer(modifier = Modifier.width(6.dp))
                Column(horizontalAlignment = Alignment.End) {
                  Text(
                    if (!item.isExternal && item.unitPrice > 0) "${currencyFmt.format(item.unitPrice.toInt())} x ${item.qtyDisplay}"
                    else "x${item.qtyDisplay}",
                    fontSize = 9.5.sp,
                    color = SlateDark
                  )
                  Text(
                    when {
                      item.isExternal -> "External / FOC"
                      item.totalCost <= 0.0 && item.detailText.contains("Shared Vial") -> "Shared Vial (0 Ks)"
                      else -> "${currencyFmt.format(item.totalCost.toInt())} Ks"
                    },
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (item.isExternal) SlateMuted else MedicalGreenDark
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
