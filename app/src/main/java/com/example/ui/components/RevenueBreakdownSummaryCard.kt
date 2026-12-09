package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.model.DoctorServiceRevenueSplit
import com.example.model.InvoicePharmacyAuditLine
import com.example.ui.theme.*
import java.text.NumberFormat

/**
 * Shared 4-category Clinic Financial Breakdown Card (Consultation, Service, Pharmacy COGS, Pharmacy Profit)
 * with category-specific FOC/Discount indicators directly beneath each bucket.
 * Lab revenues are intentionally excluded and tracked independently.
 */
@Composable
fun RevenueBreakdownSummaryCard(
  split: DoctorServiceRevenueSplit,
  currencyFmt: NumberFormat,
  modifier: Modifier = Modifier,
  selectedPeriodKey: String? = null,
  onSelectPeriodKey: ((String) -> Unit)? = null,
  isCollapsible: Boolean = false,
  isExpanded: Boolean = true,
  onToggleExpand: (() -> Unit)? = null,
  onInspectPharmacyProfit: (() -> Unit)? = null
) {
  val profitInt = split.pharmacyProfit.toInt()
  val profitPositive = split.pharmacyProfit >= 0.0
  val profitColor = if (profitPositive) MedicalGreenDark else StatusCritical
  val profitPrefix = if (profitInt > 0) "+" else ""

  Surface(
    modifier = modifier,
    shape = RoundedCornerShape(8.dp),
    color = PureWhite,
    border = BorderStroke(0.8.dp, MedicalGreen.copy(alpha = 0.45f))
  ) {
    Column(modifier = Modifier.padding(horizontal = 8.dp, vertical = 7.dp)) {
      // Top Summary Bar: Net Total & Total FOC/Discount (+ optional expand toggle)
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .then(
            if (isCollapsible && onToggleExpand != null) {
              Modifier.clickable { onToggleExpand() }
            } else Modifier
          ),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          modifier = Modifier.weight(1f)
        ) {
          Icon(
            Icons.Default.MonetizationOn,
            contentDescription = null,
            tint = OceanGreenPrimary,
            modifier = Modifier.size(14.dp)
          )
          Spacer(modifier = Modifier.width(4.dp))
          Text(
            text = "တကယ်ရငွေ: ${currencyFmt.format(split.totalNetIncome.toInt())} Ks",
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            color = OceanGreenPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
          )
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
          val totalDiscInt = split.totalDiscount.toInt()
          Surface(
            shape = RoundedCornerShape(4.dp),
            color = if (totalDiscInt > 0) RedLight else SoftLightGray
          ) {
            Text(
              text = if (totalDiscInt > 0) "FOC/လျှော့: -${currencyFmt.format(totalDiscInt)} Ks" else "FOC: 0 Ks",
              fontSize = 9.sp,
              fontWeight = FontWeight.SemiBold,
              color = if (totalDiscInt > 0) StatusCritical else SlateMuted,
              modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp),
              maxLines = 1
            )
          }
          if (isCollapsible && onToggleExpand != null) {
            Spacer(modifier = Modifier.width(3.dp))
            Icon(
              imageVector = if (isExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
              contentDescription = "Toggle breakdown",
              tint = SlateMedium,
              modifier = Modifier.size(16.dp)
            )
          }
        }
      }

      if (!isExpanded) return@Column

      // Optional Date Period Filter Bar (Today / Month / All)
      if (selectedPeriodKey != null && onSelectPeriodKey != null) {
        Spacer(modifier = Modifier.height(5.dp))
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(6.dp),
          verticalAlignment = Alignment.CenterVertically
        ) {
          Text(
            text = "ကာလ:",
            fontSize = 9.5.sp,
            color = SlateMedium,
            fontWeight = FontWeight.SemiBold
          )
          listOf(
            "TODAY" to "ဒီနေ့",
            "MONTH" to "ဒီလ",
            "ALL" to "အားလုံး"
          ).forEach { (key, label) ->
            val selected = selectedPeriodKey == key
            Box(
              modifier = Modifier
                .clip(RoundedCornerShape(4.dp))
                .background(if (selected) MedicalGreen else SoftLightGray)
                .clickable { onSelectPeriodKey(key) }
                .padding(horizontal = 8.dp, vertical = 3.dp)
            ) {
              Text(
                text = label,
                fontSize = 9.5.sp,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                color = if (selected) PureWhite else DarkGrayText
              )
            }
          }
        }
      }

      HorizontalDivider(
        modifier = Modifier.padding(vertical = 6.dp),
        color = BorderGrey,
        thickness = 0.6.dp
      )

      // 4-Way Revenue/Cost/Profit Breakdown (4 columns on wide screens, 2x2 grid on phones)
      BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        val isWide = maxWidth >= 640.dp

        @Composable
        fun consultationTile(mod: Modifier) {
          BreakdownMetricTile(
            title = "ဆရာဝန်ကြည့်ခ",
            valueText = "${currencyFmt.format(split.netConsultation.toInt())} Ks",
            subLabel = "FOC/လျှော့ငွေ:",
            subValueText = if (split.consultationDiscount > 0.5) {
              "-${currencyFmt.format(split.consultationDiscount.toInt())} Ks"
            } else "0 Ks",
            subValueColor = if (split.consultationDiscount > 0.5) StatusWarning else SlateMuted,
            icon = Icons.Default.MedicalServices,
            accentColor = MedicalGreenDark,
            containerColor = SoftGreenContainer.copy(alpha = 0.45f),
            modifier = mod
          )
        }

        @Composable
        fun serviceTile(mod: Modifier) {
          BreakdownMetricTile(
            title = "ဝန်ဆောင်ခ",
            valueText = "${currencyFmt.format(split.netService.toInt())} Ks",
            subLabel = "FOC/လျှော့ငွေ:",
            subValueText = if (split.serviceDiscount > 0.5) {
              "-${currencyFmt.format(split.serviceDiscount.toInt())} Ks"
            } else "0 Ks",
            subValueColor = if (split.serviceDiscount > 0.5) StatusWarning else SlateMuted,
            icon = Icons.Default.MedicalInformation,
            accentColor = SkyBlueDark,
            containerColor = SkyBlueLight.copy(alpha = 0.45f),
            modifier = mod
          )
        }

        @Composable
        fun pharmacyCostTile(mod: Modifier) {
          BreakdownMetricTile(
            title = "ဆေးဖိုးအရင်း",
            valueText = "${currencyFmt.format(split.pharmacyCost.toInt())} Ks",
            subLabel = "ဆေးရောင်းရငွေ:",
            subValueText = "${currencyFmt.format(split.netPharmacy.toInt())} Ks",
            subValueColor = SkyBlueDark,
            icon = Icons.Default.AccountBalance,
            accentColor = SlateDark,
            containerColor = SoftLightGray,
            modifier = mod
          )
        }

        @Composable
        fun pharmacyProfitTile(mod: Modifier) {
          BreakdownMetricTile(
            title = if (onInspectPharmacyProfit != null) "ဆေးဖိုးအမြတ်ငွေ (စစ်ရန်)" else "ဆေးဖိုးအမြတ်ငွေ",
            valueText = "$profitPrefix${currencyFmt.format(profitInt)} Ks",
            subLabel = "ဆေး FOC/လျှော့:",
            subValueText = if (split.pharmacyDiscount > 0.5) {
              "-${currencyFmt.format(split.pharmacyDiscount.toInt())} Ks"
            } else "0 Ks",
            subValueColor = if (split.pharmacyDiscount > 0.5) StatusCritical else SlateMuted,
            icon = if (profitPositive) Icons.Default.TrendingUp else Icons.Default.TrendingDown,
            accentColor = profitColor,
            containerColor = if (profitPositive) SoftGreenContainer.copy(alpha = 0.35f) else RedLight.copy(alpha = 0.6f),
            modifier = if (onInspectPharmacyProfit != null) {
              mod.clip(RoundedCornerShape(6.dp)).clickable { onInspectPharmacyProfit() }
            } else mod
          )
        }

        if (isWide) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
          ) {
            consultationTile(Modifier.weight(1f))
            serviceTile(Modifier.weight(1f))
            pharmacyCostTile(Modifier.weight(1f))
            pharmacyProfitTile(Modifier.weight(1f))
          }
        } else {
          Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(6.dp)
          ) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
              consultationTile(Modifier.weight(1f))
              serviceTile(Modifier.weight(1f))
            }
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
              pharmacyCostTile(Modifier.weight(1f))
              pharmacyProfitTile(Modifier.weight(1f))
            }
          }
        }
      }
    }
  }
}

