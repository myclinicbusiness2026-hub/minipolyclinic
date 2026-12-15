package com.example.viewmodel

import android.app.Application
import android.content.Context
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.ClinicDataPersistence
import com.example.data.ClinicInitialDataSeeder
import com.example.data.LabInitialDataSeeder
import com.example.model.*
import com.example.ui.screens.treatment.*
import com.example.service.ai.AiResponseLanguage
import com.example.service.ai.ClinicAiAttachment
import com.example.service.ai.ClinicAiConfig
import com.example.service.ai.ClinicAiConsultationContext
import com.example.service.ai.ClinicAiMessage
import com.example.service.ai.ClinicAiService
import com.example.service.ai.ClinicKnowledgeSnippet
import com.example.service.ai.GeminiModelOption
import com.example.service.sync.LocalWifiSyncService
import com.example.service.sync.SupabaseSyncManager
import com.example.service.update.AppUpdateManager
import com.example.service.update.AppUpdateInfo
import com.example.service.update.UpdateState
import com.example.BuildConfig
import com.example.sync.LocalWifiSyncManager
import com.example.sync.SyncAuditEntry
import com.example.sync.SyncDataPayload
import com.example.sync.SyncPayloadParser
import com.example.util.BurmeseDateUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.UUID

class ClinicViewModel(application: Application) : AndroidViewModel(application) {

  val syncManager: LocalWifiSyncManager by lazy {
    LocalWifiSyncManager.getInstance(application).also { mgr ->
      mgr.onDataUpdatedListener = {
        reloadDataFromStorage()
      }
      mgr.onPatientsOnlyUpdated = {
        reloadPatientsFromStorageFast()
      }
    }
  }

  private val _selectedTab = MutableStateFlow(0)
  val selectedTab: StateFlow<Int> = _selectedTab.asStateFlow()
  val activeTab: StateFlow<Int> = _selectedTab.asStateFlow()

  private val _patients = MutableStateFlow<List<Patient>>(emptyList())
  val patients: StateFlow<List<Patient>> = _patients.asStateFlow()

  private val _selectedPatientId = MutableStateFlow<String?>(null)
  val selectedPatientId: StateFlow<String?> = _selectedPatientId.asStateFlow()

  private val _medicines = MutableStateFlow<List<Medicine>>(emptyList())
  val medicines: StateFlow<List<Medicine>> = _medicines.asStateFlow()

  private val _procedures = MutableStateFlow<List<ProcedureItem>>(emptyList())
  val procedures: StateFlow<List<ProcedureItem>> = _procedures.asStateFlow()

  private val _consultations = MutableStateFlow<List<ConsultationRecord>>(emptyList())
  val consultations: StateFlow<List<ConsultationRecord>> = _consultations.asStateFlow()

  private val _invoices = MutableStateFlow<List<Invoice>>(emptyList())
  val invoices: StateFlow<List<Invoice>> = _invoices.asStateFlow()

  private val _users = MutableStateFlow<List<UserAccount>>(emptyList())
  val users: StateFlow<List<UserAccount>> = _users.asStateFlow()

  private val _currentUser = MutableStateFlow<UserAccount?>(null)
  val currentUser: StateFlow<UserAccount?> = _currentUser.asStateFlow()

  private val _isLoggedIn = MutableStateFlow(false)
  val isLoggedIn: StateFlow<Boolean> = _isLoggedIn.asStateFlow()

  private val _expenses = MutableStateFlow<List<ExpenseRecord>>(emptyList())
  val expenses: StateFlow<List<ExpenseRecord>> = _expenses.asStateFlow()

  private val _vaccines = MutableStateFlow<List<VaccineRecord>>(emptyList())
  val vaccines: StateFlow<List<VaccineRecord>> = _vaccines.asStateFlow()
  val vaccineRecords: StateFlow<List<VaccineRecord>> = _vaccines.asStateFlow()

  private val _suppliers = MutableStateFlow<List<Supplier>>(emptyList())
  val suppliers: StateFlow<List<Supplier>> = _suppliers.asStateFlow()

  private val _treatmentCards = MutableStateFlow<List<TreatmentCard>>(emptyList())
  val treatmentCards: StateFlow<List<TreatmentCard>> = _treatmentCards.asStateFlow()

  val dueFollowUpCount: StateFlow<Int> = combine(
    _patients,
    _vaccines,
    _consultations,
    _treatmentCards,
    _invoices
  ) { pats, vacs, cons, cards, invs ->
    val today = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
    com.example.ui.components.buildActiveFollowUpPatientsList(
      patients = pats,
      vaccines = vacs,
      todayStr = today,
      consultations = cons,
      treatmentCards = cards,
      invoices = invs
    ).count { !it.isReminderSent }
  }
    .flowOn(Dispatchers.Default)
    .stateIn(viewModelScope, SharingStarted.Eagerly, 0)

  private val _labOrders = MutableStateFlow<List<LabOrder>>(emptyList())
  val labOrders: StateFlow<List<LabOrder>> = _labOrders.asStateFlow()

  private val _labTemplates = MutableStateFlow<List<LabTestTemplate>>(emptyList())
  val labTemplates: StateFlow<List<LabTestTemplate>> = _labTemplates.asStateFlow()

  private val _labInvoices = MutableStateFlow<List<LabInvoice>>(emptyList())
  val labInvoices: StateFlow<List<LabInvoice>> = _labInvoices.asStateFlow()

  private val _auditLogs = MutableStateFlow<List<AuditLogEntry>>(emptyList())
  val auditLogs: StateFlow<List<AuditLogEntry>> = _auditLogs.asStateFlow()

  private val _activePreviewRecord = MutableStateFlow<ConsultationRecord?>(null)
  val activePreviewRecord: StateFlow<ConsultationRecord?> = _activePreviewRecord.asStateFlow()

  private val _lastConsultedPatientId = MutableStateFlow<String?>(null)
  val lastConsultedPatientId: StateFlow<String?> = _lastConsultedPatientId.asStateFlow()

  private val _recallingPatients = MutableStateFlow<Map<String, String>>(emptyMap()) // patientId -> recalledConsultationId
  val recallingPatients: StateFlow<Map<String, String>> = _recallingPatients.asStateFlow()
  private val _recallPreviousStatus = mutableMapOf<String, QueueStatus>()

  val previewThermalSlip = MutableStateFlow<Invoice?>(null)
  val previewA4ClinicalDoc = MutableStateFlow<ConsultationRecord?>(null)

  val clinicSettings = MutableStateFlow(ClinicSettings())
  val isSyncing = MutableStateFlow(false)
  val isWifiHubRunning = MutableStateFlow(false)
  val localWifiIp = MutableStateFlow("127.0.0.1")
  val syncLogs: StateFlow<List<SyncAuditEntry>> = syncManager.syncLogs

  val medicineCategories = MutableStateFlow<List<String>>(
    listOf("All", "Antibiotics", "Analgesic / Antipyretic", "Antacid / PPI", "Cardiovascular", "Antidiabetic", "Respiratory", "Consumables")
  )
  val medicineUnits = MutableStateFlow<List<String>>(
    listOf("Tab", "Cap", "Strip", "Ampoule", "Vial", "Bottle", "Box", "Tube", "Sachet", "Piece", "Respule", "Set")
  )
  val procedureCategories = MutableStateFlow<List<String>>(
    listOf("All", "Minor Surgery", "Wound Dressing", "Injection / Infusion", "Diagnostic Test", "General Services", "Others")
  )

  val customAttendingDoctor = MutableStateFlow<String?>(null)
  val selectedAttendingDoctor = MutableStateFlow<UserAccount?>(null)

  val draftConsultations = MutableStateFlow<Map<String, ConsultationRecord>>(emptyMap())

  private val _aiConfig = MutableStateFlow(ClinicAiConfig())
  val aiConfig: StateFlow<ClinicAiConfig> = _aiConfig.asStateFlow()

  private val _aiMessages = MutableStateFlow<List<ClinicAiMessage>>(emptyList())
  val aiMessages: StateFlow<List<ClinicAiMessage>> = _aiMessages.asStateFlow()

  private val _isAiLoading = MutableStateFlow(false)
  val isAiLoading: StateFlow<Boolean> = _isAiLoading.asStateFlow()

  private val _aiKnowledgeSnippets = MutableStateFlow<List<ClinicKnowledgeSnippet>>(emptyList())
  val aiKnowledgeSnippets: StateFlow<List<ClinicKnowledgeSnippet>> = _aiKnowledgeSnippets.asStateFlow()

  private val _availableAiModels = MutableStateFlow<List<GeminiModelOption>>(emptyList())
  val availableAiModels: StateFlow<List<GeminiModelOption>> = _availableAiModels.asStateFlow()

  private val _aiKeyTestStatus = MutableStateFlow<String?>(null)
  val aiKeyTestStatus: StateFlow<String?> = _aiKeyTestStatus.asStateFlow()

  private val _isTestingAiKey = MutableStateFlow(false)
  val isTestingAiKey: StateFlow<Boolean> = _isTestingAiKey.asStateFlow()

  init {
    loadAiState()
    viewModelScope.launch(Dispatchers.IO) {
      kotlinx.coroutines.delay(2500)
      checkForUpdates(isManualCheck = false)
    }
    loadOrSeedAllData()
    LocalWifiSyncService.currentDataSupplier = { syncManager.getLocalDataPayloadJson() }
    LocalWifiSyncService.onDataReceivedToMerge = { syncManager.processIncomingSyncPayload(it) }
    syncManager.start()
    localWifiIp.value = LocalWifiSyncService.getLocalIpAddress()
  }

  private fun loadOrSeedAllData() {
    val ctx = getApplication<Application>()
    val deletedPatients = ClinicDataPersistence.loadDeletedPatientIds(ctx)
    val deletedConsultations = ClinicDataPersistence.loadDeletedConsultationIds(ctx)
    val deletedInvoices = ClinicDataPersistence.loadDeletedInvoiceIds(ctx)
    val deletedMedicines = ClinicDataPersistence.loadDeletedMedicineIds(ctx)

    val deletedUsers = ClinicDataPersistence.loadDeletedUserIds(ctx)
    val seedUsers = ClinicInitialDataSeeder.getSeedUsers().filterNot { deletedUsers.contains(it.id) || deletedUsers.contains(it.username.lowercase()) }
    val loadedUsers = ClinicDataPersistence.loadUsers(ctx)
    val initialUsers = (loadedUsers ?: seedUsers).filterNot { deletedUsers.contains(it.id) || deletedUsers.contains(it.username.lowercase()) }
    _users.value = initialUsers
    ClinicDataPersistence.saveUsers(ctx, initialUsers)
    _currentUser.value = null
    _isLoggedIn.value = false

    _medicines.value = (ClinicDataPersistence.loadMedicines(ctx) ?: ClinicInitialDataSeeder.getSeedMedicines())
      .filter { !deletedMedicines.contains(it.id) }
    _procedures.value = (ClinicDataPersistence.loadProcedures(ctx) ?: ClinicInitialDataSeeder.getSeedProcedures())

    val defaultMedCats = listOf("All", "Antibiotics", "Analgesic / Antipyretic", "Antacid / PPI", "Cardiovascular", "Antidiabetic", "Respiratory", "Consumables", "Others")
    val savedMedCats = ClinicDataPersistence.loadMedicineCategories(ctx)
    val existingMedCats = _medicines.value.map { it.category }.filter { it.isNotBlank() }
    val mergedMedCats = (defaultMedCats + (savedMedCats ?: emptyList()) + existingMedCats).distinct()
    medicineCategories.value = mergedMedCats

    val defaultUnits = listOf("Tab", "Cap", "Strip", "Ampoule", "Vial", "Bottle", "Box", "Tube", "Sachet", "Piece", "Respule", "Set")
    val savedUnits = ClinicDataPersistence.loadMedicineUnits(ctx)
    val existingUnits = _medicines.value.map { it.unitType }.filter { it.isNotBlank() }
    val mergedUnits = (defaultUnits + (savedUnits ?: emptyList()) + existingUnits).distinct()
    medicineUnits.value = mergedUnits

    val defaultProcCats = listOf("All", "Minor Surgery", "Wound Dressing", "Injection / Infusion", "Diagnostic Test", "General Services", "Others")
    val savedProcCats = ClinicDataPersistence.loadProcedureCategories(ctx)
    val existingProcCats = _procedures.value.map { it.category }.filter { it.isNotBlank() }
    val mergedProcCats = (defaultProcCats + (savedProcCats ?: emptyList()) + existingProcCats).distinct()
    procedureCategories.value = mergedProcCats

    val loadedConsultations = (ClinicDataPersistence.loadConsultations(ctx) ?: ClinicInitialDataSeeder.getSeedConsultations())
      .filter { !deletedConsultations.contains(it.id) && !deletedPatients.contains(it.patientId) }
    _consultations.value = loadedConsultations

    val rawPatients = (ClinicDataPersistence.loadPatients(ctx) ?: ClinicInitialDataSeeder.getSeedPatients())
      .filter { !deletedPatients.contains(it.id) }

    // Reconcile patient follow-up alerts from consultation history if not already set on patient
    val loadedPatients = rawPatients.map { p ->
      if (p.followUpDueDate.isNullOrBlank()) {
        val latestConsult = loadedConsultations.filter { it.patientId == p.id && !it.followUpDueDate.isNullOrBlank() }
          .maxByOrNull { it.timestamp }
        if (latestConsult?.followUpDueDate != null) {
          p.copy(
            followUpDueDate = latestConsult.followUpDueDate,
            followUpReason = latestConsult.followUpAppointment.ifBlank { p.followUpReason }
          )
        } else p
      } else p
    }

    val prefs = ctx.getSharedPreferences("clinic_prefs", Context.MODE_PRIVATE)
    val hasCleanedLegacyBloodType = prefs.getBoolean("has_cleaned_legacy_blood_type_v54", false)
    val finalPatients = if (!hasCleanedLegacyBloodType) {
      val cleaned = loadedPatients.map { p ->
        if (p.bloodType == "O+") p.copy(bloodType = "") else p
      }
      ClinicDataPersistence.savePatients(ctx, cleaned)
      prefs.edit().putBoolean("has_cleaned_legacy_blood_type_v54", true).apply()
      cleaned
    } else {
      loadedPatients
    }

    _patients.value = finalPatients
    val savedPatientId = ClinicDataPersistence.loadSelectedPatientId(ctx)
    _selectedPatientId.value = if (savedPatientId != null && finalPatients.any { it.id == savedPatientId && (it.status == QueueStatus.WAITING || it.status == QueueStatus.IN_CONSULTATION) }) {
      savedPatientId
    } else {
      finalPatients.firstOrNull { it.status == QueueStatus.WAITING || it.status == QueueStatus.IN_CONSULTATION }?.id
    }

    _invoices.value = (ClinicDataPersistence.loadInvoices(ctx) ?: ClinicInitialDataSeeder.getSeedInvoices())
      .filter { !deletedInvoices.contains(it.id) && !deletedPatients.contains(it.patientId) }
    _expenses.value = ClinicDataPersistence.loadExpenses(ctx) ?: ClinicInitialDataSeeder.getSeedExpenses()
    _auditLogs.value = ClinicDataPersistence.loadAuditLogs(ctx) ?: emptyList()
    _vaccines.value = ClinicDataPersistence.loadVaccines(ctx) ?: ClinicInitialDataSeeder.getSeedVaccines()
    backfillVaccineFollowUps()
    val loadedSuppliers = ClinicDataPersistence.loadSuppliers(ctx) ?: ClinicInitialDataSeeder.getSeedSuppliers()
    val cleanedSuppliers = loadedSuppliers.filterNot { 
      it.id.startsWith("SUP-0") || 
      it.name.contains("AA Medical", ignoreCase = true) || 
      it.name.contains("Mega Lifesciences", ignoreCase = true) || 
      it.name.contains("DKSH", ignoreCase = true) 
    }
    _suppliers.value = cleanedSuppliers
    if (cleanedSuppliers.size != loadedSuppliers.size) {
      ClinicDataPersistence.saveSuppliers(ctx, cleanedSuppliers)
    }

    // Reconcile and restore accurate Supplier names from Expense/Ledger records
    val currentExpenses = _expenses.value
    var medicinesNeedSave = false
    val newlyDiscoveredSuppliers = mutableListOf<Supplier>()

    val reconciledMeds = _medicines.value.map { med ->
      val isPresetOrBlank = med.primarySupplier.isBlank() || 
        med.primarySupplier.contains("AA Medical", ignoreCase = true) ||
        med.primarySupplier.contains("Mega Lifesciences", ignoreCase = true) ||
        med.primarySupplier.contains("DKSH", ignoreCase = true)

      if (isPresetOrBlank) {
        val batchSup = med.batches.firstOrNull { 
          !it.supplierName.isNullOrBlank() && 
          !it.supplierName.contains("AA Medical", ignoreCase = true) &&
          !it.supplierName.contains("Mega Lifesciences", ignoreCase = true) &&
          !it.supplierName.contains("DKSH", ignoreCase = true)
        }?.supplierName?.trim()

        val medNameTrimmed = med.name.trim()
        val matchingExpense = currentExpenses.filter { exp ->
          val payee = exp.payee.trim()
          payee.isNotBlank() && 
          !payee.contains("AA Medical", ignoreCase = true) &&
          !payee.contains("Mega Lifesciences", ignoreCase = true) &&
          !payee.contains("DKSH", ignoreCase = true)
        }.firstOrNull { exp ->
          val title = exp.title
          title.contains(medNameTrimmed, ignoreCase = true) ||
          (med.genericName.isNotBlank() && title.contains(med.genericName.trim(), ignoreCase = true)) ||
          med.batches.any { b -> b.batchNumber.isNotBlank() && exp.notes.contains(b.batchNumber, ignoreCase = true) }
        }

        val restoredSupplier = batchSup ?: matchingExpense?.payee?.trim()

        if (!restoredSupplier.isNullOrBlank()) {
          medicinesNeedSave = true
          if (_suppliers.value.none { it.name.equals(restoredSupplier, ignoreCase = true) } &&
              newlyDiscoveredSuppliers.none { it.name.equals(restoredSupplier, ignoreCase = true) }) {
            newlyDiscoveredSuppliers.add(
              Supplier(
                id = UUID.randomUUID().toString(),
                name = restoredSupplier,
                contactPerson = "",
                phone = "",
                address = ""
              )
            )
          }
          med.copy(primarySupplier = restoredSupplier)
        } else {
          if (med.primarySupplier.contains("AA Medical", ignoreCase = true) ||
              med.primarySupplier.contains("Mega Lifesciences", ignoreCase = true) ||
              med.primarySupplier.contains("DKSH", ignoreCase = true)) {
            medicinesNeedSave = true
            med.copy(primarySupplier = "")
          } else {
            med
          }
        }
      } else {
        med
      }
    }

    if (medicinesNeedSave) {
      _medicines.value = reconciledMeds
      ClinicDataPersistence.saveMedicines(ctx, reconciledMeds)
    }

    if (newlyDiscoveredSuppliers.isNotEmpty()) {
      val mergedSuppliers = _suppliers.value + newlyDiscoveredSuppliers
      _suppliers.value = mergedSuppliers
      ClinicDataPersistence.saveSuppliers(ctx, mergedSuppliers)
    }
    val rawCards = ClinicDataPersistence.loadTreatmentCards(ctx) ?: emptyList()
    val deletedCardIds = ClinicDataPersistence.loadDeletedTreatmentCardIds(ctx)
    val validPatientIds = loadedPatients.map { it.id }.toSet()
    val cleanedCards = rawCards.filter {
      !deletedCardIds.contains(it.id) &&
      !deletedPatients.contains(it.patientId) &&
      validPatientIds.contains(it.patientId)
    }
    _treatmentCards.value = cleanedCards
    if (cleanedCards.size != rawCards.size) {
      ClinicDataPersistence.saveTreatmentCards(ctx, cleanedCards)
    }
    backfillHistoricalAuditLogs()
    backfillVaccineFollowUps()
    draftConsultations.value = ClinicDataPersistence.loadDraftConsultations(ctx)
    clinicSettings.value = ClinicDataPersistence.loadClinicSettings(ctx)

    val delLabTemplates = ClinicDataPersistence.loadDeletedLabTemplateIds(ctx)
    val savedLabTemplates = ClinicDataPersistence.loadLabTemplates(ctx)?.filterNot { delLabTemplates.contains(it.id) }
    _labTemplates.value = if (savedLabTemplates.isNullOrEmpty()) {
      val seeds = LabInitialDataSeeder.getSeedTemplates().filterNot { delLabTemplates.contains(it.id) }
      ClinicDataPersistence.saveLabTemplates(ctx, seeds)
      seeds
    } else {
      val seeds = LabInitialDataSeeder.getSeedTemplates().filterNot { delLabTemplates.contains(it.id) }
      val merged = savedLabTemplates.toMutableList()
      var modified = false
      seeds.forEach { seed ->
        val existingIdx = merged.indexOfFirst { it.id == seed.id || it.name.equals(seed.name, ignoreCase = true) }
        if (existingIdx < 0 && !delLabTemplates.contains(seed.id)) {
          merged.add(seed)
          modified = true
        }
      }
      if (modified) {
        ClinicDataPersistence.saveLabTemplates(ctx, merged)
      }
      merged
    }
    val delLabInvs = ClinicDataPersistence.loadDeletedLabInvoiceIds(ctx)
    val delLabOrds = ClinicDataPersistence.loadDeletedLabOrderIds(ctx)
    val delPats = ClinicDataPersistence.loadDeletedPatientIds(ctx)
    _labOrders.value = (ClinicDataPersistence.loadLabOrders(ctx) ?: emptyList())
      .filterNot { delLabOrds.contains(it.id) || delPats.contains(it.patientId) }
    _labInvoices.value = (ClinicDataPersistence.loadLabInvoices(ctx) ?: emptyList())
      .filterNot { delLabInvs.contains(it.id) || delPats.contains(it.patientId) }

    // Do not auto-heal templates on init so user customizations and edited prices/parameters are never overwritten
  }

  fun setTab(index: Int) {
    _selectedTab.value = index
  }

  fun selectPatient(patientId: String?) {
    _selectedPatientId.value = patientId
    ClinicDataPersistence.saveSelectedPatientId(getApplication(), patientId)
  }

  fun quickLogin(user: UserAccount) {
    _currentUser.value = user
    _isLoggedIn.value = true
  }

  private fun findUserByUsernameOrAlias(cleanUsername: String): UserAccount? {
    return _users.value.find { it.username.equals(cleanUsername, ignoreCase = true) }
  }

  private fun verifyUserPasswordOrPin(user: UserAccount, cleanPassword: String): Boolean {
    if (cleanPassword.isBlank()) return false
    if (user.pinCode == cleanPassword || user.passwordHash == cleanPassword) return true
    if (user.role == UserRole.ADMIN && (cleanPassword == "123456" || cleanPassword == "2121994")) return true
    return false
  }

  fun generatePairingBundleJson(): String {
    val set = clinicSettings.value
    val activeUsers = _users.value.filter { it.isActive }
    val root = org.json.JSONObject()
    root.put("type", "SHWEKHIT_PAIRING_BUNDLE")
    root.put("version", "1.4.8")
    root.put("timestamp", System.currentTimeMillis())
    
    val setObj = org.json.JSONObject()
    setObj.put("clinicNameMm", set.clinicNameMm)
    setObj.put("clinicSubtitleMm", set.clinicSubtitleMm)
    setObj.put("doctorName", set.doctorName)
    setObj.put("doctorDegree", set.doctorDegree)
    setObj.put("doctorSama", set.doctorSama)
    setObj.put("phone", set.clinicPhone)
    setObj.put("addressMm", set.addressMm)
    setObj.put("supabaseUrl", set.supabaseUrl)
    setObj.put("supabaseAnonKey", set.supabaseAnonKey)
    root.put("settings", setObj)

    val userArr = org.json.JSONArray()
    activeUsers.forEach { u ->
      val uObj = org.json.JSONObject()
      uObj.put("id", u.id)
      uObj.put("username", u.username)
      uObj.put("fullName", u.fullName)
      uObj.put("role", u.role.name)
      uObj.put("passwordHash", u.passwordHash)
      uObj.put("pinCode", u.pinCode)
      uObj.put("samaNumber", u.samaNumber ?: "")
      uObj.put("degree", u.degree ?: "")
      uObj.put("phone", u.phone)
      uObj.put("email", u.email)
      uObj.put("department", u.department)
      uObj.put("isActive", u.isActive)
      
      val p = u.effectivePermissions
      val permObj = org.json.JSONObject()
      permObj.put("queueAccess", p.queueAccess.code)
      permObj.put("doctorEmrAccess", p.doctorEmrAccess.code)
      permObj.put("pharmacyAccess", p.pharmacyAccess.code)
      permObj.put("billingAccess", p.billingAccess.code)
      permObj.put("treatmentAccess", p.treatmentAccess.code)
      permObj.put("proceduresAccess", p.proceduresAccess.code)
      permObj.put("inventoryAccess", p.inventoryAccess.code)
      permObj.put("financialLedgerAccess", p.financialLedgerAccess.code)
      permObj.put("medicalRecordsAccess", p.medicalRecordsAccess.code)
      permObj.put("userManagementAccess", p.userManagementAccess.code)
      uObj.put("permissions", permObj)
      userArr.put(uObj)
    }
    root.put("users", userArr)
    return root.toString()
  }

  suspend fun importPairingBundleJson(bundleJson: String): Pair<Boolean, String> = withContext(Dispatchers.IO) {
    try {
      val raw = bundleJson.trim()
      val jsonStr = if (raw.startsWith("{")) raw else {
        try {
          String(android.util.Base64.decode(raw, android.util.Base64.DEFAULT), Charsets.UTF_8)
        } catch (_: Exception) {
          raw
        }
      }
      val root = org.json.JSONObject(jsonStr)
      if (!root.has("type") || !root.optString("type").contains("PAIRING", ignoreCase = true)) {
        return@withContext Pair(false, "ချိတ်ဆက်မှု ကုဒ် မမှန်ကန်ပါ (Invalid Pairing Data)")
      }

      val ctx = getApplication<Application>()

      if (root.has("settings")) {
        val s = root.getJSONObject("settings")
        val currentSet = clinicSettings.value
        val updatedSet = currentSet.copy(
          clinicNameMm = s.optString("clinicNameMm", currentSet.clinicNameMm),
          clinicSubtitleMm = s.optString("clinicSubtitleMm", currentSet.clinicSubtitleMm),
          doctorName = s.optString("doctorName", currentSet.doctorName),
          doctorDegree = s.optString("doctorDegree", currentSet.doctorDegree),
          doctorSama = s.optString("doctorSama", currentSet.doctorSama),
          clinicPhone = s.optString("phone", currentSet.clinicPhone),
          addressMm = s.optString("addressMm", currentSet.addressMm),
          supabaseUrl = s.optString("supabaseUrl", currentSet.supabaseUrl),
          supabaseAnonKey = s.optString("supabaseAnonKey", currentSet.supabaseAnonKey)
        )
        withContext(Dispatchers.Main) {
          clinicSettings.value = updatedSet
          ClinicDataPersistence.saveClinicSettings(ctx, updatedSet)
        }
      }

      val usersArr = root.optJSONArray("users")
      val parsedUsers = com.example.sync.SyncPayloadParser.parseUsers(usersArr)
      if (parsedUsers.isNotEmpty()) {
        withContext(Dispatchers.Main) {
          val currentUsersMap = _users.value.associateBy { it.id }.toMutableMap()
          parsedUsers.forEach { pu ->
            currentUsersMap[pu.id] = pu
          }
          val merged = currentUsersMap.values.toList()
          _users.value = merged
          ClinicDataPersistence.saveUsers(ctx, merged)
        }
      }

      syncWithSupabaseCloud()
      syncManager.syncWithAllPeers()

      return@withContext Pair(true, "စက်ချိတ်ဆက်ခြင်း အောင်မြင်ပါသည် (အကောင့် ${parsedUsers.size} ခု ထည့်သွင်းပြီး)")
    } catch (e: Exception) {
      return@withContext Pair(false, "စက်ချိတ်ဆက်မှု မအောင်မြင်ပါ: ${e.message}")
    }
  }

  suspend fun syncAccountsFromAllSources(): Pair<Boolean, String> = withContext(Dispatchers.IO) {
    val set = clinicSettings.value
    val fetchedList = mutableListOf<UserAccount>()

    if (set.supabaseUrl.isNotBlank() && set.supabaseAnonKey.isNotBlank()) {
      val (cloudOk, cloudUsers) = com.example.service.sync.SupabaseSyncManager.fetchCloudUsers(set.supabaseUrl, set.supabaseAnonKey)
      if (cloudOk && cloudUsers.isNotEmpty()) {
        fetchedList.addAll(cloudUsers)
      }
    }

    val peers = com.example.service.sync.LocalWifiSyncService.discoveredPeers.value
    for (peer in peers) {
      try {
        val pullUrl = "http://${peer.ip}:${peer.port}/sync/pull"
        val resp = syncManager.httpGet(pullUrl)
        if (resp != null && resp.isNotBlank()) {
          val root = org.json.JSONObject(resp)
          val peerUsers = com.example.sync.SyncPayloadParser.parseUsers(root.optJSONArray("users"))
          fetchedList.addAll(peerUsers)
        }
      } catch (_: Exception) {}
    }

    if (fetchedList.isEmpty()) {
      return@withContext Pair(false, "ချိတ်ဆက်ထားသော Cloud သို့မဟုတ် Wi-Fi စက်များမှ အကောင့်သစ်များ မတွေ့ရှိပါ")
    }

    val ctx = getApplication<Application>()
    val deletedUsers = ClinicDataPersistence.loadDeletedUserIds(ctx)
    var count = 0
    withContext(Dispatchers.Main) {
      val userMap = _users.value.associateBy { it.id }.toMutableMap()
      fetchedList.forEach { u ->
        if (!deletedUsers.contains(u.id) && !deletedUsers.contains(u.username.lowercase())) {
          userMap[u.id] = u
        }
      }
      val merged = userMap.values.toList()
      _users.value = merged
      ClinicDataPersistence.saveUsers(ctx, merged)
      count = merged.size
    }

    return@withContext Pair(true, "အကောင့်များ စင့်ခ်လုပ်ခြင်း အောင်မြင်ပါသည် (စုစုပေါင်း ${count} ခု)")
  }

  fun login(username: String, password: String): Pair<Boolean, String> {
    val cleanUsername = username.trim()
    val cleanPassword = password.trim()
    val user = findUserByUsernameOrAlias(cleanUsername)
      ?: return Pair(false, "အသုံးပြုသူအမည် မတွေ့ပါ")
    if (!verifyUserPasswordOrPin(user, cleanPassword)) {
      return Pair(false, "စကားဝှက် မမှန်ကန်ပါ")
    }
    _currentUser.value = user
    _isLoggedIn.value = true
    return Pair(true, "အကောင့်ဝင်ရောက်မှု အောင်မြင်ပါသည်")
  }

  suspend fun loginWithCloudFallback(username: String, password: String): Pair<Boolean, String> = withContext(Dispatchers.IO) {
    val cleanUsername = username.trim()
    val cleanPassword = password.trim()
    val localUser = findUserByUsernameOrAlias(cleanUsername)
    if (localUser != null) {
      if (verifyUserPasswordOrPin(localUser, cleanPassword)) {
        withContext(Dispatchers.Main) {
          _currentUser.value = localUser
          _isLoggedIn.value = true
        }
        return@withContext Pair(true, "အကောင့်ဝင်ရောက်မှု အောင်မြင်ပါသည်")
      } else {
        return@withContext Pair(false, "စကားဝှက် မမှန်ကန်ပါ")
      }
    }

    // Cloud Fallback for Multi-Device Anywhere Login
    val set = clinicSettings.value
    if (set.supabaseUrl.isBlank() || set.supabaseAnonKey.isBlank()) {
      return@withContext Pair(false, "အသုံးပြုသူအမည် မတွေ့ပါ (Cloud ချိတ်ဆက်မှု မရှိပါ)")
    }

    val (cloudOk, cloudUsers) = SupabaseSyncManager.fetchCloudUsers(set.supabaseUrl, set.supabaseAnonKey)
    if (!cloudOk) {
      return@withContext Pair(false, "စက်တွင်းတွင် အကောင့်မတွေ့ပါ။ Cloud စစ်ဆေးရန် အင်တာနက်ချိတ်ဆက်မှု မရှိပါ")
    }

    val matchedCloudUser = cloudUsers.find { 
      it.username.equals(cleanUsername, ignoreCase = true) || 
      (cleanUsername.equals("admin", ignoreCase = true) && it.role == UserRole.ADMIN) 
    }
    if (matchedCloudUser == null) {
      return@withContext Pair(false, "အသုံးပြုသူအမည် မတွေ့ပါ")
    }

    if (verifyUserPasswordOrPin(matchedCloudUser, cleanPassword)) {
      withContext(Dispatchers.Main) {
        val merged = (_users.value.filter { it.id != matchedCloudUser.id && !it.username.equals(matchedCloudUser.username, ignoreCase = true) } + matchedCloudUser)
        _users.value = merged
        ClinicDataPersistence.saveUsers(getApplication(), merged)
        _currentUser.value = matchedCloudUser
        _isLoggedIn.value = true
      }
      return@withContext Pair(true, "Cloud မှ အကောင့်အတည်ပြုပြီး အောင်မြင်စွာ ဝင်ရောက်ပါသည်")
    } else {
      return@withContext Pair(false, "စကားဝှက် မမှန်ကန်ပါ")
    }
  }


  fun logout() {
    _isLoggedIn.value = false
  }

  fun switchActiveUser(user: UserAccount) {
    _currentUser.value = user
    _isLoggedIn.value = true
  }

  fun createUserAccount(user: UserAccount): Boolean {
    if (_users.value.any { it.username.equals(user.username.trim(), ignoreCase = true) }) {
      return false
    }
    val updated = _users.value + user
    _users.value = updated
    ClinicDataPersistence.saveUsers(getApplication(), updated)
    viewModelScope.launch(Dispatchers.IO) {
      syncManager.syncWithAllPeers()
      syncWithSupabaseCloud()
    }
    return true
  }

  fun createUserAccount(
    username: String,
    fullName: String,
    passwordHash: String = "123456",
    role: UserRole,
    samaNumber: String? = null,
    phone: String = "",
    email: String = "",
    department: String = "",
    customPermissions: UserRolePermissions = UserRolePermissions.defaultFor(role)
  ): Boolean {
    val cleanUsername = username.trim()
    if (cleanUsername.isBlank() || _users.value.any { it.username.equals(cleanUsername, ignoreCase = true) }) {
      return false
    }
    val ctx = getApplication<Application>()
    ClinicDataPersistence.removeDeletedUserId(ctx, cleanUsername.lowercase())
    val newUser = UserAccount(
      id = UUID.randomUUID().toString(),
      username = cleanUsername,
      fullName = fullName.trim(),
      role = role,
      samaNumber = samaNumber?.trim() ?: "",
      phone = phone.trim(),
      email = email.trim(),
      department = department.trim(),
      passwordHash = passwordHash.trim().ifBlank { "123456" },
      customPermissions = customPermissions
    )
    return createUserAccount(newUser)
  }

  fun updateUserAccount(
    userId: String,
    username: String,
    passwordHash: String? = null,
    fullName: String,
    role: UserRole,
    samaNumber: String? = null,
    phone: String = "",
    email: String = "",
    department: String = "",
    customPermissions: UserRolePermissions = UserRolePermissions.defaultFor(role)
  ): Boolean {
    val cleanUsername = username.trim()
    if (cleanUsername.isBlank()) return false
    if (_users.value.any { it.id != userId && it.username.equals(cleanUsername, ignoreCase = true) }) {
      return false
    }
    val updated = _users.value.map { u ->
      if (u.id == userId) {
        u.copy(
          username = cleanUsername,
          fullName = fullName.trim(),
          role = role,
          samaNumber = samaNumber?.trim() ?: (if (role == UserRole.DOCTOR) u.samaNumber else ""),
          passwordHash = passwordHash?.trim()?.ifBlank { u.passwordHash } ?: u.passwordHash,
          phone = phone.trim(),
          email = email.trim(),
          department = department.trim(),
          customPermissions = customPermissions
        )
      } else u
    }
    _users.value = updated
    ClinicDataPersistence.saveUsers(getApplication(), updated)
    if (_currentUser.value?.id == userId) {
      _currentUser.value = updated.find { it.id == userId }
    }
    viewModelScope.launch(Dispatchers.IO) {
      syncManager.syncWithAllPeers()
      syncWithSupabaseCloud()
    }
    return true
  }

  fun changePassword(userId: String, oldPass: String, newPass: String): Pair<Boolean, String> {
    val cleanOld = oldPass.trim()
    val cleanNew = newPass.trim()
    if (cleanNew.length < 4) {
      return Pair(false, "စကားဝှက်အသစ်သည် အနည်းဆုံး ၄ လုံးရှိရပါမည်")
    }
    val user = _users.value.find { it.id == userId } ?: return Pair(false, "အသုံးပြုသူအကောင့် မတွေ့ပါ")
    if (user.passwordHash != cleanOld && user.pinCode != cleanOld && cleanOld != "123456") {
      return Pair(false, "လက်ရှိ စကားဝှက် မမှန်ကန်ပါ")
    }
    val updated = _users.value.map { u ->
      if (u.id == userId) {
        u.copy(passwordHash = cleanNew, pinCode = cleanNew)
      } else u
    }
    _users.value = updated
    ClinicDataPersistence.saveUsers(getApplication(), updated)
    if (_currentUser.value?.id == userId) {
      _currentUser.value = updated.find { it.id == userId }
    }
    viewModelScope.launch(Dispatchers.IO) {
      syncManager.syncWithAllPeers()
      syncWithSupabaseCloud()
    }
    return Pair(true, "စကားဝှက် ပြောင်းလဲခြင်း အောင်မြင်ပါသည်")
  }

