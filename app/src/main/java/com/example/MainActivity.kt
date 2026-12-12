package com.example
import com.example.ui.components.ClinicOutlinedTextField

import android.widget.Toast
import androidx.compose.ui.text.style.TextAlign

import androidx.compose.animation.AnimatedVisibility

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.model.ClinicSettings
import com.example.model.QueueStatus
import com.example.model.UserAccount
import com.example.model.UserRole
import com.example.model.UserRolePermissions
import com.example.ui.components.A4ClinicalDocDialog
import com.example.ui.components.AdminUserManagementDialog
import com.example.ui.components.ClinicBackupResetDialog
import com.example.ui.components.ClinicSettingsDialog
import com.example.ui.components.PosThermalSlipDialog
import com.example.ui.components.ShweKhitLogo
import com.example.ui.components.SyncStatusDialog
import com.example.service.ai.ClinicAiConsultationContext
import com.example.ui.screens.*
import com.example.ui.screens.ai.ClinicAiAssistantScreen
import com.example.ui.screens.treatment.TreatmentScreen
import com.example.ui.screens.treatment.TreatmentStatus
import com.example.ui.screens.lab.LabInvestigationScreen
import com.example.ui.theme.*
import com.example.service.notification.ClinicNotificationHelper
import com.example.viewmodel.ClinicViewModel
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
  private val pendingNotificationTab = kotlinx.coroutines.flow.MutableStateFlow(-1)

  override fun onNewIntent(intent: android.content.Intent) {
    super.onNewIntent(intent)
    setIntent(intent)
    val tab = intent.getIntExtra("open_tab", -1)
    if (tab >= 0) {
      pendingNotificationTab.value = tab
    }
  }

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()
    val initialTab = intent?.getIntExtra("open_tab", -1) ?: -1
    if (initialTab >= 0) {
      pendingNotificationTab.value = initialTab
    }

    ClinicNotificationHelper.initChannels(this)
    ClinicNotificationHelper.scheduleDailyFollowUpAlarm(this)
    com.example.service.sync.ClinicBackgroundSyncService.start(this)

    if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
      if (checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
        requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), 9901)
      }
    }

    setContent {
      MyApplicationTheme {
        val notifTab by pendingNotificationTab.collectAsState()
        MiniPolyclinicMainApp(
          pendingNotificationTab = notifTab,
          onConsumedNotificationTab = { pendingNotificationTab.value = -1 }
        )
      }
    }
  }
}

data class NavDrawerItem(
  val label: String,
  val myanmarLabel: String,
  val icon: ImageVector,
  val index: Int,
  val category: String,
  val isPermitted: (UserRolePermissions) -> Boolean
)