@Composable
private fun BreakdownMetricTile(
  title: String,
  valueText: String,
  subLabel: String,
  subValueText: String,
  subValueColor: Color,
  icon: ImageVector,
  accentColor: Color,
  containerColor: Color,
  modifier: Modifier = Modifier
) {
  Surface(
    modifier = modifier,
    shape = RoundedCornerShape(6.dp),
    color = containerColor,
    border = BorderStroke(0.6.dp, BorderGrey)
  ) {
    Column(
      modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
      verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
      Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(
          imageVector = icon,
          contentDescription = null,
          tint = accentColor,
          modifier = Modifier.size(12.dp)
        )
        Spacer(modifier = Modifier.width(4.dp))
        Text(
          text = title,
          fontSize = 9.5.sp,
          fontWeight = FontWeight.SemiBold,
          color = SlateMedium,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis
        )
      }

      Text(
        text = valueText,
        fontSize = 12.sp,
        fontWeight = FontWeight.Bold,
        color = accentColor,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis
      )

      HorizontalDivider(color = BorderGrey.copy(alpha = 0.7f), thickness = 0.5.dp)

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
      ) {
        Text(
          text = subLabel,
          fontSize = 8.5.sp,
          color = SlateMedium,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis
        )
        Text(
          text = subValueText,
          fontSize = 9.sp,
          fontWeight = FontWeight.SemiBold,
          color = subValueColor,
          maxLines = 1
        )
      }
    }
  }
}