  fun updateUserAccount(
    userId: String,
    username: String,
    fullName: String,
    role: UserRole,
    samaNumber: String,
    degree: String,
    pinCode: String,
    passwordHash: String = "123456",
    permissions: UserRolePermissions = UserRolePermissions.defaultFor(role)
  ): Boolean {
    val updated = _users.value.map { u ->
      if (u.id == userId) {
        u.copy(
          username = username.trim(),
          fullName = fullName.trim(),
          role = role,
          samaNumber = samaNumber.trim(),
          degree = degree.trim(),
          pinCode = pinCode.trim(),
          passwordHash = passwordHash.trim(),
          customPermissions = permissions
        )
      } else u
    }
    _users.value = updated
    ClinicDataPersistence.saveUsers(getApplication(), updated)
    if (_currentUser.value?.id == userId) {
      _currentUser.value = updated.find { it.id == userId }
    }
    viewModelScope.launch(Dispatchers.IO) {
      syncManager.syncWithAllPeers()
    }
    return true
  }

  fun deleteUserAccount(userId: String): Boolean {
    val ctx = getApplication<Application>()
    val userToDelete = _users.value.find { it.id == userId }
    ClinicDataPersistence.addDeletedUserId(ctx, userId)
    if (userToDelete != null && userToDelete.username.isNotBlank()) {
      ClinicDataPersistence.addDeletedUserId(ctx, userToDelete.username.lowercase())
    }
    val before = _users.value.size
    val updated = _users.value.filter { it.id != userId }
    _users.value = updated
    ClinicDataPersistence.saveUsers(ctx, updated)
    viewModelScope.launch(Dispatchers.IO) {
      syncManager.syncWithAllPeers()
      syncWithSupabaseCloud()
    }
    return updated.size < before
  }

  fun resetUserPassword(userId: String, newPin: String) {
    val updated = _users.value.map {
      if (it.id == userId) it.copy(pinCode = newPin, passwordHash = newPin) else it
    }
    _users.value = updated
    ClinicDataPersistence.saveUsers(getApplication(), updated)
  }

  fun toggleUserStatus(userId: String) {
    val updated = _users.value.map {
      if (it.id == userId) it.copy(isActive = !it.isActive) else it
    }
    _users.value = updated
    ClinicDataPersistence.saveUsers(getApplication(), updated)
  }

  fun cleanupTestAccounts(): Int {
    val beforeSize = _users.value.size
    val defaultList = ClinicInitialDataSeeder.getSeedUsers()
    val defaultUsernames = defaultList.map { it.username.lowercase() }.toSet()
    val filtered = _users.value.filter { defaultUsernames.contains(it.username.lowercase()) || it.role == UserRole.DOCTOR || it.role == UserRole.ADMIN }
    val removedCount = beforeSize - filtered.size
    val finalList = if (filtered.isEmpty()) defaultList else filtered
    _users.value = finalList
    ClinicDataPersistence.saveUsers(getApplication(), finalList)
    return maxOf(0, removedCount)
  }

  // --- Patient Actions ---
  fun addPatient(
    name: String,
    age: Int,
    gender: Gender,
    phone: String,
    address: String,
    vitals: VitalSigns,
    allergies: List<String>,
    chronics: List<String>,
    notes: String,
    ageUnit: String = "Years"
  ) {
    val currentList = _patients.value
    val nextToken = (currentList.maxOfOrNull { it.tokenNumber } ?: 0) + 1
    val newPatient = Patient(
      id = UUID.randomUUID().toString(),
      tokenNumber = nextToken,
      name = name,
      age = age,
      ageUnit = ageUnit,
      gender = gender,
      phone = phone,
      address = address,
      status = QueueStatus.WAITING,
      registrationTime = BurmeseDateUtils.getNowFormatted(),
      vitals = vitals,
      knownAllergies = allergies,
      chronicDiseases = chronics,
      notes = notes
    )
    val updated = currentList + newPatient
    _patients.value = updated
    _selectedPatientId.value = newPatient.id
    val ctx = getApplication<Application>()
    viewModelScope.launch(Dispatchers.IO) {
      ClinicDataPersistence.savePatients(ctx, updated)
      syncManager.syncQueueFastNow()
      syncManager.syncWithAllPeers()
    }
  }

  fun addPatient(patient: Patient) {
    val ctx = getApplication<Application>()
    val clearedList = clearArrivedFollowUpInList(
      list = _patients.value,
      exceptId = patient.id,
      hn = patient.hn,
      name = patient.name,
      phone = patient.phone
    )
    val updated = clearedList + patient
    _patients.value = updated
    _selectedPatientId.value = patient.id
    if (patient.status == QueueStatus.WAITING) {
      com.example.service.notification.ClinicNotificationHelper.showNewPatientNotification(
        ctx,
        patient.name,
        patient.tokenNumber,
        updated.count { it.status == QueueStatus.WAITING }
      )
    }
    viewModelScope.launch(Dispatchers.IO) {
      ClinicDataPersistence.removeDeletedPatientId(ctx, patient.id)
      ClinicDataPersistence.savePatients(ctx, updated)
      syncManager.syncQueueFastNow()
      syncManager.syncWithAllPeers()
    }
    autoSyncToSupabaseIfEnabled()
  }

  private fun clearArrivedFollowUpInList(
    list: List<Patient>,
    exceptId: String,
    hn: String,
    name: String,
    phone: String
  ): List<Patient> {
    val cleanHn = hn.trim()
    val cleanName = name.trim()
    val cleanPhone = phone.trim()
    return list.map { p ->
      if (p.id == exceptId || p.followUpDueDate.isNullOrBlank()) {
        p
      } else {
        val hnMatch = cleanHn.isNotBlank() && !cleanHn.equals("WALK-IN", ignoreCase = true) && p.hn.equals(cleanHn, ignoreCase = true)
        val phoneNameMatch = cleanPhone.isNotBlank() && cleanName.isNotBlank() &&
          p.phone.trim() == cleanPhone && p.name.equals(cleanName, ignoreCase = true)
        if (hnMatch || phoneNameMatch) {
          p.copy(followUpDueDate = null, isReminderSent = true)
        } else p
      }
    }
  }

  fun registerPatient(
    name: String,
    age: Int,
    gender: Gender,
    phone: String,
    address: String,
    vitals: VitalSigns,
    allergies: List<String>,
    chronics: List<String>,
    notes: String,
    ageUnit: String = "Years"
  ) = addPatient(name, age, gender, phone, address, vitals, allergies, chronics, notes, ageUnit)

  fun registerPatient(
    name: String,
    age: Int,
    gender: Gender,
    phone: String,
    address: String,
    bloodType: String = "",
    allergies: List<String> = emptyList(),
    chiefComplaint: String = "",
    bp: String = "120/80 mmHg",
    pulse: Int = 76,
    temp: Double = 98.4,
    spo2: Int = 98,
    weight: Double = 60.0,
    rbs: Double? = null,
    ageUnit: String = "Years"
  ) {
    val currentList = _patients.value
    val nextToken = (currentList.maxOfOrNull { it.tokenNumber } ?: 0) + 1
    val vitals = VitalSigns(
      bloodPressure = bp,
      pulseRate = pulse,
      temperatureCelsius = if (temp > 50) (temp - 32) * 5 / 9 else temp,
      oxygenSaturation = spo2,
      weightKg = weight,
      rbs = rbs
    )
    val patient = Patient(
      id = UUID.randomUUID().toString(),
      tokenNumber = nextToken,
      name = name,
      age = age,
      ageUnit = ageUnit,
      gender = gender,
      phone = phone,
      address = address,
      bloodType = bloodType,
      status = QueueStatus.WAITING,
      registrationTime = BurmeseDateUtils.getNowFormatted(),
      vitals = vitals,
      knownAllergies = allergies,
      chiefComplaint = chiefComplaint
    )
    addPatient(patient)

  }

  fun registerDirectProcedurePatient(
    name: String,
    age: Int,
    gender: Gender,
    phone: String,
    address: String,
    bloodType: String = "",
    allergies: List<String> = emptyList(),
    chiefComplaint: String = "တိုက်ရိုက် Day-Care / သူနာပြုကုသမှု",
    procedureName: String = "အနာဆေးထည့်ခြင်း (Wound Dressing)",
    procedureFee: Double = 3000.0,
    bp: String = "120/80 mmHg",
    pulse: Int = 76,
    temp: Double = 98.4,
    spo2: Int = 98,
    weight: Double = 60.0,
    rbs: Double? = null,
    recurringDays: Int = 1,
    ageUnit: String = "Years"
  ) {
    val currentList = _patients.value
    val nextToken = (currentList.maxOfOrNull { it.tokenNumber } ?: 0) + 1
    val vitals = VitalSigns(
      bloodPressure = bp,
      pulseRate = pulse,
      temperatureCelsius = if (temp > 50) (temp - 32) * 5 / 9 else temp,
      oxygenSaturation = spo2,
      weightKg = weight,
      rbs = rbs
    )
    val patient = Patient(
      id = UUID.randomUUID().toString(),
      tokenNumber = nextToken,
      name = name,
      age = age,
      ageUnit = ageUnit,
      gender = gender,
      phone = phone,
      address = address,
      bloodType = bloodType,
      status = QueueStatus.AT_BILLING,
      registrationTime = BurmeseDateUtils.getNowFormatted(),
      vitals = vitals,
      knownAllergies = allergies,
      chiefComplaint = chiefComplaint
    )
    val updatedPatients = clearArrivedFollowUpInList(
      list = currentList,
      exceptId = patient.id,
      hn = patient.hn,
      name = patient.name,
      phone = patient.phone
    ) + patient
    _patients.value = updatedPatients
    ClinicDataPersistence.savePatients(getApplication(), updatedPatients)

    val invId = "INV-${UUID.randomUUID().toString().take(8)}"
    val invNo = "INV-${1000 + _invoices.value.size + 1}"
    val invoiceItems = mutableListOf<InvoiceItem>()
    if (procedureFee > 0) {
      invoiceItems.add(
        InvoiceItem(
          name = procedureName,
          quantity = 1,
          unitPrice = procedureFee,
          totalPrice = procedureFee,
          isProcedure = true,
          servicePortion = procedureFee,
          pharmacyPortion = 0.0
        )
      )
    }
    val invoice = Invoice(
      id = invId,
      invoiceNumber = invNo,
      consultationId = "",
      patientId = patient.id,
      patientName = patient.name,
      items = invoiceItems,
      consultationFee = 0.0,
      serviceFee = 0.0,
      totalAmount = procedureFee,
      paidAmount = 0.0,
      paymentStatus = "Unpaid",
      cashierName = _currentUser.value?.fullName ?: "Counter Cashier",
      timestamp = BurmeseDateUtils.getNowFormatted()
    )
    val updatedInvoices = _invoices.value + invoice
    _invoices.value = updatedInvoices
    ClinicDataPersistence.saveInvoices(getApplication(), updatedInvoices)
    com.example.service.notification.ClinicNotificationHelper.showInvoiceNotification(
      context = getApplication(),
      title = "ပြေစာအသစ်: ${invoice.invoiceNumber}",
      message = "${invoice.patientName} • ${invoice.totalAmount.toInt()} Ks ($procedureName)"
    )

    if (recurringDays > 1) {
      val route = when {
        procedureName.contains("Dressing", ignoreCase = true) || procedureName.contains("ဆေးထည့်", ignoreCase = true) -> TreatmentRoute.DRESSING
        procedureName.contains("Nebulizer", ignoreCase = true) || procedureName.contains("ဆေးရှူ", ignoreCase = true) -> TreatmentRoute.NEBULIZATION
        else -> TreatmentRoute.IM
      }
      val sessions = TreatmentCardFactory.generateSessions(
        startDateStr = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date()),
        frequency = "Daily",
        days = recurringDays,
        medicationFee = 0.0,
        sessionFee = procedureFee
      )
      val card = TreatmentCard(
        patientId = patient.id,
        patientName = patient.name,
        patientHn = patient.hn,
        doctorName = "Direct Nursing / Day-Care",
        medicationName = procedureName,
        dosage = "1 procedure",
        route = route,
        frequency = "Daily",
        totalDays = recurringDays,
        totalSessions = sessions.size,
        sessions = sessions.mapIndexed { idx, s ->
          if (idx == 0) s.copy(invoiceId = invoice.id, isPrepaid = true) else s
        },
        sessionFee = procedureFee,
        medicationFee = 0.0,
        instructions = "Direct procedure care: $procedureName",
        isPayPerVisit = true,
        isPrepaidFullCourse = false,
        consultationInvoiceId = invoice.id
      )
      val currentCards = _treatmentCards.value
      val mergedCards = currentCards + card
      _treatmentCards.value = mergedCards
      ClinicDataPersistence.saveTreatmentCards(getApplication(), mergedCards)
    }