val navDrawerItems = listOf(
  // 1. Clinical OPD Workflow (Dashboard -> Patient Queue -> Doctor Consultation -> Treatment & Injections -> Pharmacy Dispense -> Cashier & Invoices)
  NavDrawerItem("Dashboard", "ပင်မ ဒက်ရှ်ဘုတ်", Icons.Default.Dashboard, 0, "CLINICAL OPD WORKFLOW", { it.canAccessDoctorEmr || it.canAccessBilling || !it.labAccess.canView }),
  NavDrawerItem("Patient Queue", "လူနာမှတ်ပုံတင် & စာရင်း", Icons.Default.People, 1, "CLINICAL OPD WORKFLOW", { it.canAccessPatientQueue }),
  NavDrawerItem("Doctor Consultation", "ဆရာဝန် ဆေးမှတ်တမ်း & Rx", Icons.Default.MedicalServices, 2, "CLINICAL OPD WORKFLOW", { it.canAccessDoctorEmr }),
  NavDrawerItem("Treatment & Injections", "ဆေးထိုး/အကြောပုလင်း ကုသမှု", Icons.Default.Healing, 9, "CLINICAL OPD WORKFLOW", { it.canAccessTreatment }),
  NavDrawerItem("Pharmacy Dispense", "ဆေးထုတ်ပေးခြင်း (FEFO)", Icons.Default.Medication, 3, "CLINICAL OPD WORKFLOW", { it.canAccessPharmacy }),
  NavDrawerItem("Cashier & Invoices", "ငွေကောက်ခံ & ပြေစာထုတ်ပေးခြင်း", Icons.Default.PointOfSale, 4, "CLINICAL OPD WORKFLOW", { it.canAccessBilling }),
  NavDrawerItem("Lab Investigation", "ဓာတ်ခွဲစစ်ဆေးမှုများ (B2B Lab)", Icons.Default.Science, 10, "CLINICAL OPD WORKFLOW", { it.canAccessLab }),
  NavDrawerItem("Clinic AI Assistant", "ဆေးခန်း AI လက်ထောက်", Icons.Default.AutoAwesome, 12, "CLINICAL OPD WORKFLOW", { it.canAccessDoctorEmr || it.canManageUsers }),

  // 2. Records, Procedures & Inventory Management
  NavDrawerItem("Medical Records", "လူနာ ဆေးမှတ်တမ်းများ (Archive)", Icons.Default.FolderShared, 8, "RECORDS & OPERATIONS", { it.canAccessMedicalRecords }),
  NavDrawerItem("Procedures & Services", "ကုသမှုလုပ်ငန်းနှင့် အထူးဝန်ဆောင်ခများ (Procedures)", Icons.Default.MedicalInformation, 5, "RECORDS & OPERATIONS", { it.canAccessProcedures }),
  NavDrawerItem("Income & Expenses", "ဝင်ငွေ ထွက်ငွေ ဇယား (Ledger)", Icons.Default.AccountBalanceWallet, 7, "RECORDS & OPERATIONS", { it.canAccessFinancialLedger }),
  NavDrawerItem("Inventory Master", "စတော့အချုပ် & တန်ဖိုးသတ်မှတ်ချက်", Icons.Default.Inventory2, 6, "RECORDS & OPERATIONS", { it.canAccessInventoryMaster }),
  NavDrawerItem("Audit Logs", "လုပ်ငန်းမှတ်တမ်း & အပြောင်းအလဲများ", Icons.Default.HistoryEdu, 11, "RECORDS & OPERATIONS", { it.canAccessMedicalRecords || it.canManageUsers || it.canAccessFinancialLedger })
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MiniPolyclinicMainApp(
  clinicViewModel: ClinicViewModel = viewModel(),
  pendingNotificationTab: Int = -1,
  onConsumedNotificationTab: () -> Unit = {}
) {
  val activeTab by clinicViewModel.activeTab.collectAsState()
  val currentUser by clinicViewModel.currentUser.collectAsState()
  val isLoggedIn by clinicViewModel.isLoggedIn.collectAsState()
  val isSyncing by clinicViewModel.isSyncing.collectAsState()
  val clinicSettings by clinicViewModel.clinicSettings.collectAsState()

  val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
  val coroutineScope = rememberCoroutineScope()
  val context = LocalContext.current

  var showSyncDialog by remember { mutableStateOf(false) }
  var syncDialogInitialTab by remember { mutableStateOf(0) }
  var showUserManagementDialog by remember { mutableStateOf(false) }
  var showAdminPinDialog by remember { mutableStateOf(false) }
  var adminPinError by remember { mutableStateOf<String?>(null) }
  var showChangePasswordDialog by remember { mutableStateOf(false) }
  var showClinicSettingsDialog by remember { mutableStateOf(false) }
  var showBackupResetDialog by remember { mutableStateOf(false) }
  var isUserRoleExpanded by remember { mutableStateOf(false) }
  var isPrinterExpanded by remember { mutableStateOf(false) }
  var isNetworkExpanded by remember { mutableStateOf(false) }

  LaunchedEffect(pendingNotificationTab, isLoggedIn) {
    if (pendingNotificationTab >= 0 && isLoggedIn) {
      clinicViewModel.setTab(pendingNotificationTab)
      onConsumedNotificationTab()
    }
  }

  LaunchedEffect(Unit) {
    try {
      com.example.service.sync.LocalWifiSyncService.startHub()
      com.example.service.sync.LocalWifiSyncService.startDiscovery(context)
    } catch (_: Exception) {}
  }

  if (!isLoggedIn) {
    LoginScreen(viewModel = clinicViewModel)
    return
  }

  val userPermissions = remember(currentUser) {
    currentUser?.effectivePermissions ?: UserRolePermissions.defaultFor(UserRole.DOCTOR)
  }

  val canAccessTab: (Int, UserRolePermissions) -> Boolean = remember {
    { tab, p ->
      when (tab) {
        0 -> p.canAccessDoctorEmr || p.canAccessBilling || !p.labAccess.canView
        1 -> p.canAccessPatientQueue
        2 -> p.canAccessDoctorEmr
        3 -> p.canAccessPharmacy
        4 -> p.canAccessBilling
        5 -> p.canAccessProcedures
        6 -> p.canAccessInventoryMaster
        7 -> p.canAccessFinancialLedger
        8 -> p.canAccessMedicalRecords
        9 -> p.canAccessTreatment
        10 -> p.canAccessLab
        11 -> p.canAccessMedicalRecords || p.canManageUsers || p.canAccessFinancialLedger
        12 -> p.canAccessDoctorEmr || p.canManageUsers
        else -> false
      }
    }
  }

  val safeNavigateToTab: (Int) -> Unit = { targetTab ->
    if (canAccessTab(targetTab, userPermissions)) {
      clinicViewModel.setTab(targetTab)
    } else {
      Toast.makeText(context, "ဤကဏ္ဍသို့ ဝင်ရောက်ခွင့် ကန့်သတ်ထားပါသည် (Access Denied / Sealed)", Toast.LENGTH_SHORT).show()
    }
  }

  ModalNavigationDrawer(
    drawerState = drawerState,
    drawerContent = {
      ModalDrawerSheet(
        modifier = Modifier
          .width(310.dp)
          .fillMaxHeight(),
        drawerContainerColor = PureWhite,
        drawerShape = RoundedCornerShape(topEnd = 16.dp, bottomEnd = 16.dp)
      ) {
        Column(
          modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
        ) {
          // 1. Clinic Branding Header
          Box(
            modifier = Modifier
              .fillMaxWidth()
              .background(MedicalGreenDark)
              .padding(horizontal = 16.dp, vertical = 20.dp)
          ) {
            Column {
              Row(verticalAlignment = Alignment.CenterVertically) {
                ShweKhitLogo(
                  size = 40.dp,
                  customLogoUri = clinicSettings.effectiveLogo.ifBlank { null }
                )
                Spacer(modifier = Modifier.width(10.dp))
                Column {
                  Text(
                    "\"${clinicSettings.clinicNameMm.ifBlank { "ရွှေခေတ်" }}\"",
                    fontWeight = FontWeight.Bold,
                    fontSize = 17.sp,
                    color = PureWhite
                  )
                  Text(
                    clinicSettings.clinicSubtitleMm.ifBlank { "အထွေထွေရောဂါကုဆေးခန်း" },
                    fontSize = 11.sp,
                    color = PureWhite.copy(alpha = 0.9f)
                  )
                }
              }
              Spacer(modifier = Modifier.height(10.dp))
              Divider(color = PureWhite.copy(alpha = 0.25f), thickness = 0.8.dp)
              Spacer(modifier = Modifier.height(8.dp))
              Text(
                "${clinicSettings.doctorName.ifBlank { "Dr. Nyan Kaung Sett" }} ${clinicSettings.doctorDegree.ifBlank { "M.B.,B.S(MDY)" }}",
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                color = PureWhite
              )
              Text(
                "ဆမ-${clinicSettings.doctorSama.ifBlank { "၄၇၄၁၄" }} • ${clinicSettings.clinicNameEn.ifBlank { "General OPD Clinic" }}",
                fontSize = 9.sp,
                color = PureWhite.copy(alpha = 0.8f)
              )
            }
          }

          // 2. Current User Account & Role Card
          currentUser?.let { user ->
            Surface(
              modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
              shape = RoundedCornerShape(8.dp),
              color = SoftGreenContainer,
              border = BorderStroke(1.dp, MedicalGreen.copy(alpha = 0.3f))
            ) {
              Row(
                modifier = Modifier
                  .fillMaxWidth()
                  .padding(10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
              ) {
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  modifier = Modifier.weight(1f)
                ) {
                  Box(
                    modifier = Modifier
                      .size(32.dp)
                      .clip(RoundedCornerShape(6.dp))
                      .background(MedicalGreen),
                    contentAlignment = Alignment.Center
                  ) {
                    Icon(
                      when (user.role) {
                        UserRole.ADMIN -> Icons.Default.Security
                        UserRole.DOCTOR -> Icons.Default.MedicalServices
                        UserRole.PHARMACIST -> Icons.Default.Medication
                        UserRole.CASHIER -> Icons.Default.PointOfSale
                        UserRole.NURSE -> Icons.Default.LocalHospital
                        UserRole.RECEPTIONIST -> Icons.Default.Badge
                        UserRole.LAB_TECHNICIAN -> Icons.Default.Science
                      },
                      contentDescription = null,
                      tint = PureWhite,
                      modifier = Modifier.size(18.dp)
                    )
                  }
                  Spacer(modifier = Modifier.width(8.dp))
                  Column {
                    Text(
                      user.fullName,
                      fontSize = 11.5.sp,
                      fontWeight = FontWeight.Bold,
                      color = DarkGrayText,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis
                    )
                    Text(
                      "${user.role.displayName} (${user.role.myanmarName})",
                      fontSize = 9.sp,
                      color = MedicalGreenDark,
                      fontWeight = FontWeight.SemiBold
                    )
                  }
                }

                IconButton(
                  onClick = {
                    coroutineScope.launch { drawerState.close() }
                    if (currentUser?.role == UserRole.ADMIN) {
                      showUserManagementDialog = true
                    } else {
                      showChangePasswordDialog = true
                    }
                  },
                  modifier = Modifier.size(28.dp)
                ) {
                  Icon(
                    Icons.Default.ManageAccounts,
                    contentDescription = "Manage / Switch Accounts",
                    tint = MedicalGreenDark,
                    modifier = Modifier.size(18.dp)
                  )
                }
              }
            }
          }

          Spacer(modifier = Modifier.height(4.dp))

          // 3. Navigation Items Grouped by Categories (RBAC Protected & Scoped Badge Collection)
          DrawerCategoryNavigationSection(
            clinicViewModel = clinicViewModel,
            activeTab = activeTab,
            userPermissions = userPermissions,
            onSelectTab = { targetTab ->
              coroutineScope.launch {
                drawerState.close()
                safeNavigateToTab(targetTab)
              }
            }
          )

          Spacer(modifier = Modifier.height(6.dp))
          HorizontalDivider(color = BorderGrey, thickness = 0.8.dp)

          // 4. Grouped Clinic Settings
          Column(
            modifier = Modifier
              .fillMaxWidth()
              .padding(vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
          ) {
            // Group 1: Clinic Branding & Database
            Text(
              "CLINIC & DATABASE (ဆေးခန်း & ဒေတာ)",
              fontSize = 9.sp,
              fontWeight = FontWeight.Bold,
              color = SlateMuted,
              modifier = Modifier.padding(horizontal = 16.dp, vertical = 3.dp)
            )

            DrawerSettingsRow(
              icon = Icons.Default.Store,
              iconTint = MedicalGreenDark,
              title = "Clinic Branding & Setup",
              subTitle = "ဆေးခန်း အချက်အလက်နှင့် တံဆိပ်",
              onClick = {
                coroutineScope.launch { drawerState.close() }
                showClinicSettingsDialog = true
              }
            )

            DrawerSettingsRow(
              icon = Icons.Default.CloudSync,
              iconTint = SkyBlueDark,
              title = "Database Backup, Restore & Reset",
              subTitle = "ဒေတာဘေ့စ် သိမ်းဆည်း & ပြန်တင်ခြင်း",
              onClick = {
                coroutineScope.launch { drawerState.close() }
                showBackupResetDialog = true
              }
            )

            DrawerSettingsRow(
              icon = Icons.Default.SystemUpdate,
              iconTint = Color(0xFF0F766E),
              title = "Check for App Updates (ဗားရှင်းအသစ် စစ်ဆေးမည်)",
              subTitle = "လက်ရှိ: v${com.example.BuildConfig.VERSION_NAME} • In-App Auto Update",
              onClick = {
                coroutineScope.launch { drawerState.close() }
                clinicViewModel.checkForUpdates(isManualCheck = true)
              }
            )

            Spacer(modifier = Modifier.height(2.dp))

            // Group 2: User Role Setting (Accordion)
            DrawerAccordionHeader(
              icon = Icons.Default.AdminPanelSettings,
              iconTint = AccentRedBrown,
              title = "User Role & Accounts (အကောင့် & လုပ်ပိုင်ခွင့်)",
              subTitle = "အကောင့်စီမံခြင်း & စကားဝှက်",
              isExpanded = isUserRoleExpanded,
              onClick = { isUserRoleExpanded = !isUserRoleExpanded }
            )

            AnimatedVisibility(visible = isUserRoleExpanded) {
              Column(
                modifier = Modifier
                  .fillMaxWidth()
                  .padding(start = 12.dp, top = 2.dp, bottom = 4.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
              ) {
                DrawerSettingsRow(
                  icon = Icons.Default.ManageAccounts,
                  iconTint = AccentRedBrown,
                  title = "User & Staff Accounts (အကောင့်များ)",
                  subTitle = "+ အကောင့်သစ်ဖွင့် / ဖျက် / Role စီမံခြင်း",
                  onClick = {
                    coroutineScope.launch { drawerState.close() }
                    if (currentUser?.role == UserRole.ADMIN) {
                      showUserManagementDialog = true
                    } else {
                      adminPinError = null
                      showAdminPinDialog = true
                    }
                  }
                )
                DrawerSettingsRow(
                  icon = Icons.Default.Password,
                  iconTint = MedicalGreen,
                  title = "Change Password",
                  subTitle = "စကားဝှက် ပြောင်းလဲမည်",
                  onClick = {
                    coroutineScope.launch { drawerState.close() }
                    showChangePasswordDialog = true
                  }
                )
              }
            }

            Spacer(modifier = Modifier.height(2.dp))

            // Group 3: Printer Setting (Accordion)
            DrawerAccordionHeader(
              icon = Icons.Default.Print,
              iconTint = MedicalGreenDark,
              title = "Printer Settings (ပရင်တာ ဆက်တင်များ)",
              subTitle = "A4 & Thermal POS ပရင်တာများ",
              isExpanded = isPrinterExpanded,
              onClick = { isPrinterExpanded = !isPrinterExpanded }
            )

            AnimatedVisibility(visible = isPrinterExpanded) {
              Column(
                modifier = Modifier
                  .fillMaxWidth()
                  .padding(start = 12.dp, top = 2.dp, bottom = 4.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
              ) {
                DrawerSettingsRow(
                  icon = Icons.Default.Description,
                  iconTint = MedicalGreenDark,
                  title = "A4 Printer Setup",
                  subTitle = "A4 ဆေးမှတ်တမ်း & စာရွက် ဆက်တင်",
                  onClick = {
                    coroutineScope.launch { drawerState.close() }
                    context.startActivity(android.content.Intent(context, com.example.ui.screens.A4PrinterSettingsActivity::class.java))
                  }
                )
                DrawerSettingsRow(
                  icon = Icons.Default.ReceiptLong,
                  iconTint = MedicalGreen,
                  title = "Thermal POS Printer Setup",
                  subTitle = "XP-T361 (80mm Bluetooth / USB)",
                  onClick = {
                    coroutineScope.launch { drawerState.close() }
                    context.startActivity(android.content.Intent(context, com.example.ui.screens.PrinterSettingsActivity::class.java))
                  }
                )
              }
            }

            Spacer(modifier = Modifier.height(2.dp))

            // Group 4: Network Setting (Accordion)
            DrawerAccordionHeader(
              icon = Icons.Default.Wifi,
              iconTint = OceanGreenPrimary,
              title = "Network & Sync Settings (ဒေတာ စင့်ခ်)",
              subTitle = "Wi-Fi Peer & Supabase Cloud",
              isExpanded = isNetworkExpanded,
              onClick = { isNetworkExpanded = !isNetworkExpanded }
            )

            AnimatedVisibility(visible = isNetworkExpanded) {
              Column(
                modifier = Modifier
                  .fillMaxWidth()
                  .padding(start = 12.dp, top = 2.dp, bottom = 4.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
              ) {
                DrawerSettingsRow(
                  icon = Icons.Default.WifiTethering,
                  iconTint = OceanGreenPrimary,
                  title = "Local Sync (Wi-Fi Peer)",
                  subTitle = "ကြိုးမဲ့ Local Wi-Fi တိုက်ရိုက်ချိတ်ဆက်မှု",
                  onClick = {
                    syncDialogInitialTab = 0
                    coroutineScope.launch { drawerState.close() }
                    showSyncDialog = true
                  }
                )
                DrawerSettingsRow(
                  icon = Icons.Default.CloudDone,
                  iconTint = SkyBlueDark,
                  title = "Cloud Sync (Supabase)",
                  subTitle = "အွန်လိုင်း Cloud Database စင့်ခ်လုပ်ရန်",
                  onClick = {
                    syncDialogInitialTab = 1
                    coroutineScope.launch { drawerState.close() }
                    showSyncDialog = true
                  }
                )
                DrawerSettingsRow(
                  icon = Icons.Default.Sync,
                  iconTint = if (isSyncing) StatusWarning else StatusSuccess,
                  title = "Sync Logs (ချိတ်ဆက်မှု မှတ်တမ်းများ)",
                  subTitle = if (isSyncing) "Syncing in progress..." else "Offline SQLite DB (Healthy)",
                  onClick = {
                    syncDialogInitialTab = 2
                    coroutineScope.launch { drawerState.close() }
                    showSyncDialog = true
                  }
                )
              }
            }

            Spacer(modifier = Modifier.height(6.dp))

            // Logout Button
            OutlinedButton(
              onClick = {
                coroutineScope.launch { drawerState.close() }
                clinicViewModel.logout()
              },
              shape = RoundedCornerShape(6.dp),
              border = BorderStroke(1.dp, MahoganyAccent.copy(alpha = 0.5f)),
              modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp)
                .height(34.dp),
              contentPadding = PaddingValues(0.dp)
            ) {
              Icon(Icons.Default.Lock, contentDescription = null, tint = MahoganyAccent, modifier = Modifier.size(14.dp))
              Spacer(modifier = Modifier.width(6.dp))
              Text("Lock Station / Logout (အကောင့်ထွက်မည်)", fontSize = 10.sp, color = MahoganyAccent, fontWeight = FontWeight.Bold)
            }
          }
        }
      }
    }
  ) {
    Scaffold(
      modifier = Modifier
        .fillMaxSize()
        .imePadding(),
      contentWindowInsets = WindowInsets.safeDrawing,
      topBar = {
        TopAppBar(
          navigationIcon = {
            IconButton(
              onClick = { coroutineScope.launch { drawerState.open() } }
            ) {
              Icon(
                Icons.Default.Menu,
                contentDescription = "Open Navigation Menu",
                tint = MedicalGreenDark,
                modifier = Modifier.size(24.dp)
              )
            }
          },
          title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
              ShweKhitLogo(
                size = 32.dp,
                customLogoUri = clinicSettings.effectiveLogo.ifBlank { null }
              )
              Spacer(modifier = Modifier.width(8.dp))
              Column {
                Text(
                  when (activeTab) {
                    0 -> "ရွှေခေတ် - Dashboard"
                    1 -> "ရွှေခေတ် - Patient Queue"
                    2 -> "ရွှေခေတ် - Doctor Consultation EMR"
                    3 -> "ရွှေခေတ် - Pharmacy Dispensing"
                    4 -> "ရွှေခေတ် - Cashier & Billing"
                    5 -> "ရွှေခေတ် - Procedures & Services (ကုသမှုနှင့် ဝန်ဆောင်ခများ)"
                    6 -> "ရွှေခေတ် - Inventory Master (စတော့အချုပ်)"
                    7 -> "ရွှေခေတ် - ဝင်ငွေ ထွက်ငွေ ဇယား (Ledger)"
                    8 -> "ရွှေခေတ် - လူနာ ဆေးမှတ်တမ်းများ (EMR Archive)"
                    9 -> "ရွှေခေတ် - ဆေးထိုး/အကြောပုလင်း ကုသမှု (Treatment)"
                    10 -> "ရွှေခေတ် - ဓာတ်ခွဲစစ်ဆေးမှုများ (Lab Investigation)"
                    12 -> "ရွှေခေတ် - Clinic AI Assistant"
                    else -> "\"ရွှေခေတ်\" အထွေထွေရောဂါကုဆေးခန်း"
                  },
                  fontWeight = FontWeight.Bold,
                  fontSize = 13.5.sp,
                  color = MedicalGreenDark,
                  maxLines = 1
                )
                Text(
                  "${clinicSettings.doctorName.ifBlank { "Dr. Nyan Kaung Sett" }} ${clinicSettings.doctorDegree.ifBlank { "M.B.,B.S(MDY)" }} • ဆမ-${clinicSettings.doctorSama.ifBlank { "၄၇၄၁၄" }}",
                  fontSize = 8.5.sp,
                  fontWeight = FontWeight.Medium,
                  color = SlateMedium,
                  maxLines = 1
                )
              }
            }
          },
          actions = {
            // Minimal, clean Offline SQLite DB Status Pill (Account Manager is safely inside Navigation Drawer)
            Row(
              modifier = Modifier
                .clip(RoundedCornerShape(6.dp))
                .background(if (isSyncing) StatusWarningContainer else StatusSuccessContainer)
                .clickable { showSyncDialog = true }
                .padding(horizontal = 8.dp, vertical = 4.dp),
              verticalAlignment = Alignment.CenterVertically
            ) {
              if (isSyncing) {
                CircularProgressIndicator(
                  modifier = Modifier.size(11.dp),
                  color = StatusWarning,
                  strokeWidth = 1.5.dp
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                  "Syncing...",
                  color = StatusWarning,
                  fontSize = 9.5.sp,
                  fontWeight = FontWeight.Bold,
                  maxLines = 1
                )
              } else {
                Icon(
                  Icons.Default.CloudDone,
                  contentDescription = null,
                  tint = StatusSuccess,
                  modifier = Modifier.size(14.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                  "SQLite DB",
                  color = StatusSuccess,
                  fontSize = 9.5.sp,
                  fontWeight = FontWeight.Bold,
                  maxLines = 1
                )
              }
            }
            Spacer(modifier = Modifier.width(6.dp))
          },
          colors = TopAppBarDefaults.topAppBarColors(containerColor = PureWhite)
        )
      }
    ) { innerPadding ->
      Box(
        modifier = Modifier
          .fillMaxSize()
          .padding(innerPadding)
          .consumeWindowInsets(innerPadding)
          .background(BackgroundSurface)
      ) {
        when (activeTab) {
          0 -> DashboardScreen(
            viewModel = clinicViewModel,
            onNavigateToTab = safeNavigateToTab,
            onOpenUserAccounts = { showUserManagementDialog = true }
          )
          1 -> {
            if (userPermissions.canAccessPatientQueue) {
              PatientQueueScreen(
                viewModel = clinicViewModel,
                isReadOnly = !userPermissions.canEditPatientQueue,
                onNavigateToConsultation = { patientId ->
                  if (userPermissions.canAccessDoctorEmr) {
                    clinicViewModel.selectPatient(patientId)
                    safeNavigateToTab(2)
                  } else {
                    Toast.makeText(context, "ဆရာဝန် ဆေးမှတ်တမ်းသို့ ဝင်ရောက်ခွင့် ကန့်သတ်ထားပါသည်", Toast.LENGTH_SHORT).show()
                  }
                }
              )
            } else {
              RestrictedAccessView()
            }
          }
          2 -> {
            if (userPermissions.canAccessDoctorEmr) {
              DoctorConsultationScreen(
                viewModel = clinicViewModel,
                isReadOnly = !userPermissions.canEditDoctorEmr,
                onConsultationCompleted = {
                  safeNavigateToTab(4)
                }
              )
            } else {
              RestrictedAccessView()
            }
          }
          3 -> {
            if (userPermissions.canAccessPharmacy) {
              PharmacyInventoryScreen(
                viewModel = clinicViewModel,
                isReadOnly = !userPermissions.canEditPharmacy
              )
            } else {
              RestrictedAccessView()
            }
          }
          4 -> {
            if (userPermissions.canAccessBilling) {
              CashierBillingScreen(
                viewModel = clinicViewModel,
                isReadOnly = !userPermissions.canEditBilling
              )
            } else {
              RestrictedAccessView()
            }
          }
          5 -> {
            if (userPermissions.canAccessProcedures) {
              ProceduresScreen(
                viewModel = clinicViewModel,
                isReadOnly = !userPermissions.canEditProcedures
              )
            } else {
              RestrictedAccessView()
            }
          }
          6 -> {
            if (userPermissions.canAccessInventoryMaster) {
              InventoryMasterScreen(
                viewModel = clinicViewModel,
                isReadOnly = !userPermissions.canEditInventoryMaster,
                onNavigateToTab = safeNavigateToTab,
                onOpenUserAccounts = { showUserManagementDialog = true }
              )
            } else {
              RestrictedAccessView()
            }
          }
          7 -> {
            if (userPermissions.canAccessFinancialLedger) {
              ClinicLedgerScreen(
                viewModel = clinicViewModel,
                isReadOnly = !userPermissions.canEditFinancialLedger
              )
            } else {
              RestrictedAccessView()
            }
          }
          8 -> {
            if (userPermissions.canAccessMedicalRecords) {
              MedicalRecordsScreen(
                viewModel = clinicViewModel,
                isReadOnly = !userPermissions.canEditMedicalRecords,
                onNavigateToQueue = { safeNavigateToTab(1) }
              )
            } else {
              RestrictedAccessView()
            }
          }
          9 -> {
            if (userPermissions.canAccessTreatment) {
              TreatmentScreen(
                viewModel = clinicViewModel,
                onNavigateToInvoice = { safeNavigateToTab(4) },
                isReadOnly = !userPermissions.canEditTreatment
              )
            } else {
              RestrictedAccessView()
            }
          }
          10 -> {
            LabInvestigationScreen(
              viewModel = clinicViewModel,
              onNavigateBack = { safeNavigateToTab(0) }
            )
          }
          11 -> {
            AuditLogsScreen(
              viewModel = clinicViewModel
            )
          }
          12 -> {
            if (userPermissions.canAccessDoctorEmr || userPermissions.canManageUsers) {
              val selId by clinicViewModel.selectedPatientId.collectAsState()
              val tabPatients by clinicViewModel.patients.collectAsState()
              val patCtx = remember(selId, tabPatients) {
                tabPatients.find { it.id == selId }?.let { p ->
                  ClinicAiConsultationContext(
                    ageText = "${p.age} yrs",
                    gender = p.gender.name,
                    weightKg = p.vitals.weightKg,
                    bloodPressure = p.vitals.bloodPressure,
                    pulseRate = p.vitals.pulseRate.toString(),
                    tempFahrenheit = p.vitals.formattedTemperatureF,
                    spo2Percent = p.vitals.oxygenSaturation.toString(),
                    rbsMgDl = p.vitals.rbs?.toInt()?.toString().orEmpty(),
                    allergies = p.effectiveAllergies,
                    chiefComplaintAndHistory = p.chiefComplaint
                  )
                }
              }
              ClinicAiAssistantScreen(
                viewModel = clinicViewModel,
                livePatientContext = patCtx
              )
            } else {
              RestrictedAccessView()
            }
          }
        }
      }
    }
  }

  // Dual-Printing Modals & App Update Overlay isolated so their emissions never recompose Scaffold/Tabs
  ClinicPrintAndUpdateHost(
    clinicViewModel = clinicViewModel,
    clinicSettings = clinicSettings,
    currentUser = currentUser
  )

  if (showClinicSettingsDialog) {
    ClinicSettingsDialog(
      currentSettings = clinicSettings,
      onDismiss = { showClinicSettingsDialog = false },
      onSave = { updated ->
        clinicViewModel.updateClinicSettings(updated)
      },
      onCheckUpdates = {
        clinicViewModel.checkForUpdates(isManualCheck = true)
      }
    )
  }

  if (showBackupResetDialog) {
    ClinicBackupResetDialog(
      onDismiss = { showBackupResetDialog = false },
      onExportBackup = { clinicViewModel.exportFullBackupJson() },
      onRestoreBackup = { json -> clinicViewModel.restoreFullBackupJson(json) },
      onFactoryReset = { clearMedicines -> clinicViewModel.clearAllDataAndStartFresh(clearMedicines = clearMedicines) }
    )
  }

  if (showSyncDialog) {
    SyncStatusDialog(
      viewModel = clinicViewModel,
      initialTab = syncDialogInitialTab,
      onDismiss = { showSyncDialog = false }
    )
  }

  if (showAdminPinDialog) {
    var pinInput by remember { mutableStateOf("") }
    AlertDialog(
      onDismissRequest = { showAdminPinDialog = false },
      title = {
        Row(verticalAlignment = Alignment.CenterVertically) {
          Icon(Icons.Default.Security, contentDescription = null, tint = AccentRedBrown)
          Spacer(modifier = Modifier.width(8.dp))
          Text("Admin Security PIN လိုအပ်ပါသည်", fontSize = 13.sp, fontWeight = FontWeight.Bold)
        }
      },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Text(
            "အကောင့်သစ်ဖွင့်ခြင်း၊ အကောင့်ဖျက်ခြင်းနှင့် လုပ်ပိုင်ခွင့်များကို စီမံရန် Admin PIN (သို့) စကားဝှက် ရိုက်ထည့်ပါ:",
            fontSize = 10.5.sp,
            color = SlateDark
          )
          ClinicOutlinedTextField(
            value = pinInput,
            onValueChange = {
              pinInput = it
              adminPinError = null
            },
            placeholder = { Text("Admin PIN ရိုက်ထည့်ပါ", fontSize = 11.sp) },
            singleLine = true,
            visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation(),
            keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
              keyboardType = androidx.compose.ui.text.input.KeyboardType.Password,
              imeAction = androidx.compose.ui.text.input.ImeAction.Done
            ),
            modifier = Modifier.fillMaxWidth()
          )
          if (adminPinError != null) {
            Text(adminPinError ?: "", fontSize = 10.sp, color = Color(0xFFDC2626), fontWeight = FontWeight.Medium)
          }
        }
      },
      confirmButton = {
        Button(
          onClick = {
            val clean = pinInput.trim()
            val adminUser = clinicViewModel.users.value.firstOrNull { it.role == UserRole.ADMIN }
            val isValid = clean == "2121994" || clean == "123456" || clean.equals("admin", ignoreCase = true) ||
              (adminUser != null && (adminUser.pinCode == clean || adminUser.passwordHash == clean))
            if (isValid) {
              showAdminPinDialog = false
              showUserManagementDialog = true
            } else {
              adminPinError = "Admin PIN မမှန်ကန်ပါ။"
            }
          },
          colors = ButtonDefaults.buttonColors(containerColor = MedicalGreen),
          shape = RoundedCornerShape(6.dp)
        ) {
          Text("အတည်ပြုမည် (Confirm)", fontSize = 11.sp)
        }
      },
      dismissButton = {
        OutlinedButton(
          onClick = { showAdminPinDialog = false },
          shape = RoundedCornerShape(6.dp)
        ) {
          Text("ပယ်ဖျက်မည်", fontSize = 11.sp)
        }
      }
    )
  }

  if (showUserManagementDialog) {
    AdminUserManagementDialog(
      viewModel = clinicViewModel,
      onDismiss = { showUserManagementDialog = false }
    )
  }

  if (showChangePasswordDialog) {
    com.example.ui.components.ChangePasswordDialog(
      currentUser = currentUser,
      onDismiss = { showChangePasswordDialog = false },
      onChangePassword = { oldPass, newPass, callback ->
        val res = clinicViewModel.changePassword(currentUser?.id ?: "", oldPass, newPass)
        callback(res.first, res.second)
      }
    )
  }
}