/**
 * Interactive audit modal showing per-invoice pharmacy revenue, COGS, discounts, and net profit
 * (sorted from negative/lowest profit first) so the owner can pinpoint exact causes of losses.
 */
@Composable
fun PharmacyProfitInspectorDialog(
  auditLines: List<InvoicePharmacyAuditLine>,
  currencyFmt: NumberFormat,
  periodLabel: String,
  onDismiss: () -> Unit
) {
  val lossCount = remember(auditLines) { auditLines.count { it.pharmacyProfit < 0.0 } }
  val totalProfit = remember(auditLines) { auditLines.sumOf { it.pharmacyProfit } }

  Dialog(
    onDismissRequest = onDismiss,
    properties = DialogProperties(usePlatformDefaultWidth = false)
  ) {
    Surface(
      modifier = Modifier
        .fillMaxWidth(0.95f)
        .fillMaxHeight(0.86f),
      shape = RoundedCornerShape(12.dp),
      color = PureWhite,
      border = BorderStroke(1.dp, BorderGrey)
    ) {
      Column(modifier = Modifier.fillMaxSize().padding(12.dp)) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically
        ) {
          Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
            Icon(Icons.Default.Analytics, contentDescription = null, tint = MedicalGreenDark, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Column {
              Text(
                "ဆေးဖိုးအရင်းနှင့် အမြတ် စစ်ဆေးရန်",
                fontSize = 13.5.sp,
                fontWeight = FontWeight.Bold,
                color = DarkGrayText
              )
              Text(
                "$periodLabel • ပြေစာ ${auditLines.size} ခု (အရှုံး: $lossCount ခု)",
                fontSize = 10.sp,
                color = if (lossCount > 0) StatusCritical else SlateMedium,
                fontWeight = FontWeight.Medium
              )
            }
          }
          IconButton(onClick = onDismiss, modifier = Modifier.size(28.dp)) {
            Icon(Icons.Default.Close, contentDescription = "Close", tint = SlateMedium)
          }
        }

        Spacer(modifier = Modifier.height(6.dp))

        val prefix = if (totalProfit > 0) "+" else ""
        Surface(
          modifier = Modifier.fillMaxWidth(),
          shape = RoundedCornerShape(6.dp),
          color = if (totalProfit >= 0) SoftGreenContainer else RedLight
        ) {
          Text(
            text = "စုစုပေါင်း ဆေးဖိုးအမြတ်: $prefix${currencyFmt.format(totalProfit.toInt())} Ks",
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            color = if (totalProfit >= 0) MedicalGreenDark else StatusCritical,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
          )
        }

        Spacer(modifier = Modifier.height(8.dp))

        if (auditLines.isEmpty()) {
          Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text("ဤကာလအတွင်း ဆေးဝါးရောင်းရငွေ ဘောင်ချာမရှိသေးပါ", fontSize = 11.sp, color = SlateMedium)
          }
        } else {
          LazyColumn(
            modifier = Modifier.fillMaxWidth().weight(1f),
            verticalArrangement = Arrangement.spacedBy(6.dp)
          ) {
            items(auditLines, key = { it.invoiceId }) { line ->
              val isLoss = line.pharmacyProfit < 0.0
              val pInt = line.pharmacyProfit.toInt()
              val pPrefix = if (pInt > 0) "+" else ""
              var isExpanded by remember(line.invoiceId) { mutableStateOf(isLoss) }
              Surface(
                modifier = Modifier
                  .fillMaxWidth()
                  .clip(RoundedCornerShape(8.dp))
                  .clickable { isExpanded = !isExpanded },
                shape = RoundedCornerShape(8.dp),
                color = if (isLoss) RedLight.copy(alpha = 0.45f) else BackgroundSurface,
                border = BorderStroke(0.8.dp, if (isLoss) StatusCritical.copy(alpha = 0.45f) else BorderGrey)
              ) {
                Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                  Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                  ) {
                    Column(modifier = Modifier.weight(1f)) {
                      Text(
                        "${line.receiptNumber} • ${line.patientName}",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = DarkGrayText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                      )
                      Text(line.dateString, fontSize = 9.sp, color = SlateMuted)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                      Text(
                        "$pPrefix${currencyFmt.format(pInt)} Ks",
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (isLoss) StatusCritical else MedicalGreenDark
                      )
                      Spacer(modifier = Modifier.width(3.dp))
                      Icon(
                        imageVector = if (isExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                        contentDescription = "Details",
                        tint = SlateMedium,
                        modifier = Modifier.size(16.dp)
                      )
                    }
                  }
                  HorizontalDivider(color = BorderGrey.copy(alpha = 0.5f), thickness = 0.5.dp)
                  Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                  ) {
                    Text(
                      "ရောင်း: ${currencyFmt.format(line.netPharmacy.toInt())} Ks",
                      fontSize = 9.5.sp,
                      color = SkyBlueDark,
                      fontWeight = FontWeight.SemiBold
                    )
                    Text(
                      "အရင်း: ${currencyFmt.format(line.pharmacyCost.toInt())} Ks",
                      fontSize = 9.5.sp,
                      color = SlateDark,
                      fontWeight = FontWeight.SemiBold
                    )
                    val discText = if (line.pharmacyDiscount > 0.5) "-${currencyFmt.format(line.pharmacyDiscount.toInt())} Ks" else "0 Ks"
                    Text(
                      "လျှော့: $discText",
                      fontSize = 9.5.sp,
                      color = if (line.pharmacyDiscount > 0.5) StatusCritical else SlateMuted,
                      fontWeight = FontWeight.SemiBold
                    )
                  }
                  if (line.overallDiscountShare > 0.5) {
                    Text(
                      "• Overall/Shortfall မှ ခွဲတမ်းလျှော့ငွေ: -${currencyFmt.format(line.overallDiscountShare.toInt())} Ks ပါဝင်သည်",
                      fontSize = 8.5.sp,
                      color = StatusWarning
                    )
                  }

                  if (isExpanded) {
                    HorizontalDivider(color = BorderGrey.copy(alpha = 0.4f), thickness = 0.5.dp)
                    line.diagnosticNote?.let { note ->
                      Surface(
                        shape = RoundedCornerShape(4.dp),
                        color = StatusCriticalContainer.copy(alpha = 0.7f),
                        modifier = Modifier.fillMaxWidth()
                      ) {
                        Text(
                          text = "⚠️ $note",
                          fontSize = 8.8.sp,
                          fontWeight = FontWeight.SemiBold,
                          color = StatusCritical,
                          modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp)
                        )
                      }
                    }
                    if (line.billedItemLines.isNotEmpty()) {
                      Text(
                        "ဘောင်ချာထဲမှ ပစ္စည်း/ဝန်ဆောင်ခ (ရောင်းစာရင်း):",
                        fontSize = 8.8.sp,
                        fontWeight = FontWeight.Bold,
                        color = SkyBlueDark
                      )
                      line.billedItemLines.forEach { bLine ->
                        Text(bLine, fontSize = 8.5.sp, color = DarkGrayText)
                      }
                    }
                    if (line.costBreakdownLines.isNotEmpty()) {
                      Spacer(modifier = Modifier.height(2.dp))
                      Text(
                        "ဆေးဖိုးအရင်း (COGS) တွက်ချက်မှု:",
                        fontSize = 8.8.sp,
                        fontWeight = FontWeight.Bold,
                        color = SlateDark
                      )
                      line.costBreakdownLines.forEach { cLine ->
                        Text(
                          cLine,
                          fontSize = 8.5.sp,
                          color = if (cLine.contains("⚠️") || cLine.contains("⛔")) StatusCritical else SlateMedium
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
  }
}