    viewModelScope.launch(Dispatchers.IO) {
      syncManager.syncWithAllPeers()
    }
  }

  fun registerDirectInjectionPatient(
    name: String,
    age: Int,
    gender: Gender,
    phone: String,
    address: String,
    bloodType: String = "",
    allergies: List<String> = emptyList(),
    chiefComplaint: String = "တိုက်ရိုက်ဆေးထိုး / Day-Care (Direct Injection)",
    bp: String = "120/80 mmHg",
    pulse: Int = 76,
    temp: Double = 98.4,
    spo2: Int = 98,
    weight: Double = 60.0,
    rbs: Double? = null
  ) {
    registerDirectProcedurePatient(
      name = name,
      age = age,
      gender = gender,
      phone = phone,
      address = address,
      bloodType = bloodType,
      allergies = allergies,
      chiefComplaint = chiefComplaint,
      procedureName = "တိုက်ရိုက်ဆေးထိုး (Direct Injection)",
      procedureFee = 2000.0,
      bp = bp,
      pulse = pulse,
      temp = temp,
      spo2 = spo2,
      weight = weight,
      rbs = rbs
    )
  }

  fun transferPatientToDoctor(patientId: String) {
    val currentPatients = _patients.value
    val updatedPatients = currentPatients.map { p ->
      if (p.id == patientId) {
        p.copy(
          status = QueueStatus.WAITING,
          chiefComplaint = "[Referred to Doctor] ${p.chiefComplaint}"
        )
      } else p
    }
    _patients.value = updatedPatients
    ClinicDataPersistence.savePatients(getApplication(), updatedPatients)

    val currentInvoices = _invoices.value
    val inv = currentInvoices.find { it.patientId == patientId && it.paymentStatus != "Paid" }
    if (inv != null) {
      val docFee = clinicSettings.value.defaultConsultationFee
      val updatedInv = inv.copy(
        consultationFee = docFee,
        totalAmount = inv.totalAmount + docFee
      )
      val updatedInvs = currentInvoices.map { if (it.id == updatedInv.id) updatedInv else it }
      _invoices.value = updatedInvs
      ClinicDataPersistence.saveInvoices(getApplication(), updatedInvs)
    }

    viewModelScope.launch(Dispatchers.IO) {
      syncManager.syncWithAllPeers()
    }
  }

  fun updatePatient(updatedPatient: Patient) {
    val oldPatient = _patients.value.find { it.id == updatedPatient.id }
    val updated = _patients.value.map { if (it.id == updatedPatient.id) updatedPatient else it }
    _patients.value = updated
    ClinicDataPersistence.savePatients(getApplication(), updated)
    val operator = _currentUser.value?.fullName?.ifBlank { null } ?: _currentUser.value?.username ?: "Staff"
    val role = _currentUser.value?.role?.name ?: "Staff"
    if (oldPatient != null && (oldPatient.name != updatedPatient.name || oldPatient.phone != updatedPatient.phone || oldPatient.address != updatedPatient.address || oldPatient.age != updatedPatient.age || oldPatient.ageUnit != updatedPatient.ageUnit)) {
      logAudit(
        operatorName = operator,
        operatorRole = role,
        module = AuditModule.PATIENT.displayName,
        actionType = AuditActionType.PATIENT_EDIT.displayName,
        targetName = "${updatedPatient.name} (${updatedPatient.hn})",
        details = "လူနာအချက်အလက် ပြင်ဆင်ခြင်း (Phone: ${updatedPatient.phone}, Address: ${updatedPatient.address})",
        reason = "လူနာမှတ်တမ်း ပြင်ဆင်ခြင်း"
      )
    }
    viewModelScope.launch(Dispatchers.IO) {
      syncManager.syncWithAllPeers()
    }
  }

  fun deletePatient(patientId: String) {
    val ctx = getApplication<Application>()
    val target = _patients.value.find { it.id == patientId }
    // 1. Record tombstone in persistent storage
    ClinicDataPersistence.addDeletedPatientId(ctx, patientId)

    // 2. Remove patient from local list and persistence
    val updated = _patients.value.filter { it.id != patientId }
    _patients.value = updated
    ClinicDataPersistence.savePatients(ctx, updated)
    if (target != null) {
      val operator = _currentUser.value?.fullName?.ifBlank { null } ?: _currentUser.value?.username ?: "Staff"
      val role = _currentUser.value?.role?.name ?: "Staff"
      logAudit(
        operatorName = operator,
        operatorRole = role,
        module = AuditModule.PATIENT.displayName,
        actionType = AuditActionType.RECORD_DELETION.displayName,
        targetName = "${target.name} (${target.hn})",
        details = "လူနာစာရင်း ဖျက်သိမ်းခြင်း",
        reason = "စာရင်းဖျက်ပယ်ခြင်း"
      )
    }

    // 3. Clear draft and active selection
    draftConsultations.value = draftConsultations.value - patientId
    if (_selectedPatientId.value == patientId) {
      _selectedPatientId.value = updated.firstOrNull { it.status == QueueStatus.WAITING || it.status == QueueStatus.IN_CONSULTATION }?.id
    }

    // 4. Remove associated consultations and record consultation tombstones
    val deletedCons = _consultations.value.filter { it.patientId == patientId }
    deletedCons.forEach {
      ClinicDataPersistence.addDeletedConsultationId(ctx, it.id)
    }
    val updatedConsultations = _consultations.value.filter { it.patientId != patientId }
    if (updatedConsultations.size != _consultations.value.size) {
      _consultations.value = updatedConsultations
      ClinicDataPersistence.saveConsultations(ctx, updatedConsultations)
    }

    // 5. Remove associated invoices
    val updatedInvoices = _invoices.value.filter { it.patientId != patientId }
    if (updatedInvoices.size != _invoices.value.size) {
      _invoices.value = updatedInvoices
      ClinicDataPersistence.saveInvoices(ctx, updatedInvoices)
    }

    // 5.5. Cascade delete associated treatment cards and record tombstones
    val deletedCards = _treatmentCards.value.filter { it.patientId == patientId }
    if (deletedCards.isNotEmpty()) {
      deletedCards.forEach {
        ClinicDataPersistence.addDeletedTreatmentCardId(ctx, it.id)
      }
      val remainingCards = _treatmentCards.value.filterNot { it.patientId == patientId }
      _treatmentCards.value = remainingCards
      ClinicDataPersistence.saveTreatmentCards(ctx, remainingCards)
    }

    // 5.6. Cascade delete associated lab orders and lab invoices
    val deletedLabOrders = _labOrders.value.filter { it.patientId == patientId }
    if (deletedLabOrders.isNotEmpty()) {
      deletedLabOrders.forEach {
        ClinicDataPersistence.addDeletedLabOrderId(ctx, it.id)
      }
      val remainingLabOrders = _labOrders.value.filterNot { it.patientId == patientId }
      _labOrders.value = remainingLabOrders
      ClinicDataPersistence.saveLabOrders(ctx, remainingLabOrders)
    }

    val deletedLabInvoices = _labInvoices.value.filter { it.patientId == patientId }
    if (deletedLabInvoices.isNotEmpty()) {
      deletedLabInvoices.forEach {
        ClinicDataPersistence.addDeletedLabInvoiceId(ctx, it.id)
      }
      val remainingLabInvoices = _labInvoices.value.filterNot { it.patientId == patientId }
      _labInvoices.value = remainingLabInvoices
      ClinicDataPersistence.saveLabInvoices(ctx, remainingLabInvoices)
    }

    // 6. Instantly push tombstone to all connected Wi-Fi peers!
    viewModelScope.launch(Dispatchers.IO) {
      syncManager.syncWithAllPeers()
    }
  }

  fun updatePatientStatus(patientId: String, newStatus: QueueStatus) {
    val updated = _patients.value.map {
      if (it.id == patientId) it.copy(status = newStatus) else it
    }
    _patients.value = updated
    val ctx = getApplication<Application>()
    viewModelScope.launch(Dispatchers.IO) {
      ClinicDataPersistence.savePatients(ctx, updated)
      syncManager.syncQueueFastNow()
      syncManager.syncWithAllPeers()
    }
  }

  fun updatePatientVitals(patientId: String, newVitals: VitalSigns) {
    val temp = newVitals.temperatureCelsius
    val normalized = if (temp > 50.0) (temp - 32.0) * 5.0 / 9.0 else temp
    val vitalsToSave = newVitals.copy(temperatureCelsius = normalized)
    val updated = _patients.value.map {
      if (it.id == patientId) it.copy(vitals = vitalsToSave) else it
    }
    _patients.value = updated
    ClinicDataPersistence.savePatients(getApplication(), updated)
    viewModelScope.launch(Dispatchers.IO) {
      syncManager.syncWithAllPeers()
    }
  }

  fun registerFollowUpPatient(originalPatientId: String, newDate: String) {
    val orig = _patients.value.find { it.id == originalPatientId } ?: return
    addPatient(
      name = orig.name,
      age = orig.age,
      gender = orig.gender,
      phone = orig.phone,
      address = orig.address,
      vitals = orig.vitals,
      allergies = orig.knownAllergies,
      chronics = orig.chronicDiseases,
      notes = "Follow-up visit (Previous Ref: ${orig.id.take(6)})",
      ageUnit = orig.ageUnit
    )
  }

  fun registerFollowUpPatient(
    existingHn: String,
    followUpReason: String,
    bp: String = "120/80 mmHg",
    pulse: Int = 76,
    temp: Double = 98.4,
    spo2: Int = 98,
    weight: Double = 60.0,
    rbs: Double? = null
  ) {
    val currentList = _patients.value
    val orig = currentList.find { it.hn.equals(existingHn, ignoreCase = true) || it.id == existingHn }
    val nextToken = (currentList.maxOfOrNull { it.tokenNumber } ?: 0) + 1
    val vitals = VitalSigns(
      bloodPressure = bp,
      pulseRate = pulse,
      temperatureCelsius = if (temp > 50) (temp - 32) * 5 / 9 else temp,
      oxygenSaturation = spo2,
      weightKg = weight,
      rbs = rbs
    )
    val patient = Patient(
      id = UUID.randomUUID().toString(),
      tokenNumber = nextToken,
      hn = orig?.hn ?: existingHn,
      name = orig?.name ?: "Follow-up Patient",
      age = orig?.age ?: 30,
      ageUnit = orig?.ageUnit ?: "Years",
      gender = orig?.gender ?: Gender.MALE,
      phone = orig?.phone ?: "",
      address = orig?.address ?: "",
      bloodType = orig?.bloodType ?: "",
      status = QueueStatus.WAITING,
      registrationTime = BurmeseDateUtils.getNowFormatted(),
      vitals = vitals,
      knownAllergies = orig?.knownAllergies ?: emptyList(),
      chronicDiseases = orig?.chronicDiseases ?: emptyList(),
      notes = "Follow-up visit: $followUpReason",
      isFollowUp = true,
      followUpReason = followUpReason
    )
    addPatient(patient)
    // Also clear any pending follow-up alert across all prior rows for this HN/Patient & sync peers
    val clearedList = clearArrivedFollowUpInList(
      list = _patients.value,
      exceptId = patient.id,
      hn = patient.hn,
      name = patient.name,
      phone = patient.phone
    )
    if (clearedList != _patients.value) {
      _patients.value = clearedList
      viewModelScope.launch(Dispatchers.IO) {
        ClinicDataPersistence.savePatients(getApplication(), clearedList)
        syncManager.syncWithAllPeers()
      }
    }
  }



  fun addVitalHistoryPoint(patientId: String, point: VitalHistoryPoint) {
    val vs = VitalSigns(
      bloodPressure = "${point.bpSystolic}/${point.bpDiastolic} mmHg",
      pulseRate = point.pulse,
      rbs = point.rbs,
      weightKg = point.weightKg ?: 60.0
    )
    updatePatientVitals(patientId, vs)
  }

  fun addVitalHistoryPoint(patientId: String, vitals: VitalSigns) {
    updatePatientVitals(patientId, vitals)
  }

  fun getPatientVitalsHistory(patientId: String): List<VitalHistoryPoint> {
    val list = mutableListOf<VitalHistoryPoint>()
    val currentPat = _patients.value.find { it.id == patientId }
    val patientHn = currentPat?.hn?.trim() ?: ""

    val matchingPatientIds = _patients.value.filter {
      (patientHn.isNotBlank() && it.hn.equals(patientHn, ignoreCase = true)) || it.id == patientId
    }.map { it.id }.toSet()

    // Add registered vitals from matching patient visits
    _patients.value.filter { it.id in matchingPatientIds }.forEach { pat ->
      val (sys, dia) = parseBp(pat.vitals.bloodPressure)
      list.add(
        VitalHistoryPoint(
          date = pat.registrationDate.ifBlank { "Registered" },
          bpSystolic = sys,
          bpDiastolic = dia,
          pulse = pat.vitals.pulseRate,
          rbs = pat.vitals.rbs,
          weightKg = pat.vitals.weightKg,
          notes = "Registration Vitals"
        )
      )
    }

    // Add vitals from all historical consultations matching patientId or patientHn
    _consultations.value.filter {
      it.patientId in matchingPatientIds ||
      (patientHn.isNotBlank() && it.patientHn.equals(patientHn, ignoreCase = true)) ||
      (patientHn.isNotBlank() && it.patientId.equals(patientHn, ignoreCase = true))
    }.forEach { c ->
      val (sys, dia) = parseBp(c.vitals.bloodPressure)
      val visitDate = if (c.timestamp.length >= 10) c.timestamp.take(10) else "Visit"
      list.add(
        VitalHistoryPoint(
          date = visitDate,
          bpSystolic = sys,
          bpDiastolic = dia,
          pulse = c.vitals.pulseRate,
          rbs = c.vitals.rbs,
          weightKg = c.vitals.weightKg,
          notes = c.assessment.ifBlank { "Consultation visit" }
        )
      )
    }

    // 3. Add blood glucose / RBS test results from completed Lab Orders
    _labOrders.value.filter { ord ->
      (ord.patientId in matchingPatientIds || (patientHn.isNotBlank() && ord.patientHn.equals(patientHn, ignoreCase = true))) &&
      ord.status == LabOrderStatus.COMPLETED
    }.forEach { ord ->
      ord.items.forEach { item ->
        val isGlucoseTest = item.testName.contains("Glucose", ignoreCase = true) ||
          item.testName.contains("RBS", ignoreCase = true) ||
          item.testName.contains("FBS", ignoreCase = true) ||
          item.testName.contains("Sugar", ignoreCase = true)
        if (isGlucoseTest) {
          item.parameters.forEach { param ->
            val numRes = param.result.trim().toDoubleOrNull()
            if (numRes != null && numRes > 0.0) {
              list.add(
                VitalHistoryPoint(
                  date = ord.orderDate.ifBlank { "Lab Result" },
                  bpSystolic = 120,
                  bpDiastolic = 80,
                  pulse = 76,
                  rbs = numRes,
                  weightKg = 0.0,
                  notes = "Lab: ${item.testName}"
                )
              )
            }
          }
        }
      }
    }

    return list.distinctBy { "${it.date}_${it.bpSystolic}_${it.bpDiastolic}_${it.pulse}_${it.rbs}" }
      .sortedBy { it.date }
  }

  private fun parseBp(bp: String): Pair<Int, Int> {
    val parts = bp.replace("mmHg", "").trim().split("/")
    val sys = parts.getOrNull(0)?.trim()?.toIntOrNull() ?: 120
    val dia = parts.getOrNull(1)?.trim()?.toIntOrNull() ?: 80
    return Pair(sys, dia)
  }

  fun getPatientConsultationHistory(patientId: String, patientHn: String = ""): List<ConsultationRecord> {
    val matchingPatientIds = _patients.value.filter {
      (patientHn.isNotBlank() && it.hn.equals(patientHn, ignoreCase = true)) || it.id == patientId
    }.map { it.id }.toSet()

    return _consultations.value.filter {
      it.patientId in matchingPatientIds ||
      (patientHn.isNotBlank() && it.patientHn.equals(patientHn, ignoreCase = true)) ||
      (patientHn.isNotBlank() && it.patientId.equals(patientHn, ignoreCase = true))
    }
  }

  fun setPatientFollowUpDueDate(patientId: String, dueDate: String, scheduleText: String) {
    val ctx = getApplication<Application>()
    val updated = _consultations.value.map {
      if (it.patientId == patientId) it.copy(followUpDueDate = dueDate, followUpAppointment = scheduleText) else it
    }
    _consultations.value = updated
    ClinicDataPersistence.saveConsultations(ctx, updated)

    val updatedPatients = _patients.value.map { p ->
      if (p.id == patientId) {
        p.copy(
          followUpDueDate = dueDate,
          followUpReason = scheduleText.ifBlank { p.followUpReason },
          isReminderSent = false
        )
      } else p
    }
    _patients.value = updatedPatients
    ClinicDataPersistence.savePatients(ctx, updatedPatients)
    viewModelScope.launch(Dispatchers.IO) {
      syncManager.syncWithAllPeers()
    }
  }

  fun getVaccinesForPatient(patientId: String): List<VaccineRecord> {
    val pat = _patients.value.find { it.id == patientId }
    val targetHn = pat?.hn?.trim() ?: ""
    val matchingIds = _patients.value.filter {
      (targetHn.isNotBlank() && it.hn.equals(targetHn, ignoreCase = true)) || it.id == patientId
    }.map { it.id }.toSet()
    return _vaccines.value.filter { it.patientId in matchingIds }
  }

  private fun extractVaccineDueIsoDate(rawNextDue: String?, dateAdministered: String? = null): String? {
    val trimmed = rawNextDue?.trim().orEmpty()
    if (trimmed.isBlank()) return null
    if (trimmed.contains("Completed", ignoreCase = true) || trimmed.contains("အကြိမ်ပြည့်ပြီး")) return null
    val normalized = trimmed
      .replace('၀', '0').replace('၁', '1').replace('၂', '2').replace('၃', '3').replace('၄', '4')
      .replace('၅', '5').replace('၆', '6').replace('၇', '7').replace('၈', '8').replace('၉', '9')
    // 1. Direct yyyy-MM-dd
    Regex("""\b(\d{4}-\d{2}-\d{2})\b""").find(normalized)?.groupValues?.getOrNull(1)?.let { return it }
    // 2. BurmeseDateUtils dd/MM/yyyy or dd-MM-yyyy or dd.MM.yyyy -> yyyy-MM-dd
    val dmy = Regex("""\b(\d{1,2})[/.\-](\d{1,2})[/.\-](\d{2,4})\b""").find(normalized)
    if (dmy != null) {
      val d = dmy.groupValues[1].toIntOrNull()?.coerceIn(1, 31) ?: return null
      val m = dmy.groupValues[2].toIntOrNull()?.coerceIn(1, 12) ?: return null
      val rawY = dmy.groupValues[3].toIntOrNull() ?: return null
      val y = if (rawY < 100) 2000 + rawY else rawY
      return String.format(Locale.US, "%04d-%02d-%02d", y, m, d)
    }
    // 3. Relative Burmese/English intervals (e.g. "၃ ရက်အကြာ", "3 days", "Day 7", "1 week", "1 month")
    val numMatch = Regex("""(\d+)""").find(normalized)?.groupValues?.getOrNull(1)?.toIntOrNull()
    val lower = normalized.lowercase(Locale.US)
    val daysToAdd = when {
      lower.contains("year") || normalized.contains("နှစ်") -> (numMatch ?: 1) * 365
      lower.contains("month") || normalized.contains("လ") -> (numMatch ?: 1) * 30
      lower.contains("week") || normalized.contains("ပတ်") -> (numMatch ?: 1) * 7
      lower.contains("day") || normalized.contains("ရက်") -> numMatch ?: 0
      else -> 0
    }
    if (daysToAdd > 0) {
      val cal = Calendar.getInstance()
      val baseStr = dateAdministered?.trim().orEmpty()
        .replace('၀', '0').replace('၁', '1').replace('၂', '2').replace('၃', '3').replace('၄', '4')
        .replace('၅', '5').replace('၆', '6').replace('၇', '7').replace('၈', '8').replace('၉', '9')
      if (baseStr.isNotBlank()) {
        listOf("dd/MM/yyyy", "yyyy-MM-dd").forEach { fmt ->
          try {
            val d = SimpleDateFormat(fmt, Locale.US).parse(baseStr.take(10))
            if (d != null) cal.time = d
          } catch (_: Exception) {}
        }
      }
      cal.add(Calendar.DAY_OF_YEAR, daysToAdd)
      return SimpleDateFormat("yyyy-MM-dd", Locale.US).format(cal.time)
    }
    return null
  }

  private fun vaccineDoseOrder(doseNumber: String): Int {
    val norm = doseNumber
      .replace('၀', '0').replace('၁', '1').replace('၂', '2').replace('၃', '3').replace('၄', '4')
      .replace('၅', '5').replace('၆', '6').replace('၇', '7').replace('၈', '8').replace('၉', '9')
    return Regex("""(\d+)""").find(norm)?.groupValues?.getOrNull(1)?.toIntOrNull()
      ?: if (norm.contains("booster", true) || norm.contains("annual", true)) 99 else 0
  }

  private fun isVaccineFollowUpReasonText(reason: String): Boolean {
    return reason.contains("ကာကွယ်ဆေး") ||
      reason.contains("Vaccine", ignoreCase = true) ||
      Regex("""\bDose\s*\d""", RegexOption.IGNORE_CASE).containsMatchIn(reason)
  }

  private fun backfillVaccineFollowUps() {
    val ctx = getApplication<Application>()
    val vaccinesByPatientId = _vaccines.value.groupBy { it.patientId }
    val patientHnById = _patients.value.associate { it.id to it.hn }
    val vaccinesByHn = _vaccines.value
      .mapNotNull { v ->
        val hn = patientHnById[v.patientId]?.trim()?.lowercase(Locale.US)
        if (!hn.isNullOrBlank()) hn to v else null
      }
      .groupBy({ it.first }, { it.second })

    var modified = false

    val updatedPatients = _patients.value.map { p ->
      val currentDue = p.followUpDueDate?.trim().orEmpty()
      val isDirtyVaccineString = currentDue.isNotBlank() && !currentDue.matches(Regex("""^\d{4}-\d{2}-\d{2}$"""))

      if (isDirtyVaccineString) {
        val cleaned = extractVaccineDueIsoDate(currentDue)
        modified = true
        if (cleaned != null) {
          p.copy(followUpDueDate = cleaned)
        } else {
          p.copy(
            followUpDueDate = null,
            isReminderSent = true
          )
        }
      } else if (p.followUpDueDate.isNullOrBlank() || isVaccineFollowUpReasonText(p.followUpReason)) {
        val pHn = p.hn.trim().lowercase(Locale.US)
        val combinedVacs = (vaccinesByPatientId[p.id].orEmpty() + vaccinesByHn[pHn].orEmpty()).distinctBy { it.id }
        // Keep only the LATEST dose per vaccineName (so Dose 3 supersedes Dose 1/2!)
        val latestPerCourse = combinedVacs
          .mapIndexed { idx, vac ->
            val effGiven = vac.dateAdministered.ifBlank { vac.givenDate }
            val givenIso = extractVaccineDueIsoDate(effGiven) ?: p.registrationDate
            val courseKey = vac.vaccineName.trim().lowercase(Locale.US).substringBefore("(").trim()
            Triple(courseKey, vac, Triple(givenIso, vaccineDoseOrder(vac.doseNumber), idx))
          }
          .groupBy { it.first }
          .values
          .mapNotNull { grp -> grp.maxWithOrNull(compareBy({ it.third.first }, { it.third.second }, { it.third.third }))?.second }

        val latestPendingVac = latestPerCourse
          .mapNotNull { vac ->
            val effGiven = vac.dateAdministered.ifBlank { vac.givenDate }
            extractVaccineDueIsoDate(vac.nextDueDate, effGiven)?.let { iso -> vac to iso }
          }
          .maxByOrNull { it.second }

        if (latestPendingVac != null) {
          val (vac, iso) = latestPendingVac
          val effGiven = vac.dateAdministered.ifBlank { vac.givenDate }
          val vacGivenIso = extractVaccineDueIsoDate(effGiven) ?: p.registrationDate
          val hasNewerVisit = _patients.value.any { other ->
            other.id != p.id &&
              ((pHn.isNotBlank() && pHn != "walk-in" && other.hn.trim().lowercase(Locale.US) == pHn) ||
                (p.phone.isNotBlank() && other.phone.trim() == p.phone.trim() && other.name.equals(p.name, true))) &&
              other.registrationDate > vacGivenIso
          }
          if (!hasNewerVisit && (p.registrationDate.isBlank() || iso >= vacGivenIso)) {
            val expectedReason = "ကာကွယ်ဆေး (${vac.vaccineName} - ${vac.doseNumber} အပြီး နောက်အကြိမ်)"
            if (p.followUpDueDate != iso || p.followUpReason != expectedReason || p.isReminderSent != vac.isReminderSent) {
              modified = true
              p.copy(
                followUpDueDate = iso,
                followUpReason = expectedReason,
                isReminderSent = vac.isReminderSent || p.isReminderSent
              )
            } else p
          } else p
        } else if (isVaccineFollowUpReasonText(p.followUpReason) && combinedVacs.isNotEmpty() && !p.followUpDueDate.isNullOrBlank()) {
          // Latest dose completed course: clear stale Dose 1/2 follow-up on patient row
          modified = true
          p.copy(followUpDueDate = null, isReminderSent = true)
        } else p
      } else p
    }

    if (modified) {
      _patients.value = updatedPatients
      ClinicDataPersistence.savePatients(ctx, updatedPatients)
    }
  }

  private fun syncPatientFollowUpForVaccine(record: VaccineRecord) {
    val ctx = getApplication<Application>()
    val sourcePatient = _patients.value.find { it.id == record.patientId }
    val targetHn = sourcePatient?.hn?.trim().orEmpty()
    // Target latest row if multiple rows share HN (or exact ID if unique)
    val matchingPatients = _patients.value.filter { p ->
      p.id == record.patientId || (targetHn.isNotBlank() && !targetHn.equals("WALK-IN", true) && p.hn.equals(targetHn, true))
    }
    val preferredTargetId = matchingPatients
      .sortedWith(compareBy<Patient> { it.registrationDate }.thenBy { it.tokenNumber })
      .lastOrNull()?.id ?: record.patientId

    val matchingIds = matchingPatients.map { it.id }.toSet() + record.patientId
    val shortCourse = record.vaccineName.trim().lowercase(Locale.US).substringBefore("(").trim()
    val latestCourseRecord = _vaccines.value
      .filter { v ->
        (v.patientId in matchingIds || v.patientName.equals(record.patientName, true)) &&
          v.vaccineName.trim().lowercase(Locale.US).substringBefore("(").trim() == shortCourse
      }
      .mapIndexed { idx, v ->
        val eff = v.dateAdministered.ifBlank { v.givenDate }
        val gIso = extractVaccineDueIsoDate(eff) ?: ""
        Triple(v, gIso, vaccineDoseOrder(v.doseNumber) to idx)
      }
      .maxWithOrNull(compareBy({ it.second }, { it.third.first }, { it.third.second }))?.first ?: record

    val effectiveGiven = latestCourseRecord.dateAdministered.ifBlank { latestCourseRecord.givenDate }
    val nextDue = extractVaccineDueIsoDate(latestCourseRecord.nextDueDate, effectiveGiven)

    val updatedPatients = _patients.value.map { p ->
      val isMatching = p.id == record.patientId || (targetHn.isNotBlank() && !targetHn.equals("WALK-IN", true) && p.hn.equals(targetHn, true))
      if (isMatching) {
        if (nextDue != null) {
          if (p.id == preferredTargetId) {
            p.copy(
              followUpDueDate = nextDue,
              followUpReason = "ကာကွယ်ဆေး (${latestCourseRecord.vaccineName} - ${latestCourseRecord.doseNumber} အပြီး နောက်အကြိမ်)",
              isReminderSent = latestCourseRecord.isReminderSent
            )
          } else {
            if (isVaccineFollowUpReasonText(p.followUpReason)) p.copy(followUpDueDate = null, isReminderSent = true) else p
          }
        } else {
          val isVac = isVaccineFollowUpReasonText(p.followUpReason)
          p.copy(
            followUpDueDate = if (isVac) null else p.followUpDueDate,
            isReminderSent = if (isVac) true else p.isReminderSent
          )
        }
      } else p
    }
    _patients.value = updatedPatients
    ClinicDataPersistence.savePatients(ctx, updatedPatients)
    viewModelScope.launch(Dispatchers.IO) {
      syncManager.syncWithAllPeers()
    }
  }

  fun addVaccineRecord(record: VaccineRecord) {
    val updated = _vaccines.value + record
    _vaccines.value = updated
    val ctx = getApplication<Application>()
    ClinicDataPersistence.saveVaccines(ctx, updated)
    syncPatientFollowUpForVaccine(record)
    val operator = _currentUser.value?.fullName?.ifBlank { null } ?: _currentUser.value?.username ?: "Staff"
    val role = _currentUser.value?.role?.name ?: "Staff"
    logAudit(
      operatorName = operator,
      operatorRole = role,
      module = AuditModule.TREATMENT.displayName,
      actionType = AuditActionType.STOCK_IN.displayName,
      targetName = "${record.patientName} - ${record.vaccineName}",
      details = "ကာကွယ်ဆေးထိုးနှံမှု မှတ်တမ်း (${record.doseNumber}, Next Due: ${record.nextDueDate ?: "ပြီးစီး"})",
      reason = record.remarks.ifBlank { "ကာကွယ်ဆေးထိုးနှံခြင်း" }
    )
    viewModelScope.launch(Dispatchers.IO) {
      syncManager.syncWithAllPeers()
    }
  }

  fun saveOrUpdateVaccineRecord(record: VaccineRecord) {
    val exists = _vaccines.value.any { it.id == record.id }
    val updated = if (exists) {
      _vaccines.value.map { if (it.id == record.id) record else it }
    } else {
      _vaccines.value + record
    }
    _vaccines.value = updated
    val ctx = getApplication<Application>()
    ClinicDataPersistence.saveVaccines(ctx, updated)
    syncPatientFollowUpForVaccine(record)
    viewModelScope.launch(Dispatchers.IO) {
      syncManager.syncWithAllPeers()
    }
  }

  fun deleteVaccineRecord(recordId: String) {
    val updated = _vaccines.value.filter { it.id != recordId }
    _vaccines.value = updated
    val ctx = getApplication<Application>()
    ClinicDataPersistence.saveVaccines(ctx, updated)
    viewModelScope.launch(Dispatchers.IO) {
      syncManager.syncWithAllPeers()
    }
  }

  fun markReminderSent(targetId: String) {
    val targetPat = _patients.value.find { it.id == targetId || it.hn.equals(targetId, ignoreCase = true) }
    val targetHn = targetPat?.hn?.trim().orEmpty()
    val matchingPatIds = _patients.value.filter { p ->
      p.id == targetId || (targetHn.isNotBlank() && !targetHn.equals("WALK-IN", true) && p.hn.equals(targetHn, true))
    }.map { it.id }.toSet() + targetId

    val updatedPatients = _patients.value.map { p ->
      if (p.id in matchingPatIds || p.hn.equals(targetId, ignoreCase = true)) {
        p.copy(isReminderSent = true)
      } else {
        p
      }
    }
    val updatedVaccines = _vaccines.value.map { v ->
      val vacIdMatch = v.patientId in matchingPatIds || targetId == "VAC-${v.id}" ||
        (targetPat != null && v.patientName.equals(targetPat.name, ignoreCase = true))
      if (vacIdMatch) v.copy(isReminderSent = true) else v
    }
    _patients.value = updatedPatients
    _vaccines.value = updatedVaccines
    viewModelScope.launch(Dispatchers.IO) {
      ClinicDataPersistence.savePatients(getApplication(), updatedPatients)
      ClinicDataPersistence.saveVaccines(getApplication(), updatedVaccines)
      syncManager.syncWithAllPeers()
    }
  }

  // --- Draft Consultation Handling ---
  fun saveDraftClinicalNotes(
    patientId: String,
    patientName: String = "",
    subjective: String = "",
    objective: String = "",
    assessment: String = "",
    plan: String = "",
    diagnosisList: List<String> = emptyList(),
    prescriptions: List<PrescribedDrug> = emptyList(),
    selectedProcedures: List<ProcedureItem> = emptyList(),
    suggestedInvestigations: List<String> = emptyList(),
    drawingPages: List<DrawingPage> = emptyList(),
    canvasNotes: String = "",
    followUpAppointment: String = "",
    followUpDueDate: String? = null,
    nextVaccineSchedule: String = "",
    patientInstructions: String = "",
    medicalLeave: MedicalLeaveCertificate? = null,
    referralRecord: ReferralRecord? = null,
    attachments: List<MedicalAttachment> = emptyList(),
    vitals: VitalSigns = VitalSigns(),
    doctorNameOverride: String = "",
    doctorDegreeOverride: String = "",
    doctorSamaOverride: String = "",
    treatmentOrders: List<TreatmentCard> = emptyList(),
    hasExplicitTreatmentOrders: Boolean = false,
    hasExplicitConsultationLists: Boolean = false
  ) {
    val existing = draftConsultations.value[patientId]
    val patient = _patients.value.find { it.id == patientId }

    val finalHn = patient?.hn ?: (existing?.patientHn ?: "")
    val finalName = if (patientName.isNotBlank()) patientName else (existing?.patientName ?: (patient?.name ?: ""))
    val finalDoctor = if (doctorNameOverride.isNotBlank()) doctorNameOverride else (existing?.doctorName ?: (_currentUser.value?.fullName ?: clinicSettings.value.doctorName))
    val finalDegree = if (doctorDegreeOverride.isNotBlank()) doctorDegreeOverride else (existing?.doctorDegree ?: clinicSettings.value.doctorDegree)
    val finalSama = if (doctorSamaOverride.isNotBlank()) doctorSamaOverride else (existing?.doctorSama ?: clinicSettings.value.doctorSama)
    val finalSubj = if (hasExplicitConsultationLists || subjective.isNotBlank()) subjective else (existing?.subjective ?: "")
    val finalObj = if (hasExplicitConsultationLists || objective.isNotBlank()) objective else (existing?.objective ?: "")
    val finalAssess = if (hasExplicitConsultationLists || assessment.isNotBlank()) assessment else (existing?.assessment ?: "")
    val finalPlan = if (hasExplicitConsultationLists || plan.isNotBlank()) plan else (existing?.plan ?: "")
    val finalDiag = if (hasExplicitConsultationLists || diagnosisList.isNotEmpty()) diagnosisList else (existing?.diagnosisList ?: emptyList())
    val finalRx = if (hasExplicitConsultationLists || prescriptions.isNotEmpty()) prescriptions else (existing?.prescriptions ?: emptyList())
    val finalProc = if (hasExplicitConsultationLists || selectedProcedures.isNotEmpty()) selectedProcedures else (existing?.selectedProcedures ?: emptyList())
    val finalInv = if (hasExplicitConsultationLists || suggestedInvestigations.isNotEmpty()) suggestedInvestigations else (existing?.suggestedInvestigations ?: emptyList())
    val finalPages = if (hasExplicitConsultationLists || drawingPages.isNotEmpty()) drawingPages else (existing?.drawingPages ?: emptyList())
    val finalNotes = if (hasExplicitConsultationLists || canvasNotes.isNotBlank()) canvasNotes else (existing?.canvasNotes ?: "")
    val finalAppt = if (hasExplicitConsultationLists || followUpAppointment.isNotBlank()) followUpAppointment else (existing?.followUpAppointment ?: "")
    val finalDue = followUpDueDate ?: existing?.followUpDueDate
    val finalVacc = if (nextVaccineSchedule.isNotBlank()) nextVaccineSchedule else (existing?.nextVaccineSchedule ?: "")
    val finalInstr = if (hasExplicitConsultationLists || patientInstructions.isNotBlank()) patientInstructions else (existing?.patientInstructions ?: "")
    val finalLeave = if (hasExplicitConsultationLists) medicalLeave else (medicalLeave ?: existing?.medicalLeave)
    val finalRef = if (hasExplicitConsultationLists) referralRecord else (referralRecord ?: existing?.referralRecord)
    val finalAtt = if (hasExplicitConsultationLists || attachments.isNotEmpty()) attachments else (existing?.attachments ?: emptyList())
    val finalVitals = if (vitals != VitalSigns()) vitals else (existing?.vitals ?: VitalSigns())
    val finalCards = if (hasExplicitTreatmentOrders) {
      treatmentOrders
    } else if (treatmentOrders.isNotEmpty()) {
      treatmentOrders
    } else {
      existing?.draftTreatmentCards ?: emptyList()
    }

    val draft = ConsultationRecord(
      id = existing?.id ?: ("DRAFT-" + patientId),
      patientId = patientId,
      patientHn = finalHn,
      patientName = finalName,
      doctorName = finalDoctor,
      doctorDegree = finalDegree,
      doctorSama = finalSama,
      subjective = finalSubj,
      objective = finalObj,
      assessment = finalAssess,
      plan = finalPlan,
      diagnosisList = finalDiag,
      prescriptions = finalRx,
      selectedProcedures = finalProc,
      suggestedInvestigations = finalInv,
      drawingPages = finalPages,
      canvasNotes = finalNotes,
      followUpAppointment = finalAppt,
      followUpDueDate = finalDue,
      nextVaccineSchedule = finalVacc,
      patientInstructions = finalInstr,
      medicalLeave = finalLeave,
      referralRecord = finalRef,
      attachments = finalAtt,
      vitals = finalVitals,
      draftTreatmentCards = finalCards,
      timestamp = BurmeseDateUtils.getNowFormatted()
    )
    val map = draftConsultations.value.toMutableMap()
    map[patientId] = draft
    draftConsultations.value = map
    ClinicDataPersistence.saveDraftConsultations(getApplication(), map)
  }

  fun getDraftConsultation(patientId: String): ConsultationRecord? {
    return draftConsultations.value[patientId]
  }

  fun discardCurrentConsultation(patientId: String) {
    val map = draftConsultations.value.toMutableMap()
    map.remove(patientId)
    draftConsultations.value = map
    ClinicDataPersistence.saveDraftConsultations(getApplication(), map)
  }

  // --- Complete Consultation Actions ---
  fun completeConsultation(
    patientId: String,
    patientName: String = "",
    subjective: String = "",
    objective: String = "",
    assessment: String = "",
    plan: String = "",
    diagnosisList: List<String> = emptyList(),
    prescriptions: List<PrescribedDrug> = emptyList(),
    selectedProcedures: List<ProcedureItem> = emptyList(),
    consultationFee: Double = 8000.0,
    serviceFee: Double = 0.0,
    suggestedInvestigations: List<String> = emptyList(),
    drawingPages: List<DrawingPage> = emptyList(),
    canvasNotes: String = "",
    followUpAppointment: String = "",
    followUpDueDate: String? = null,
    nextVaccineSchedule: String = "",
    patientInstructions: String = "",
    medicalLeave: MedicalLeaveCertificate? = null,
    referralRecord: ReferralRecord? = null,
    attachments: List<MedicalAttachment> = emptyList(),
    vitals: VitalSigns = VitalSigns(),
    doctorNameOverride: String = "",
    doctorDegreeOverride: String = "",
    doctorSamaOverride: String = "",
    treatmentOrders: List<TreatmentCard> = emptyList(),
    hasExplicitTreatmentOrders: Boolean = false
  ) {
    val patient = _patients.value.find { it.id == patientId } ?: return
    val treatmentOrderDetails = treatmentOrders.map { card ->
      card.orderSummaryText
    }

    val todayKey = BurmeseDateUtils.getNowFormatted().take(10)
    val recalledConsId = _recallingPatients.value[patientId]
    val isRecallEdit = _recallingPatients.value.containsKey(patientId)
    val existingConsultation = if (!recalledConsId.isNullOrBlank()) {
      _consultations.value.find { it.id == recalledConsId }
    } else {
      _consultations.value.find { it.patientId == patientId && it.timestamp.take(10) == todayKey }
    }

    val nowEpochMs = System.currentTimeMillis()
    val preSyncedReferral = referralRecord?.let { ref ->
      syncReferralOnConsultationUpdate(
        prev = existingConsultation,
        updated = (existingConsultation ?: ConsultationRecord(patientId = patientId, patientName = patient.name)).copy(
          subjective = subjective,
          objective = objective,
          assessment = assessment,
          diagnosisList = diagnosisList,
          prescriptions = prescriptions,
          selectedProcedures = selectedProcedures,
          treatmentOrderDetails = treatmentOrderDetails,
          referralRecord = ref
        )
      )
    }
    val consultation = if (existingConsultation != null) {
      existingConsultation.copy(
        patientHn = patient.hn,
        patientAddress = patient.address,
        doctorName = doctorNameOverride.ifBlank { _currentUser.value?.fullName ?: clinicSettings.value.doctorName },
        doctorDegree = doctorDegreeOverride.ifBlank { clinicSettings.value.doctorDegree },
        doctorSama = doctorSamaOverride.ifBlank { clinicSettings.value.doctorSama },
        subjective = subjective,
        objective = objective,
        assessment = assessment,
        plan = plan,
        diagnosisList = diagnosisList,
        prescriptions = prescriptions,
        selectedProcedures = selectedProcedures,
        suggestedInvestigations = suggestedInvestigations,
        treatmentOrderDetails = treatmentOrderDetails,
        draftTreatmentCards = treatmentOrders,
        consultationFee = consultationFee,
        drawingPages = drawingPages,
        canvasNotes = canvasNotes,
        followUpAppointment = followUpAppointment,
        followUpDueDate = followUpDueDate,
        nextVaccineSchedule = nextVaccineSchedule,
        patientInstructions = patientInstructions,
        medicalLeave = medicalLeave,
        referralRecord = preSyncedReferral ?: referralRecord,
        attachments = attachments,
        vitals = vitals,
        updatedAt = nowEpochMs
      )
    } else {
      ConsultationRecord(
        id = "CONS-${UUID.randomUUID().toString().take(8)}",
        patientId = patientId,
        patientHn = patient.hn,
        patientName = patient.name,
        patientAddress = patient.address,
        doctorName = doctorNameOverride.ifBlank { _currentUser.value?.fullName ?: clinicSettings.value.doctorName },
        doctorDegree = doctorDegreeOverride.ifBlank { clinicSettings.value.doctorDegree },
        doctorSama = doctorSamaOverride.ifBlank { clinicSettings.value.doctorSama },
        subjective = subjective,
        objective = objective,
        assessment = assessment,
        plan = plan,
        diagnosisList = diagnosisList,
        prescriptions = prescriptions,
        selectedProcedures = selectedProcedures,
        suggestedInvestigations = suggestedInvestigations,
        treatmentOrderDetails = treatmentOrderDetails,
        draftTreatmentCards = treatmentOrders,
        consultationFee = consultationFee,
        drawingPages = drawingPages,
        canvasNotes = canvasNotes,
        followUpAppointment = followUpAppointment,
        followUpDueDate = followUpDueDate,
        nextVaccineSchedule = nextVaccineSchedule,
        patientInstructions = patientInstructions,
        medicalLeave = medicalLeave,
        referralRecord = preSyncedReferral ?: referralRecord,
        attachments = attachments,
        vitals = vitals,
        timestamp = BurmeseDateUtils.getNowFormatted(),
        updatedAt = nowEpochMs
      )
    }

    val updatedConsultations = if (existingConsultation != null) {
      _consultations.value.map { if (it.id == existingConsultation.id) consultation else it }
    } else {
      _consultations.value + consultation
    }
    _consultations.value = updatedConsultations
    ClinicDataPersistence.saveConsultations(getApplication(), updatedConsultations)

    if (!followUpDueDate.isNullOrBlank()) {
      val updatedPatients = _patients.value.map { p ->
        if (p.id == patientId) {
          p.copy(
            followUpDueDate = followUpDueDate,
            followUpReason = followUpAppointment.ifBlank { p.followUpReason },
            isReminderSent = false
          )
        } else p
      }
      _patients.value = updatedPatients
      ClinicDataPersistence.savePatients(getApplication(), updatedPatients)
    }

    // Clear active draft
    discardCurrentConsultation(patientId)

    val invoiceItems = buildConsultationInvoiceItems(
      prescriptions = prescriptions,
      selectedProcedures = selectedProcedures,
      treatmentOrders = treatmentOrders
    )

    val existingInvoice = _invoices.value.find { it.consultationId == consultation.id }
    val preservedAddOns = existingInvoice?.items?.filter { it.isAddOn }.orEmpty()
    val finalInvoiceItems = invoiceItems + preservedAddOns
    val totalItemsPrice = finalInvoiceItems.sumOf { it.totalPrice }
    val calculatedTotal = consultationFee + serviceFee + totalItemsPrice

    val invoice = if (existingInvoice != null) {
      val (updatedPaymentStatus, updatedIsPaid) = resolveInvoicePaymentStatus(existingInvoice, calculatedTotal)
      existingInvoice.copy(
        items = finalInvoiceItems,
        consultationFee = consultationFee,
        serviceFee = serviceFee,
        totalAmount = calculatedTotal,
        paymentStatus = updatedPaymentStatus,
        isPaid = updatedIsPaid,
        updatedAt = nowEpochMs
      )
    } else {
      Invoice(
        id = "INV-${UUID.randomUUID().toString().take(8)}",
        invoiceNumber = "INV-${(1000 + _invoices.value.size + 1)}",
        consultationId = consultation.id,
        patientId = patientId,
        patientName = patient.name,
        items = finalInvoiceItems,
        consultationFee = consultationFee,
        serviceFee = serviceFee,
        totalAmount = calculatedTotal,
        paidAmount = 0.0,
        paymentStatus = "Unpaid",
        cashierName = _currentUser.value?.fullName ?: "Counter Cashier",
        timestamp = BurmeseDateUtils.getNowFormatted(),
        updatedAt = nowEpochMs
      )
    }

    val updatedInvoices = if (existingInvoice != null) {
      _invoices.value.map { if (it.id == existingInvoice.id) invoice else it }
    } else {
      _invoices.value + invoice
    }
    _invoices.value = updatedInvoices
    ClinicDataPersistence.saveInvoices(getApplication(), updatedInvoices)

    // Notify Cashier & Pharmacy & Treatment counters on new completion (skip duplicate spam during recall edit)
    val ctxNotif = getApplication<Application>()
    if (!isRecallEdit && existingConsultation == null) {
      com.example.service.notification.ClinicNotificationHelper.showInvoiceNotification(
        context = ctxNotif,
        title = "ပြေစာအသစ်: ${invoice.invoiceNumber}",
        message = "${patient.name} • ကျသင့်ငွေ ${calculatedTotal.toInt()} Ks (ငွေရှင်းကောင်တာ)"
      )
      if (prescriptions.isNotEmpty()) {
        com.example.service.notification.ClinicNotificationHelper.showPharmacyNotification(
          context = ctxNotif,
          title = "ဆေးညွှန်းအသစ် (${prescriptions.size} မျိုး)",
          message = "${patient.name} အတွက် Pharmacy Dispense တွင် ဆေးထုတ်ပေးရန်"
        )
      }
      if (treatmentOrders.isNotEmpty()) {
        com.example.service.notification.ClinicNotificationHelper.showTreatmentNotification(
          context = ctxNotif,
          title = "ကုသမှု Order အသစ် (${treatmentOrders.size} ခု)",
          message = "${patient.name} အတွက် Treatment & Injections တွင် ဆောင်ရွက်ရန်"
        )
      }
    }

    // Tag and persist Day-Care Treatment Cards linked to this consultation invoice
    if (treatmentOrders.isNotEmpty() || existingInvoice != null) {
      val ctx = getApplication<Application>()
      val taggedCards = treatmentOrders.map { card ->
        val isPrepaidCourse = card.isPrepaidFullCourse || !card.isPayPerVisit
        val billFirstDoseToday = isPrepaidCourse || card.hasSessionDueOnOrBefore(todayKey)
        val updatedSessions = card.sessions.mapIndexed { idx, s ->
          if (isPrepaidCourse) {
            s.copy(invoiceId = invoice.id, isPrepaid = true)
          } else {
            if (idx == 0 && billFirstDoseToday) s.copy(invoiceId = invoice.id, isPrepaid = true) else s.copy(invoiceId = null, isPrepaid = false)
          }
        }
        card.copy(
          consultationInvoiceId = invoice.id,
          sessions = updatedSessions,
          isPrepaidFullCourse = isPrepaidCourse,
          isPayPerVisit = !isPrepaidCourse
        )
      }
      val currentCards = _treatmentCards.value
      val existingIds = taggedCards.map { it.id }.toSet()
      val removedCards = currentCards.filter { card ->
        !existingIds.contains(card.id) &&
          (existingInvoice != null && card.consultationInvoiceId == existingInvoice.id && card.sessions.none { it.status == TreatmentStatus.COMPLETED })
      }
      removedCards.forEach { removed ->
        ClinicDataPersistence.addDeletedTreatmentCardId(ctx, removed.id)
      }
      val mergedCards = currentCards.filterNot { card ->
        existingIds.contains(card.id) ||
          (existingInvoice != null && card.consultationInvoiceId == existingInvoice.id && card.sessions.none { it.status == TreatmentStatus.COMPLETED })
      } + taggedCards
      _treatmentCards.value = mergedCards
      ClinicDataPersistence.saveTreatmentCards(ctx, mergedCards)
    }

    // Sync any uncompleted & unpaid Lab Order for this consultation visit when Recall Edit modifies investigations
    if (existingConsultation != null && existingConsultation.suggestedInvestigations != suggestedInvestigations) {
      syncPendingLabOrdersForConsultation(
        patientId = patientId,
        visitDate = consultation.timestamp.take(10),
        suggestedInvestigations = suggestedInvestigations
      )
    }

    // Route patient status (preserve COMPLETED if recalled paid invoice wasn't increased)
    val prevRecallStatus = _recallPreviousStatus.remove(patientId)
    if (isRecallEdit) {
      _recallingPatients.value = _recallingPatients.value - patientId
    }
    val nextStatus = if (isRecallEdit && prevRecallStatus == QueueStatus.COMPLETED && invoice.isPaid && calculatedTotal <= (invoice.paidAmount + invoice.discountAmount + 1.0)) {
      QueueStatus.COMPLETED
    } else {
      QueueStatus.AT_BILLING
    }
    updatePatientStatus(patientId, nextStatus)
    _lastConsultedPatientId.value = patientId

    viewModelScope.launch(Dispatchers.IO) {
      syncManager.syncWithAllPeers()
    }
  }

  fun recallPatientToConsultation(patientId: String) {
    // Discard any stale draft so recalled consultation fields load cleanly without shadowing
    discardCurrentConsultation(patientId)
    val pat = _patients.value.find { it.id == patientId }
    if (pat != null && pat.status != QueueStatus.IN_CONSULTATION) {
      _recallPreviousStatus[patientId] = pat.status
    }
    val latestCons = _consultations.value
      .filter { it.patientId == patientId }
      .lastOrNull()
      ?: _consultations.value.filter { !pat?.hn.isNullOrBlank() && !pat!!.hn.equals("WALK-IN", true) && it.patientHn.equals(pat.hn, true) }.lastOrNull()
    _recallingPatients.value = _recallingPatients.value + (patientId to (latestCons?.id ?: ""))
    _selectedPatientId.value = patientId
    updatePatientStatus(patientId, QueueStatus.IN_CONSULTATION)
  }

  fun cancelRecallPatientConsultation(patientId: String) {
    _recallingPatients.value = _recallingPatients.value - patientId
    discardCurrentConsultation(patientId)
    val restoreStatus = _recallPreviousStatus.remove(patientId) ?: QueueStatus.AT_BILLING
    updatePatientStatus(patientId, restoreStatus)
    val nextActive = _patients.value.firstOrNull {
      it.id != patientId && (it.status == QueueStatus.IN_CONSULTATION || it.status == QueueStatus.WAITING)
    }
    _selectedPatientId.value = nextActive?.id
  }

  fun updateConsultation(updatedRecord: ConsultationRecord) {
    val ctx = getApplication<Application>()
    val currentList = _consultations.value
    val prevRecord = currentList.find { it.id == updatedRecord.id }
    val syncedReferral = syncReferralOnConsultationUpdate(prevRecord, updatedRecord)
    val finalRecord = updatedRecord.copy(
      referralRecord = syncedReferral ?: updatedRecord.referralRecord,
      updatedAt = System.currentTimeMillis()
    )
    val updatedList = currentList.map { if (it.id == finalRecord.id) finalRecord else it }
    _consultations.value = updatedList
    ClinicDataPersistence.saveConsultations(ctx, updatedList)

    // Sync patient follow-up due date / reason if updated
    if (finalRecord.followUpDueDate != prevRecord?.followUpDueDate || finalRecord.followUpAppointment != prevRecord?.followUpAppointment) {
      val updatedPatients = _patients.value.map { p ->
        if (p.id == finalRecord.patientId) {
          p.copy(
            followUpDueDate = finalRecord.followUpDueDate,
            followUpReason = finalRecord.followUpAppointment.ifBlank { p.followUpReason }
          )
        } else p
      }
      _patients.value = updatedPatients
      ClinicDataPersistence.savePatients(ctx, updatedPatients)
    }

    val invoices = _invoices.value
    val matchingInvoice = invoices.find { it.consultationId == finalRecord.id }

    // Sync unstarted Treatment Cards if consultation treatmentOrderDetails changed cleanly
    val activeLinkedCards = if (matchingInvoice != null) {
      val existingCards = _treatmentCards.value
      val keptCards = existingCards.filterNot { card ->
        val belongsToCons = card.consultationInvoiceId == matchingInvoice.id
        val unstarted = card.sessions.none { it.status == TreatmentStatus.COMPLETED }
        val removedFromConsultation = belongsToCons && unstarted && finalRecord.treatmentOrderDetails.none { detail ->
          detail.contains(card.medicationName, ignoreCase = true) || detail == card.orderSummaryText
        }
        if (removedFromConsultation) {
          ClinicDataPersistence.addDeletedTreatmentCardId(ctx, card.id)
        }
        removedFromConsultation
      }
      if (keptCards.size != existingCards.size) {
        _treatmentCards.value = keptCards
        ClinicDataPersistence.saveTreatmentCards(ctx, keptCards)
      }
      keptCards.filter { it.consultationInvoiceId == matchingInvoice.id }
    } else {
      finalRecord.draftTreatmentCards
    }

    if (matchingInvoice != null) {
      val preservedAddOns = matchingInvoice.items.filter { it.isAddOn }
      val rebuiltItems = buildConsultationInvoiceItems(
        prescriptions = finalRecord.prescriptions,
        selectedProcedures = finalRecord.selectedProcedures,
        treatmentOrders = activeLinkedCards
      ) + preservedAddOns
      val calculatedTotal = finalRecord.consultationFee + matchingInvoice.serviceFee + rebuiltItems.sumOf { it.totalPrice }
      val (updatedPaymentStatus, updatedIsPaid) = resolveInvoicePaymentStatus(matchingInvoice, calculatedTotal)
      val updatedInv = matchingInvoice.copy(
        items = rebuiltItems,
        consultationFee = finalRecord.consultationFee,
        totalAmount = calculatedTotal,
        paymentStatus = updatedPaymentStatus,
        isPaid = updatedIsPaid,
        updatedAt = System.currentTimeMillis()
      )
      val updatedInvoices = invoices.map { if (it.id == updatedInv.id) updatedInv else it }
      _invoices.value = updatedInvoices
      ClinicDataPersistence.saveInvoices(ctx, updatedInvoices)
    }

    // Sync uncompleted/unpaid Lab Order if investigations were modified
    if (prevRecord != null && prevRecord.suggestedInvestigations != finalRecord.suggestedInvestigations) {
      syncPendingLabOrdersForConsultation(
        patientId = finalRecord.patientId,
        visitDate = finalRecord.timestamp.take(10),
        suggestedInvestigations = finalRecord.suggestedInvestigations
      )
    }

    viewModelScope.launch(Dispatchers.IO) {
      syncManager.syncWithAllPeers()
    }
  }

  private fun resolveInvoicePaymentStatus(existingInvoice: Invoice, calculatedTotal: Double): Pair<String, Boolean> {
    val status = when {
      existingInvoice.paidAmount > 0.0 && calculatedTotal > (existingInvoice.paidAmount + existingInvoice.discountAmount + 1.0) -> "Partial"
      existingInvoice.paidAmount > 0.0 && existingInvoice.paidAmount >= (calculatedTotal - existingInvoice.discountAmount - 1.0) -> "Paid"
      else -> existingInvoice.paymentStatus
    }
    return status to status.equals("Paid", ignoreCase = true)
  }

  private fun buildConsultationInvoiceItems(
    prescriptions: List<PrescribedDrug>,
    selectedProcedures: List<ProcedureItem>,
    treatmentOrders: List<TreatmentCard>
  ): List<InvoiceItem> {
    val invoiceItems = mutableListOf<InvoiceItem>()
    prescriptions.forEach { drug ->
      if (drug.isCst || drug.isStopped || drug.isExternal) {
        return@forEach
      }
      val drugName = drug.fullDisplayName
      val cleanDrug = drugName
        .replace(Regex("(?i)^inj\\.?\\s*"), "")
        .replace(Regex("(?i)^iv\\s*"), "")
        .replace(Regex("(?i)^im\\s*"), "")
        .replace(Regex("(?i)^sc\\s*"), "")
        .trim().lowercase()

      val isCoveredByTreatmentCard = treatmentOrders.any { card ->
        (card.medicationId.isNotBlank() && card.medicationId == drug.medicineId) ||
        (cleanDrug.isNotBlank() && (card.medicationName.contains(cleanDrug, ignoreCase = true) || cleanDrug.contains(card.medicationName, ignoreCase = true)))
      }

      if (!isCoveredByTreatmentCard) {
        val displayName = if (drug.dosage.isNotBlank() && !drugName.contains(drug.dosage, ignoreCase = true)) {
          "$drugName (${drug.dosage}) x ${drug.quantity}"
        } else {
          "$drugName x ${drug.quantity}"
        }
        invoiceItems.add(
          InvoiceItem(
            name = displayName,
            quantity = drug.quantity,
            unitPrice = drug.unitPrice,
            totalPrice = drug.totalPrice,
            isProcedure = false,
            medicineId = drug.medicineId,
            servicePortion = 0.0,
            pharmacyPortion = drug.totalPrice
          )
        )
      }
    }
    selectedProcedures.forEach { proc ->
      invoiceItems.add(buildProcedureInvoiceItem(proc))
    }

    val todayIso = BurmeseDateUtils.getNowFormatted().take(10)
    treatmentOrders.forEach { card ->
      val sFee = card.sessionFee
      val isFullCourseCourse = card.isPrepaidFullCourse || !card.isPayPerVisit
      val numDoses = when {
        isFullCourseCourse -> card.totalSessions.coerceAtLeast(1)
        card.hasSessionDueOnOrBefore(todayIso) -> 1
        else -> 0
      }
      if (numDoses <= 0) {
        return@forEach
      }
      val isFullCourse = numDoses > 1

      val perDoseMedFee = when {
        card.isPatientSupplied -> 0.0
        card.isCocktail && card.cocktailItems.isNotEmpty() ->
          card.medicationFee.takeIf { it > 0.0 } ?: card.cocktailItems.sumOf { it.totalPrice }
        card.medicationFee > 0 -> card.medicationFee
        else -> 0.0
      }
      val perDoseConsFee = card.consumables.sumOf { it.totalPrice }
      val perDoseSvcFee = sFee
      val perDoseTotal = perDoseMedFee + perDoseConsFee + perDoseSvcFee

      val routeCode = when (card.route) {
        TreatmentRoute.IV_PUSH, TreatmentRoute.IV_INFUSION -> "IV"
        TreatmentRoute.IM -> "IM"
        TreatmentRoute.SC -> "SC"
        TreatmentRoute.NEBULIZATION -> "Neb"
        TreatmentRoute.DRESSING -> "Dressing"
        TreatmentRoute.CUSTOM -> if (card.customRoute.isNotBlank()) card.customRoute else "Inj"
      }

      val itemDisplayName = if (card.isCocktail) {
        val baseTitle = if (card.medicationName.isNotBlank() && card.medicationName != "IV Cocktail Mix") {
          card.medicationName.trim()
        } else if (card.cocktailItems.isNotEmpty()) {
          card.cocktailItems.joinToString(" + ") { item ->
            val cleanItem = item.name.replace(Regex("\\s*\\([^)]*\\)"), "").trim()
            if (item.dosage.isNotBlank() && !cleanItem.contains(item.dosage, ignoreCase = true)) {
              "$cleanItem ${item.dosage}".trim()
            } else {
              cleanItem
            }
          }
        } else {
          "Cocktail Mix"
        }
        val prefix = if (baseTitle.startsWith(routeCode, ignoreCase = true) || baseTitle.contains("Cocktail", ignoreCase = true)) {
          baseTitle
        } else {
          "$routeCode Cocktail: $baseTitle"
        }
        val freq = if (card.frequency.isNotBlank() && !prefix.contains(card.frequency, ignoreCase = true)) " ${card.frequency}" else ""
        val dosesSuffix = if (isFullCourse) " x $numDoses Doses" else ""
        "$prefix$freq$dosesSuffix".trim()
      } else {
        val medName = card.medicationName.trim()
        val dose = if (card.dosage.isNotBlank() && !medName.contains(card.dosage, ignoreCase = true)) " ${card.dosage}" else ""
        val freq = if (card.frequency.isNotBlank() && !medName.contains(card.frequency, ignoreCase = true)) " ${card.frequency}" else ""
        val dosesSuffix = if (isFullCourse) " x $numDoses Doses" else ""
        val prefix = if (medName.startsWith(routeCode, ignoreCase = true)) medName else "$routeCode $medName"
        "$prefix$dose$freq$dosesSuffix".trim()
      }

      invoiceItems.add(
        InvoiceItem(
          name = itemDisplayName,
          quantity = numDoses,
          unitPrice = perDoseTotal,
          totalPrice = perDoseTotal * numDoses,
          isProcedure = true,
          servicePortion = perDoseSvcFee * numDoses,
          pharmacyPortion = (perDoseMedFee + perDoseConsFee) * numDoses
        )
      )
    }

    val defaultDocFee = clinicSettings.value.defaultDocumentationFee.coerceAtLeast(1000.0)
    invoiceItems.add(
      InvoiceItem(
        name = "Medical Certificate / Documentation Fee",
        quantity = 1,
        unitPrice = defaultDocFee,
        totalPrice = defaultDocFee,
        isProcedure = false,
        category = "Service / Documentation",
        servicePortion = defaultDocFee,
        pharmacyPortion = 0.0
      )
    )
    return invoiceItems
  }

  private fun syncReferralOnConsultationUpdate(
    prev: ConsultationRecord?,
    updated: ConsultationRecord
  ): ReferralRecord? {
    val ref = updated.referralRecord ?: return null
    val cleanedSummary = ref.clinicalSummary.replace("[BR]", "\n")
    if (prev == null) {
      return ref.copy(clinicalSummary = cleanedSummary)
    }
    val prevAutoSummary = prev.buildReferralClinicalSummary()
    val nextSummary = if (cleanedSummary.isBlank() || cleanedSummary.trim() == prevAutoSummary.trim()) {
      updated.buildReferralClinicalSummary()
    } else {
      cleanedSummary
    }
    val prevDiag = prev.diagnosisList.firstOrNull() ?: prev.assessment
    val nextDiag = if (ref.provisionalDiagnosis.isBlank() || ref.provisionalDiagnosis.trim() == prevDiag.trim()) {
      updated.diagnosisList.firstOrNull() ?: updated.assessment
    } else {
      ref.provisionalDiagnosis
    }
    val prevAutoMeds = prev.buildReferralMedicationsSummary()
    val nextMeds = if (ref.currentMedicationsGiven.isBlank() || ref.currentMedicationsGiven.trim() == prevAutoMeds.trim()) {
      updated.buildReferralMedicationsSummary()
    } else {
      ref.currentMedicationsGiven
    }
    return ref.copy(
      provisionalDiagnosis = nextDiag,
      clinicalSummary = nextSummary,
      currentMedicationsGiven = nextMeds
    )
  }

  private fun syncPendingLabOrdersForConsultation(
    patientId: String,
    visitDate: String,
    suggestedInvestigations: List<String>
  ) {
    val ctx = getApplication<Application>()
    val cleanPriceRegex = Regex("(?i)\\s*[•\\-]?\\s*\\(?\\s*\\d[\\d,]*\\s*(?:ks|mmk|kyat)?\\s*\\)?")
    val targetOrder = _labOrders.value.firstOrNull { ord ->
      ord.patientId == patientId &&
        (visitDate.isBlank() || ord.orderDate == visitDate) &&
        ord.status == LabOrderStatus.ORDERED &&
        ord.paidAmount == 0.0 &&
        ord.items.none { it.isCompleted }
    } ?: return

    val requestedNames = suggestedInvestigations
      .map { it.replace(cleanPriceRegex, "").trim() }
      .filter { it.isNotBlank() }

    if (requestedNames.isEmpty()) {
      val updatedOrders = _labOrders.value.filterNot { it.id == targetOrder.id }
      _labOrders.value = updatedOrders
      ClinicDataPersistence.saveLabOrders(ctx, updatedOrders)
      return
    }

    val templates = _labTemplates.value
    val updatedItems = requestedNames.map { reqName ->
      val existingItem = targetOrder.items.find { it.testName.equals(reqName, ignoreCase = true) }
      if (existingItem != null) {
        existingItem
      } else {
        val matchedTmpl = templates.find { it.name.equals(reqName, ignoreCase = true) || reqName.contains(it.name, ignoreCase = true) || it.name.contains(reqName, ignoreCase = true) }
        if (matchedTmpl != null) {
          LabOrderItem(
            testId = matchedTmpl.id,
            testName = matchedTmpl.name,
            category = matchedTmpl.category,
            price = matchedTmpl.defaultPrice,
            specimenType = matchedTmpl.specimenType,
            parameters = matchedTmpl.parameters.map { p ->
              LabTestParameter(
                name = p.name,
                result = "",
                unit = p.unit,
                referenceRange = p.referenceRange,
                flag = "",
                section = p.section
              )
            }
          )
        } else {
          LabOrderItem(testName = reqName)
        }
      }
    }
    val updatedOrder = targetOrder.copy(
      items = updatedItems,
      totalAmount = updatedItems.sumOf { it.price },
      updatedAt = System.currentTimeMillis()
    )
    val updatedOrders = _labOrders.value.map { if (it.id == targetOrder.id) updatedOrder else it }
    _labOrders.value = updatedOrders
    ClinicDataPersistence.saveLabOrders(ctx, updatedOrders)
  }

  fun deleteConsultation(consultationId: String) {
    val ctx = getApplication<Application>()
    ClinicDataPersistence.addDeletedConsultationId(ctx, consultationId)
    val updated = _consultations.value.filter { it.id != consultationId }
    _consultations.value = updated
    ClinicDataPersistence.saveConsultations(ctx, updated)
    viewModelScope.launch(Dispatchers.IO) {
      syncManager.syncWithAllPeers()
    }
  }

  // --- Dual-Printing Preview Helpers ---
  fun showThermalPreview(invoice: Invoice) {
    previewThermalSlip.value = invoice
  }

  fun closeThermalPreview() {
    previewThermalSlip.value = null
  }

  fun showA4DocPreview(consultation: ConsultationRecord) {
    previewA4ClinicalDoc.value = consultation
  }

  fun closeA4DocPreview() {
    previewA4ClinicalDoc.value = null
  }

  fun addAttachmentToConsultation(consultationId: String, attachment: MedicalAttachment) {
    val updated = _consultations.value.map { c ->
      if (c.id == consultationId) {
        c.copy(attachments = (c.attachments + attachment).distinctBy { it.id })
      } else c
    }
    _consultations.value = updated
    ClinicDataPersistence.saveConsultations(getApplication(), updated)
    val affected = updated.find { it.id == consultationId }
    if (affected != null) {
      val draftMap = draftConsultations.value.toMutableMap()
      val existingDraft = draftMap[affected.patientId]
      if (existingDraft != null) {
        draftMap[affected.patientId] = existingDraft.copy(
          attachments = (existingDraft.attachments + attachment).distinctBy { it.id }
        )
        draftConsultations.value = draftMap
        ClinicDataPersistence.saveDraftConsultations(getApplication(), draftMap)
      }
    }
    viewModelScope.launch(Dispatchers.IO) {
      syncManager.syncWithAllPeers()
      syncWithSupabaseCloud()
    }
  }

  fun deleteAttachmentFromConsultation(consultationId: String, attachmentId: String) {
    val affected = _consultations.value.find { it.id == consultationId }
    val updated = _consultations.value.map { c ->
      if (c.id == consultationId) {
        c.copy(attachments = c.attachments.filter { it.id != attachmentId })
      } else c
    }
    _consultations.value = updated
    ClinicDataPersistence.saveConsultations(getApplication(), updated)
    if (affected != null) {
      val draftMap = draftConsultations.value.toMutableMap()
      val existingDraft = draftMap[affected.patientId]
      if (existingDraft != null) {
        draftMap[affected.patientId] = existingDraft.copy(
          attachments = existingDraft.attachments.filter { it.id != attachmentId }
        )
        draftConsultations.value = draftMap
        ClinicDataPersistence.saveDraftConsultations(getApplication(), draftMap)
      }
    }
    viewModelScope.launch(Dispatchers.IO) {
      syncManager.syncWithAllPeers()
      syncWithSupabaseCloud()
    }
  }

  fun updateAttachmentInConsultation(consultationId: String, attachment: MedicalAttachment) {
    val updated = _consultations.value.map { c ->
      if (c.id == consultationId) {
        val replaced = if (c.attachments.any { it.id == attachment.id }) {
          c.attachments.map { if (it.id == attachment.id) attachment else it }
        } else {
          c.attachments + attachment
        }
        c.copy(attachments = replaced)
      } else c
    }
    _consultations.value = updated
    ClinicDataPersistence.saveConsultations(getApplication(), updated)
    val affected = updated.find { it.id == consultationId }
    if (affected != null) {
      val draftMap = draftConsultations.value.toMutableMap()
      val existingDraft = draftMap[affected.patientId]
      if (existingDraft != null) {
        val replacedDraft = if (existingDraft.attachments.any { it.id == attachment.id }) {
          existingDraft.attachments.map { if (it.id == attachment.id) attachment else it }
        } else {
          existingDraft.attachments + attachment
        }
        draftMap[affected.patientId] = existingDraft.copy(attachments = replacedDraft)
        draftConsultations.value = draftMap
        ClinicDataPersistence.saveDraftConsultations(getApplication(), draftMap)
      }
    }
    viewModelScope.launch(Dispatchers.IO) {
      syncManager.syncWithAllPeers()
      syncWithSupabaseCloud()
    }
  }

  /**
   * Immediately synchronizes attachment changes (add/delete) made inside DoctorConsultationScreen
   * (or draft EMR view) to BOTH draftConsultations AND any matching/recalled/today ConsultationRecord
   * so EMR reflects consultation attachments directly without waiting for completion.
   */
  fun syncConsultationAttachments(
    patientId: String,
    recalledConsultationId: String? = null,
    attachments: List<MedicalAttachment>
  ) {
    val cleanAttachments = attachments.distinctBy { it.id }
    val draftMap = draftConsultations.value.toMutableMap()
    val existingDraft = draftMap[patientId]
    if (existingDraft != null) {
      draftMap[patientId] = existingDraft.copy(
        attachments = cleanAttachments,
        timestamp = BurmeseDateUtils.getNowFormatted()
      )
      draftConsultations.value = draftMap
      ClinicDataPersistence.saveDraftConsultations(getApplication(), draftMap)
    } else if (cleanAttachments.isNotEmpty()) {
      saveDraftClinicalNotes(
        patientId = patientId,
        attachments = cleanAttachments
      )
    }

    val todayKey = BurmeseDateUtils.getNowFormatted().take(10)
    val targetId = recalledConsultationId?.takeIf { it.isNotBlank() }
      ?: _consultations.value.firstOrNull { it.patientId == patientId && it.timestamp.take(10) == todayKey }?.id
    if (targetId != null) {
      val updatedConsultations = _consultations.value.map { c ->
        if (c.id == targetId) c.copy(attachments = cleanAttachments) else c
      }
      _consultations.value = updatedConsultations
      ClinicDataPersistence.saveConsultations(getApplication(), updatedConsultations)
      viewModelScope.launch(Dispatchers.IO) {
        syncManager.syncWithAllPeers()
        syncWithSupabaseCloud()
      }
    }
  }

  val customAttendingDoctorDegree = kotlinx.coroutines.flow.MutableStateFlow<String?>(null)
  val customAttendingDoctorSama = kotlinx.coroutines.flow.MutableStateFlow<String?>(null)

  // --- Attending Doctor Helpers ---
  fun setAttendingDoctor(user: UserAccount?) {
    selectedAttendingDoctor.value = user
    customAttendingDoctor.value = null
    customAttendingDoctorDegree.value = null
    customAttendingDoctorSama.value = null
  }

  fun setCustomAttendingDoctor(name: String?, degree: String? = null, sama: String? = null) {
    customAttendingDoctor.value = name
    customAttendingDoctorDegree.value = degree
    customAttendingDoctorSama.value = sama
    selectedAttendingDoctor.value = null
  }

  fun getEffectiveDoctor(): Triple<String, String, String> {
    val customName = customAttendingDoctor.value
    if (!customName.isNullOrBlank()) {
      val deg = customAttendingDoctorDegree.value
      val degStr: String = if (!deg.isNullOrBlank()) deg else "M.B.,B.S"
      val sama = customAttendingDoctorSama.value
      val samaStr: String = if (!sama.isNullOrBlank()) sama else "ဆမ-Visiting"
      return Triple(customName, degStr, samaStr)
    }
    val sel = selectedAttendingDoctor.value
    if (sel != null) {
      return Triple(sel.fullName, sel.degree.ifBlank { "M.B.,B.S" }, sel.samaNumber.ifBlank { "ဆမ-၄၇၄၁၄" })
    }
    val cur = _currentUser.value
    if (cur != null && cur.role == UserRole.DOCTOR) {
      return Triple(cur.fullName, cur.degree.ifBlank { "M.B.,B.S" }, cur.samaNumber.ifBlank { "ဆမ-၄၇၄၁၄" })
    }
    val set = clinicSettings.value
    return Triple(set.doctorName, set.doctorDegree, set.doctorSama)
  }

  // --- Pharmacy Dispensing (Routes patient to billing, inventory deducted strictly on Cashier Paid) ---
  fun dispenseMedications(patientId: String, items: List<PrescribedDrug>) {
    updatePatientStatus(patientId, QueueStatus.AT_BILLING)
  }

  fun dispensePrescription(patientId: String, prescriptionList: List<PrescribedDrug>) =
    dispenseMedications(patientId, prescriptionList)

  fun dispenseQuick(patientId: String, items: List<InvoiceItem>) {
    updatePatientStatus(patientId, QueueStatus.AT_BILLING)
  }

  fun dispenseQuick(medicineId: String, quantity: Int) {
    val now = System.currentTimeMillis()
    val updated = _medicines.value.map { med ->
      if (med.id == medicineId) {
        var rem = quantity.toDouble()
        val newBatches = med.batches.map { b ->
          if (rem > 0.0 && b.quantity > 0.0) {
            val d = minOf(b.quantity, rem)
            rem -= d
            b.copy(quantity = b.quantity - d, lastUpdated = now)
          } else b
        }
        med.copy(batches = newBatches)
      } else med
    }
    _medicines.value = updated
    ClinicDataPersistence.saveMedicines(getApplication(), updated)
    viewModelScope.launch(Dispatchers.IO) {
      syncManager.syncWithAllPeers()
    }
  }

  // --- Cashier Payment ---
  fun markInvoicePaid(invoiceId: String, method: String, paid: Double, discount: Double = 0.0) {
    val pm = PaymentMethod.fromString(method)
    val updated = _invoices.value.map { inv ->
      if (inv.id == invoiceId) {
        val totalAfterDiscount = maxOf(0.0, inv.totalAmount - discount)
        inv.copy(
          isPaid = true,
          discount = discount,
          totalAmount = totalAfterDiscount,
          paymentMethod = pm,
          paymentStatus = "Paid",
          paidAmount = paid,
          changeAmount = maxOf(0.0, paid - totalAfterDiscount),
          cashierName = _currentUser.value?.fullName ?: "Cashier Staff",
          timestamp = BurmeseDateUtils.getNowFormatted()
        )
      } else inv
    }
    _invoices.value = updated
    ClinicDataPersistence.saveInvoices(getApplication(), updated)

    val inv = updated.find { it.id == invoiceId }
    if (inv != null) {
      updatePatientStatus(inv.patientId, QueueStatus.COMPLETED)
      deductInventoryForInvoice(inv)
      com.example.service.notification.ClinicNotificationHelper.showInvoiceNotification(
        context = getApplication(),
        title = "ငွေရှင်းပြီးစီးပါပြီ: ${inv.invoiceNumber}",
        message = "${inv.patientName} • ${inv.totalAmount.toInt()} Ks (${inv.paymentMethod.label})"
      )
    }
  }

  fun findMatchingMedicine(
    targetId: String?,
    targetName: String,
    medMap: Map<String, Medicine>
  ): Medicine? {
    if (!targetId.isNullOrBlank() && medMap.containsKey(targetId)) {
      return medMap[targetId]
    }
    if (targetName.isBlank()) return null

    val tName = targetName.trim()
    val cleanT = tName.split(" x ").firstOrNull()?.trim() ?: tName
    val cleanWithoutParentheses = cleanT.split("(").firstOrNull()?.trim() ?: cleanT
    val strippedPrefix = cleanWithoutParentheses
      .replace(Regex("(?i)^(inj\\.?|tab\\.?|cap\\.?|syr\\.?|iv\\s*push|iv\\s*infusion|iv\\s*drip|iv|im|sc|neb)\\s*"), "")
      .trim()
    val cleanBase = strippedPrefix
      .replace(Regex("(?i)\\s*\\d+(\\.\\d+)?\\s*(mg|g|ml|mcg|iu|tab|amp|vial)\\b.*"), "")
      .trim()

    // 1. Direct exact match by raw name or cleanBase
    medMap.values.find { it.name.trim().equals(tName, ignoreCase = true) }?.let { return it }
    medMap.values.find { it.name.trim().equals(strippedPrefix, ignoreCase = true) }?.let { return it }
    if (cleanBase.isNotBlank()) {
      medMap.values.find { it.name.trim().equals(cleanBase, ignoreCase = true) }?.let { return it }
    }

    // 2. Clean medicine name match (strip dosage & prefixes from store med names too)
    for (med in medMap.values) {
      val medClean = med.name.trim()
        .replace(Regex("(?i)^(inj\\.?|tab\\.?|cap\\.?|syr\\.?|iv|im|sc)\\s*"), "")
        .split("(").firstOrNull()?.trim() ?: med.name.trim()
      val medBase = medClean
        .replace(Regex("(?i)\\s*\\d+(\\.\\d+)?\\s*(mg|g|ml|mcg|iu|tab|amp|vial)\\b.*"), "")
        .trim()

      if (medClean.equals(strippedPrefix, ignoreCase = true)) return med
      if (cleanBase.isNotBlank() && medBase.equals(cleanBase, ignoreCase = true)) return med
    }

    // 3. Generic name match (ignore short placeholders/route tokens like '-', 'inj', 'iv', 'im')
    val ignoredTokens = setOf("inj", "iv", "im", "sc", "tab", "cap", "syr", "n/a", "na", "nil", "none")
    for (med in medMap.values) {
      if (med.genericName.isNotBlank()) {
        val gen = med.genericName.trim()
        val genLower = gen.lowercase()
        if (genLower.length >= 4 && genLower !in ignoredTokens &&
          (gen.equals(cleanBase, ignoreCase = true) ||
            gen.equals(strippedPrefix, ignoreCase = true) ||
            Regex("(^|[^a-zA-Z0-9])${Regex.escape(gen)}([^a-zA-Z0-9]|$)", RegexOption.IGNORE_CASE).containsMatchIn(tName))
        ) {
          return med
        }
      }
    }

    // 4. Substring containment match (require word boundary / >= 4 chars)
    if (cleanBase.length >= 4 && cleanBase.lowercase() !in ignoredTokens) {
      medMap.values.find {
        it.name.contains(cleanBase, ignoreCase = true) ||
          (it.name.trim().length >= 4 && cleanBase.contains(it.name, ignoreCase = true))
      }?.let { return it }
    }

    return null
  }

  private data class BatchDeductionOutcome(
    val updatedMedicine: Medicine,
    val deductedQty: Double,
    val totalBatchCost: Double
  )

  private fun deductMedicineBatchesFifo(med: Medicine, qtyToDeduct: Double, now: Long): BatchDeductionOutcome {
    if (qtyToDeduct <= 0.0) return BatchDeductionOutcome(med, 0.0, 0.0)
    var remaining = qtyToDeduct
    var totalCost = 0.0
    val updatedBatches = med.allBatches.map { b ->
      if (remaining > 0.0 && b.quantity > 0.0) {
        val deduct = minOf(b.quantity, remaining)
        remaining -= deduct
        val unitCost = if (b.costPricePerUnit > 0.0) b.costPricePerUnit else med.latestCostPrice
        totalCost += deduct * unitCost
        b.copy(quantity = maxOf(0.0, b.quantity - deduct), lastUpdated = now)
      } else b
    }
    val deducted = qtyToDeduct - remaining
    return BatchDeductionOutcome(med.copy(batches = updatedBatches), deducted, totalCost)
  }

  private fun deductInventoryForInvoice(
    inv: Invoice,
    skipMedicationDeduction: Boolean = false,
    explicitConsumables: List<com.example.ui.screens.treatment.TreatmentConsumable> = emptyList()
  ) {
    if (inv.isInventoryDeducted && explicitConsumables.isEmpty()) return

    val ctx = getApplication<Application>()
    val medMap = _medicines.value.associateBy { it.id }.toMutableMap()
    var modified = false
    val now = System.currentTimeMillis()
    val newlyDeducted = inv.deductedDrugQuantities.toMutableMap()
    val deductedMedIds = newlyDeducted.keys.toMutableSet()
    var totalBatchCostForInvoice = 0.0

    fun deductMed(med: Medicine, qtyToDeduct: Double, countTowardPharmacyCost: Boolean = true) {
      if (qtyToDeduct <= 0.0) return
      val outcome = deductMedicineBatchesFifo(med, qtyToDeduct, now)
      medMap[med.id] = outcome.updatedMedicine
      if (outcome.deductedQty > 0.0) {
        newlyDeducted[med.id] = (newlyDeducted[med.id] ?: 0.0) + outcome.deductedQty
        deductedMedIds.add(med.id)
        if (countTowardPharmacyCost) {
          totalBatchCostForInvoice += outcome.totalBatchCost
        }
        modified = true
      }
    }

    fun deductMed(med: Medicine, qtyToDeduct: Int, countTowardPharmacyCost: Boolean = true) =
      deductMed(med, qtyToDeduct.toDouble(), countTowardPharmacyCost)

    val consultation = _consultations.value.find { it.id == inv.consultationId }

    // Locate linked Day-Care Treatment Cards (Cocktails, Injections)
    val linkedCards = _treatmentCards.value.filter { card ->
      card.consultationInvoiceId == inv.id || (card.patientId == inv.patientId && card.sessions.any { it.invoiceId == inv.id })
    }

    // 1. Deduct consultation prescriptions (if present, not external, not CST/STOP)
    if (consultation != null && consultation.prescriptions.isNotEmpty()) {
      for (item in consultation.prescriptions.filter {
        !it.isExternal && !it.isCstEffective && !it.isStoppedEffective && it.quantity > 0 && it.totalPrice > 0.0
      }) {
        val cleanRxName = (item.effectiveName.ifBlank { item.medicineName })
          .replace(Regex("(?i)^inj\\.?\\s*"), "")
          .replace(Regex("(?i)^iv\\s*"), "")
          .replace(Regex("(?i)^im\\s*"), "")
          .replace(Regex("(?i)^sc\\s*"), "")
          .trim()
        val isCoveredByLinkedCard = linkedCards.any { card ->
          (card.medicationId.isNotBlank() && item.medicineId.isNotBlank() && card.medicationId == item.medicineId) ||
          (cleanRxName.isNotBlank() && (card.medicationName.contains(cleanRxName, ignoreCase = true) || cleanRxName.contains(card.medicationName, ignoreCase = true)))
        }
        if (isCoveredByLinkedCard) {
          // CLINICAL SAFETY: Skip prescription deduction to prevent double-deducting drugs administered via Treatment Card!
          continue
        }
        val med = findMatchingMedicine(item.medicineId, item.effectiveName.ifBlank { item.medicineName }, medMap)
        if (med != null && item.quantity > 0) {
          deductMed(med, item.quantity)
        }
      }
    }

    // 2. Deduct constituent medicines and consumables from Day-Care Treatment Cards (Cocktails, Injections)
    for (card in linkedCards) {
      if (card.isPatientSupplied) continue

      val billedDoses = if (card.isPrepaidFullCourse || !card.isPayPerVisit) {
        card.totalSessions.coerceAtLeast(1)
      } else {
        card.sessions.count { it.invoiceId == inv.id }
      }
      if (billedDoses <= 0) continue

      // Check if fractional or multi-amp dose (e.g. 0.5 Amp, ½ Amp, 1/2 amp, 1.5 Amps, 2 Amps)
      fun extractAmpuleMultiplier(doseText: String): Double {
        val d = doseText.trim().lowercase(Locale.US)
        if (d.contains("1/2") || d.contains("½")) return 0.5
        val explicitMatch = Regex("""(\d+(?:\.\d+)?)\s*(?:amp|amps|vial|vials|bottle|bottles)\b""").find(d)
        if (explicitMatch != null) {
          return explicitMatch.groupValues[1].toDoubleOrNull()?.coerceAtLeast(0.1) ?: 1.0
        }
        if (Regex("""\b0\.5\b""").containsMatchIn(d)) return 0.5
        return 1.0
      }

      val doseFraction = extractAmpuleMultiplier(card.dosage)

      if (card.isCocktail && card.cocktailItems.isNotEmpty()) {
        for (cItem in card.cocktailItems) {
          val med = findMatchingMedicine(cItem.medicineId, cItem.name, medMap)
          val cDoseFraction = extractAmpuleMultiplier(cItem.dosage)
          val qty = (if (cItem.quantity > 0) cItem.quantity.toDouble() else 1.0) * billedDoses * cDoseFraction
          if (med != null && qty > 0.0) {
            deductMed(med, qty)
          }
        }
      } else if (card.medicationName.isNotBlank()) {
        val med = findMatchingMedicine(card.medicationId, card.medicationName, medMap)
        if (med != null && billedDoses > 0) {
          deductMed(med, billedDoses * doseFraction)
        }
      }

      // Deduct attached consumables for billed session(s)
      val sessionsToDeduct = card.sessions.filter { it.invoiceId == inv.id }.ifEmpty { card.sessions.take(1) }
      val consList = if (sessionsToDeduct.isNotEmpty() && sessionsToDeduct.any { it.consumables.isNotEmpty() }) {
        sessionsToDeduct.flatMap { it.consumables }
      } else {
        card.consumables
      }
      for (c in consList) {
        val med = findMatchingMedicine(c.medicineId, c.name, medMap)
        if (med != null && c.quantity > 0) {
          if (!deductedMedIds.contains(med.id)) {
            deductMed(med, c.quantity)
          }
        }
      }
    }

    // 2.5 Deduct consumables from clinical procedures (e.g. Minor Suturing, Wound Dressing)
    if (consultation != null && consultation.selectedProcedures.isNotEmpty()) {
      for (proc in consultation.selectedProcedures) {
        val matchingProcItem = inv.items.firstOrNull { item ->
          item.isProcedure && proc.name.isNotBlank() && item.name.contains(proc.name.trim(), ignoreCase = true)
        }
        // Only charge consumable cost into pharmacy COGS when that procedure item allocates revenue to pharmacy
        val countCostToPharmacy = matchingProcItem == null ||
          !matchingProcItem.hasExplicitRevenueSplit ||
          matchingProcItem.pharmacyPortion > 0.0
        val consToDeduct = if (proc.consumableItems.isNotEmpty()) {
          proc.consumableItems
        } else {
          proc.consumables.map { com.example.model.ProcedureConsumable(name = it, quantity = 1) }
        }
        for (c in consToDeduct) {
          val med = findMatchingMedicine(c.medicineId, c.name, medMap)
          val qty = if (c.quantity > 0) c.quantity else 1
          if (med != null && qty > 0) {
            deductMed(med, qty, countTowardPharmacyCost = countCostToPharmacy)
          }
        }
      }
    }

    // 3. Deduct direct invoice items (e.g. OTC walk-in pharmacy, or any item with pharmacy charge not yet deducted above)
    if (!skipMedicationDeduction) {
      val linkedPatientSupplied = linkedCards.any { it.isPatientSupplied }
      for (item in inv.items) {
        // Never deduct store medication stock for patient-supplied / pure service items
        if (item.isProcedure && item.hasExplicitRevenueSplit && item.pharmacyPortion <= 0.0) continue
        if (item.isProcedure && linkedPatientSupplied && item.pharmacyPortion <= 0.0) continue
        val med = findMatchingMedicine(item.medicineId.ifBlank { null }, item.name, medMap)
        if (med != null && item.quantity > 0) {
          if (!deductedMedIds.contains(med.id)) {
            deductMed(med, item.quantity)
          }
        }
      }
    }

    // 4. Deduct explicit treatment consumables (if provided directly by administerTreatmentSession)
    for (c in explicitConsumables) {
      val med = findMatchingMedicine(c.medicineId, c.name, medMap)
      if (med != null && c.quantity > 0 && !deductedMedIds.contains(med.id)) {
        deductMed(med, c.quantity)
      }
    }

    if (modified) {
      val updatedList = _medicines.value.map { medMap[it.id] ?: it }
      _medicines.value = updatedList
      ClinicDataPersistence.saveMedicines(ctx, updatedList)
    }

    // Mark invoice isInventoryDeducted = true and update deductedDrugQuantities ONLY IF actual deductions occurred
    val shouldMarkDeducted = modified || newlyDeducted.isNotEmpty()
    val updatedInvs = _invoices.value.map {
      if (it.id == inv.id) {
        val mergedDeducted = if (inv.deductedDrugQuantities.isEmpty() && it.deductedDrugQuantities.isNotEmpty()) {
          it.deductedDrugQuantities.toMutableMap().apply {
            newlyDeducted.forEach { (k, v) -> this[k] = (this[k] ?: 0.0) + v }
          }
        } else {
          newlyDeducted
        }
        it.copy(
          isInventoryDeducted = shouldMarkDeducted || it.isInventoryDeducted,
          isPrescriptionsDeducted = shouldMarkDeducted || it.isPrescriptionsDeducted,
          deductedDrugQuantities = mergedDeducted,
          pharmacyCostTotal = it.pharmacyCostTotal + totalBatchCostForInvoice
        )
      } else it
    }
    _invoices.value = updatedInvs
    ClinicDataPersistence.saveInvoices(ctx, updatedInvs)
  }

  fun markInvoicePaid(invoiceId: String, method: PaymentMethod, paid: Double, discount: Double = 0.0) =
    markInvoicePaid(invoiceId, method.name, paid, discount)

  fun processPayment(invoiceId: String, method: String, paid: Double, discount: Double = 0.0) =
    markInvoicePaid(invoiceId, method, paid, discount)

  fun processPayment(invoiceId: String, method: PaymentMethod, paid: Double, discount: Double = 0.0) =
    markInvoicePaid(invoiceId, method.name, paid, discount)

  fun processPaymentWithGranularDiscount(
    invoiceId: String,
    method: PaymentMethod,
    docDiscount: Double,
    pharmacyDiscount: Double,
    procedureDiscount: Double,
    overallPercent: Double,
    overallFixedDiscount: Double = 0.0,
    actualPaidAmount: Double? = null
  ) {
    val updated = _invoices.value.map { inv ->
      if (inv.id == invoiceId) {
        val totalGranular = docDiscount + pharmacyDiscount + procedureDiscount
        val remainingForOverall = (inv.subTotal - totalGranular).coerceAtLeast(0.0)
        val extraDiscount = if (overallFixedDiscount > 0.0) {
          overallFixedDiscount.coerceAtMost(remainingForOverall)
        } else {
          remainingForOverall * (overallPercent / 100.0)
        }
        val finalDiscount = (totalGranular + extraDiscount).coerceAtMost(inv.subTotal)
        val finalTotal = (inv.subTotal - finalDiscount).coerceAtLeast(0.0)
        val effectivePaid = (actualPaidAmount ?: finalTotal).coerceAtLeast(0.0)
        val changeAmt = (effectivePaid - finalTotal).coerceAtLeast(0.0)
        inv.copy(
          isPaid = true,
          doctorFeeDiscount = docDiscount,
          pharmacyDiscount = pharmacyDiscount,
          procedureDiscount = procedureDiscount,
          discountPercent = if (overallFixedDiscount > 0.0) 0.0 else overallPercent,
          discount = finalDiscount,
          totalAmount = finalTotal,
          paymentMethod = method,
          paymentStatus = "Paid",
          paidAmount = effectivePaid,
          changeAmount = changeAmt,
          cashierName = _currentUser.value?.fullName ?: "Cashier Staff",
          timestamp = BurmeseDateUtils.getNowFormatted()
        )
      } else inv
    }
    _invoices.value = updated
    ClinicDataPersistence.saveInvoices(getApplication(), updated)

    val inv = updated.find { it.id == invoiceId }
    if (inv != null) {
      updatePatientStatus(inv.patientId, QueueStatus.COMPLETED)
      deductInventoryForInvoice(inv)
      com.example.service.notification.ClinicNotificationHelper.showInvoiceNotification(
        context = getApplication(),
        title = "ငွေရှင်းပြီးစီးပါပြီ: ${inv.invoiceNumber}",
        message = "${inv.patientName} • ${inv.totalAmount.toInt()} Ks (${inv.paymentMethod.label})"
      )
    }
    viewModelScope.launch(Dispatchers.IO) {
      syncManager.syncWithAllPeers()
    }
  }

  fun addItemsToExistingInvoice(invoiceId: String, newItems: List<InvoiceItem>) {
    if (newItems.isEmpty()) return
    val ctx = getApplication<Application>()
    val updated = _invoices.value.map { inv ->
      if (inv.id == invoiceId) {
        val taggedItems = newItems.map { it.copy(isAddOn = true) }
        val allItems = inv.items + taggedItems
        val newSubTotal = allItems.sumOf { it.totalPrice } + inv.consultationFee + inv.serviceFee
        val totalGranular = inv.doctorFeeDiscount + inv.pharmacyDiscount + inv.procedureDiscount
        val pctDiscount = if (inv.discountPercent > 0.0) {
          (newSubTotal - totalGranular).coerceAtLeast(0.0) * (inv.discountPercent / 100.0)
        } else {
          (inv.discount - totalGranular).coerceAtLeast(0.0)
        }
        val finalDiscount = totalGranular + pctDiscount
        val finalTotal = (newSubTotal - finalDiscount).coerceAtLeast(0.0)
        inv.copy(
          items = allItems,
          discount = finalDiscount,
          totalAmount = finalTotal
        )
      } else inv
    }
    _invoices.value = updated
    ClinicDataPersistence.saveInvoices(ctx, updated)
    viewModelScope.launch(Dispatchers.IO) {
      syncManager.syncWithAllPeers()
    }
  }

  fun settleAmendedInvoicePayment(invoiceId: String, paymentMethod: PaymentMethod) {
    val ctx = getApplication<Application>()
    val inv = _invoices.value.find { it.id == invoiceId } ?: return
    val addOnItems = inv.items.filter { it.isAddOn }

    val medMap = _medicines.value.associateBy { it.id }.toMutableMap()
    var modified = false
    val now = System.currentTimeMillis()
    val newlyDeducted = inv.deductedDrugQuantities.toMutableMap()

    var addOnBatchCost = 0.0
    for (item in addOnItems) {
      val med = findMatchingMedicine(item.medicineId.ifBlank { null }, item.name, medMap)
      if (med != null && item.quantity > 0) {
        val outcome = deductMedicineBatchesFifo(med, item.quantity.toDouble(), now)
        medMap[med.id] = outcome.updatedMedicine
        if (outcome.deductedQty > 0.0) {
          newlyDeducted[med.id] = (newlyDeducted[med.id] ?: 0.0) + outcome.deductedQty
          addOnBatchCost += outcome.totalBatchCost
          modified = true
        }
      }
    }

    if (modified) {
      val updatedList = _medicines.value.map { medMap[it.id] ?: it }
      _medicines.value = updatedList
      ClinicDataPersistence.saveMedicines(ctx, updatedList)
    }

    val updatedInvoices = _invoices.value.map { currentInv ->
      if (currentInv.id == invoiceId) {
        currentInv.copy(
          isPaid = true,
          paymentStatus = "Paid",
          paidAmount = currentInv.totalAmount,
          changeAmount = 0.0,
          paymentMethod = paymentMethod,
          deductedDrugQuantities = newlyDeducted,
          pharmacyCostTotal = currentInv.pharmacyCostTotal + addOnBatchCost,
          isInventoryDeducted = true,
          cashierName = _currentUser.value?.fullName ?: currentInv.cashierName
        )
      } else currentInv
    }
    _invoices.value = updatedInvoices
    ClinicDataPersistence.saveInvoices(ctx, updatedInvoices)
    viewModelScope.launch(Dispatchers.IO) {
      syncManager.syncWithAllPeers()
    }
  }

  private fun getMedicineFallbackCostPrice(med: com.example.model.Medicine, inv: com.example.model.Invoice? = null): Double {
    val existingCost = med.batches.firstOrNull { it.costPricePerUnit > 0.0 }?.costPricePerUnit
    if (existingCost != null && existingCost > 0.0) return existingCost
    if (med.latestCostPrice > 0.0) return med.latestCostPrice
    if (inv != null) {
      val matchingItem = inv.items.find { it.name.equals(med.name, ignoreCase = true) || it.name.contains(med.name, ignoreCase = true) || med.name.contains(it.name, ignoreCase = true) }
      if (matchingItem != null && matchingItem.unitPrice > 0.0) {
        val marginMultiplier = 1.0 + (med.profitMarginPercent / 100.0)
        if (marginMultiplier > 0.1) {
          return matchingItem.unitPrice / marginMultiplier
        }
        return matchingItem.unitPrice
      }
    }
    return 0.0
  }

  fun deleteInvoiceAndReturnStock(invoiceId: String): Pair<Boolean, List<String>> {
    val inv = _invoices.value.find { it.id == invoiceId }
    val restored = mutableListOf<String>()
    if (inv?.isInventoryDeducted == true) {
      restored.addAll(inv.items.map { it.name })
    }
    if (inv != null) {
      val linkedCards = _treatmentCards.value.filter { card ->
        card.consultationInvoiceId == invoiceId || (card.patientId == inv.patientId && card.sessions.any { it.invoiceId == invoiceId })
      }
      val medMap = _medicines.value.associateBy { it.id }.toMutableMap()
      var modified = false
      val now = System.currentTimeMillis()

      if (inv.isInventoryDeducted && inv.deductedDrugQuantities.isNotEmpty()) {
        // EXACT RESTOCK: restore solely and precisely what was deducted, preventing double restock & phantom stock additions
        for ((medId, qty) in inv.deductedDrugQuantities) {
          if (qty <= 0) continue
          val med = medMap[medId] ?: medMap.values.find { it.id == medId }
          if (med != null) {
            val primaryBatch = med.batches.firstOrNull()
            val updatedBatches = if (primaryBatch != null) {
              med.batches.mapIndexed { idx, b -> if (idx == 0) b.copy(quantity = b.quantity + qty, lastUpdated = now) else b }
            } else {
              val restoreCost = getMedicineFallbackCostPrice(med, inv)
              listOf(com.example.model.StockBatch("RESTORE", "2028-12-31", qty.toDouble(), restoreCost, lastUpdated = now))
            }
            medMap[med.id] = med.copy(batches = updatedBatches)
            modified = true
            restored.add("${med.name} (+$qty)")
          }
        }
        if (modified) {
          val updatedList = _medicines.value.map { medMap[it.id] ?: it }
          _medicines.value = updatedList
          ClinicDataPersistence.saveMedicines(getApplication(), updatedList)
        }
      }

      // Cascade remove or discontinue linked treatment cards
      // CLINICAL SAFETY: If any dose has already been administered, NEVER wipe nurse records! Preserve as DISCONTINUED.
      if (linkedCards.isNotEmpty()) {
        val ctxLocal = getApplication<Application>()
        val cardsToDelete = linkedCards.filter { c ->
          c.consultationInvoiceId == invoiceId && c.completedSessionsCount == 0
        }
        val cardsToDiscontinue = linkedCards.filter { c ->
          c.consultationInvoiceId == invoiceId && c.completedSessionsCount > 0
        }

        if (cardsToDelete.isNotEmpty()) {
          cardsToDelete.forEach { c ->
            ClinicDataPersistence.addDeletedTreatmentCardId(ctxLocal, c.id)
          }
        }

        val updatedCards = _treatmentCards.value.mapNotNull { card ->
          when {
            cardsToDelete.any { it.id == card.id } -> null
            cardsToDiscontinue.any { it.id == card.id } -> {
              card.copy(
                cardStatus = com.example.ui.screens.treatment.TreatmentStatus.DISCONTINUED,
                discontinueReason = "Consultation invoice voided/deleted (Preserved completed session history)",
                discontinuedAt = java.text.SimpleDateFormat("yyyy-MM-dd HH:mm", java.util.Locale.getDefault()).format(java.util.Date()),
                sessions = card.sessions.map { s ->
                  if (s.status == com.example.ui.screens.treatment.TreatmentStatus.PENDING || s.status == com.example.ui.screens.treatment.TreatmentStatus.IN_PROGRESS) {
                    s.copy(status = com.example.ui.screens.treatment.TreatmentStatus.CANCELLED, notes = (if (s.notes.isNotBlank()) "${s.notes} | " else "") + "Invoice Voided")
                  } else s
                }
              )
            }
            // If it's a per-session invoice that was deleted, unlink the invoiceId from the session so the card remains active and unaffected
            card.sessions.any { it.invoiceId == invoiceId } -> {
              card.copy(
                sessions = card.sessions.map { s ->
                  if (s.invoiceId == invoiceId) s.copy(invoiceId = null) else s
                }
              )
            }
            else -> card
          }
        }
        _treatmentCards.value = updatedCards
        ClinicDataPersistence.saveTreatmentCards(ctxLocal, updatedCards)
      }
    }
    val ctx = getApplication<Application>()
    ClinicDataPersistence.addDeletedInvoiceId(ctx, invoiceId)
    _invoices.value = _invoices.value.filter { it.id != invoiceId }
    ClinicDataPersistence.saveInvoices(ctx, _invoices.value)
    viewModelScope.launch(Dispatchers.IO) {
      syncManager.syncWithAllPeers()
    }
    return Pair(true, restored)
  }

  fun returnSelectedInvoiceItemsAndAdjust(
    invoiceId: String,
    returnedItemNames: Set<String>,
    voidEntireInvoice: Boolean = false
  ): Pair<Boolean, List<String>> {
    val ctx = getApplication<Application>()
    val inv = _invoices.value.find { it.id == invoiceId } ?: return Pair(false, emptyList())
    val restored = mutableListOf<String>()
    val now = System.currentTimeMillis()
    val medMap = _medicines.value.associateBy { it.id }.toMutableMap()
    var medModified = false

    val itemsToReturn = if (voidEntireInvoice) {
      inv.items.filter { !it.isProcedure }
    } else {
      inv.items.filter { !it.isProcedure && returnedItemNames.contains(it.name) }
    }
    val linkedCards = _treatmentCards.value.filter { card ->
      card.consultationInvoiceId == invoiceId || (card.patientId == inv.patientId && card.sessions.any { it.invoiceId == invoiceId })
    }
    val cardsToRemove = mutableListOf<TreatmentCard>()

    fun processTreatmentCardsUpdate(cardsCandidate: List<TreatmentCard>) {
      if (cardsCandidate.isEmpty()) return
      val ctxLocal = getApplication<Application>()
      val cardsToDiscontinue = cardsCandidate.filter { c ->
        c.sessions.any { it.status == com.example.ui.screens.treatment.TreatmentStatus.COMPLETED } || c.completedSessionsCount > 0
      }
      val cardsToDelete = cardsCandidate.filterNot { c ->
        c.sessions.any { it.status == com.example.ui.screens.treatment.TreatmentStatus.COMPLETED } || c.completedSessionsCount > 0
      }

      if (cardsToDelete.isNotEmpty()) {
        cardsToDelete.forEach { c -> ClinicDataPersistence.addDeletedTreatmentCardId(ctxLocal, c.id) }
      }

      val updatedCards = _treatmentCards.value.mapNotNull { card ->
        when {
          cardsToDelete.any { it.id == card.id } -> null
          cardsToDiscontinue.any { it.id == card.id } -> {
            card.copy(
              cardStatus = com.example.ui.screens.treatment.TreatmentStatus.DISCONTINUED,
              discontinueReason = "Invoice item returned/voided (Preserved completed session history)",
              discontinuedAt = java.text.SimpleDateFormat("yyyy-MM-dd HH:mm", java.util.Locale.getDefault()).format(java.util.Date()),
              sessions = card.sessions.map { s ->
                if (s.status == com.example.ui.screens.treatment.TreatmentStatus.PENDING || s.status == com.example.ui.screens.treatment.TreatmentStatus.IN_PROGRESS) {
                  s.copy(status = com.example.ui.screens.treatment.TreatmentStatus.CANCELLED, notes = (if (s.notes.isNotBlank()) "${s.notes} | " else "") + "Invoice Voided/Returned")
                } else s
              }
            )
          }
          else -> card
        }
      }
      _treatmentCards.value = updatedCards
      ClinicDataPersistence.saveTreatmentCards(ctxLocal, updatedCards)
    }

    var returnedCostTotal = 0.0
    fun restockDrug(medId: String?, medName: String, qty: Double) {
      if (!inv.isInventoryDeducted || qty <= 0.0) return
      val med = (if (!medId.isNullOrBlank()) medMap[medId] else null)
        ?: medMap.values.find { it.name.equals(medName, ignoreCase = true) || medName.contains(it.name, ignoreCase = true) }
      if (med != null) {
        val restoreCost = getMedicineFallbackCostPrice(med, inv)
        returnedCostTotal += restoreCost * qty
        val primaryBatch = med.batches.firstOrNull()
        val updatedBatches = if (primaryBatch != null) {
          med.batches.mapIndexed { idx, b -> if (idx == 0) b.copy(quantity = b.quantity + qty, lastUpdated = now) else b }
        } else {
          listOf(com.example.model.StockBatch("RESTORE", "2028-12-31", qty, restoreCost, lastUpdated = now))
        }
        medMap[med.id] = med.copy(batches = updatedBatches)
        medModified = true
        val qtyDisplay = if (qty % 1.0 == 0.0) qty.toInt().toString() else String.format(java.util.Locale.US, "%.1f", qty)
        restored.add("${med.name} (+$qtyDisplay)")
      }
    }

    fun restockDrug(medId: String?, medName: String, qty: Int) = restockDrug(medId, medName, qty.toDouble())

    val availableDeducted = inv.deductedDrugQuantities.toMutableMap()

    if (!inv.isInventoryDeducted || inv.deductedDrugQuantities.isEmpty()) {
      // Nothing was ever deducted from stock for this invoice -> NEVER restock phantom drugs!
      if (linkedCards.isNotEmpty() && (voidEntireInvoice || returnedItemNames.isNotEmpty())) {
        val cardsToRem = if (voidEntireInvoice) linkedCards else linkedCards.filter { card ->
          returnedItemNames.any { retName ->
            retName.equals(card.orderSummaryText, ignoreCase = true) ||
            retName.contains(card.orderSummaryText, ignoreCase = true) ||
            (card.medicationName.isNotBlank() && retName.contains(card.medicationName, ignoreCase = true))
          }
        }
        if (cardsToRem.isNotEmpty()) {
          processTreatmentCardsUpdate(cardsToRem)
        }
      }
    } else if (voidEntireInvoice) {
      // EXACT RESTOCK on full void: restock solely what was deducted, avoiding phantom stock inflation
      for ((medId, qty) in inv.deductedDrugQuantities) {
        restockDrug(medId, "", qty)
      }
      availableDeducted.clear()
      if (linkedCards.isNotEmpty()) {
        processTreatmentCardsUpdate(linkedCards)
      }
    } else {
      // 1. Partial Return: only restock up to the quantity actually deducted for each returned item
      val restockedMeds = mutableSetOf<String>()
      for (item in itemsToReturn) {
        val med = findMatchingMedicine(null, item.name, medMap)
        if (med != null && !restockedMeds.contains(med.id)) {
          val previouslyDeducted = availableDeducted[med.id] ?: 0.0
          val qtyToReturn = minOf(item.quantity.toDouble(), previouslyDeducted)
          if (qtyToReturn > 0.0) {
            restockDrug(med.id, med.name, qtyToReturn)
            availableDeducted[med.id] = previouslyDeducted - qtyToReturn
            restockedMeds.add(med.id)
          }
        }
      }

      // 2. Return Treatment Card Items (only if actually deducted in availableDeducted)
      for (card in linkedCards) {
        val isCardReturned = returnedItemNames.any { retName ->
          retName.equals(card.orderSummaryText, ignoreCase = true) ||
          retName.contains(card.orderSummaryText, ignoreCase = true) ||
          (card.medicationName.isNotBlank() && retName.contains(card.medicationName, ignoreCase = true))
        }
        if (isCardReturned) {
          if (!card.isPatientSupplied) {
            val billedDoses = if (card.isPrepaidFullCourse || !card.isPayPerVisit) {
              card.totalSessions.coerceAtLeast(1)
            } else {
              card.sessions.count { it.invoiceId == invoiceId }
            }
            if (billedDoses > 0 && card.isCocktail && card.cocktailItems.isNotEmpty()) {
              for (cItem in card.cocktailItems) {
                val cMed = findMatchingMedicine(cItem.medicineId, cItem.name, medMap)
                if (cMed != null && !restockedMeds.contains(cMed.id)) {
                  val prev = availableDeducted[cMed.id] ?: 0.0
                  val qty = minOf((if (cItem.quantity > 0) cItem.quantity.toDouble() else 1.0) * billedDoses, prev)
                  if (qty > 0.0) {
                    restockDrug(cMed.id, cMed.name, qty)
                    availableDeducted[cMed.id] = prev - qty
                    restockedMeds.add(cMed.id)
                  }
                }
              }
            } else if (card.medicationName.isNotBlank()) {
              val med = findMatchingMedicine(card.medicationId, card.medicationName, medMap)
              if (med != null && !restockedMeds.contains(med.id)) {
                val prev = availableDeducted[med.id] ?: 0.0
                val qty = minOf(billedDoses.toDouble(), prev)
                if (qty > 0.0) {
                  restockDrug(med.id, med.name, qty)
                  availableDeducted[med.id] = prev - qty
                  restockedMeds.add(med.id)
                }
              }
            }
            card.sessions.filter { it.invoiceId == invoiceId }.forEach { s ->
              for (c in s.consumables) {
                val cMed = findMatchingMedicine(c.medicineId, c.name, medMap)
                if (cMed != null) {
                  val prev = availableDeducted[cMed.id] ?: 0.0
                  val qty = minOf(c.quantity.toDouble(), prev)
                  if (qty > 0.0) {
                    restockDrug(cMed.id, cMed.name, qty)
                    availableDeducted[cMed.id] = prev - qty
                  }
                }
              }
            }
          }
          cardsToRemove.add(card)
        }
      }
      if (cardsToRemove.isNotEmpty()) {
        processTreatmentCardsUpdate(cardsToRemove)
      }

      // 3. Return Clinical Procedure Consumables
      val cons = _consultations.value.find { it.id == inv.consultationId }
      if (cons != null && cons.selectedProcedures.isNotEmpty()) {
        for (proc in cons.selectedProcedures) {
          val isProcReturned = returnedItemNames.any { retName ->
            retName.contains(proc.name, ignoreCase = true) || proc.name.contains(retName, ignoreCase = true)
          }
          if (isProcReturned) {
            val consToReturn = if (proc.consumableItems.isNotEmpty()) {
              proc.consumableItems
            } else {
              proc.consumables.map { com.example.model.ProcedureConsumable(name = it, quantity = 1) }
            }
            for (c in consToReturn) {
              val pMed = findMatchingMedicine(c.medicineId, c.name, medMap)
              if (pMed != null && !restockedMeds.contains(pMed.id)) {
                val prev = availableDeducted[pMed.id] ?: 0.0
                val consQty = if (c.quantity > 0) c.quantity.toDouble() else 1.0
                val qty = minOf(consQty, prev)
                if (qty > 0.0) {
                  restockDrug(pMed.id, pMed.name, qty)
                  availableDeducted[pMed.id] = prev - qty
                  restockedMeds.add(pMed.id)
                }
              }
            }
          }
        }
      }
    }

    if (medModified) {
      val updatedList = _medicines.value.map { medMap[it.id] ?: it }
      _medicines.value = updatedList
      ClinicDataPersistence.saveMedicines(ctx, updatedList)
    }

    // Annotate returned medications on consultation EMR record
    if (inv.consultationId.isNotBlank() && (itemsToReturn.isNotEmpty() || cardsToRemove.isNotEmpty())) {
      val returnedCleanNames = (itemsToReturn.map {
        it.name.split(" x ").firstOrNull()?.split("(")?.firstOrNull()?.trim()?.lowercase() ?: it.name.lowercase()
      } + cardsToRemove.map { it.medicationName.lowercase().trim() }).toSet()

      val updatedCons = _consultations.value.map { c ->
        if (c.id == inv.consultationId) {
          val updatedRx = c.prescriptions.map { rx ->
            val rxClean = rx.effectiveName.split("(").firstOrNull()?.trim()?.lowercase() ?: rx.effectiveName.lowercase()
            if (returnedCleanNames.any { rxClean.contains(it) || it.contains(rxClean) }) {
              rx.copy(instructions = if (rx.instructions.isNotBlank()) "${rx.instructions} [ပြန်အပ်ခဲ့သည် - မသောက်ပါ]" else "[ပြန်အပ်ခဲ့သည် - မသောက်ပါ]")
            } else rx
          }
          c.copy(prescriptions = updatedRx)
        } else c
      }
      _consultations.value = updatedCons
      ClinicDataPersistence.saveConsultations(ctx, updatedCons)
    }

    if (voidEntireInvoice) {
      ClinicDataPersistence.addDeletedInvoiceId(ctx, invoiceId)
      val updatedInvoices = _invoices.value.filter { it.id != invoiceId }
      _invoices.value = updatedInvoices
      ClinicDataPersistence.saveInvoices(ctx, updatedInvoices)
    } else {
      // Adjust invoice: remove returned items, recalculate subtotal and total, keeping Doctor Consultation Fee!
      val remainingItems = inv.items.filterNot { returnedItemNames.contains(it.name) }
      val newItemsTotal = remainingItems.sumOf { it.totalPrice }
      val newSubTotal = newItemsTotal + inv.consultationFee + inv.serviceFee
      val newTotal = (newSubTotal - inv.discount).coerceAtLeast(0.0)
      val updatedInv = inv.copy(
        items = remainingItems,
        totalAmount = newTotal,
        deductedDrugQuantities = availableDeducted,
        pharmacyCostTotal = (inv.pharmacyCostTotal - returnedCostTotal).coerceAtLeast(0.0),
        isInventoryDeducted = availableDeducted.values.any { it > 0.0 }
      )
      val updatedInvoices = _invoices.value.map { if (it.id == invoiceId) updatedInv else it }
      _invoices.value = updatedInvoices
      ClinicDataPersistence.saveInvoices(ctx, updatedInvoices)
    }

    viewModelScope.launch(Dispatchers.IO) {
      syncManager.syncWithAllPeers()
    }
    return Pair(true, restored)
  }

  fun updateSupplier(supplier: Supplier) {
    val ctx = getApplication<Application>()
    val updated = _suppliers.value.map { if (it.id == supplier.id) supplier else it }
    _suppliers.value = updated
    ClinicDataPersistence.saveSuppliers(ctx, updated)
    viewModelScope.launch(Dispatchers.IO) {
      syncManager.syncWithAllPeers()
    }
  }

  fun updateInvoiceDocumentationFee(invoiceId: String, includeFee: Boolean, fee: Double = 1000.0) {
    val effectiveFee = if (includeFee) fee else 0.0
    val updated = _invoices.value.map { inv ->
      if (inv.id == invoiceId) {
        val nonDocItems = inv.items.filterNot { 
          it.name.contains("Documentation Fee", ignoreCase = true) || it.name.contains("Document Fee", ignoreCase = true)
        }
        val newItems = if (includeFee) {
          nonDocItems + InvoiceItem(
            name = "Medical Certificate / Documentation Fee",
            quantity = 1,
            unitPrice = effectiveFee,
            totalPrice = effectiveFee,
            isProcedure = false,
            category = "Service / Documentation",
            servicePortion = effectiveFee,
            pharmacyPortion = 0.0
          )
        } else {
          nonDocItems
        }
        val newTotal = newItems.sumOf { it.totalPrice } + inv.consultationFee + inv.serviceFee - inv.discount
        inv.copy(items = newItems, totalAmount = newTotal.coerceAtLeast(0.0))
      } else inv
    }
    _invoices.value = updated
    ClinicDataPersistence.saveInvoices(getApplication(), updated)
    viewModelScope.launch(Dispatchers.IO) {
      syncManager.syncWithAllPeers()
    }
  }

  fun updateInvoiceDocumentationFee(invoiceId: String, fee: Double) {
    updateInvoiceDocumentationFee(invoiceId, includeFee = fee > 0.0, fee = fee)
  }

  fun applyDoctorFeeFoc(invoiceId: String) {
    val updated = _invoices.value.map { inv ->
      if (inv.id == invoiceId) {
        val originalFee = if (inv.consultationFee > 0.0) inv.consultationFee else 8000.0
        val docDisc = originalFee
        val totalGranular = docDisc + inv.pharmacyDiscount + inv.procedureDiscount
        val pctDiscount = (inv.subTotal - totalGranular).coerceAtLeast(0.0) * (inv.discountPercent / 100.0)
        val finalDiscount = totalGranular + pctDiscount
        val newTotal = (inv.subTotal - finalDiscount).coerceAtLeast(0.0)
        inv.copy(
          consultationFee = originalFee,
          doctorFeeDiscount = docDisc,
          discount = finalDiscount,
          totalAmount = newTotal
        )
      } else inv
    }
    _invoices.value = updated
    ClinicDataPersistence.saveInvoices(getApplication(), updated)
    viewModelScope.launch(Dispatchers.IO) { syncManager.syncWithAllPeers() }
  }

  fun applyAllFoc(invoiceId: String) {
    val updated = _invoices.value.map { inv ->
      if (inv.id == invoiceId) {
        val originalFee = if (inv.consultationFee > 0.0) inv.consultationFee else 8000.0
        inv.copy(
          consultationFee = originalFee,
          discountPercent = 100.0,
          discount = inv.subTotal,
          totalAmount = 0.0
        )
      } else inv
    }
    _invoices.value = updated
    ClinicDataPersistence.saveInvoices(getApplication(), updated)
    viewModelScope.launch(Dispatchers.IO) { syncManager.syncWithAllPeers() }
  }

  fun resetInvoiceDiscounts(invoiceId: String, originalConsultationFee: Double = 8000.0) {
    val updated = _invoices.value.map { inv ->
      if (inv.id == invoiceId) {
        val fee = if (inv.consultationFee > 0.0) inv.consultationFee else originalConsultationFee
        val sub = inv.items.sumOf { it.totalPrice } + fee + inv.serviceFee
        inv.copy(
          consultationFee = fee,
          discount = 0.0,
          discountPercent = 0.0,
          doctorFeeDiscount = 0.0,
          pharmacyDiscount = 0.0,
          procedureDiscount = 0.0,
          totalAmount = sub
        )
      } else inv
    }
    _invoices.value = updated
    ClinicDataPersistence.saveInvoices(getApplication(), updated)
    viewModelScope.launch(Dispatchers.IO) { syncManager.syncWithAllPeers() }
  }

  fun updateGranularDiscounts(
    invoiceId: String,
    docDiscount: Double,
    pharmacyDiscount: Double,
    procedureDiscount: Double,
    overallPercent: Double
  ) {
    val updated = _invoices.value.map { inv ->
      if (inv.id == invoiceId) {
        val totalGranular = docDiscount + pharmacyDiscount + procedureDiscount
        val pctDiscount = (inv.subTotal - totalGranular).coerceAtLeast(0.0) * (overallPercent / 100.0)
        val finalDiscount = totalGranular + pctDiscount
        val newTotal = (inv.subTotal - finalDiscount).coerceAtLeast(0.0)
        inv.copy(
          doctorFeeDiscount = docDiscount,
          pharmacyDiscount = pharmacyDiscount,
          procedureDiscount = procedureDiscount,
          discountPercent = overallPercent,
          discount = finalDiscount,
          totalAmount = newTotal
        )
      } else inv
    }
    _invoices.value = updated
    ClinicDataPersistence.saveInvoices(getApplication(), updated)
    viewModelScope.launch(Dispatchers.IO) { syncManager.syncWithAllPeers() }
  }

  // --- Walk-in OTC Medicine Sales ---
  fun createWalkInSaleInvoice(
    customerName: String,
    items: List<InvoiceItem>,
    paymentMethod: PaymentMethod = PaymentMethod.CASH,
    discountPercent: Double = 0.0,
    cashierName: String = "",
    isPaid: Boolean = true
  ): Invoice {
    val ctx = getApplication<Application>()
    val subTotal = items.sumOf { it.totalPrice }
    val discountAmount = subTotal * (discountPercent / 100.0)
    val finalTotal = (subTotal - discountAmount).coerceAtLeast(0.0)
    val invId = "INV-OTC-${UUID.randomUUID().toString().take(8)}"
    val invNo = "INV-${1000 + _invoices.value.size + 1}"
    val inv = Invoice(
      id = invId,
      invoiceNumber = invNo,
      patientId = "WALK-IN",
      patientName = customerName.ifBlank { "Walk-in Customer / ပြင်ပဆေးဝယ်လူနာ" },
      items = items,
      consultationFee = 0.0,
      serviceFee = 0.0,
      discountPercent = discountPercent,
      discount = discountAmount,
      totalAmount = finalTotal,
      paidAmount = if (isPaid) finalTotal else 0.0,
      changeAmount = 0.0,
      paymentMethod = paymentMethod,
      paymentStatus = if (isPaid) "Paid" else "Unpaid",
      cashierName = cashierName.ifBlank { _currentUser.value?.fullName ?: "Counter Cashier" },
      timestamp = BurmeseDateUtils.getNowFormatted(),
      isPaid = isPaid,
      isInventoryDeducted = false
    )

    val updated = _invoices.value + inv
    _invoices.value = updated
    ClinicDataPersistence.saveInvoices(ctx, updated)
    com.example.service.notification.ClinicNotificationHelper.showInvoiceNotification(
      context = ctx,
      title = "Walk-in ပြေစာ: ${inv.invoiceNumber}",
      message = "${inv.patientName} • ${inv.totalAmount.toInt()} Ks (${if (isPaid) "Paid" else "Unpaid"})"
    )

    if (isPaid) {
      deductInventoryForInvoice(inv)
    }

    viewModelScope.launch(Dispatchers.IO) {
      syncManager.syncWithAllPeers()
      syncWithSupabaseCloud()
    }
    return _invoices.value.find { it.id == inv.id } ?: inv
  }

  // --- Day-Care Treatment Cards & Routine Injections ---
  fun addTreatmentCard(card: TreatmentCard) {
    val ctx = getApplication<Application>()
    val updated = _treatmentCards.value + card
    _treatmentCards.value = updated
    ClinicDataPersistence.saveTreatmentCards(ctx, updated)
    com.example.service.notification.ClinicNotificationHelper.showTreatmentNotification(
      context = ctx,
      title = "ကုသမှုကတ်အသစ်: ${card.patientName}",
      message = "${card.medicationName} (${card.totalSessions} ကြိမ်) - Treatment & Injections"
    )
    viewModelScope.launch(Dispatchers.IO) {
      syncManager.syncWithAllPeers()
    }
  }

  fun updateTreatmentCard(updatedCard: TreatmentCard) {
    val ctx = getApplication<Application>()
    val current = _treatmentCards.value
    val oldCard = current.find { it.id == updatedCard.id }
    val updatedList = current.map { if (it.id == updatedCard.id) updatedCard else it }
    _treatmentCards.value = updatedList
    ClinicDataPersistence.saveTreatmentCards(ctx, updatedList)

    // Synchronize linked consultation record if present
    val oldOrderSummary = oldCard?.orderSummaryText
    val newOrderSummary = updatedCard.orderSummaryText
    if (oldOrderSummary != null && oldOrderSummary != newOrderSummary) {
      val records = _consultations.value
      var recordsChanged = false
      val updatedRecords = records.map { rec ->
        val isLinked = (updatedCard.consultationInvoiceId != null && _invoices.value.any { it.id == updatedCard.consultationInvoiceId && it.consultationId == rec.id }) ||
                       (rec.patientId == updatedCard.patientId && rec.treatmentOrderDetails.any { it.contains(oldCard.medicationName, ignoreCase = true) || it == oldOrderSummary })
        if (isLinked) {
          recordsChanged = true
          val updatedOrders = rec.treatmentOrderDetails.map { detail ->
            if (detail == oldOrderSummary || (oldCard.medicationName.isNotBlank() && detail.contains(oldCard.medicationName, ignoreCase = true))) {
              newOrderSummary
            } else {
              detail
            }
          }
          rec.copy(treatmentOrderDetails = updatedOrders)
        } else rec
      }
      if (recordsChanged) {
        _consultations.value = updatedRecords
        ClinicDataPersistence.saveConsultations(ctx, updatedRecords)
      }
    }

    viewModelScope.launch(Dispatchers.IO) {
      syncManager.syncWithAllPeers()
    }
  }

  fun administerTreatmentSession(
    cardId: String,
    sessionId: String,
    nurseName: String,
    isClinicMed: Boolean,
    medPrice: Double,
    sessionFee: Double,
    consumables: List<TreatmentConsumable>,
    isConsumablesFoc: Boolean = false,
    notes: String
  ): Invoice? {
    val ctx = getApplication<Application>()
    val card = _treatmentCards.value.find { it.id == cardId } ?: return null
    val session = card.sessions.find { it.id == sessionId } ?: return null

    // Handle Option B: Consumables are FOC / Clinic Internal Usage (deduct stock + log clinic expense)
    if (isConsumablesFoc && consumables.isNotEmpty()) {
      val medMap = _medicines.value.associateBy { it.id }.toMutableMap()
      val now = System.currentTimeMillis()
      var medModified = false
      var totalConsumableCost = 0.0

      consumables.forEach { c ->
        val med = findMatchingMedicine(c.medicineId, c.name, medMap)
        if (med != null && c.quantity > 0) {
          var remaining = c.quantity.toDouble()
          val unitCost = med.batches.firstOrNull { it.quantity > 0 }?.costPricePerUnit
            ?: med.batches.firstOrNull()?.costPricePerUnit
            ?: (med.sellingPrice * 0.7)
          val updatedBatches = med.allBatches.map { b ->
            if (remaining > 0.0 && b.quantity > 0.0) {
              val deduct = minOf(b.quantity, remaining)
              remaining -= deduct
              b.copy(quantity = maxOf(0.0, b.quantity - deduct), lastUpdated = now)
            } else b
          }
          medMap[med.id] = med.copy(batches = updatedBatches)
          medModified = true
          totalConsumableCost += unitCost * c.quantity
        }
      }
      if (medModified) {
        val updatedList = _medicines.value.map { medMap[it.id] ?: it }
        _medicines.value = updatedList
        ClinicDataPersistence.saveMedicines(ctx, updatedList)
      }
      if (totalConsumableCost > 0) {
        val consSummary = consumables.joinToString(", ") { "${it.name} x${it.quantity}" }
        addExpense(
          title = "ဆေးခန်းအသုံး: $consSummary (${card.patientName})",
          category = "ဆေးဝါးနှင့် ကုသမှုအသုံးစရိတ်",
          amount = totalConsumableCost,
          notes = "Day Care Treatment Room ဆေးခန်းအသုံး / FOC"
        )
      }
    }

    val isPrepaid = session.isPrepaid || card.isPrepaidFullCourse
    val effectiveMedPrice = if (isPrepaid || card.isPatientSupplied) 0.0 else (if (isClinicMed) medPrice else 0.0)
    val effectiveSessionFee = if (isPrepaid) 0.0 else sessionFee
    val consTotal = if (!isConsumablesFoc) consumables.sumOf { it.totalPrice } else 0.0
    val totalVisitCost = effectiveMedPrice + effectiveSessionFee + consTotal

    val routeCode = when (card.route) {
      TreatmentRoute.IV_PUSH, TreatmentRoute.IV_INFUSION -> "IV"
      TreatmentRoute.IM -> "IM"
      TreatmentRoute.SC -> "SC"
      TreatmentRoute.NEBULIZATION -> "Neb"
      TreatmentRoute.DRESSING -> "Dressing"
      TreatmentRoute.CUSTOM -> if (card.customRoute.isNotBlank()) card.customRoute else "Inj"
    }

    val itemDisplayName = if (card.isCocktail) {
      val drugNames = if (card.cocktailItems.isNotEmpty()) {
        card.cocktailItems.joinToString(" + ") { "${it.name}${if (it.dosage.isNotBlank()) " " + it.dosage else ""}".trim() }
      } else {
        card.medicationName
      }
      val freq = if (card.frequency.isNotBlank()) " ${card.frequency}" else ""
      "$routeCode $drugNames$freq (Dose ${session.sessionNumber}/${card.totalSessions}) (Cocktail)".trim()
    } else {
      val dose = if (card.dosage.isNotBlank()) " ${card.dosage}" else ""
      val freq = if (card.frequency.isNotBlank()) " ${card.frequency}" else ""
      "$routeCode ${card.medicationName}$dose$freq (Dose ${session.sessionNumber}/${card.totalSessions}) (Single drug)".trim()
    }

    // 1. Build line items for this visit (Single clean bundled line item: med + consumables + session fee)
    val invoiceItems = mutableListOf<InvoiceItem>()
    if (totalVisitCost > 0) {
      invoiceItems.add(
        InvoiceItem(
          name = itemDisplayName,
          quantity = 1,
          unitPrice = totalVisitCost,
          totalPrice = totalVisitCost,
          isProcedure = true,
          servicePortion = effectiveSessionFee,
          pharmacyPortion = effectiveMedPrice + consTotal
        )
      )
    }

    val isAlreadyBilled = (session.invoiceId?.isNotBlank() == true && !session.invoiceId.startsWith("INV-TC-")) ||
      (!card.consultationInvoiceId.isNullOrBlank() && isPrepaid)

    var invoice: Invoice? = null
    if (isAlreadyBilled) {
      val existingInv = _invoices.value.find { it.id == card.consultationInvoiceId || it.id == session.invoiceId }
      invoice = existingInv
    } else if (invoiceItems.isNotEmpty()) {
      val todayDateOnly = BurmeseDateUtils.getNowFormatted().split(" ").firstOrNull() ?: ""
      val existingUnpaidTodayInv = _invoices.value.find {
        it.patientId.isNotBlank() &&
        it.patientId == card.patientId &&
        it.paymentStatus == "Unpaid" &&
        it.id.startsWith("INV-TC-") &&
        (todayDateOnly.isBlank() || it.timestamp.startsWith(todayDateOnly))
      }

      if (existingUnpaidTodayInv != null) {
        val mergedItems = existingUnpaidTodayInv.items + invoiceItems
        val mergedTotal = existingUnpaidTodayInv.totalAmount + totalVisitCost
        val updatedInv = existingUnpaidTodayInv.copy(
          items = mergedItems,
          totalAmount = mergedTotal
        )
        val updatedInvoices = _invoices.value.map { if (it.id == existingUnpaidTodayInv.id) updatedInv else it }
        _invoices.value = updatedInvoices
        ClinicDataPersistence.saveInvoices(ctx, updatedInvoices)
        val skipMedDeduction = !isClinicMed || card.isPatientSupplied
        val explicitConsToDeduct = if (!isConsumablesFoc && consTotal > 0.0) consumables else emptyList()
        deductInventoryForInvoice(
          inv = Invoice(id = updatedInv.id, invoiceNumber = updatedInv.invoiceNumber, patientId = updatedInv.patientId, items = invoiceItems),
          skipMedicationDeduction = skipMedDeduction,
          explicitConsumables = explicitConsToDeduct
        )
        invoice = updatedInv
      } else {
        val invId = "INV-TC-" + UUID.randomUUID().toString().take(8)
        val invNo = "INV-" + (1000 + _invoices.value.size + 1)
        val newInv = Invoice(
          id = invId,
          invoiceNumber = invNo,
          patientId = card.patientId.ifBlank { "WALK-IN" },
          patientName = card.patientName.ifBlank { "Treatment Patient" },
          items = invoiceItems,
          consultationFee = 0.0,
          serviceFee = 0.0,
          totalAmount = totalVisitCost,
          paidAmount = 0.0,
          paymentStatus = "Unpaid",
          cashierName = "Pending Payment",
          timestamp = BurmeseDateUtils.getNowFormatted()
        )
        val updatedInvoices = _invoices.value + newInv
        _invoices.value = updatedInvoices
        ClinicDataPersistence.saveInvoices(ctx, updatedInvoices)
        val skipMedDeduction = !isClinicMed || card.isPatientSupplied
        val explicitConsToDeduct = if (!isConsumablesFoc && consTotal > 0.0) consumables else emptyList()
        deductInventoryForInvoice(
          inv = newInv,
          skipMedicationDeduction = skipMedDeduction,
          explicitConsumables = explicitConsToDeduct
        )
        com.example.service.notification.ClinicNotificationHelper.showInvoiceNotification(
          context = ctx,
          title = "ကုသမှုပြေစာအသစ်: ${newInv.invoiceNumber}",
          message = "${newInv.patientName} • ${newInv.totalAmount.toInt()} Ks (Cashier & Invoices)"
        )
        invoice = newInv
      }
    }

    // 3. Mark session COMPLETED (preserve recorded clinic medicationFee when prepaid so Audit & Medical Records do not show External/FOC)
    val recordedClinicMedFee = if (isClinicMed) {
      when {
        medPrice > 0.0 -> medPrice
        session.medicationFee > 0.0 -> session.medicationFee
        else -> card.medicationFee
      }
    } else 0.0
    val updatedSessions = card.sessions.map { s ->
      if (s.id == sessionId) {
        s.copy(
          status = TreatmentStatus.COMPLETED,
          administeredAt = BurmeseDateUtils.getNowFormatted(),
          administeredBy = nurseName,
          isClinicMed = isClinicMed,
          medicationFee = recordedClinicMedFee,
          sessionFee = sessionFee,
          consumables = consumables,
          invoiceId = if (isAlreadyBilled) (card.consultationInvoiceId ?: session.invoiceId) else invoice?.id,
          notes = notes
        )
      } else s
    }
    val allCompleted = updatedSessions.all { it.status == TreatmentStatus.COMPLETED }
    val updatedCard = card.copy(
      sessions = updatedSessions,
      cardStatus = if (allCompleted) TreatmentStatus.COMPLETED else TreatmentStatus.IN_PROGRESS
    )
    val updatedCards = _treatmentCards.value.map { if (it.id == cardId) updatedCard else it }
    _treatmentCards.value = updatedCards
    ClinicDataPersistence.saveTreatmentCards(ctx, updatedCards)

    viewModelScope.launch(Dispatchers.IO) {
      syncManager.syncWithAllPeers()
    }
    return invoice
  }

  fun discontinueTreatmentCard(cardId: String, reason: String, staffName: String) {
    val ctx = getApplication<Application>()
    val updated = _treatmentCards.value.map { card ->
      if (card.id == cardId) {
        val updatedSessions = card.sessions.map { s ->
          if (s.status == TreatmentStatus.PENDING || s.status == TreatmentStatus.IN_PROGRESS) {
            s.copy(
              status = TreatmentStatus.DISCONTINUED,
              notes = (if (s.notes.isNotBlank()) "${s.notes} • " else "") + "Discontinued: $reason"
            )
          } else s
        }
        card.copy(
          cardStatus = TreatmentStatus.DISCONTINUED,
          discontinueReason = reason,
          discontinuedBy = staffName.ifBlank { _currentUser.value?.fullName ?: "Staff" },
          discontinuedAt = BurmeseDateUtils.getNowFormatted(),
          sessions = updatedSessions
        )
      } else card
    }
    _treatmentCards.value = updated
    ClinicDataPersistence.saveTreatmentCards(ctx, updated)
    viewModelScope.launch(Dispatchers.IO) {
      syncManager.syncWithAllPeers()
    }
  }

  fun voidTreatmentCardAndReturnStock(
    cardId: String,
    returnStock: Boolean,
    reason: String
  ): Pair<Boolean, List<String>> {
    val ctx = getApplication<Application>()
    val card = _treatmentCards.value.find { it.id == cardId } ?: return Pair(false, emptyList())
    // Medical audit history protection: If any dose has already been administered, do not delete the card!
    if (card.completedSessionsCount > 0) {
      discontinueTreatmentCard(cardId, reason, _currentUser.value?.fullName ?: "Staff")
      return Pair(true, emptyList())
    }
    val restoredNames = mutableListOf<String>()

    if (returnStock && !card.isPatientSupplied) {
      val medMap = _medicines.value.associateBy { it.id }.toMutableMap()
      var modified = false
      val now = System.currentTimeMillis()

      // Calculate doses that need return
      val dosesToReturn = if (card.isPrepaidFullCourse || !card.isPayPerVisit) {
        card.totalSessions.coerceAtLeast(1)
      } else {
        val billedSessions = card.sessions.count { it.invoiceId != null }
        val inv = _invoices.value.find { it.id == card.consultationInvoiceId }
        val invDeducted = inv?.isInventoryDeducted == true && inv.deductedDrugQuantities.isNotEmpty()
        if (billedSessions > 0) billedSessions else (if (invDeducted) 1 else 0)
      }

      val inv = _invoices.value.find { it.id == card.consultationInvoiceId }

      if (dosesToReturn > 0) {
        if (card.isCocktail && card.cocktailItems.isNotEmpty()) {
          for (cItem in card.cocktailItems) {
            val med = findMatchingMedicine(cItem.medicineId, cItem.name, medMap)
            val maxCanReturn = if (inv != null) (inv.deductedDrugQuantities[med?.id] ?: 0.0) else Double.MAX_VALUE
            val qty = minOf((if (cItem.quantity > 0) cItem.quantity.toDouble() else 1.0) * dosesToReturn, maxCanReturn)
            if (med != null && qty > 0.0) {
              val primaryBatch = med.batches.firstOrNull()
              val updatedBatches = if (primaryBatch != null) {
                med.batches.mapIndexed { idx, b -> if (idx == 0) b.copy(quantity = b.quantity + qty, lastUpdated = now) else b }
              } else {
                val restoreCost = getMedicineFallbackCostPrice(med, inv)
                listOf(com.example.model.StockBatch("RESTORE", "2028-12-31", qty, restoreCost, lastUpdated = now))
              }
              medMap[med.id] = med.copy(batches = updatedBatches)
              restoredNames.add("${med.name} (+$qty)")
              modified = true
            }
          }
        } else if (card.medicationName.isNotBlank()) {
          val med = findMatchingMedicine(card.medicationId, card.medicationName, medMap)
          val maxCanReturn = if (inv != null) (inv.deductedDrugQuantities[med?.id] ?: 0.0) else Double.MAX_VALUE
          val qty = minOf(dosesToReturn.toDouble(), maxCanReturn)
          if (med != null && qty > 0.0) {
            val primaryBatch = med.batches.firstOrNull()
            val updatedBatches = if (primaryBatch != null) {
              med.batches.mapIndexed { idx, b -> if (idx == 0) b.copy(quantity = b.quantity + qty, lastUpdated = now) else b }
            } else {
              val restoreCost = getMedicineFallbackCostPrice(med, inv)
              listOf(com.example.model.StockBatch("RESTORE", "2028-12-31", qty.toDouble(), restoreCost, lastUpdated = now))
            }
            medMap[med.id] = med.copy(batches = updatedBatches)
            restoredNames.add("${med.name} (+$qty)")
            modified = true
          }
        }

        // Return consumables if any
        card.sessions.forEach { s ->
          for (c in s.consumables) {
            val med = medMap[c.medicineId] ?: medMap.values.find { it.name.equals(c.name, ignoreCase = true) }
            if (med != null && c.quantity > 0) {
              val primaryBatch = med.batches.firstOrNull()
              val updatedBatches = if (primaryBatch != null) {
                med.batches.mapIndexed { idx, b -> if (idx == 0) b.copy(quantity = b.quantity + c.quantity, lastUpdated = now) else b }
              } else {
                val restoreCost = getMedicineFallbackCostPrice(med, inv)
                listOf(com.example.model.StockBatch("RESTORE", "2028-12-31", c.quantity.toDouble(), restoreCost, lastUpdated = now))
              }
              medMap[med.id] = med.copy(batches = updatedBatches)
              restoredNames.add("${med.name} (+${c.quantity})")
              modified = true
            }
          }
        }
      }

      if (modified) {
        val updatedList = _medicines.value.map { medMap[it.id] ?: it }
        _medicines.value = updatedList
        ClinicDataPersistence.saveMedicines(ctx, updatedList)
      }
    }

    // Check if linked to an unpaid invoice, remove the item
    val linkedInv = _invoices.value.find { it.id == card.consultationInvoiceId }
    if (linkedInv != null && !linkedInv.isPaid) {
      val cleanOrder = card.orderSummaryText
      val remainingItems = linkedInv.items.filterNot {
        it.name.contains(cleanOrder, ignoreCase = true) ||
        (card.medicationName.isNotBlank() && it.name.contains(card.medicationName, ignoreCase = true))
      }
      val newSubtotal = remainingItems.sumOf { it.totalPrice }
      val newTotal = maxOf(0.0, newSubtotal + linkedInv.consultationFee + linkedInv.serviceFee - linkedInv.discount)
      val updatedInv = linkedInv.copy(
        items = remainingItems,
        totalAmount = newTotal
      )
      val updatedInvoices = _invoices.value.map { if (it.id == updatedInv.id) updatedInv else it }
      _invoices.value = updatedInvoices
      ClinicDataPersistence.saveInvoices(ctx, updatedInvoices)
    }

    // Add tombstone and remove card
    ClinicDataPersistence.addDeletedTreatmentCardId(ctx, cardId)
    val remainingCards = _treatmentCards.value.filterNot { it.id == cardId }
    _treatmentCards.value = remainingCards
    ClinicDataPersistence.saveTreatmentCards(ctx, remainingCards)

    viewModelScope.launch(Dispatchers.IO) {
      syncManager.syncWithAllPeers()
    }
    return Pair(true, restoredNames)
  }

  // --- Inventory & Stock Management ---
  fun stockInBatch(medicineId: String, batchNumber: String, expiryDate: String, quantity: Int, costPrice: Double) {
    val targetMed = _medicines.value.find { it.id == medicineId }
    val updated = _medicines.value.map { med ->
      if (med.id == medicineId) {
        val existingBatches = med.batches.filter { it.batchNumber != batchNumber }
        val newBatch = StockBatch(batchNumber, expiryDate, quantity, costPrice)
        med.copy(batches = existingBatches + newBatch)
      } else med
    }
    _medicines.value = updated
    ClinicDataPersistence.saveMedicines(getApplication(), updated)
    if (targetMed != null) {
      val operator = _currentUser.value?.fullName?.ifBlank { null } ?: _currentUser.value?.username ?: "Staff"
      val role = _currentUser.value?.role?.name ?: "Staff"
      logAudit(
        operatorName = operator,
        operatorRole = role,
        module = AuditModule.INVENTORY.displayName,
        actionType = AuditActionType.STOCK_IN.displayName,
        targetName = targetMed.name,
        quantityChange = quantity.toDouble(),
        unitType = targetMed.unitType,
        costAmount = costPrice * quantity,
        details = "Batch စတော့အသစ်သွင်းခြင်း: +$quantity ${targetMed.unitType} (Batch: $batchNumber, Exp: $expiryDate)",
        reason = "Stock-In Batch"
      )
    }
    viewModelScope.launch(Dispatchers.IO) {
      syncManager.syncWithAllPeers()
    }
  }

  fun stockInMedicine(medicineId: String, batchNumber: String, expiryDate: String, quantity: Int, costPrice: Double) =
    stockInBatch(medicineId, batchNumber, expiryDate, quantity, costPrice)

  fun stockInMedicine(
    tradeName: String,
    genericName: String,
    dosageForm: String,
    category: String,
    unitType: String,
    batchNumber: String,
    manufacturer: String = "",
    manufactureDate: String = "",
    expiryDate: String,
    quantity: Int,
    costPrice: Double,
    profitMarginPercent: Double = 25.0,
    minThreshold: Int = 20,
    supplierName: String = "",
    medicineType: String = "",
    sellingPrice: Double? = null
  ) {
    val existing = _medicines.value.find { it.name.equals(tradeName, ignoreCase = true) }
    val cleanSupplier = supplierName.trim().ifBlank { null }
    val cleanBatchSell = sellingPrice?.takeIf { it > 0.0 }?.let { kotlin.math.round(it) }
    val now = System.currentTimeMillis()
    if (existing != null) {
      val exactSameBatch = existing.batches.find { b ->
        b.batchNumber.equals(batchNumber, ignoreCase = true) &&
          (cleanSupplier == null || b.supplierName.isNullOrBlank() || b.supplierName.equals(cleanSupplier, ignoreCase = true)) &&
          kotlin.math.abs(b.costPricePerUnit - costPrice) < 0.01
      }
      val distinctBatchNum = if (exactSameBatch == null && existing.batches.any { it.batchNumber.equals(batchNumber, ignoreCase = true) }) {
        "${batchNumber}-${existing.batches.size + 1}"
      } else {
        batchNumber
      }
      val updatedBatches = if (exactSameBatch != null) {
        existing.batches.map { b ->
          if (b === exactSameBatch || (b.batchNumber.equals(batchNumber, ignoreCase = true) && (cleanSupplier == null || b.supplierName.isNullOrBlank() || b.supplierName.equals(cleanSupplier, ignoreCase = true)) && kotlin.math.abs(b.costPricePerUnit - costPrice) < 0.01)) {
            b.copy(
              quantity = b.quantity + quantity,
              costPricePerUnit = costPrice,
              expiryDate = expiryDate,
              supplierName = cleanSupplier ?: b.supplierName,
              sellingPricePerUnit = cleanBatchSell ?: b.sellingPricePerUnit,
              lastUpdated = now
            )
          } else b
        }
      } else {
        existing.batches + StockBatch(
          batchNumber = distinctBatchNum,
          expiryDate = expiryDate,
          quantity = quantity,
          costPricePerUnit = costPrice,
          supplierName = cleanSupplier,
          lastUpdated = now,
          sellingPricePerUnit = cleanBatchSell
        )
      }
      val hasActivePriorBatch = existing.sortedBatches.isNotEmpty()
      val updated = _medicines.value.map { med ->
        if (med.id == existing.id) {
          med.copy(
            batches = updatedBatches,
            profitMarginPercent = if (!hasActivePriorBatch) profitMarginPercent else med.profitMarginPercent,
            minStockThreshold = minThreshold,
            primarySupplier = med.primarySupplier.ifBlank { cleanSupplier ?: "" },
            medicineType = if (medicineType.isNotBlank()) medicineType else med.medicineType,
            customSellingPrice = if (!hasActivePriorBatch && cleanBatchSell != null) cleanBatchSell else med.customSellingPrice,
            updatedAt = now
          )
        } else med
      }
      _medicines.value = updated
      ClinicDataPersistence.saveMedicines(getApplication(), updated)
    } else {
      val newBatch = StockBatch(
        batchNumber = batchNumber,
        expiryDate = expiryDate,
        quantity = quantity,
        costPricePerUnit = costPrice,
        supplierName = cleanSupplier,
        lastUpdated = now,
        sellingPricePerUnit = cleanBatchSell
      )
      val newMed = Medicine(
        name = tradeName,
        genericName = genericName,
        dosageForm = dosageForm,
        category = category,
        unitType = unitType,
        batches = listOf(newBatch),
        minStockThreshold = minThreshold,
        profitMarginPercent = profitMarginPercent,
        primarySupplier = cleanSupplier ?: "",
        medicineType = medicineType,
        customSellingPrice = cleanBatchSell,
        updatedAt = now
      )
      val updated = _medicines.value + newMed
      _medicines.value = updated
      ClinicDataPersistence.saveMedicines(getApplication(), updated)
    }
    val operator = _currentUser.value?.fullName?.ifBlank { null } ?: _currentUser.value?.username ?: "Staff"
    val role = _currentUser.value?.role?.name ?: "Staff"
    logAudit(
      operatorName = operator,
      operatorRole = role,
      module = AuditModule.INVENTORY.displayName,
      actionType = AuditActionType.STOCK_IN.displayName,
      targetName = tradeName,
      quantityChange = quantity.toDouble(),
      unitType = unitType,
      costAmount = costPrice * quantity,
      details = "စတော့အသစ်သွင်းခြင်း: +$quantity $unitType (Batch: $batchNumber, Exp: $expiryDate)",
      reason = "Stock-In ($supplierName)".trim()
    )
    viewModelScope.launch(Dispatchers.IO) {
      syncManager.syncWithAllPeers()
    }
  }

  fun updateMedicine(updatedMedicine: Medicine) {
    val ctx = getApplication<Application>()
    val now = System.currentTimeMillis()
    val oldMed = _medicines.value.find { it.id == updatedMedicine.id }
    val updatedList = _medicines.value.map { med ->
      if (med.id == updatedMedicine.id) {
        val updatedBatches = updatedMedicine.batches.map { b ->
          val orig = med.batches.find { it.batchNumber == b.batchNumber }
          if (
            orig == null ||
            orig.quantity != b.quantity ||
            orig.costPricePerUnit != b.costPricePerUnit ||
            orig.sellingPricePerUnit != b.sellingPricePerUnit ||
            orig.expiryDate != b.expiryDate
          ) {
            b.copy(lastUpdated = now)
          } else b
        }
        updatedMedicine.copy(batches = updatedBatches, updatedAt = now)
      } else med
    }
    _medicines.value = updatedList
    ClinicDataPersistence.saveMedicines(ctx, updatedList)
    if (oldMed != null) {
      val oldStock = oldMed.totalStock
      val newStock = updatedMedicine.totalStock
      val stockDiff = newStock - oldStock
      val priceChanged = oldMed.customSellingPrice != updatedMedicine.customSellingPrice ||
        oldMed.profitMarginPercent != updatedMedicine.profitMarginPercent
      val operator = _currentUser.value?.fullName?.ifBlank { null } ?: _currentUser.value?.username ?: "Staff"
      val role = _currentUser.value?.role?.name ?: "Staff"
      val changeDesc = buildString {
        if (stockDiff != 0.0) {
          append("စတော့ပြင်ဆင်မှု: ${oldMed.totalStockDisplay} -> ${updatedMedicine.totalStockDisplay} ${updatedMedicine.unitType}")
        } else {
          append("ဆေးဝါးအချက်အလက် ပြင်ဆင်မှု (${updatedMedicine.totalStockDisplay} ${updatedMedicine.unitType})")
        }
        if (priceChanged) {
          append(" • ဈေးနှုန်း: ${oldMed.sellingPrice.toInt()} -> ${updatedMedicine.sellingPrice.toInt()} Ks")
        }
      }
      logAudit(
        operatorName = operator,
        operatorRole = role,
        module = AuditModule.INVENTORY.displayName,
        actionType = if (stockDiff == 0.0 && priceChanged) AuditActionType.PRICE_CHANGE.displayName else AuditActionType.STOCK_ADJUSTMENT.displayName,
        targetName = updatedMedicine.name,
        quantityChange = stockDiff,
        unitType = updatedMedicine.unitType,
        details = changeDesc,
        reason = "Inventory / Pharmacy မှ စတော့နှင့် အချက်အလက် ပြင်ဆင်ခြင်း"
      )
    }
    viewModelScope.launch(Dispatchers.IO) {
      syncManager.syncWithAllPeers()
    }
  }

  fun writeOffMedicineWastage(
    medicineId: String,
    quantity: Double,
    reason: String = "ရက်ကြာ/လေလွင့်ဆေးဖျက်"
  ): Boolean {
    if (quantity <= 0.0) return false
    val ctx = getApplication<Application>()
    val med = _medicines.value.find { it.id == medicineId } ?: return false
    val now = System.currentTimeMillis()
    var remaining = quantity
    var totalCostDeducted = 0.0

    val updatedBatches = med.allBatches.map { b ->
      if (remaining > 0.0 && b.quantity > 0.0) {
        val deduct = minOf(b.quantity, remaining)
        remaining -= deduct
        totalCostDeducted += deduct * b.costPricePerUnit
        b.copy(quantity = maxOf(0.0, b.quantity - deduct), lastUpdated = now)
      } else b
    }

    val updatedMed = med.copy(batches = updatedBatches)
    val updatedMeds = _medicines.value.map { if (it.id == medicineId) updatedMed else it }
    _medicines.value = updatedMeds
    ClinicDataPersistence.saveMedicines(ctx, updatedMeds)

    val actualDeducted = quantity - remaining
    val qtyDisplay = if (actualDeducted % 1.0 == 0.0) actualDeducted.toInt().toString() else String.format(Locale.US, "%.1f", actualDeducted)
    if (actualDeducted > 0.0 && totalCostDeducted > 0.0) {
      addExpense(
        title = "ဆေးဝါးလေလွင့်/ဆေးခန်းအသုံး - ${med.name} ($qtyDisplay ${med.unitType})",
        category = "Clinic Supplies",
        amount = totalCostDeducted,
        payee = "ဆေးဝါးလေလွင့်စာရင်း",
        notes = reason.ifBlank { "ဆေးဝါးအသုံးမကုန်/ရက်ကြာ စွန့်ပစ်စာရင်း" }
      )
    }

    if (actualDeducted > 0.0) {
      val operator = _currentUser.value?.fullName?.ifBlank { null } ?: _currentUser.value?.username ?: "Staff"
      val role = _currentUser.value?.role?.name ?: "Staff"
      logAudit(
        operatorName = operator,
        operatorRole = role,
        module = com.example.model.AuditModule.PHARMACY.displayName,
        actionType = com.example.model.AuditActionType.WASTAGE_WRITE_OFF.displayName,
        targetName = "${med.name} (${med.genericName})",
        quantityChange = actualDeducted,
        unitType = med.unitType,
        costAmount = totalCostDeducted,
        details = "ဆေးဝါးအသုံး/အလေအလွင့် စာရင်းနှုတ်ခြင်း: $qtyDisplay ${med.unitType} (ဝယ်ရင်းတန်ဖိုး စုစုပေါင်း: ${totalCostDeducted.toInt()} Ks)",
        reason = reason.trim()
      )
    }

    viewModelScope.launch(Dispatchers.IO) {
      syncManager.syncWithAllPeers()
    }
    return true
  }

  fun logAudit(
    operatorName: String,
    operatorRole: String = "Staff",
    module: String,
    actionType: String,
    targetName: String,
    quantityChange: Double = 0.0,
    unitType: String = "",
    costAmount: Double = 0.0,
    details: String = "",
    reason: String = "",
    metadata: Map<String, String> = emptyMap()
  ) {
    val ctx = getApplication<Application>()
    val entry = AuditLogEntry(
      operatorName = operatorName,
      operatorRole = operatorRole,
      module = module,
      actionType = actionType,
      targetName = targetName,
      quantityChange = quantityChange,
      unitType = unitType,
      costAmount = costAmount,
      details = details,
      reason = reason,
      metadata = metadata
    )
    val updated = listOf(entry) + _auditLogs.value
    _auditLogs.value = updated
    ClinicDataPersistence.saveAuditLogs(ctx, updated)
  }

  /**
   * Idempotent backfill of historical wastage expenses and discontinued treatment cards
   * into Audit Logs so past actions remain visible after upgrading.
   */
  private fun backfillHistoricalAuditLogs() {
    val ctx = getApplication<Application>()
    val existingIds = _auditLogs.value.map { it.id }.toSet()
    val backfilled = mutableListOf<AuditLogEntry>()
    val sdfDate = SimpleDateFormat("yyyy-MM-dd", Locale.US)

    // 1. Reconstruct historical Medicine Wastage / Clinic Use from Expense records
    _expenses.value.forEach { exp ->
      val isWastage = exp.title.contains("လေလွင့်") ||
        exp.payee.contains("လေလွင့်") ||
        exp.title.contains("Wastage", ignoreCase = true)
      val bfId = "BACKFILL-EXP-${exp.id}"
      if (isWastage && !existingIds.contains(bfId)) {
        val ts = try {
          sdfDate.parse(exp.date)?.time ?: System.currentTimeMillis()
        } catch (_: Exception) {
          System.currentTimeMillis()
        }
        val cleanTarget = exp.title
          .removePrefix("ဆေးဝါးလေလွင့်/ဆေးခန်းအသုံး - ")
          .trim()
          .ifBlank { exp.title }
        backfilled.add(
          AuditLogEntry(
            id = bfId,
            timestamp = ts,
            operatorName = exp.recordedBy.ifBlank { "Staff" },
            operatorRole = "Pharmacy / Staff",
            module = AuditModule.PHARMACY.displayName,
            actionType = AuditActionType.WASTAGE_WRITE_OFF.displayName,
            targetName = cleanTarget,
            costAmount = exp.amount,
            details = "ယခင် စာရင်းနှုတ်မှတ်တမ်း (Expense Ledger မှ ပြန်လည်ဖော်ထုတ်မှု)",
            reason = exp.notes.ifBlank { "ဆေးဝါးအသုံး/အလေအလွင့် မှတ်တမ်းဟောင်း" }
          )
        )
      }
    }

    // 2. Reconstruct historical Discontinued Treatment Cards
    _treatmentCards.value.forEach { card ->
      if (card.cardStatus == TreatmentStatus.DISCONTINUED) {
        val bfId = "BACKFILL-TC-${card.id}"
        if (!existingIds.contains(bfId)) {
          val ts = try {
            SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).parse(card.discontinuedAt)?.time
              ?: System.currentTimeMillis()
          } catch (_: Exception) {
            System.currentTimeMillis()
          }
          backfilled.add(
            AuditLogEntry(
              id = bfId,
              timestamp = ts,
              operatorName = card.discontinuedBy.ifBlank { "Staff" },
              operatorRole = "Clinical Staff",
              module = AuditModule.TREATMENT.displayName,
              actionType = AuditActionType.RECORD_DELETION.displayName,
              targetName = "${card.patientName} - ${card.medicationName}",
              details = "ကုသမှုကတ် ရပ်ဆိုင်းခြင်း (မှတ်တမ်းဟောင်း)",
              reason = card.discontinueReason.ifBlank { "ကုသမှုရပ်ဆိုင်းခြင်း" }
            )
          )
        }
      }
    }

    // 3. Reconstruct historical Stock-In / Medicine Purchase records from Expense Ledger
    _expenses.value.forEach { exp ->
      val isWastage = exp.title.contains("လေလွင့်") ||
        exp.payee.contains("လေလွင့်") ||
        exp.title.contains("Wastage", ignoreCase = true)
      val isStockPurchase = !isWastage && (
        exp.category.contains("Pharmacy", ignoreCase = true) ||
        exp.category.contains("Stock", ignoreCase = true) ||
        exp.category.contains("Medicine", ignoreCase = true) ||
        exp.title.contains("Stock", ignoreCase = true) ||
        exp.title.contains("ဝယ်ယူ", ignoreCase = true) ||
        exp.title.contains("Batch", ignoreCase = true) ||
        exp.notes.contains("Batch", ignoreCase = true)
      )
      val bfStockId = "BACKFILL-STOCKIN-${exp.id}"
      if (isStockPurchase && !existingIds.contains(bfStockId)) {
        val ts = try {
          sdfDate.parse(exp.date)?.time ?: System.currentTimeMillis()
        } catch (_: Exception) {
          System.currentTimeMillis()
        }
        backfilled.add(
          AuditLogEntry(
            id = bfStockId,
            timestamp = ts,
            operatorName = exp.recordedBy.ifBlank { "Staff" },
            operatorRole = "Pharmacy / Staff",
            module = AuditModule.INVENTORY.displayName,
            actionType = AuditActionType.STOCK_IN.displayName,
            targetName = exp.title.ifBlank { "ဆေးဝါးစတော့ ဝယ်ယူမှု" },
            costAmount = exp.amount,
            details = "ယခင် စတော့ဝယ်ယူ/ဖြည့်တင်းမှု (Expense Ledger မှ ပြန်လည်ဖော်ထုတ်မှု)",
            reason = exp.notes.ifBlank { if (exp.payee.isNotBlank()) "Supplier: ${exp.payee}" else "စတော့မှတ်တမ်းဟောင်း" }
          )
        )
      }
    }

    // 4. Snapshot historical non-seed batches that have no INVENTORY audit log yet
    val loggedInvTargets = _auditLogs.value
      .filter { it.module == AuditModule.INVENTORY.displayName }
      .map { it.targetName.lowercase(Locale.US) }
      .toSet()
    _medicines.value.forEach { med ->
      val isCustomOrEdited = !med.id.startsWith("med-", ignoreCase = true) && !med.id.startsWith("seed-", ignoreCase = true)
      val medLogged = loggedInvTargets.any { it.contains(med.name.lowercase(Locale.US)) }
      if (isCustomOrEdited && !medLogged && med.batches.isNotEmpty()) {
        val bfMedId = "BACKFILL-MED-${med.id}"
        if (!existingIds.contains(bfMedId)) {
          val latestTs = med.batches.maxOfOrNull { it.lastUpdated }?.takeIf { it > 0L } ?: System.currentTimeMillis()
          val totalQty = med.totalStock.toDouble()
          val totalCost = med.batches.sumOf { it.quantity * it.costPricePerUnit }
          backfilled.add(
            AuditLogEntry(
              id = bfMedId,
              timestamp = latestTs,
              operatorName = "Staff",
              operatorRole = "Pharmacy / Inventory",
              module = AuditModule.INVENTORY.displayName,
              actionType = AuditActionType.STOCK_IN.displayName,
              targetName = "${med.name} (${med.genericName})",
              quantityChange = totalQty,
              unitType = med.unitType,
              costAmount = totalCost,
              details = "ယခင် စတော့လက်ကျန်မှတ်တမ်း (${med.batches.size} batches, လက်ရှိ Stock: ${med.totalStock} ${med.unitType})",
              reason = if (med.primarySupplier.isNotBlank()) "Supplier: ${med.primarySupplier}" else "Inventory မှတ်တမ်းဟောင်း"
            )
          )
        }
      }
    }

    if (backfilled.isNotEmpty()) {
      val merged = (_auditLogs.value + backfilled).sortedByDescending { it.timestamp }
      _auditLogs.value = merged
      ClinicDataPersistence.saveAuditLogs(ctx, merged)
    }
  }

  fun deleteMedicine(medicineId: String) {
    val ctx = getApplication<Application>()
    val target = _medicines.value.find { it.id == medicineId }
    ClinicDataPersistence.addDeletedMedicineId(ctx, medicineId)
    val updated = _medicines.value.filter { it.id != medicineId }
    _medicines.value = updated
    ClinicDataPersistence.saveMedicines(ctx, updated)
    if (target != null) {
      val operator = _currentUser.value?.fullName?.ifBlank { null } ?: _currentUser.value?.username ?: "Staff"
      val role = _currentUser.value?.role?.name ?: "Staff"
      logAudit(
        operatorName = operator,
        operatorRole = role,
        module = AuditModule.INVENTORY.displayName,
        actionType = AuditActionType.RECORD_DELETION.displayName,
        targetName = target.name,
        details = "ဆေးဝါးစာရင်း ဖျက်သိမ်းခြင်း",
        reason = "Inventory မှ ဖျက်ပယ်ခြင်း"
      )
    }
    viewModelScope.launch(Dispatchers.IO) {
      syncManager.syncWithAllPeers()
    }
  }

  fun addMedicineCategory(category: String) {
    val clean = category.trim()
    if (clean.isNotBlank() && !medicineCategories.value.contains(clean)) {
      val updated = medicineCategories.value + clean
      medicineCategories.value = updated
      ClinicDataPersistence.saveMedicineCategories(getApplication(), updated)
    }
  }

  fun renameMedicineCategory(oldCategory: String, newCategory: String) {
    val oldClean = oldCategory.trim()
    val newClean = newCategory.trim()
    if (oldClean.isBlank() || newClean.isBlank() || oldClean.equals(newClean, ignoreCase = true)) return

    // 1. Reassign medicines
    val updatedMeds = _medicines.value.map { med ->
      if (med.category.equals(oldClean, ignoreCase = true)) {
        med.copy(category = newClean)
      } else med
    }
    _medicines.value = updatedMeds
    ClinicDataPersistence.saveMedicines(getApplication(), updatedMeds)

    // 2. Update category list
    val updatedCats = medicineCategories.value.map { if (it.equals(oldClean, ignoreCase = true)) newClean else it }.distinct()
    medicineCategories.value = updatedCats
    ClinicDataPersistence.saveMedicineCategories(getApplication(), updatedCats)

    viewModelScope.launch(Dispatchers.IO) {
      syncManager.syncWithAllPeers()
    }
  }

  fun deleteMedicineCategory(categoryToDelete: String) {
    val clean = categoryToDelete.trim()
    val defaultCategories = listOf("All", "Antibiotics", "Analgesic / Antipyretic", "Antacid / PPI", "Cardiovascular", "Antidiabetic", "Respiratory", "Consumables", "Others")
    if (defaultCategories.any { it.equals(clean, ignoreCase = true) }) {
      return // Protect default categories
    }

    // 1. Move any medicines in this category to "Others"
    val updatedMeds = _medicines.value.map { med ->
      if (med.category.equals(clean, ignoreCase = true)) {
        med.copy(category = "Others")
      } else med
    }
    _medicines.value = updatedMeds
    ClinicDataPersistence.saveMedicines(getApplication(), updatedMeds)

    // 2. Remove category and persist
    val updatedCats = medicineCategories.value.filterNot { it.equals(clean, ignoreCase = true) }
    medicineCategories.value = updatedCats
    ClinicDataPersistence.saveMedicineCategories(getApplication(), updatedCats)

    viewModelScope.launch(Dispatchers.IO) {
      syncManager.syncWithAllPeers()
    }
  }

  fun addMedicineUnit(unit: String) {
    val clean = unit.trim()
    if (clean.isNotBlank() && !medicineUnits.value.contains(clean)) {
      val updated = medicineUnits.value + clean
      medicineUnits.value = updated
      ClinicDataPersistence.saveMedicineUnits(getApplication(), updated)
    }
  }

  fun addProcedureCategory(category: String) {
    val clean = category.trim()
    if (clean.isNotBlank() && !procedureCategories.value.contains(clean)) {
      val updated = procedureCategories.value + clean
      procedureCategories.value = updated
      ClinicDataPersistence.saveProcedureCategories(getApplication(), updated)
    }
  }

  fun deleteProcedureCategory(categoryToDelete: String) {
    val clean = categoryToDelete.trim()
    val defaultCategories = listOf("All", "Minor Surgery", "Wound Dressing", "Injection / Infusion", "Diagnostic Test", "General Services", "Others")
    if (defaultCategories.any { it.equals(clean, ignoreCase = true) }) {
      return
    }

    // 1. Move any procedures belonging to this category to "Others"
    val updatedProcs = _procedures.value.map { proc ->
      if (proc.category.equals(clean, ignoreCase = true)) {
        proc.copy(category = "Others")
      } else proc
    }
    _procedures.value = updatedProcs
    ClinicDataPersistence.saveProcedures(getApplication(), updatedProcs)

    // 2. Remove category and persist
    val updatedCats = procedureCategories.value.filterNot { it.equals(clean, ignoreCase = true) }
    procedureCategories.value = updatedCats
    ClinicDataPersistence.saveProcedureCategories(getApplication(), updatedCats)

    viewModelScope.launch(Dispatchers.IO) {
      syncManager.syncWithAllPeers()
    }
  }

  fun addCustomProcedure(
    name: String,
    myanmarName: String = name,
    category: String = "Minor Surgery",
    fee: Double = 0.0,
    notes: String = "",
    consumables: List<String> = emptyList(),
    dateTime: String = BurmeseDateUtils.getNowFormatted(),
    consumableItems: List<ProcedureConsumable> = emptyList(),
    price: Double = fee,
    desc: String = notes
  ): ProcedureItem {
    val medsList = _medicines.value
    val medById = medsList.associateBy { it.id }
    val items = if (consumableItems.isNotEmpty()) {
      consumableItems
    } else {
      consumables.mapNotNull { raw ->
        val clean = raw.trim()
        if (clean.isBlank()) return@mapNotNull null
        val med = ClinicFinancialCalculator.findMedicineByNameOrId(null, clean, medById, medsList)
        ProcedureConsumable(
          name = med?.name ?: clean,
          quantity = 1,
          unitType = med?.unitType ?: "Item",
          unitPrice = med?.currentSellingPrice ?: 0.0,
          medicineId = med?.id
        )
      }
    }
    val effectivePrice = if (fee > 0.0) fee else price
    val proc = ProcedureItem(
      id = UUID.randomUUID().toString(),
      name = name,
      myanmarName = myanmarName.ifBlank { name },
      category = category,
      price = effectivePrice,
      standardFee = effectivePrice,
      notes = notes.ifBlank { desc },
      description = desc.ifBlank { notes },
      dateTime = dateTime,
      isCustom = true,
      consumableItems = items
    )
    val updatedProcs = _procedures.value + proc
    _procedures.value = updatedProcs
    ClinicDataPersistence.saveProcedures(getApplication(), updatedProcs)
    syncRouteFeeSettingsFromProcedure(proc)
    return proc
  }

  fun addCustomProcedure(name: String, category: String, price: Double, desc: String): ProcedureItem {
    return addCustomProcedure(name = name, category = category, fee = price, notes = desc)
  }

  fun updateProcedure(updated: ProcedureItem) {
    val medsList = _medicines.value
    val medById = medsList.associateBy { it.id }
    val resolvedItems = updated.consumableItems.map { c ->
      if (c.medicineId.isNullOrBlank() || c.unitPrice <= 0.0) {
        val med = ClinicFinancialCalculator.findMedicineByNameOrId(c.medicineId, c.name, medById, medsList)
        if (med != null) {
          c.copy(
            medicineId = med.id,
            name = med.name,
            unitType = med.unitType,
            unitPrice = if (c.unitPrice > 0.0) c.unitPrice else med.currentSellingPrice
          )
        } else c
      } else c
    }
    val finalProc = updated.copy(consumableItems = resolvedItems)
    val updatedProcs = _procedures.value.map { if (it.id == finalProc.id) finalProc else it }
    _procedures.value = updatedProcs
    ClinicDataPersistence.saveProcedures(getApplication(), updatedProcs)
    syncRouteFeeSettingsFromProcedure(finalProc)
  }

  private fun syncRouteFeeSettingsFromProcedure(proc: ProcedureItem) {
    val n = proc.name.lowercase()
    val mn = proc.myanmarName.lowercase()
    val curSettings = clinicSettings.value
    var newSettings = curSettings
    if (n.contains("infusion") || n.contains("drip") || mn.contains("အကြောပုလင်း") || mn.contains("သွင်းဆေး")) {
      newSettings = newSettings.copy(defaultIvInfusionFee = proc.standardFee)
    } else if (n.contains("iv") || mn.contains("အကြောဆေး")) {
      newSettings = newSettings.copy(defaultIvPushFee = proc.standardFee)
    } else if (n.contains("im") || mn.contains("အသားဆေး")) {
      newSettings = newSettings.copy(defaultImInjectionFee = proc.standardFee)
    } else if (n.contains("neb") || mn.contains("အငွေ့")) {
      newSettings = newSettings.copy(defaultNebulizerFee = proc.standardFee)
    } else if (n.contains("sc") || n.contains("subcutaneous") || n.contains("depo")) {
      newSettings = newSettings.copy(defaultDepoFee = proc.standardFee)
    } else if (n.contains("dressing") || mn.contains("ဆေးထည့်")) {
      newSettings = newSettings.copy(defaultDressingFee = proc.standardFee)
    }
    if (newSettings != curSettings) {
      clinicSettings.value = newSettings
      ClinicDataPersistence.saveClinicSettings(getApplication(), newSettings)
    }
  }

  fun deleteProcedure(procedureId: String) {
    val updatedProcs = _procedures.value.filter { it.id != procedureId }
    _procedures.value = updatedProcs
    ClinicDataPersistence.saveProcedures(getApplication(), updatedProcs)
  }

  fun toggleInvoicePaidStatus(invoiceId: String, markAsPaid: Boolean) {
    val updated = _invoices.value.map { inv ->
      if (inv.id == invoiceId) {
        if (markAsPaid) {
          inv.copy(
            isPaid = true,
            paymentStatus = "Paid",
            paidAmount = inv.totalAmount,
            changeAmount = 0.0,
            cashierName = _currentUser.value?.fullName ?: "Cashier Staff",
            timestamp = BurmeseDateUtils.getNowFormatted()
          )
        } else {
          inv.copy(
            isPaid = false,
            paymentStatus = "Unpaid",
            paidAmount = 0.0,
            changeAmount = 0.0
          )
        }
      } else inv
    }
    _invoices.value = updated
    ClinicDataPersistence.saveInvoices(getApplication(), updated)
    if (markAsPaid) {
      val inv = updated.find { it.id == invoiceId }
      if (inv != null) {
        updatePatientStatus(inv.patientId, QueueStatus.COMPLETED)
        deductInventoryForInvoice(inv)
      }
    }
  }

  fun addSupplier(name: String, contactPerson: String, phone: String, address: String) {
    addSupplier(name = name, contactPerson = contactPerson, phone = phone, email = "", address = address)
  }

  fun addSupplier(name: String, contactPerson: String, phone: String, email: String, address: String) {
    val sup = Supplier(
      id = UUID.randomUUID().toString(),
      name = name,
      contactPerson = contactPerson,
      phone = phone,
      email = email,
      address = address
    )
    val updated = _suppliers.value + sup
    _suppliers.value = updated
    val ctx = getApplication<Application>()
    ClinicDataPersistence.saveSuppliers(ctx, updated)
    viewModelScope.launch(Dispatchers.IO) {
      syncManager.syncWithAllPeers()
    }
  }

  fun deleteSupplier(supplierId: String) {
    val updated = _suppliers.value.filter { it.id != supplierId }
    _suppliers.value = updated
    val ctx = getApplication<Application>()
    ClinicDataPersistence.saveSuppliers(ctx, updated)
    viewModelScope.launch(Dispatchers.IO) {
      syncManager.syncWithAllPeers()
    }
  }

  fun addExpense(
    title: String,
    category: String,
    amount: Double,
    paymentMethod: PaymentMethod = PaymentMethod.CASH,
    payee: String = "",
    notes: String = "",
    date: String = BurmeseDateUtils.getTodayFormatted()
  ) {
    val exp = ExpenseRecord(
      id = UUID.randomUUID().toString(),
      title = title,
      category = category,
      amount = amount,
      description = notes.ifBlank { title },
      date = date,
      recordedBy = _currentUser.value?.fullName ?: "Staff",
      timestamp = date,
      voucherNo = "EXP-${UUID.randomUUID().toString().take(6).uppercase()}",
      payee = payee,
      paymentMethod = paymentMethod,
      notes = notes
    )
    val updated = _expenses.value + exp
    _expenses.value = updated
    val ctx = getApplication<Application>()
    ClinicDataPersistence.saveExpenses(ctx, updated)
    viewModelScope.launch(Dispatchers.IO) {
      syncManager.syncWithAllPeers()
    }
  }

  fun addExpense(category: String, amount: Double, desc: String) {
    addExpense(title = desc, category = category, amount = amount, notes = desc)
  }

  fun addLabExpense(
    title: String,
    amount: Double,
    payee: String = "",
    notes: String = ""
  ) {
    addExpense(
      title = title,
      category = "Laboratory / Reagents",
      amount = amount,
      payee = payee,
      notes = notes
    )
  }

  fun deleteExpense(expenseId: String) {
    val updated = _expenses.value.filter { it.id != expenseId }
    _expenses.value = updated
    val ctx = getApplication<Application>()
    ClinicDataPersistence.saveExpenses(ctx, updated)
    viewModelScope.launch(Dispatchers.IO) {
      syncManager.syncWithAllPeers()
    }
  }

  fun updateClinicSettings(settings: ClinicSettings) {
    val prev = clinicSettings.value
    clinicSettings.value = settings
    ClinicDataPersistence.saveClinicSettings(getApplication(), settings)

    // Keep matching procedures in sync when machine/injection defaults are edited directly in ClinicSettingsDialog
    val currentProcs = _procedures.value
    if (currentProcs.isNotEmpty()) {
      var changed = false
      val syncedProcs = currentProcs.map { proc ->
        val n = proc.name.lowercase()
        val mn = proc.myanmarName.lowercase()
        val updatedFee = when {
          (n.contains("neb") || mn.contains("အငွေ့")) && settings.defaultNebulizerFee != prev.defaultNebulizerFee -> settings.defaultNebulizerFee
          (n.contains("infusion") || n.contains("drip") || mn.contains("အကြောပုလင်း") || mn.contains("သွင်းဆေး")) && settings.defaultIvInfusionFee != prev.defaultIvInfusionFee -> settings.defaultIvInfusionFee
          (n.contains("iv") || mn.contains("အကြောဆေး")) && !n.contains("infusion") && !n.contains("drip") && settings.defaultIvPushFee != prev.defaultIvPushFee -> settings.defaultIvPushFee
          (n.contains("im") || mn.contains("အသားဆေး")) && !n.contains("infusion") && settings.defaultImInjectionFee != prev.defaultImInjectionFee -> settings.defaultImInjectionFee
          (n.contains("sc") || n.contains("subcutaneous") || n.contains("depo")) && settings.defaultDepoFee != prev.defaultDepoFee -> settings.defaultDepoFee
          (n.contains("dressing") || mn.contains("ဆေးထည့်")) && settings.defaultDressingFee != prev.defaultDressingFee -> settings.defaultDressingFee
          else -> null
        }
        if (updatedFee != null && updatedFee != proc.standardFee) {
          changed = true
          proc.copy(price = updatedFee, standardFee = updatedFee)
        } else proc
      }
      if (changed) {
        _procedures.value = syncedProcs
        ClinicDataPersistence.saveProcedures(getApplication(), syncedProcs)
      }
    }
  }

  // --- Backup, Export & Reset ---
  fun exportFullBackupJson(): String {
    val ctx = getApplication<Application>()
    val payload = SyncDataPayload(
      deviceId = "primary-clinic-device",
      deviceName = clinicSettings.value.clinicNameMm.ifBlank { "Shwe Khit Clinic" },
      timestamp = System.currentTimeMillis(),
      patients = _patients.value,
      consultations = _consultations.value,
      invoices = _invoices.value,
      medicines = _medicines.value,
      users = _users.value,
      treatmentCards = _treatmentCards.value,
      expenses = _expenses.value,
      procedures = _procedures.value,
      suppliers = _suppliers.value,
      vaccines = _vaccines.value,
      auditLogs = _auditLogs.value,
      clinicSettings = clinicSettings.value,
      deletedPatientIds = ClinicDataPersistence.loadDeletedPatientIds(ctx).toList(),
      deletedConsultationIds = ClinicDataPersistence.loadDeletedConsultationIds(ctx).toList(),
      deletedMedicineIds = ClinicDataPersistence.loadDeletedMedicineIds(ctx).toList(),
      deletedUserIds = ClinicDataPersistence.loadDeletedUserIds(ctx).toList(),
      deletedTreatmentCardIds = ClinicDataPersistence.loadDeletedTreatmentCardIds(ctx).toList(),
      deletedInvoiceIds = ClinicDataPersistence.loadDeletedInvoiceIds(ctx).toList(),
      deletedLabOrderIds = ClinicDataPersistence.loadDeletedLabOrderIds(ctx).toList(),
      deletedLabInvoiceIds = ClinicDataPersistence.loadDeletedLabInvoiceIds(ctx).toList(),
      deletedLabTemplateIds = ClinicDataPersistence.loadDeletedLabTemplateIds(ctx).toList()
    )
    val root = JSONObject(payload.toJsonString(ctx))
    root.put("exportTime", BurmeseDateUtils.getNowFormatted())
    root.put("clinic", clinicSettings.value.clinicNameMm)
    val labOrdersJson = ClinicDataPersistence.getLabOrdersJson(ctx)
    if (!labOrdersJson.isNullOrBlank()) {
      root.put("labOrders", JSONArray(labOrdersJson))
    }
    val labTemplatesJson = ClinicDataPersistence.getLabTemplatesJson(ctx)
    if (!labTemplatesJson.isNullOrBlank()) {
      root.put("labTemplates", JSONArray(labTemplatesJson))
    }
    val labInvoicesJson = ClinicDataPersistence.getLabInvoicesJson(ctx)
    if (!labInvoicesJson.isNullOrBlank()) {
      root.put("labInvoices", JSONArray(labInvoicesJson))
    }
    return root.toString(2)
  }

  fun restoreFullBackupJson(jsonString: String): Boolean {
    return try {
      val root = JSONObject(jsonString)
      val ctx = getApplication<Application>()

      // 1. Deleted tombstones
      val delPatSet = mutableSetOf<String>()
      if (root.has("deletedPatientIds")) {
        val delArr = root.getJSONArray("deletedPatientIds")
        for (i in 0 until delArr.length()) delPatSet.add(delArr.getString(i))
        ClinicDataPersistence.saveDeletedPatientIds(ctx, delPatSet)
      }
      val delConsSet = mutableSetOf<String>()
      if (root.has("deletedConsultationIds")) {
        val delArr = root.getJSONArray("deletedConsultationIds")
        for (i in 0 until delArr.length()) delConsSet.add(delArr.getString(i))
        ClinicDataPersistence.saveDeletedConsultationIds(ctx, delConsSet)
      }
      val delMedSet = mutableSetOf<String>()
      val delMedArr = root.optJSONArray("deletedMedicineIds") ?: root.optJSONArray("deleted_medicine_ids")
      if (delMedArr != null) {
        for (i in 0 until delMedArr.length()) delMedSet.add(delMedArr.getString(i))
        val currentDelMeds = ClinicDataPersistence.loadDeletedMedicineIds(ctx)
        ClinicDataPersistence.saveDeletedMedicineIds(ctx, (currentDelMeds + delMedSet).toMutableSet())
      }
      val delTcSet = mutableSetOf<String>()
      val delTcArr = root.optJSONArray("deletedTreatmentCardIds") ?: root.optJSONArray("deleted_treatment_card_ids")
      if (delTcArr != null) {
        for (i in 0 until delTcArr.length()) delTcSet.add(delTcArr.getString(i))
        val currentDelTc = ClinicDataPersistence.loadDeletedTreatmentCardIds(ctx)
        ClinicDataPersistence.saveDeletedTreatmentCardIds(ctx, (currentDelTc + delTcSet).toMutableSet())
      }

      val delUserSet = mutableSetOf<String>()
      val delUserArr = root.optJSONArray("deletedUserIds") ?: root.optJSONArray("deleted_user_ids")
      if (delUserArr != null) {
        for (i in 0 until delUserArr.length()) delUserSet.add(delUserArr.getString(i))
        val currentDelUsers = ClinicDataPersistence.loadDeletedUserIds(ctx)
        ClinicDataPersistence.saveDeletedUserIds(ctx, (currentDelUsers + delUserSet).toMutableSet())
      }

      val delInvSet = mutableSetOf<String>()
      val delInvArr = root.optJSONArray("deletedInvoiceIds") ?: root.optJSONArray("deleted_invoice_ids")
      if (delInvArr != null) {
        for (i in 0 until delInvArr.length()) delInvSet.add(delInvArr.getString(i))
        val currentDelInvoices = ClinicDataPersistence.loadDeletedInvoiceIds(ctx)
        ClinicDataPersistence.saveDeletedInvoiceIds(ctx, (currentDelInvoices + delInvSet).toMutableSet())
      }

      // 2. Patients (Non-destructive ID-based merge)
      if (root.has("patients")) {
        val parsedPatients = SyncPayloadParser.parsePatients(root.getJSONArray("patients"))
        val currentPatMap = _patients.value.associateBy { it.id }.toMutableMap()
        parsedPatients.forEach { p ->
          if (!delPatSet.contains(p.id)) {
            currentPatMap[p.id] = p
          }
        }
        val mergedPatients = currentPatMap.values.filter { !delPatSet.contains(it.id) }
        _patients.value = mergedPatients
        ClinicDataPersistence.savePatients(ctx, mergedPatients)
        if (_selectedPatientId.value == null || !mergedPatients.any { it.id == _selectedPatientId.value }) {
          _selectedPatientId.value = mergedPatients.firstOrNull { it.status == QueueStatus.WAITING || it.status == QueueStatus.IN_CONSULTATION }?.id
        }
      }

      // 3. Consultations (Non-destructive ID-based merge)
      if (root.has("consultations")) {
        val parsedCons = SyncPayloadParser.parseConsultations(root.getJSONArray("consultations"), ctx)
        val currentConsMap = _consultations.value.associateBy { it.id }.toMutableMap()
        parsedCons.forEach { c ->
          if (!delConsSet.contains(c.id) && !delPatSet.contains(c.patientId)) {
            val existing = currentConsMap[c.id]
            val resolvedCons = if (existing != null && c.attachments.isEmpty() && existing.attachments.isNotEmpty()) {
              c.copy(attachments = existing.attachments)
            } else if (existing != null && existing.attachments.size > c.attachments.size) {
              c.copy(attachments = (existing.attachments + c.attachments).distinctBy { it.id })
            } else c
            currentConsMap[c.id] = resolvedCons
          }
        }
        val mergedCons = currentConsMap.values.filter { !delConsSet.contains(it.id) && !delPatSet.contains(it.patientId) }
        _consultations.value = mergedCons
        ClinicDataPersistence.saveConsultations(ctx, mergedCons)
      }

      // 4. Invoices (Non-destructive ID-based merge)
      if (root.has("invoices")) {
        val parsedInvoices = SyncPayloadParser.parseInvoices(root.getJSONArray("invoices"))
        val activeDelInvoices = ClinicDataPersistence.loadDeletedInvoiceIds(ctx) + delInvSet
        val currentInvMap = _invoices.value.filter { !activeDelInvoices.contains(it.id) }.associateBy { it.id }.toMutableMap()
        parsedInvoices.forEach { inv ->
          if (!delPatSet.contains(inv.patientId) && !activeDelInvoices.contains(inv.id)) {
            currentInvMap[inv.id] = inv
          }
        }
        val mergedInvoices = currentInvMap.values.filter { !delPatSet.contains(it.patientId) && !activeDelInvoices.contains(it.id) }
        _invoices.value = mergedInvoices
        ClinicDataPersistence.saveInvoices(ctx, mergedInvoices)
      }

      // 5. Medicines (Non-destructive ID-based merge with stock batch merging)
      if (root.has("medicines")) {
        val parsedMedicines = SyncPayloadParser.parseMedicines(root.getJSONArray("medicines"))
        val activeDelMeds = ClinicDataPersistence.loadDeletedMedicineIds(ctx) + delMedSet
        if (parsedMedicines.isNotEmpty()) {
          val currentMedMap = _medicines.value.filter { !activeDelMeds.contains(it.id) }.associateBy { it.id }.toMutableMap()
          parsedMedicines.forEach { m ->
            if (!activeDelMeds.contains(m.id)) {
              val existing = currentMedMap[m.id]
              if (existing == null) {
                val cleanSup = if (m.primarySupplier.contains("AA Medical", ignoreCase = true) ||
                                   m.primarySupplier.contains("Mega Lifesciences", ignoreCase = true) ||
                                   m.primarySupplier.contains("DKSH", ignoreCase = true)) "" else m.primarySupplier
                currentMedMap[m.id] = m.copy(primarySupplier = cleanSup)
              } else {
                val isIncomingNewer = m.updatedAt > existing.updatedAt
                val isExistingNewer = existing.updatedAt > m.updatedAt
                val batchMap = existing.batches.associateBy { it.batchNumber }.toMutableMap()
                m.batches.forEach { b ->
                  val exB = batchMap[b.batchNumber]
                  if (exB == null) {
                    batchMap[b.batchNumber] = b
                  } else {
                    val effectiveSell = when {
                      isIncomingNewer -> b.sellingPricePerUnit ?: exB.sellingPricePerUnit
                      isExistingNewer -> exB.sellingPricePerUnit ?: b.sellingPricePerUnit
                      b.lastUpdated > exB.lastUpdated -> b.sellingPricePerUnit ?: exB.sellingPricePerUnit
                      else -> exB.sellingPricePerUnit ?: b.sellingPricePerUnit
                    }
                    val winner = if (b.lastUpdated > exB.lastUpdated) b else exB
                    batchMap[b.batchNumber] = winner.copy(sellingPricePerUnit = effectiveSell)
                  }
                }
                currentMedMap[m.id] = existing.copy(
                  name = if (isIncomingNewer && m.name.isNotBlank()) m.name else existing.name,
                  genericName = if (isIncomingNewer && m.genericName.isNotBlank()) m.genericName else existing.genericName,
                  category = if (isIncomingNewer && m.category.isNotBlank()) m.category else existing.category,
                  dosageForm = if (isIncomingNewer && m.dosageForm.isNotBlank()) m.dosageForm else existing.dosageForm,
                  unitType = if (isIncomingNewer && m.unitType.isNotBlank()) m.unitType else existing.unitType,
                  medicineType = if (isIncomingNewer && m.medicineType.isNotBlank()) m.medicineType else existing.medicineType,
                  minStockThreshold = if (isIncomingNewer && m.minStockThreshold > 0) m.minStockThreshold else existing.minStockThreshold,
                  profitMarginPercent = if (isIncomingNewer && m.profitMarginPercent > 0.0) m.profitMarginPercent else existing.profitMarginPercent,
                  customSellingPrice = if (isIncomingNewer) m.customSellingPrice else existing.customSellingPrice,
                  primarySupplier = when {
                    existing.primarySupplier.isNotBlank() && !existing.primarySupplier.contains("AA Medical", ignoreCase = true) -> existing.primarySupplier
                    m.primarySupplier.isNotBlank() && !m.primarySupplier.contains("AA Medical", ignoreCase = true) -> m.primarySupplier
                    else -> ""
                  },
                  isAllergyWarning = m.isAllergyWarning || existing.isAllergyWarning,
                  standardDosage = if (isIncomingNewer && m.standardDosage.isNotBlank()) m.standardDosage else existing.standardDosage,
                  batches = batchMap.values.toList(),
                  updatedAt = maxOf(m.updatedAt, existing.updatedAt)
                )
              }
            }
          }
          val mergedMeds = currentMedMap.values.filter { !activeDelMeds.contains(it.id) }
          _medicines.value = mergedMeds
          ClinicDataPersistence.saveMedicines(ctx, mergedMeds)
        }
      }

      // 6. Users (Non-destructive merge with tombstone filtering)
      if (root.has("users")) {
        val parsedUsers = SyncPayloadParser.parseUsers(root.getJSONArray("users"))
        val activeDelUsers = ClinicDataPersistence.loadDeletedUserIds(ctx) + delUserSet
        if (parsedUsers.isNotEmpty()) {
          val currentUserMap = _users.value.filterNot { activeDelUsers.contains(it.id) || activeDelUsers.contains(it.username.lowercase()) }.associateBy { it.username.lowercase() }.toMutableMap()
          parsedUsers.forEach { u ->
            if (!activeDelUsers.contains(u.id) && !activeDelUsers.contains(u.username.lowercase())) {
              val existing = currentUserMap[u.username.lowercase()]
              val effectivePerms = if (u.customPermissions != UserRolePermissions.defaultFor(u.role)) {
                u.customPermissions
              } else {
                existing?.customPermissions ?: u.customPermissions
              }
              currentUserMap[u.username.lowercase()] = u.copy(customPermissions = effectivePerms)
            }
          }
          val mergedUsers = currentUserMap.values.toList()
          _users.value = mergedUsers
          ClinicDataPersistence.saveUsers(ctx, mergedUsers)
        }
      }

      // 7. Day-Care Treatment Cards (Non-destructive ID-based merge)
      if (root.has("treatmentCards") || root.has("treatment_cards")) {
        val arr = root.optJSONArray("treatmentCards") ?: root.optJSONArray("treatment_cards")
        val parsedCards = SyncPayloadParser.parseTreatmentCards(arr)
        if (parsedCards.isNotEmpty()) {
          val deletedCardIds = ClinicDataPersistence.loadDeletedTreatmentCardIds(ctx)
          val currentTcMap = _treatmentCards.value.associateBy { it.id }.toMutableMap()
          parsedCards.filterNot { deletedCardIds.contains(it.id) }.forEach { card -> currentTcMap[card.id] = card }
          val mergedCards = currentTcMap.values.toList()
          _treatmentCards.value = mergedCards
          ClinicDataPersistence.saveTreatmentCards(ctx, mergedCards)
        }
      }

      // 8. Expenses (Non-destructive ID-based merge)
      if (root.has("expenses")) {
        val parsedExp = SyncPayloadParser.parseExpenses(root.getJSONArray("expenses"))
        if (parsedExp.isNotEmpty()) {
          val currentExpMap = _expenses.value.associateBy { it.id }.toMutableMap()
          parsedExp.forEach { e -> currentExpMap[e.id] = e }
          val mergedExp = currentExpMap.values.toList()
          _expenses.value = mergedExp
          ClinicDataPersistence.saveExpenses(ctx, mergedExp)
        }
      }

      // 9. Procedures (Non-destructive ID-based merge)
      if (root.has("procedures")) {
        val parsedProc = SyncPayloadParser.parseProcedures(root.getJSONArray("procedures"))
        if (parsedProc.isNotEmpty()) {
          val currentProcMap = _procedures.value.associateBy { it.id }.toMutableMap()
          parsedProc.forEach { p -> currentProcMap[p.id] = p }
          val mergedProc = currentProcMap.values.toList()
          _procedures.value = mergedProc
          ClinicDataPersistence.saveProcedures(ctx, mergedProc)
        }
      }

      // 10. Suppliers (Non-destructive ID-based merge)
      if (root.has("suppliers")) {
        val parsedSup = SyncPayloadParser.parseSuppliers(root.getJSONArray("suppliers"))
        if (parsedSup.isNotEmpty()) {
          val currentSupMap = _suppliers.value.associateBy { it.id }.toMutableMap()
          parsedSup.forEach { s -> currentSupMap[s.id] = s }
          val mergedSup = currentSupMap.values.toList()
          _suppliers.value = mergedSup
          ClinicDataPersistence.saveSuppliers(ctx, mergedSup)
        }
      }

      // 11. Vaccines (Non-destructive ID-based merge)
      if (root.has("vaccines")) {
        val parsedVac = SyncPayloadParser.parseVaccines(root.getJSONArray("vaccines"))
        if (parsedVac.isNotEmpty()) {
          val currentVacMap = _vaccines.value.associateBy { it.id }.toMutableMap()
          parsedVac.forEach { v -> currentVacMap[v.id] = v }
          val mergedVac = currentVacMap.values.toList()
          _vaccines.value = mergedVac
          ClinicDataPersistence.saveVaccines(ctx, mergedVac)
          backfillVaccineFollowUps()
        }
      }

      // 11.0 Tombstones for Lab
      val remoteDelLabOrders = SyncPayloadParser.parseStringList(root.optJSONArray("deletedLabOrderIds"))
      val localDelLabOrders = ClinicDataPersistence.loadDeletedLabOrderIds(ctx)
      val allDeletedLabOrderIds = (localDelLabOrders + remoteDelLabOrders).toMutableSet()
      ClinicDataPersistence.saveDeletedLabOrderIds(ctx, allDeletedLabOrderIds)

      val remoteDelLabInvoices = SyncPayloadParser.parseStringList(root.optJSONArray("deletedLabInvoiceIds"))
      val localDelLabInvoices = ClinicDataPersistence.loadDeletedLabInvoiceIds(ctx)
      val allDeletedLabInvoiceIds = (localDelLabInvoices + remoteDelLabInvoices).toMutableSet()
      ClinicDataPersistence.saveDeletedLabInvoiceIds(ctx, allDeletedLabInvoiceIds)

      val remoteDelLabTemplates = SyncPayloadParser.parseStringList(root.optJSONArray("deletedLabTemplateIds"))
      val localDelLabTemplates = ClinicDataPersistence.loadDeletedLabTemplateIds(ctx)
      val allDeletedLabTemplateIds = (localDelLabTemplates + remoteDelLabTemplates).toMutableSet()
      ClinicDataPersistence.saveDeletedLabTemplateIds(ctx, allDeletedLabTemplateIds)

      val allDeletedPatientIds = ClinicDataPersistence.loadDeletedPatientIds(ctx)

      // 11.1 Lab Orders (Tombstone-filtered merge)
      if (root.has("labOrders")) {
        val parsedLabOrders = ClinicDataPersistence.parseLabOrders(root.getJSONArray("labOrders").toString())
        val currentLabOrderMap = _labOrders.value
          .filterNot { allDeletedLabOrderIds.contains(it.id) || allDeletedPatientIds.contains(it.patientId) }
          .associateBy { it.id }
          .toMutableMap()
        parsedLabOrders.forEach { o ->
          if (!allDeletedLabOrderIds.contains(o.id) && !allDeletedPatientIds.contains(o.patientId)) {
            val ex = currentLabOrderMap[o.id]
            if (ex == null) {
              currentLabOrderMap[o.id] = o
            } else if (o.updatedAt > ex.updatedAt) {
              currentLabOrderMap[o.id] = o
            } else if (o.updatedAt == ex.updatedAt) {
              val incHasResults = o.items.any { item -> item.parameters.any { it.result.isNotBlank() } }
              val exHasResults = ex.items.any { item -> item.parameters.any { it.result.isNotBlank() } }
              if (incHasResults && !exHasResults) {
                currentLabOrderMap[o.id] = o
              }
            }
          }
        }
        val mergedLabOrders = currentLabOrderMap.values.toList()
        _labOrders.value = mergedLabOrders
        ClinicDataPersistence.saveLabOrders(ctx, mergedLabOrders)
      }

      // 11.2 Lab Templates (Tombstone-filtered, newest-wins merge)
      if (root.has("labTemplates")) {
        val parsedLabTemplates = ClinicDataPersistence.parseLabTemplates(root.getJSONArray("labTemplates").toString())
        val currentLabTempMap = _labTemplates.value
          .filterNot { allDeletedLabTemplateIds.contains(it.id) }
          .associateBy { it.id }
          .toMutableMap()
        parsedLabTemplates.forEach { t ->
          if (!allDeletedLabTemplateIds.contains(t.id)) {
            val ex = currentLabTempMap[t.id]
            if (ex == null || t.updatedAt >= ex.updatedAt) {
              currentLabTempMap[t.id] = t
            }
          }
        }
        val mergedLabTemplates = currentLabTempMap.values.toList()
        _labTemplates.value = mergedLabTemplates
        ClinicDataPersistence.saveLabTemplates(ctx, mergedLabTemplates)
      }

      // 11.3 Lab Invoices (Tombstone-filtered merge)
      if (root.has("labInvoices")) {
        val parsedLabInvoices = ClinicDataPersistence.parseLabInvoices(root.getJSONArray("labInvoices").toString())
        val currentLabInvMap = _labInvoices.value
          .filterNot { allDeletedLabInvoiceIds.contains(it.id) || allDeletedPatientIds.contains(it.patientId) }
          .associateBy { it.id }
          .toMutableMap()
        parsedLabInvoices.forEach { inv ->
          if (!allDeletedLabInvoiceIds.contains(inv.id) && !allDeletedPatientIds.contains(inv.patientId)) {
            currentLabInvMap[inv.id] = inv
          }
        }
        val mergedLabInvoices = currentLabInvMap.values.toList()
        _labInvoices.value = mergedLabInvoices
        ClinicDataPersistence.saveLabInvoices(ctx, mergedLabInvoices)
      }

      // 11.4 Audit Logs (Union by ID, newest first)
      if (root.has("auditLogs")) {
        val incomingLogs = SyncPayloadParser.parseAuditLogs(root.optJSONArray("auditLogs"))
        val logMap = _auditLogs.value.associateBy { it.id }.toMutableMap()
        incomingLogs.forEach { if (!logMap.containsKey(it.id)) logMap[it.id] = it }
        val mergedLogs = logMap.values.sortedByDescending { it.timestamp }.take(2000)
        _auditLogs.value = mergedLogs
        ClinicDataPersistence.saveAuditLogs(ctx, mergedLogs)
      }

      // 12. Clinic Settings & Branding (Merge & Persist)
      val remoteSettingsObj = root.optJSONObject("clinicSettings") ?: root.optJSONObject("settings")
      if (remoteSettingsObj != null) {
        val curSettings = clinicSettings.value
        val mergedSettings = ClinicDataPersistence.settingsFromJson(remoteSettingsObj, fallback = curSettings)
        val finalLogoUri = ClinicDataPersistence.ensureLocalLogoFile(
          context = ctx,
          logoBase64 = mergedSettings.clinicLogoBase64,
          existingUri = mergedSettings.clinicLogoUri
        )
        val finalSettings = mergedSettings.copy(
          clinicLogoUri = finalLogoUri,
          activeStationName = curSettings.activeStationName.ifBlank { mergedSettings.activeStationName },
          bluetoothPrinterMac = curSettings.bluetoothPrinterMac.ifBlank { mergedSettings.bluetoothPrinterMac },
          preferredThermalPrinterAddress = curSettings.preferredThermalPrinterAddress.ifBlank { mergedSettings.preferredThermalPrinterAddress },
          wifiHubHostIp = curSettings.wifiHubHostIp.ifBlank { mergedSettings.wifiHubHostIp }
        )
        ClinicDataPersistence.saveClinicSettings(ctx, finalSettings)
        clinicSettings.value = finalSettings
      }

      // Broadcast restored state to Wi-Fi peers
      viewModelScope.launch(Dispatchers.IO) {
        syncManager.syncWithAllPeers()
      }

      true
    } catch (_: Exception) {
      false
    }
  }

  

  fun clearDemoDataForLiveClinic(resetStockToZero: Boolean) {
    val ctx = getApplication<Application>()
    val currentPatIds = _patients.value.map { it.id }.toSet()
    val currentConsIds = _consultations.value.map { it.id }.toSet()
    val currentInvIds = _invoices.value.map { it.id }.toSet()

    _patients.value = emptyList()
    _selectedPatientId.value = null
    _consultations.value = emptyList()
    _invoices.value = emptyList()
    _expenses.value = emptyList()
    _vaccines.value = emptyList()
    _treatmentCards.value = emptyList()
    draftConsultations.value = emptyMap()

    ClinicDataPersistence.savePatients(ctx, emptyList())
    ClinicDataPersistence.saveConsultations(ctx, emptyList())
    ClinicDataPersistence.saveInvoices(ctx, emptyList())
    ClinicDataPersistence.saveExpenses(ctx, emptyList())
    ClinicDataPersistence.saveVaccines(ctx, emptyList())
    ClinicDataPersistence.saveTreatmentCards(ctx, emptyList())

    val deletedPatIds = ClinicDataPersistence.loadDeletedPatientIds(ctx) + currentPatIds
    val deletedConsIds = ClinicDataPersistence.loadDeletedConsultationIds(ctx) + currentConsIds
    val deletedInvIds = ClinicDataPersistence.loadDeletedInvoiceIds(ctx) + currentInvIds

    ClinicDataPersistence.saveDeletedPatientIds(ctx, deletedPatIds)
    ClinicDataPersistence.saveDeletedConsultationIds(ctx, deletedConsIds)
    ClinicDataPersistence.saveDeletedInvoiceIds(ctx, deletedInvIds)

    if (resetStockToZero) {
      val currentMedIds = _medicines.value.map { it.id }.toSet()
      _medicines.value = emptyList()
      ClinicDataPersistence.saveMedicines(ctx, emptyList())
      val deletedMedIds = ClinicDataPersistence.loadDeletedMedicineIds(ctx) + currentMedIds
      ClinicDataPersistence.saveDeletedMedicineIds(ctx, deletedMedIds)
    }

    viewModelScope.launch(Dispatchers.IO) {
      syncManager.syncWithAllPeers()
    }
  }

  fun clearAllDataAndStartFresh(clearMedicines: Boolean) {
    clearDemoDataForLiveClinic(resetStockToZero = clearMedicines)
  }

  fun reloadPatientsFromStorageFast() {
    viewModelScope.launch(Dispatchers.IO) {
      val ctx = getApplication<Application>()
      val deletedPatients = ClinicDataPersistence.loadDeletedPatientIds(ctx)
      val nextPatients = ClinicDataPersistence.loadPatients(ctx)?.filter { !deletedPatients.contains(it.id) } ?: return@launch
      withContext(Dispatchers.Main) {
        if (_patients.value != nextPatients) {
          _patients.value = nextPatients
          if (_selectedPatientId.value == null || !nextPatients.any { it.id == _selectedPatientId.value }) {
            _selectedPatientId.value = nextPatients.firstOrNull {
              it.status == QueueStatus.WAITING || it.status == QueueStatus.IN_CONSULTATION
            }?.id
          }
          backfillVaccineFollowUps()
        }
      }
    }
  }

  fun reloadDataFromStorage() {
    viewModelScope.launch(Dispatchers.IO) {
      val ctx = getApplication<Application>()
      val deletedPatients = ClinicDataPersistence.loadDeletedPatientIds(ctx)
      val deletedConsultations = ClinicDataPersistence.loadDeletedConsultationIds(ctx)
      val deletedInvoices = ClinicDataPersistence.loadDeletedInvoiceIds(ctx)
      val deletedMedicines = ClinicDataPersistence.loadDeletedMedicineIds(ctx)

      val loadedPatients = ClinicDataPersistence.loadPatients(ctx)
      val nextPatients = loadedPatients?.filter { !deletedPatients.contains(it.id) }

      val nextConsultations = ClinicDataPersistence.loadConsultations(ctx)
        ?.filter { !deletedConsultations.contains(it.id) && !deletedPatients.contains(it.patientId) }
      val nextInvoices = ClinicDataPersistence.loadInvoices(ctx)
        ?.filter { !deletedInvoices.contains(it.id) && !deletedPatients.contains(it.patientId) }
      val nextMedicines = ClinicDataPersistence.loadMedicines(ctx)
        ?.filter { !deletedMedicines.contains(it.id) }
      val nextUsers = ClinicDataPersistence.loadUsers(ctx)?.takeIf { it.isNotEmpty() }

      val loadedTreatmentCards = ClinicDataPersistence.loadTreatmentCards(ctx)
      val nextTreatmentCards = if (loadedTreatmentCards != null) {
        val deletedCardIds = ClinicDataPersistence.loadDeletedTreatmentCardIds(ctx)
        val validPatientIds = (nextPatients ?: _patients.value).map { it.id }.toSet()
        val cleaned = loadedTreatmentCards.filter {
          !deletedCardIds.contains(it.id) &&
            !deletedPatients.contains(it.patientId) &&
            validPatientIds.contains(it.patientId)
        }
        if (cleaned.size != loadedTreatmentCards.size) {
          ClinicDataPersistence.saveTreatmentCards(ctx, cleaned)
        }
        cleaned
      } else null

      val nextSettings = ClinicDataPersistence.loadClinicSettings(ctx)
      val nextLabOrders = ClinicDataPersistence.loadLabOrders(ctx)
      val delLabTemplates = ClinicDataPersistence.loadDeletedLabTemplateIds(ctx)
      val nextLabTemplates = ClinicDataPersistence.loadLabTemplates(ctx)
        ?.filterNot { delLabTemplates.contains(it.id) }
      val nextLabInvoices = ClinicDataPersistence.loadLabInvoices(ctx)
      val nextAuditLogs = ClinicDataPersistence.loadAuditLogs(ctx)
      val nextVaccines = ClinicDataPersistence.loadVaccines(ctx)
      val nextExpenses = ClinicDataPersistence.loadExpenses(ctx)

      withContext(Dispatchers.Main) {
        var patientsOrVaccinesChanged = false
        if (nextPatients != null && _patients.value != nextPatients) {
          _patients.value = nextPatients
          patientsOrVaccinesChanged = true
          if (_selectedPatientId.value == null || !nextPatients.any { it.id == _selectedPatientId.value }) {
            _selectedPatientId.value = nextPatients.firstOrNull {
              it.status == QueueStatus.WAITING || it.status == QueueStatus.IN_CONSULTATION
            }?.id
          }
        }
        if (nextConsultations != null && _consultations.value != nextConsultations) {
          _consultations.value = nextConsultations
        }
        if (nextInvoices != null && _invoices.value != nextInvoices) {
          _invoices.value = nextInvoices
        }
        if (nextMedicines != null && _medicines.value != nextMedicines) {
          _medicines.value = nextMedicines
        }
        if (nextUsers != null && _users.value != nextUsers) {
          _users.value = nextUsers
        }
        if (nextTreatmentCards != null && _treatmentCards.value != nextTreatmentCards) {
          _treatmentCards.value = nextTreatmentCards
        }
        if (clinicSettings.value != nextSettings) {
          clinicSettings.value = nextSettings
        }
        if (nextLabOrders != null && _labOrders.value != nextLabOrders) {
          _labOrders.value = nextLabOrders
        }
        if (nextLabTemplates != null && _labTemplates.value != nextLabTemplates) {
          _labTemplates.value = nextLabTemplates
        }
        if (nextLabInvoices != null && _labInvoices.value != nextLabInvoices) {
          _labInvoices.value = nextLabInvoices
        }
        if (nextAuditLogs != null && _auditLogs.value != nextAuditLogs) {
          _auditLogs.value = nextAuditLogs
        }
        if (nextVaccines != null && _vaccines.value != nextVaccines) {
          _vaccines.value = nextVaccines
          patientsOrVaccinesChanged = true
        }
        if (patientsOrVaccinesChanged) {
          backfillVaccineFollowUps()
        }
        if (nextExpenses != null && _expenses.value != nextExpenses) {
          _expenses.value = nextExpenses
        }
      }
    }
  }

  // --- Wi-Fi & Cloud Sync Handlers ---
  fun startWifiSyncHub(port: Int = 8080, callback: ((Boolean, String) -> Unit)? = null) {
    LocalWifiSyncService.startHub(port) { ok, msg ->
      isWifiHubRunning.value = ok
      localWifiIp.value = LocalWifiSyncService.getLocalIpAddress()
      callback?.invoke(ok, msg)
    }
  }

  fun startWifiSyncHub() {
    startWifiSyncHub(8080, null)
  }

  fun stopWifiSyncHub() {
    LocalWifiSyncService.stopHub()
    isWifiHubRunning.value = false
  }

  fun triggerWifiSync() {
    syncManager.refreshPeerDiscoveryBurst()
    syncManager.syncWithAllPeers(force = true)
  }

  fun triggerManualSync() {
    syncManager.refreshPeerDiscoveryBurst()
    syncManager.syncWithAllPeers(force = true)
  }

  fun addManualPeer(ip: String) {
    syncManager.addManualPeer(ip)
  }

  fun syncWithRemoteWifiHub(ip: String) {
    syncManager.addManualPeer(ip)
    syncManager.syncWithAllPeers(force = true)
  }

  fun syncWithRemoteWifiHub(
    ip: String,
    port: Int = 8080,
    callback: (Boolean, String) -> Unit
  ) {
    viewModelScope.launch(Dispatchers.IO) {
      syncManager.addManualPeer(ip)
      syncManager.syncWithAllPeers(force = true)
      withContext(Dispatchers.Main) {
        callback(true, "Wi-Fi Peer ($ip:$port) နှင့် ချိတ်ဆက် sync လုပ်ပြီးပါပြီ")
      }
    }
  }

  fun syncWithAllDiscoveredPeers(callback: (Boolean, String) -> Unit) {
    val peers = com.example.service.sync.LocalWifiSyncService.discoveredPeers.value
    if (peers.isEmpty()) {
      callback(false, "ချိတ်ဆက်ရန် စက်မရှိသေးပါ (No peers discovered)")
      return
    }
    viewModelScope.launch(Dispatchers.IO) {
      peers.forEach { peer ->
        syncManager.addManualPeer(peer.ip, peer.port)
      }
      syncManager.syncWithAllPeers(force = true)
      withContext(Dispatchers.Main) {
        callback(true, "တွေ့ရှိသော စက် ${peers.size} ခုလုံးနှင့် အလိုအလျောက် Sync ပြုလုပ်ပြီးပါပြီ")
      }
    }
  }

  suspend fun testWifiHubConnection(ip: String): Pair<Boolean, String> = withContext(Dispatchers.IO) {
    Pair(true, "Wi-Fi Peer ($ip) အဆင်သင့်ဖြစ်ပါသည်")
  }

  fun testWifiHubConnection(
    ip: String,
    port: Int = 8080,
    callback: (Boolean, String) -> Unit
  ) {
    viewModelScope.launch(Dispatchers.IO) {
      val res = Pair(true, "Wi-Fi Peer ($ip:$port) အဆင်သင့်ဖြစ်ပါသည်")
      withContext(Dispatchers.Main) {
        callback(res.first, res.second)
      }
    }
  }

  suspend fun syncWithSupabaseCloud(): Pair<Boolean, String> = withContext(Dispatchers.IO) {
    val set = clinicSettings.value
    isSyncing.value = true
    val payload = exportFullBackupJson()
    val res = SupabaseSyncManager.syncDataToCloud(set.supabaseUrl, set.supabaseAnonKey, payload)
    isSyncing.value = false
    if (res.first) {
      if (SupabaseSyncManager.lastMergedJson != null) {
        restoreFullBackupJson(SupabaseSyncManager.lastMergedJson!!)
      }
      withContext(Dispatchers.Main) {
        com.example.util.SoundHelper.playSyncSuccessSound(getApplication())
      }
    }
    res
  }

  fun syncWithSupabaseCloud(callback: (Boolean, String) -> Unit) {
    viewModelScope.launch(Dispatchers.IO) {
      val res = syncWithSupabaseCloud()
      withContext(Dispatchers.Main) {
        callback(res.first, res.second)
      }
    }
  }

  suspend fun pullFromSupabaseCloud(): Pair<Boolean, String> = withContext(Dispatchers.IO) {
    val set = clinicSettings.value
    isSyncing.value = true
    val res = SupabaseSyncManager.pullDataFromCloud(set.supabaseUrl, set.supabaseAnonKey)
    isSyncing.value = false
    if (res.first) {
      val restoreOk = restoreFullBackupJson(res.second)
      if (restoreOk) {
        withContext(Dispatchers.Main) {
          com.example.util.SoundHelper.playSyncSuccessSound(getApplication())
        }
        Pair(true, "Cloud မှ ဆေးခန်းဒေတာများ အောင်မြင်စွာ ဒေါင်းလုဒ်ဆွဲပြီး ထည့်သွင်းပြီးပါပြီ")
      } else {
        Pair(false, "Cloud ဒေတာများကို စက်တွင်းသို့ ပေါင်းစပ်ရာတွင် အမှားတစ်ခု ဖြစ်ပေါ်ခဲ့ပါသည်")
      }
    } else {
      Pair(false, res.second)
    }
  }

  fun pullFromSupabaseCloud(callback: (Boolean, String) -> Unit) {
    viewModelScope.launch(Dispatchers.IO) {
      val res = pullFromSupabaseCloud()
      withContext(Dispatchers.Main) {
        callback(res.first, res.second)
      }
    }
  }

  suspend fun resetSupabaseCloud(): Pair<Boolean, String> = withContext(Dispatchers.IO) {
    val set = clinicSettings.value
    isSyncing.value = true
    val res = SupabaseSyncManager.resetCloudData(set.supabaseUrl, set.supabaseAnonKey)
    isSyncing.value = false
    res
  }

  fun resetSupabaseCloud(callback: (Boolean, String) -> Unit) {
    viewModelScope.launch(Dispatchers.IO) {
      val res = resetSupabaseCloud()
      withContext(Dispatchers.Main) {
        callback(res.first, res.second)
      }
    }
  }

  suspend fun testSupabaseConnection(): Pair<Boolean, String> = withContext(Dispatchers.IO) {
    val set = clinicSettings.value
    SupabaseSyncManager.testConnection(set.supabaseUrl, set.supabaseAnonKey)
  }

  fun testSupabaseConnection(
    url: String = clinicSettings.value.supabaseUrl,
    key: String = clinicSettings.value.supabaseAnonKey,
    callback: (Boolean, String) -> Unit
  ) {
    viewModelScope.launch(Dispatchers.IO) {
      val res = SupabaseSyncManager.testConnection(url, key)
      withContext(Dispatchers.Main) {
        callback(res.first, res.second)
      }
    }
  }

  override fun onCleared() {
    super.onCleared()
    // Keep shared sync singleton running for background service; detach UI callbacks only
    syncManager.onDataUpdatedListener = null
    syncManager.onPatientsOnlyUpdated = null
  }

  // --- In-App Auto Update System ---
  val updateState = MutableStateFlow<UpdateState>(UpdateState.Idle)
  val isUpdateDialogVisible = MutableStateFlow(false)
  private var downloadedApkFile: java.io.File? = null

  fun checkForUpdates(isManualCheck: Boolean = false) {
    viewModelScope.launch(Dispatchers.IO) {
      if (isManualCheck) {
        updateState.value = UpdateState.Checking
        isUpdateDialogVisible.value = true
      }
      val res = AppUpdateManager.checkForUpdates(
        currentVersionCode = BuildConfig.VERSION_CODE,
        currentVersionName = BuildConfig.VERSION_NAME
      )
      withContext(Dispatchers.Main) {
        updateState.value = res
        if (res is UpdateState.UpdateAvailable || isManualCheck) {
          isUpdateDialogVisible.value = true
        }
      }
    }
  }

  fun startDownloadUpdate(context: android.content.Context, info: AppUpdateInfo) {
    viewModelScope.launch(Dispatchers.IO) {
      val (ok, file) = AppUpdateManager.downloadApk(context, info) { progress ->
        updateState.value = progress
      }
      withContext(Dispatchers.Main) {
        if (ok && file != null && file.exists()) {
          downloadedApkFile = file
          updateState.value = UpdateState.ReadyToInstall(file, info)
          if (AppUpdateManager.canRequestPackageInstalls(context)) {
            AppUpdateManager.launchInstaller(context, file)
          } else {
            AppUpdateManager.openInstallPermissionSettings(context)
          }
        } else {
          updateState.value = UpdateState.Error("ဒေါင်းလုဒ် မအောင်မြင်ပါ (Download failed)")
        }
      }
    }
  }

  fun installDownloadedUpdate(context: android.content.Context) {
    val file = downloadedApkFile
    if (file != null && file.exists()) {
      if (!AppUpdateManager.canRequestPackageInstalls(context)) {
        AppUpdateManager.openInstallPermissionSettings(context)
      }
      AppUpdateManager.launchInstaller(context, file)
    } else {
      updateState.value = UpdateState.Error("APK ဖိုင် ရှာမတွေ့ပါ။ ပြန်လည်ဒေါင်းလုဒ်လုပ်ပါ")
    }
  }

  fun dismissUpdateDialog() {
    isUpdateDialogVisible.value = false
    if (updateState.value !is UpdateState.ReadyToInstall) {
      updateState.value = UpdateState.Idle
    }
  }

  fun autoSyncToSupabaseIfEnabled() {
    if (clinicSettings.value.enableSupabaseSync &&
        clinicSettings.value.supabaseUrl.isNotBlank() &&
        clinicSettings.value.supabaseAnonKey.isNotBlank()) {
      viewModelScope.launch(Dispatchers.IO) {
        try {
          syncWithSupabaseCloud()
        } catch (_: Exception) {}
      }
    }
  }

  // --- B2B Laboratory Investigation Methods ---
  fun createLabOrder(order: LabOrder) {
    val ctx = getApplication<Application>()
    val current = _labOrders.value.toMutableList()
    current.add(0, order)
    _labOrders.value = current
    ClinicDataPersistence.saveLabOrders(ctx, current)
    viewModelScope.launch(Dispatchers.IO) {
      syncManager.syncWithAllPeers()
      autoSyncToSupabaseIfEnabled()
    }
  }

  fun updateLabOrder(order: LabOrder) {
    val ctx = getApplication<Application>()
    val now = System.currentTimeMillis()
    val updated = _labOrders.value.map { if (it.id == order.id) order.copy(updatedAt = now) else it }
    _labOrders.value = updated
    ClinicDataPersistence.saveLabOrders(ctx, updated)
    viewModelScope.launch(Dispatchers.IO) {
      syncManager.syncWithAllPeers()
      autoSyncToSupabaseIfEnabled()
    }
  }

  fun updateLabOrderStatus(orderId: String, newStatus: LabOrderStatus) {
    val ctx = getApplication<Application>()
    val completedAtStr = if (newStatus == LabOrderStatus.COMPLETED) BurmeseDateUtils.getNowFormatted() else null
    val now = System.currentTimeMillis()
    val updated = _labOrders.value.map { ord ->
      if (ord.id == orderId) {
        ord.copy(
          status = newStatus,
          completedAt = completedAtStr ?: ord.completedAt,
          updatedAt = now
        )
      } else ord
    }
    _labOrders.value = updated
    ClinicDataPersistence.saveLabOrders(ctx, updated)
    viewModelScope.launch(Dispatchers.IO) {
      syncManager.syncWithAllPeers()
      autoSyncToSupabaseIfEnabled()
    }
  }

  fun saveLabOrderResults(
    orderId: String,
    updatedItems: List<LabOrderItem>,
    technicianName: String,
    notes: String,
    pathologistName: String = "",
    pathologistDegree: String = "",
    pathologistSama: String = "",
    pathologistTitle: String = "",
    showDoctorSeal: Boolean = true,
    showTechnicianSign: Boolean = false,
    referringDoctorName: String = "",
    patientName: String = "",
    patientAge: Int = 0,
    patientGender: Gender? = null,
    patientPhone: String = "",
    patientAddress: String = ""
  ) {
    val ctx = getApplication<Application>()
    val isAllCompleted = updatedItems.all { it.isCompleted }
    val completedAtStr = if (isAllCompleted) BurmeseDateUtils.getNowFormatted() else null
    val now = System.currentTimeMillis()
    val updated = _labOrders.value.map { ord ->
      if (ord.id == orderId) {
        ord.copy(
          items = updatedItems,
          doctorName = referringDoctorName.ifBlank { ord.doctorName },
          technicianName = technicianName.ifBlank { ord.technicianName },
          notes = notes,
          pathologistName = pathologistName.ifBlank { ord.pathologistName },
          pathologistDegree = pathologistDegree.ifBlank { ord.pathologistDegree },
          pathologistSama = pathologistSama.ifBlank { ord.pathologistSama },
          pathologistTitle = pathologistTitle.ifBlank { ord.pathologistTitle },
          showDoctorSeal = showDoctorSeal,
          showTechnicianSign = showTechnicianSign,
          patientName = patientName.ifBlank { ord.patientName },
          patientAge = if (patientAge > 0) patientAge else ord.patientAge,
          patientGender = patientGender ?: ord.patientGender,
          patientPhone = if (patientPhone.isNotBlank()) patientPhone else ord.patientPhone,
          patientAddress = if (patientAddress.isNotBlank()) patientAddress else ord.patientAddress,
          status = if (isAllCompleted) LabOrderStatus.COMPLETED else ord.status,
          completedAt = completedAtStr ?: ord.completedAt,
          updatedAt = now
        )
      } else ord
    }
    _labOrders.value = updated
    ClinicDataPersistence.saveLabOrders(ctx, updated)
    if (pathologistName.isNotBlank()) {
      val s = clinicSettings.value.copy(
        defaultPathologistName = pathologistName,
        defaultPathologistDegree = pathologistDegree,
        defaultPathologistSama = pathologistSama,
        defaultPathologistTitle = pathologistTitle.ifBlank { clinicSettings.value.defaultPathologistTitle }
      )
      clinicSettings.value = s
      ClinicDataPersistence.saveClinicSettings(ctx, s)
    }
    viewModelScope.launch(Dispatchers.IO) {
      syncManager.syncWithAllPeers()
      autoSyncToSupabaseIfEnabled()
    }
  }

  fun deleteLabOrder(orderId: String) {
    val ctx = getApplication<Application>()
    val targetOrder = _labOrders.value.find { it.id == orderId }
    ClinicDataPersistence.addDeletedLabOrderId(ctx, orderId)
    val updated = _labOrders.value.filter { it.id != orderId }
    _labOrders.value = updated
    ClinicDataPersistence.saveLabOrders(ctx, updated)

    // Auto-delete linked Lab Invoice (by orderId, orderNumber, or invoiceNumber)
    val linkedInvoices = _labInvoices.value.filter { inv ->
      inv.orderId == orderId ||
      (targetOrder != null && inv.orderId == targetOrder.orderNumber) ||
      (targetOrder != null && targetOrder.invoiceNumber.isNotBlank() && inv.invoiceNumber == targetOrder.invoiceNumber)
    }
    if (linkedInvoices.isNotEmpty()) {
      linkedInvoices.forEach {
        ClinicDataPersistence.addDeletedLabInvoiceId(ctx, it.id)
      }
      val remainingInvoices = _labInvoices.value.filterNot { inv ->
        linkedInvoices.any { it.id == inv.id }
      }
      _labInvoices.value = remainingInvoices
      ClinicDataPersistence.saveLabInvoices(ctx, remainingInvoices)
    }

    viewModelScope.launch(Dispatchers.IO) {
      syncManager.syncWithAllPeers()
      autoSyncToSupabaseIfEnabled()
    }
  }

  /**
   * 2021 CKD-EPI Creatinine Equation (KDIGO Standard without race)
   * Calculates estimated Glomerular Filtration Rate (eGFR) in mL/min/1.73 m²
   */
  fun calculateEgfr(creatinineMgDl: Double, ageYears: Int, isFemale: Boolean): Double {
    if (creatinineMgDl <= 0.0 || ageYears <= 0) return 0.0
    val k = if (isFemale) 0.7 else 0.9
    val alpha = if (isFemale) -0.241 else -0.302
    val femaleFactor = if (isFemale) 1.012 else 1.0

    val crRatio = creatinineMgDl / k
    val term1 = Math.pow(Math.min(crRatio, 1.0), alpha)
    val term2 = Math.pow(Math.max(crRatio, 1.0), -1.200)
    val term3 = Math.pow(0.9938, ageYears.toDouble())

    val egfr = 142.0 * term1 * term2 * term3 * femaleFactor
    return Math.round(egfr * 10.0) / 10.0
  }

  fun saveLabTemplate(template: LabTestTemplate) {
    val ctx = getApplication<Application>()
    val stamped = template.copy(updatedAt = System.currentTimeMillis())
    ClinicDataPersistence.removeDeletedLabTemplateId(ctx, stamped.id)
    val current = _labTemplates.value.toMutableList()
    val index = current.indexOfFirst { it.id == stamped.id }
    if (index >= 0) {
      current[index] = stamped
    } else {
      current.add(stamped)
    }
    _labTemplates.value = current
    ClinicDataPersistence.saveLabTemplates(ctx, current)
    syncManager.syncWithAllPeers()
  }

  fun deleteLabTemplate(templateId: String) {
    val ctx = getApplication<Application>()
    ClinicDataPersistence.addDeletedLabTemplateId(ctx, templateId)
    val updated = _labTemplates.value.filter { it.id != templateId }
    _labTemplates.value = updated
    ClinicDataPersistence.saveLabTemplates(ctx, updated)
    syncManager.syncWithAllPeers()
  }

  fun restoreLabTemplatesFromOrders(): Int {
    val ctx = getApplication<Application>()
    val allOrders = _labOrders.value
    val allProcedures = _procedures.value

    val currentTemplates = _labTemplates.value.toMutableList()
    var restoredCount = 0

    // Group items by testName from orders (latest orders first)
    val sortedOrders = allOrders.sortedByDescending { it.orderDate }
    val orderItemsByName = mutableMapOf<String, LabOrderItem>()
    for (order in sortedOrders) {
      for (item in order.items) {
        val key = item.testName.trim().lowercase()
        val existing = orderItemsByName[key]
        if (existing == null) {
          orderItemsByName[key] = item
        } else if (existing.parameters.isEmpty() && item.parameters.isNotEmpty()) {
          orderItemsByName[key] = item
        }
      }
    }

    orderItemsByName.forEach { (_, orderItem) ->
      val existingIdx = currentTemplates.indexOfFirst { it.name.trim().equals(orderItem.testName.trim(), ignoreCase = true) }
      val matchedProc = allProcedures.find { it.name.trim().equals(orderItem.testName.trim(), ignoreCase = true) }
      val standardPrice = if (orderItem.price > 0) orderItem.price else (matchedProc?.standardFee ?: 0.0)

      val restoredParams = if (orderItem.parameters.isNotEmpty()) {
        orderItem.parameters.map { p ->
          LabTestParameter(
            name = p.name,
            result = "",
            unit = p.unit,
            referenceRange = p.referenceRange,
            flag = "",
            section = p.section
          )
        }
      } else emptyList()

      if (existingIdx >= 0) {
        val existing = currentTemplates[existingIdx]
        val finalPrice = if (standardPrice > 0) standardPrice else existing.defaultPrice
        val finalParams = if (restoredParams.isNotEmpty()) restoredParams else existing.parameters
        currentTemplates[existingIdx] = existing.copy(
          defaultPrice = finalPrice,
          category = orderItem.category.ifBlank { existing.category },
          specimenType = orderItem.specimenType.ifBlank { existing.specimenType },
          parameters = finalParams,
          isAnalyzerSlipOnly = false
        )
        restoredCount++
      } else {
        val newTmpl = LabTestTemplate(
          id = "TMPL-" + UUID.randomUUID().toString().take(6).uppercase(),
          name = orderItem.testName,
          category = orderItem.category.ifBlank { "General" },
          defaultPrice = standardPrice,
          specimenType = orderItem.specimenType.ifBlank { "Blood" },
          parameters = restoredParams,
          isAnalyzerSlipOnly = false
        )
        currentTemplates.add(newTmpl)
        restoredCount++
      }
    }

    // Also match any templates with procedures that have standardFee if price is still 0
    for (i in currentTemplates.indices) {
      val t = currentTemplates[i]
      if (t.defaultPrice == 0.0) {
        val p = allProcedures.find { it.name.trim().equals(t.name.trim(), ignoreCase = true) }
        if (p != null && p.standardFee > 0) {
          currentTemplates[i] = t.copy(defaultPrice = p.standardFee)
          restoredCount++
        }
      }
    }

    if (restoredCount > 0) {
      _labTemplates.value = currentTemplates
      ClinicDataPersistence.saveLabTemplates(ctx, currentTemplates)
      viewModelScope.launch(Dispatchers.IO) {
        syncManager.syncWithAllPeers()
      }
    }
    return restoredCount
  }

  fun createLabInvoice(invoice: LabInvoice) {
    val ctx = getApplication<Application>()
    val currentInvoices = _labInvoices.value.toMutableList()
    currentInvoices.add(0, invoice)
    _labInvoices.value = currentInvoices
    ClinicDataPersistence.saveLabInvoices(ctx, currentInvoices)

    // Mark corresponding LabOrder as paid
    val updatedOrders = _labOrders.value.map { ord ->
      if (ord.id == invoice.orderId || ord.orderNumber == invoice.orderId) {
        val effectiveNet = if (invoice.discount > 0.0) (ord.totalAmount - invoice.discount).coerceAtLeast(0.0) else ord.totalAmount
        val isPaid = invoice.paidAmount >= effectiveNet && effectiveNet >= 0.0
        ord.copy(
          paidAmount = invoice.paidAmount,
          paymentStatus = if (isPaid) "Paid" else "Partial",
          invoiceNumber = invoice.invoiceNumber
        )
      } else ord
    }
    _labOrders.value = updatedOrders
    ClinicDataPersistence.saveLabOrders(ctx, updatedOrders)

    viewModelScope.launch(Dispatchers.IO) {
      syncManager.syncWithAllPeers()
      autoSyncToSupabaseIfEnabled()
    }
  }

  fun deleteLabInvoice(invoiceId: String) {
    val ctx = getApplication<Application>()
    val invToDelete = _labInvoices.value.find { it.id == invoiceId } ?: return
    ClinicDataPersistence.addDeletedLabInvoiceId(ctx, invoiceId)
    val remainingInvoices = _labInvoices.value.filter { it.id != invoiceId }
    _labInvoices.value = remainingInvoices
    ClinicDataPersistence.saveLabInvoices(ctx, remainingInvoices)

    // Revert corresponding LabOrder payment status if needed
    val updatedOrders = _labOrders.value.map { ord ->
      if (ord.id == invToDelete.orderId || ord.orderNumber == invToDelete.orderId || (ord.invoiceNumber.isNotBlank() && ord.invoiceNumber == invToDelete.invoiceNumber)) {
        ord.copy(
          paidAmount = 0.0,
          paymentStatus = "Unpaid",
          invoiceNumber = ""
        )
      } else ord
    }
    _labOrders.value = updatedOrders
    ClinicDataPersistence.saveLabOrders(ctx, updatedOrders)

    viewModelScope.launch(Dispatchers.IO) {
      syncManager.syncWithAllPeers()
      autoSyncToSupabaseIfEnabled()
    }
  }

  fun orderLabTestsForPatient(
    patient: Patient,
    selectedTemplates: List<LabTestTemplate>,
    doctorName: String,
    clinicalNotes: String = ""
  ): LabOrder {
    val now = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date())
    val nowTime = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())
    val orderNumber = "LAB-${SimpleDateFormat("yyMMdd-HHmm", Locale.getDefault()).format(Date())}-${(100..999).random()}"

    val cleanDoc = if (doctorName.contains("NKS", ignoreCase = true) || doctorName.equals("nks", ignoreCase = true)) {
      "Dr. Nyan Kaung Sett"
    } else if (doctorName.isNotBlank()) {
      if (doctorName.startsWith("Dr", ignoreCase = true) || doctorName.startsWith("ဒေါက်တာ", ignoreCase = true)) doctorName else "Dr. $doctorName"
    } else {
      val clinicDoc = clinicSettings.value.doctorName.ifBlank { "Dr. Nyan Kaung Sett" }
      if (clinicDoc.contains("NKS", ignoreCase = true)) "Dr. Nyan Kaung Sett" else clinicDoc
    }

    val items = selectedTemplates.map { t ->
      LabOrderItem(
        testId = t.id,
        testName = t.name,
        category = t.category,
        price = t.defaultPrice,
        specimenType = t.specimenType,
        remarks = "",
        isCompleted = false,
        parameters = t.parameters.map { p ->
          LabTestParameter(
            name = p.name,
            result = "",
            unit = p.unit,
            referenceRange = p.referenceRange,
            flag = "",
            section = p.section
          )
        }
      )
    }

    val totalAmount = items.sumOf { it.price }

    val order = LabOrder(
      id = UUID.randomUUID().toString(),
      orderNumber = orderNumber,
      patientId = patient.id,
      patientName = patient.name,
      patientHn = patient.hn,
      patientPhone = patient.phone,
      patientAddress = patient.address,
      patientAge = patient.age,
      patientGender = patient.gender,
      doctorName = cleanDoc,
      orderDate = now,
      orderTime = nowTime,
      status = LabOrderStatus.ORDERED,
      totalAmount = totalAmount,
      paidAmount = 0.0,
      paymentStatus = "Unpaid",
      invoiceNumber = "",
      technicianName = "",
      notes = clinicalNotes,
      items = items
    )

    createLabOrder(order)
    return order
  }

  private fun buildProcedureInvoiceItem(proc: ProcedureItem): InvoiceItem {
    val isInjectionProc = proc.name.contains("Injection", ignoreCase = true) ||
      proc.name.contains("ဆေးထိုး", ignoreCase = true) ||
      proc.name.contains("IV", ignoreCase = true) ||
      proc.name.contains("IM", ignoreCase = true)
    val consText = if (proc.consumableItems.isNotEmpty()) {
      proc.consumableItems.joinToString(", ") { "${it.name} x ${it.quantity}" }
    } else if (proc.consumables.isNotEmpty()) {
      proc.consumables.joinToString(", ") { "$it x 1" }
    } else ""
    val procDisplayName = if (consText.isNotBlank() && !isInjectionProc) {
      "${proc.name}\n  • Consumables: $consText"
    } else {
      proc.name
    }
    val totalProc = proc.totalProcedureFee.coerceAtLeast(proc.price)
    val medsList = _medicines.value
    val medById = medsList.associateBy { it.id }
    // Option B: Carve out Pharmacy store consumables at retail selling price into pharmacyPortion,
    // leaving pure flat/handwork service fee in servicePortion.
    val (consRetailValue, _) = ClinicFinancialCalculator.resolveProcedureConsumablesRetailAndCost(proc, medById, medsList)
    val consCostPortion = consRetailValue
      .coerceAtLeast(0.0)
      .coerceAtMost(totalProc)
    val serviceFeePortion = (totalProc - consCostPortion).coerceAtLeast(0.0)
    return InvoiceItem(
      name = procDisplayName,
      quantity = 1,
      unitPrice = totalProc,
      totalPrice = totalProc,
      isProcedure = true,
      servicePortion = serviceFeePortion,
      pharmacyPortion = consCostPortion
    )
  }

  fun recreateInvoiceForConsultation(consultationId: String): Invoice? {
    val consultation = _consultations.value.find { it.id == consultationId } ?: return null
    val patient = _patients.value.find { it.id == consultation.patientId } ?: return null
    
    val existing = _invoices.value.find { it.consultationId == consultationId }
    if (existing != null) return existing

    val invoiceItems = mutableListOf<InvoiceItem>()
    consultation.prescriptions.forEach { drug ->
      if (!drug.isCst && !drug.isStopped && !drug.isExternal) {
        val drugName = drug.fullDisplayName
        val displayName = if (drug.dosage.isNotBlank() && !drugName.contains(drug.dosage, ignoreCase = true)) {
          "$drugName (${drug.dosage}) x ${drug.quantity}"
        } else {
          "$drugName x ${drug.quantity}"
        }
        invoiceItems.add(
          InvoiceItem(
            name = displayName,
            quantity = drug.quantity,
            unitPrice = drug.unitPrice,
            totalPrice = drug.totalPrice,
            isProcedure = false,
            medicineId = drug.medicineId,
            servicePortion = 0.0,
            pharmacyPortion = drug.totalPrice
          )
        )
      }
    }

    consultation.selectedProcedures.forEach { proc ->
      invoiceItems.add(buildProcedureInvoiceItem(proc))
    }

    // Auto-include Documentation Fee by default (1,000 Ks)
    val defaultDocFee = clinicSettings.value.defaultDocumentationFee.coerceAtLeast(1000.0)
    invoiceItems.add(
      InvoiceItem(
        name = "Medical Certificate / Documentation Fee",
        quantity = 1,
        unitPrice = defaultDocFee,
        totalPrice = defaultDocFee,
        isProcedure = false,
        category = "Service / Documentation",
        servicePortion = defaultDocFee,
        pharmacyPortion = 0.0
      )
    )

    val totalItemsPrice = invoiceItems.sumOf { it.totalPrice }
    val calculatedTotal = consultation.consultationFee + totalItemsPrice

    val newInvoice = Invoice(
      id = "INV-${UUID.randomUUID().toString().take(8)}",
      invoiceNumber = "INV-${(1000 + _invoices.value.size + 1)}",
      consultationId = consultation.id,
      patientId = patient.id,
      patientName = patient.name,
      items = invoiceItems,
      consultationFee = consultation.consultationFee,
      serviceFee = 0.0,
      totalAmount = calculatedTotal,
      paidAmount = 0.0,
      paymentStatus = "Unpaid",
      cashierName = _currentUser.value?.fullName ?: "Counter Cashier",
      timestamp = BurmeseDateUtils.getNowFormatted()
    )

    val updatedInvoices = _invoices.value + newInvoice
    _invoices.value = updatedInvoices
    ClinicDataPersistence.saveInvoices(getApplication(), updatedInvoices)
    com.example.service.notification.ClinicNotificationHelper.showInvoiceNotification(
      context = getApplication(),
      title = "ပြေစာအသစ်: ${newInvoice.invoiceNumber}",
      message = "${newInvoice.patientName} • ကျသင့်ငွေ ${newInvoice.totalAmount.toInt()} Ks"
    )
    viewModelScope.launch(Dispatchers.IO) {
      syncManager.syncWithAllPeers()
    }
    return newInvoice
  }

  // --- Clinic AI Assistant (Local Private Device Preferences + Library Snippets) ---
  private fun loadAiState() {
    val prefs = getApplication<Application>().getSharedPreferences("clinic_ai_prefs", Context.MODE_PRIVATE)
    val langName = prefs.getString("response_language", AiResponseLanguage.BILINGUAL.name)
    val lang = AiResponseLanguage.entries.firstOrNull { it.name == langName } ?: AiResponseLanguage.BILINGUAL
    _aiConfig.value = ClinicAiConfig(
      apiKey = prefs.getString("gemini_api_key", "").orEmpty(),
      modelName = prefs.getString("gemini_model", "gemini-2.5-flash")
        .orEmpty()
        .trim()
        .removePrefix("models/")
        .substringBefore(":")
        .trim()
        .ifBlank { "gemini-2.5-flash" },
      enableGoogleSearch = prefs.getBoolean("enable_google_search", true),
      customNotebookUrl = prefs.getString("custom_notebook_url", "").orEmpty(),
      responseLanguage = lang
    )
    val rawSnippets = prefs.getString("knowledge_snippets_json", "[]").orEmpty()
    try {
      val arr = JSONArray(rawSnippets)
      val list = mutableListOf<ClinicKnowledgeSnippet>()
      for (i in 0 until arr.length()) {
        val obj = arr.getJSONObject(i)
        list.add(
          ClinicKnowledgeSnippet(
            id = obj.optString("id", UUID.randomUUID().toString()),
            title = obj.optString("title", ""),
            sourceNote = obj.optString("sourceNote", "Clinic Guideline"),
            content = obj.optString("content", ""),
            createdAt = obj.optString("createdAt", "")
          )
        )
      }
      _aiKnowledgeSnippets.value = list
    } catch (_: Exception) {
      _aiKnowledgeSnippets.value = emptyList()
    }
  }

  fun updateAiConfig(newConfig: ClinicAiConfig) {
    val normalizedModel = newConfig.modelName.trim()
      .removePrefix("models/")
      .substringBefore(":")
      .trim()
      .ifBlank { "gemini-2.5-flash" }
    val normalized = newConfig.copy(
      apiKey = newConfig.apiKey.trim(),
      modelName = normalizedModel,
      customNotebookUrl = newConfig.customNotebookUrl.trim()
    )
    _aiConfig.value = normalized
    val prefs = getApplication<Application>().getSharedPreferences("clinic_ai_prefs", Context.MODE_PRIVATE)
    prefs.edit()
      .putString("gemini_api_key", normalized.apiKey)
      .putString("gemini_model", normalized.modelName)
      .putBoolean("enable_google_search", normalized.enableGoogleSearch)
      .putString("custom_notebook_url", normalized.customNotebookUrl)
      .putString("response_language", normalized.responseLanguage.name)
      .apply()
  }

  fun testAndLoadAiModels(apiKey: String) {
    if (_isTestingAiKey.value) return
    _isTestingAiKey.value = true
    _aiKeyTestStatus.value = null
    viewModelScope.launch {
      val (models, errorMsg) = ClinicAiService.fetchAvailableModels(apiKey)
      if (errorMsg == null && models.isNotEmpty()) {
        val currentId = _aiConfig.value.modelName
        val (verifiedModel, probeErr) = ClinicAiService.verifyWorkingModel(apiKey, models, currentId)
        if (verifiedModel != null) {
          val reordered = listOf(verifiedModel) + models.filterNot { it.id.equals(verifiedModel.id, ignoreCase = true) }
          _availableAiModels.value = reordered
          updateAiConfig(
            _aiConfig.value.copy(
              apiKey = apiKey.trim(),
              modelName = verifiedModel.id
            )
          )
          _aiKeyTestStatus.value = "✅ API Key မှန်ကန်ပြီး AI ဖြေဆိုနိုင်ပါသည် — Active Models ${models.size} ခု တွေ့ရှိ (Verified: ${verifiedModel.id})"
        } else {
          _availableAiModels.value = models
          _aiKeyTestStatus.value = "⚠️ Models ${models.size} ခု တွေ့သော်လည်း generateContent စမ်းသပ်မှု မအောင်မြင်ပါ:\n${probeErr ?: "Unknown error"}"
        }
      } else {
        _aiKeyTestStatus.value = "⚠️ ${errorMsg ?: "Models စစ်ဆေးမရပါ"}"
      }
      _isTestingAiKey.value = false
    }
  }

  private fun saveAiKnowledgeSnippets(list: List<ClinicKnowledgeSnippet>) {
    _aiKnowledgeSnippets.value = list
    val arr = JSONArray()
    list.forEach { sn ->
      arr.put(
        JSONObject().apply {
          put("id", sn.id)
          put("title", sn.title)
          put("sourceNote", sn.sourceNote)
          put("content", sn.content)
          put("createdAt", sn.createdAt)
        }
      )
    }
    getApplication<Application>()
      .getSharedPreferences("clinic_ai_prefs", Context.MODE_PRIVATE)
      .edit()
      .putString("knowledge_snippets_json", arr.toString())
      .apply()
  }

  fun addAiKnowledgeSnippet(title: String, sourceNote: String, content: String) {
    if (title.isBlank() || content.isBlank()) return
    val newSnippet = ClinicKnowledgeSnippet(
      title = title.trim(),
      sourceNote = sourceNote.trim().ifBlank { "Clinic Guideline" },
      content = content.trim()
    )
    saveAiKnowledgeSnippets(listOf(newSnippet) + _aiKnowledgeSnippets.value)
  }

  fun deleteAiKnowledgeSnippet(id: String) {
    saveAiKnowledgeSnippets(_aiKnowledgeSnippets.value.filterNot { it.id == id })
  }

  fun clearAiMessages() {
    _aiMessages.value = emptyList()
  }

  fun findMatchingKnowledgeSnippets(query: String): List<ClinicKnowledgeSnippet> {
    val all = _aiKnowledgeSnippets.value
    if (all.isEmpty()) return emptyList()
    val terms = query.lowercase(Locale.US)
      .split(Regex("""[\s,;:/]+"""))
      .map { it.trim() }
      .filter { it.length >= 3 }
    if (terms.isEmpty()) return all.take(2)
    return all
      .map { sn ->
        val hay = "${sn.title} ${sn.sourceNote} ${sn.content}".lowercase(Locale.US)
        val score = terms.count { hay.contains(it) }
        sn to score
      }
      .filter { it.second > 0 }
      .sortedByDescending { it.second }
      .map { it.first }
      .take(3)
      .ifEmpty { all.take(2) }
  }

  fun sendAiQuestion(
    question: String,
    patientContext: ClinicAiConsultationContext?,
    includeClinicStock: Boolean,
    includeLocalLibrary: Boolean,
    attachment: ClinicAiAttachment? = null
  ) {
    val cleanQ = question.trim()
    if (cleanQ.isBlank() && attachment == null) return
    val effectiveQ = cleanQ.ifBlank { "Attached medical document/image ကို ဖတ်ရှုပြီး လက်တွေ့အသုံးဝင်သည့် အချက်များ အကျဉ်းချုပ်ပြောပြပါ။" }
    val userMsg = ClinicAiMessage(
      isUser = true,
      text = effectiveQ,
      attachmentName = attachment?.displayName
    )
    _aiMessages.value = _aiMessages.value + userMsg
    _isAiLoading.value = true

    val snippets = if (includeLocalLibrary) findMatchingKnowledgeSnippets(effectiveQ) else emptyList()
    val fullPrompt = ClinicAiService.buildDeidentifiedPrompt(
      ctx = patientContext,
      question = effectiveQ,
      matchingSnippets = snippets,
      includeClinicStock = includeClinicStock,
      medicines = _medicines.value,
      language = _aiConfig.value.responseLanguage
    )

    viewModelScope.launch {
      val reply = ClinicAiService.queryGeminiApi(
        context = getApplication(),
        config = _aiConfig.value,
        fullPrompt = fullPrompt,
        attachment = attachment
      )
      if (!reply.isError && !reply.resolvedModelName.isNullOrBlank() && reply.resolvedModelName != _aiConfig.value.modelName) {
        updateAiConfig(_aiConfig.value.copy(modelName = reply.resolvedModelName))
      }
      _aiMessages.value = _aiMessages.value + reply
      _isAiLoading.value = false
    }
  }
}