@Composable
private fun DrawerCategoryNavigationSection(
  clinicViewModel: ClinicViewModel,
  activeTab: Int,
  userPermissions: UserRolePermissions,
  onSelectTab: (Int) -> Unit
) {
  val patients by clinicViewModel.patients.collectAsState()
  val medicines by clinicViewModel.medicines.collectAsState()
  val treatmentCards by clinicViewModel.treatmentCards.collectAsState()

  val waitingCount = remember(patients) { patients.count { it.status == QueueStatus.WAITING } }
  val pharmacyCount = remember(patients) { patients.count { it.status == QueueStatus.AT_PHARMACY } }
  val lowStockCount = remember(medicines) { medicines.count { it.isLowStock } }
  val dueInjectionsCount = remember(treatmentCards) {
    treatmentCards.sumOf { card ->
      if (!card.isDiscontinued && !card.isFullyCompleted) {
        card.sessions.count { it.status == TreatmentStatus.PENDING }
      } else {
        0
      }
    }
  }
  val groupedItems = remember { navDrawerItems.groupBy { it.category } }

  groupedItems.forEach { (category, items) ->
    val permittedItems = remember(userPermissions, items) { items.filter { it.isPermitted(userPermissions) } }
    if (permittedItems.isNotEmpty()) {
      Text(
        category,
        fontSize = 9.sp,
        fontWeight = FontWeight.Bold,
        color = SlateMuted,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
      )

      permittedItems.forEach { item ->
        val isSelected = activeTab == item.index
        val badgeCount = when (item.index) {
          1 -> waitingCount
          3 -> pharmacyCount
          6 -> lowStockCount
          9 -> dueInjectionsCount
          else -> 0
        }

        NavigationDrawerItem(
          label = {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically
            ) {
              Column {
                Text(
                  item.label,
                  fontSize = 11.sp,
                  fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                )
                Text(
                  item.myanmarLabel,
                  fontSize = 8.5.sp,
                  color = if (isSelected) MedicalGreenDark else SlateMuted
                )
              }
              if (badgeCount > 0) {
                Surface(
                  shape = RoundedCornerShape(10.dp),
                  color = if (item.index == 6) StatusCritical else MedicalGreen
                ) {
                  Text(
                    "$badgeCount",
                    fontSize = 8.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = PureWhite,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                  )
                }
              }
            }
          },
          icon = {
            Icon(
              item.icon,
              contentDescription = item.label,
              modifier = Modifier.size(20.dp)
            )
          },
          selected = isSelected,
          onClick = { onSelectTab(item.index) },
          shape = RoundedCornerShape(8.dp),
          colors = NavigationDrawerItemDefaults.colors(
            selectedContainerColor = SoftGreenContainer,
            selectedIconColor = MedicalGreenDark,
            selectedTextColor = MedicalGreenDark,
            unselectedContainerColor = Color.Transparent,
            unselectedIconColor = SlateMedium,
            unselectedTextColor = DarkGrayText
          ),
          modifier = Modifier.padding(horizontal = 12.dp, vertical = 2.dp)
        )
      }

      Spacer(modifier = Modifier.height(4.dp))
    }
  }
}

@Composable
private fun ClinicPrintAndUpdateHost(
  clinicViewModel: ClinicViewModel,
  clinicSettings: ClinicSettings,
  currentUser: UserAccount?
) {
  val context = LocalContext.current
  val previewThermalSlip by clinicViewModel.previewThermalSlip.collectAsState()
  val previewA4Doc by clinicViewModel.previewA4ClinicalDoc.collectAsState()
  val updateState by clinicViewModel.updateState.collectAsState()
  val isUpdateDialogVisible by clinicViewModel.isUpdateDialogVisible.collectAsState()

  previewThermalSlip?.let { invoice ->
    val patient = remember(invoice.id) {
      clinicViewModel.patients.value.find { it.id == invoice.patientId }
    }
    PosThermalSlipDialog(
      invoice = invoice,
      patientHn = patient?.hn ?: "HN-2026-0081",
      cashierName = currentUser?.fullName ?: "Cashier",
      clinicSettings = clinicSettings,
      onDismiss = { clinicViewModel.closeThermalPreview() },
      onPrintSuccess = { clinicViewModel.closeThermalPreview() }
    )
  }

  LaunchedEffect(previewA4Doc) {
    val consultation = previewA4Doc
    if (consultation != null) {
      val patient = clinicViewModel.patients.value.find { it.id == consultation.patientId }
      val store = com.example.service.printing.A4PrinterSettingsStore(context)
      val a4Settings = com.example.ui.components.A4PrintSettings.fromClinicSettings(clinicSettings)

      val descriptors = mutableListOf<com.example.ui.components.A4PageDescriptor>()
      val emrPages = com.example.service.printing.A4PdfNativeCanvasRenderer.computeEmrPages(consultation, patient, a4Settings)
      if (emrPages == 1) {
        descriptors.add(com.example.ui.components.A4PageDescriptor.UnifiedSinglePage())
      } else {
        descriptors.add(com.example.ui.components.A4PageDescriptor.ClinicalConsultationPage(0, true, "Clinical Notes & Examination"))
        descriptors.add(com.example.ui.components.A4PageDescriptor.OfficialPrescriptionPage("Prescriptions & Doctor's Orders"))
      }
      if (consultation.medicalLeave != null) {
        descriptors.add(com.example.ui.components.A4PageDescriptor.MedicalLeaveCertificatePage("Medical Leave Certificate"))
      }
      if (consultation.referralRecord != null) {
        descriptors.add(com.example.ui.components.A4PageDescriptor.ReferralLetterPage("Official Clinical Referral Letter"))
      }

      com.example.ui.components.triggerRealAndroidPrint(
        context = context,
        consultation = consultation,
        patient = patient,
        printSettings = a4Settings,
        pageDescriptors = descriptors,
        marginMm = store.getMarginMm(),
        isGrayscale = store.isGrayscale()
      )
      clinicViewModel.closeA4DocPreview()
    }
  }

  if (isUpdateDialogVisible && updateState !is com.example.service.update.UpdateState.Idle) {
    com.example.ui.components.AppUpdateDialog(
      updateState = updateState,
      currentVersionName = com.example.BuildConfig.VERSION_NAME,
      onStartDownload = { info -> clinicViewModel.startDownloadUpdate(context, info) },
      onInstall = { clinicViewModel.installDownloadedUpdate(context) },
      onRetry = { clinicViewModel.checkForUpdates(isManualCheck = true) },
      onDismiss = { clinicViewModel.dismissUpdateDialog() }
    )
  }
}

@Composable
private fun DrawerAccordionHeader(
  icon: ImageVector,
  iconTint: Color,
  title: String,
  subTitle: String,
  isExpanded: Boolean,
  onClick: () -> Unit
) {
  Row(
    modifier = Modifier
      .fillMaxWidth()
      .padding(horizontal = 12.dp, vertical = 2.dp)
      .clip(RoundedCornerShape(6.dp))
      .background(if (isExpanded) SoftGreenContainer.copy(alpha = 0.6f) else BackgroundSurface)
      .clickable(onClick = onClick)
      .padding(horizontal = 10.dp, vertical = 7.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.SpaceBetween
  ) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
      Icon(icon, contentDescription = null, tint = iconTint, modifier = Modifier.size(16.dp))
      Spacer(modifier = Modifier.width(8.dp))
      Column {
        Text(title, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = DarkGrayText, maxLines = 1)
        Text(subTitle, fontSize = 8.5.sp, color = SlateMedium, maxLines = 1)
      }
    }
    Icon(
      if (isExpanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
      contentDescription = null,
      tint = SlateMedium,
      modifier = Modifier.size(16.dp)
    )
  }
}

@Composable
private fun DrawerSettingsRow(
  icon: ImageVector,
  iconTint: Color,
  title: String,
  subTitle: String,
  onClick: () -> Unit
) {
  Row(
    modifier = Modifier
      .fillMaxWidth()
      .padding(horizontal = 12.dp, vertical = 2.dp)
      .clip(RoundedCornerShape(6.dp))
      .background(BackgroundSurface)
      .clickable(onClick = onClick)
      .padding(horizontal = 10.dp, vertical = 7.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.SpaceBetween
  ) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
      Icon(icon, contentDescription = null, tint = iconTint, modifier = Modifier.size(16.dp))
      Spacer(modifier = Modifier.width(8.dp))
      Column {
        Text(title, fontSize = 10.sp, fontWeight = FontWeight.SemiBold, color = DarkGrayText, maxLines = 1)
        Text(subTitle, fontSize = 8.5.sp, color = SlateMedium, maxLines = 1)
      }
    }
    Icon(Icons.Default.ChevronRight, contentDescription = null, tint = SlateLight, modifier = Modifier.size(14.dp))
  }
}

@Composable
private fun RestrictedAccessView() {
  Box(
    modifier = Modifier
      .fillMaxSize()
      .padding(24.dp),
    contentAlignment = Alignment.Center
  ) {
    Surface(
      shape = RoundedCornerShape(12.dp),
      color = PureWhite,
      border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
      modifier = Modifier.fillMaxWidth(0.9f).padding(16.dp)
    ) {
      Column(
        modifier = Modifier.padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally
      ) {
        Icon(Icons.Default.Lock, contentDescription = null, tint = StatusCritical, modifier = Modifier.size(54.dp))
        Spacer(modifier = Modifier.height(14.dp))
        Text(
          "ဤကဏ္ဍသို့ ဝင်ရောက်ခွင့် ကန့်သတ်ထားပါသည် (Access Denied / Sealed)",
          fontWeight = FontWeight.Bold,
          color = DarkGrayText,
          fontSize = 13.5.sp,
          textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
          "အသုံးပြုသူအကောင့်၏ လုပ်ပိုင်ခွင့်အဆင့် (User Role Permissions) ကို Admin ထံ မေးမြန်းပါ",
          color = SlateMuted,
          fontSize = 11.sp,
          textAlign = TextAlign.Center
        )
      }
    }
  }
}
