package com.example.sync

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.os.Build
import android.os.PowerManager
import android.util.Log
import com.example.data.ClinicDataPersistence
import com.example.model.*
import com.example.ui.screens.treatment.TreatmentCard
import com.example.ui.screens.treatment.TreatmentSession
import com.example.ui.screens.treatment.TreatmentStatus
import com.example.util.BurmeseDateUtils
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

class LocalWifiSyncManager(
  private val context: Context,
  private val onDataUpdated: () -> Unit = {}
) {
  private var scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
  private val powerManager = context.applicationContext.getSystemService(Context.POWER_SERVICE) as? PowerManager

  val deviceId: String = "DEV-${Build.MODEL.replace(" ", "_")}-${UUID.randomUUID().toString().take(4)}"
  val deviceName: String = "Device (${Build.MODEL.ifEmpty { "Clinic Tablet" }})"
  var userRole: String = "DOCTOR"

  private val _localIp = MutableStateFlow("127.0.0.1")
  val localIp: StateFlow<String> = _localIp.asStateFlow()

  private val _discoveredPeers = MutableStateFlow<List<PeerDevice>>(emptyList())
  val discoveredPeers: StateFlow<List<PeerDevice>> = _discoveredPeers.asStateFlow()

  private val _syncStatus = MutableStateFlow(SyncStatus.IDLE)
  val syncStatus: StateFlow<SyncStatus> = _syncStatus.asStateFlow()

  private val _isAutoSyncEnabled = MutableStateFlow(true)
  val isAutoSyncEnabled: StateFlow<Boolean> = _isAutoSyncEnabled.asStateFlow()

  private val _lastSyncTimestamp = MutableStateFlow("Never")
  val lastSyncTimestamp: StateFlow<String> = _lastSyncTimestamp.asStateFlow()

  private val _syncLogs = MutableStateFlow<List<SyncAuditEntry>>(emptyList())
  val syncLogs: StateFlow<List<SyncAuditEntry>> = _syncLogs.asStateFlow()

  private val activeSyncingPeers = java.util.Collections.synchronizedSet(mutableSetOf<String>())
  private val activeFastQueuePeers = java.util.Collections.synchronizedSet(mutableSetOf<String>())

  // Revision tracking per peer IP so idle intervals skip redundant JSON/Base64 serialization & transfers
  private val lastPushedRevByIp = ConcurrentHashMap<String, Long>()
  private val lastPulledRevByIp = ConcurrentHashMap<String, Long>()
  private val lastDeviceIdByIp = ConcurrentHashMap<String, String>()

  private val payloadCacheLock = Any()
  @Volatile private var cachedPayloadRevision: Long = -1L
  @Volatile private var cachedPayloadJson: String? = null
  @Volatile private var isStarted: Boolean = false
  private var nsdDiscoveryTimeoutJob: Job? = null

  /** Attachable listener for UI ViewModel reloads when data merges in background or foreground. */
  @Volatile
  var onDataUpdatedListener: (() -> Unit)? = onDataUpdated

  /** Optional lightweight callback when only queue/patient records changed via fast sync. */
  @Volatile
  var onPatientsOnlyUpdated: (() -> Unit)? = null

  private var nsdManager: NsdManager? = null
  private var nsdRegistrationListener: NsdManager.RegistrationListener? = null
  private var nsdDiscoveryListener: NsdManager.DiscoveryListener? = null

  private val wifiHelper = WifiNetworkHelper(context) { peer ->
    registerDiscoveredPeer(peer)
  }.also { helper ->
    helper.hasActivePeersProvider = { _discoveredPeers.value.isNotEmpty() }
  }

  private val httpServer = LocalSyncHttpServer(
    port = WifiNetworkHelper.HTTP_SYNC_PORT,
    getDeviceStatusJson = { getLocalDeviceStatusJson() },
    getDataPayloadJson = { getCachedOrBuildLocalPayloadJson(ClinicDataPersistence.getDataRevision(context)) },
    onDataReceived = { json -> processIncomingSyncPayload(json) }
  )

  companion object {
    private const val TAG = "LocalWifiSyncManager"
    private const val SERVICE_TYPE = "_shwekhit_sync._tcp."
    private const val AUTO_SYNC_ACTIVE_MS = 15_000L
    private const val AUTO_SYNC_IDLE_MS = 60_000L

    @Volatile
    private var sharedInstance: LocalWifiSyncManager? = null

    /** Process-wide shared instance so UI ViewModel and background Service never run duplicate loops/locks. */
    fun getInstance(context: Context): LocalWifiSyncManager {
      return sharedInstance ?: synchronized(this) {
        sharedInstance ?: LocalWifiSyncManager(context.applicationContext).also { sharedInstance = it }
      }
    }
  }

  @Synchronized
  fun start() {
    if (isStarted) return
    isStarted = true
    if (!scope.isActive) {
      scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    }

    _localIp.value = wifiHelper.getLocalIpAddress()
    val savedIps = com.example.data.ClinicDataPersistence.loadKnownPeerIps(context)
    if (savedIps.isNotEmpty()) {
      val restoredPeers = savedIps.filter { it.isNotBlank() && it != _localIp.value }.map { ip ->
        PeerDevice(
          id = "SAVED-$ip",
          name = "Clinic Peer ($ip)",
          ipAddress = ip,
          port = WifiNetworkHelper.HTTP_SYNC_PORT,
          role = "PEER"
        )
      }
      _discoveredPeers.value = restoredPeers
    }
    httpServer.start()
    wifiHelper.startDiscovery(deviceId, deviceName, userRole)
    startNsd()
    startAutoSyncLoop()
    if (_discoveredPeers.value.isNotEmpty()) {
      scope.launch {
        delay(1200)
        syncWithAllPeers(force = false)
      }
    }
  }

  @Synchronized
  fun stop() {
    isStarted = false
    nsdDiscoveryTimeoutJob?.cancel()
    nsdDiscoveryTimeoutJob = null
    stopNsd()
    wifiHelper.stopDiscovery()
    httpServer.stop()
    synchronized(payloadCacheLock) {
      cachedPayloadJson = null
      cachedPayloadRevision = -1L
    }
    scope.cancel()
  }

  fun refreshPeerDiscoveryBurst() {
    wifiHelper.triggerDiscoveryBurst()
    startNsdDiscoveryBurst()
  }

  fun setAutoSyncEnabled(enabled: Boolean) {
    _isAutoSyncEnabled.value = enabled
  }

  fun addManualPeer(ip: String, port: Int = WifiNetworkHelper.HTTP_SYNC_PORT) {
    val cleanIp = ip.trim()
    if (cleanIp.isEmpty() || cleanIp == _localIp.value) return
    val peer = PeerDevice(
      id = "MANUAL-$cleanIp",
      name = "Clinic Peer ($cleanIp)",
      ipAddress = cleanIp,
      port = port,
      role = "PEER"
    )
    registerDiscoveredPeer(peer)
    scope.launch {
      syncWithPeer(peer, force = true)
    }
  }

  private fun registerDiscoveredPeer(peer: PeerDevice) {
    if (peer.ipAddress == _localIp.value) return
    val current = _discoveredPeers.value.toMutableList()
    val idx = current.indexOfFirst { it.ipAddress == peer.ipAddress || it.id == peer.id }
    if (idx >= 0) {
      current[idx] = peer.copy(lastSeenMillis = System.currentTimeMillis(), isConnected = true)
    } else {
      current.add(peer)
      addLog("Peer Discovered", "Found device '${peer.name}' at ${peer.ipAddress}", "ONLINE")
    }
    _discoveredPeers.value = current
    val validIps = current.map { it.ipAddress }.filter { it.isNotBlank() && it != _localIp.value }.toSet()
    com.example.data.ClinicDataPersistence.saveKnownPeerIps(context, validIps)
  }

  private fun startNsd() {
    try {
      nsdManager = context.getSystemService(Context.NSD_SERVICE) as? NsdManager
      registerNsdService()
      startNsdDiscoveryBurst()
    } catch (e: Exception) {
      Log.e(TAG, "NSD initialization failed: ${e.message}")
    }
  }

  private fun startNsdDiscoveryBurst(durationMs: Long = 20_000L) {
    if (nsdManager == null) return
    nsdDiscoveryTimeoutJob?.cancel()
    stopNsdDiscoveryOnly()
    discoverNsdServices()
    nsdDiscoveryTimeoutJob = scope.launch {
      delay(durationMs)
      stopNsdDiscoveryOnly()
    }
  }

  private fun stopNsdDiscoveryOnly() {
    try {
      nsdDiscoveryListener?.let { nsdManager?.stopServiceDiscovery(it) }
    } catch (_: Exception) {}
    nsdDiscoveryListener = null
  }

  private fun registerNsdService() {
    try {
      val serviceInfo = NsdServiceInfo().apply {
        serviceName = "ShweKhit_${deviceId.takeLast(4)}"
        serviceType = SERVICE_TYPE
        port = WifiNetworkHelper.HTTP_SYNC_PORT
      }
      nsdRegistrationListener = object : NsdManager.RegistrationListener {
        override fun onServiceRegistered(info: NsdServiceInfo?) {
          Log.i(TAG, "NSD Service registered: ${info?.serviceName}")
        }
        override fun onRegistrationFailed(info: NsdServiceInfo?, err: Int) {}
        override fun onServiceUnregistered(info: NsdServiceInfo?) {}
        override fun onUnregistrationFailed(info: NsdServiceInfo?, err: Int) {}
      }
      nsdManager?.registerService(serviceInfo, NsdManager.PROTOCOL_DNS_SD, nsdRegistrationListener)
    } catch (e: Exception) {
      Log.e(TAG, "NSD register error: ${e.message}")
    }
  }

  private fun discoverNsdServices() {
    try {
      nsdDiscoveryListener = object : NsdManager.DiscoveryListener {
        override fun onDiscoveryStarted(regType: String) {}
        override fun onServiceFound(serviceInfo: NsdServiceInfo) {
          if (serviceInfo.serviceType == SERVICE_TYPE && !serviceInfo.serviceName.contains(deviceId.takeLast(4))) {
            try {
              nsdManager?.resolveService(serviceInfo, object : NsdManager.ResolveListener {
                override fun onResolveFailed(info: NsdServiceInfo, err: Int) {}
                override fun onServiceResolved(info: NsdServiceInfo) {
                  val host = info.host?.hostAddress ?: return
                  val peer = PeerDevice(
                    id = info.serviceName,
                    name = info.serviceName,
                    ipAddress = host,
                    port = info.port,
                    role = "PEER"
                  )
                  scope.launch(Dispatchers.Main) {
                    registerDiscoveredPeer(peer)
                  }
                }
              })
            } catch (_: Exception) {}
          }
        }
        override fun onServiceLost(service: NsdServiceInfo) {}
        override fun onDiscoveryStopped(serviceType: String) {}
        override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) {}
        override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) {}
      }
      nsdManager?.discoverServices(SERVICE_TYPE, NsdManager.PROTOCOL_DNS_SD, nsdDiscoveryListener)
    } catch (e: Exception) {
      Log.e(TAG, "NSD discover error: ${e.message}")
    }
  }

  private fun stopNsd() {
    try {
      nsdRegistrationListener?.let { nsdManager?.unregisterService(it) }
    } catch (_: Exception) {}
    nsdRegistrationListener = null
    stopNsdDiscoveryOnly()
  }

  private fun startAutoSyncLoop() {
    scope.launch {
      while (isActive) {
        val isScreenOn = powerManager?.isInteractive != false
        delay(if (isScreenOn) AUTO_SYNC_ACTIVE_MS else AUTO_SYNC_IDLE_MS)
        _localIp.value = wifiHelper.getLocalIpAddress()

        // Drop stale cached JSON between idle cycles so multi-MB strings are not pinned in RAM
        val currentRev = ClinicDataPersistence.getDataRevision(context)
        synchronized(payloadCacheLock) {
          if (cachedPayloadRevision != currentRev || !isScreenOn) {
            cachedPayloadJson = null
            cachedPayloadRevision = -1L
          }
        }

        if (_isAutoSyncEnabled.value && _discoveredPeers.value.isNotEmpty()) {
          syncWithAllPeers(force = false)
        }
      }
    }
  }

  /**
   * Immediately pushes lightweight patient queue & tombstones JSON to all peers without waiting
   * behind full payload serialization or heavy Base64 attachment transfers.
   */
  fun syncQueueFastNow() {
    scope.launch(Dispatchers.IO) {
      val peers = _discoveredPeers.value.toList()
      if (peers.isEmpty()) return@launch
      val deletedPatients = ClinicDataPersistence.loadDeletedPatientIds(context).toList()
      val patients = (ClinicDataPersistence.loadPatients(context) ?: emptyList())
        .filter { !deletedPatients.contains(it.id) }
      val fastPayload = SyncDataPayload(
        deviceId = deviceId,
        deviceName = deviceName,
        timestamp = System.currentTimeMillis(),
        patients = patients,
        consultations = emptyList(),
        invoices = emptyList(),
        medicines = emptyList(),
        deletedPatientIds = deletedPatients
      ).toPatientsQueueJsonString()

      peers.forEach { peer ->
        launch(Dispatchers.IO) {
          if (!activeFastQueuePeers.add(peer.ipAddress)) return@launch
          try {
            httpPost("${peer.baseUrl}/sync/push", fastPayload)
          } catch (_: Exception) {
          } finally {
            activeFastQueuePeers.remove(peer.ipAddress)
          }
        }
      }
    }
  }

  fun syncWithAllPeers(force: Boolean = false) {
    scope.launch(Dispatchers.IO) {
      val peers = _discoveredPeers.value.toList()
      peers.forEach { peer ->
        launch(Dispatchers.IO) {
          syncWithPeer(peer, force = force)
        }
      }
    }
  }

  private fun getCachedOrBuildLocalPayloadJson(localRev: Long): String {
    synchronized(payloadCacheLock) {
      if (cachedPayloadRevision == localRev && cachedPayloadJson != null) {
        return cachedPayloadJson!!
      }
    }
    val built = getLocalDataPayloadJson()
    synchronized(payloadCacheLock) {
      cachedPayloadRevision = localRev
      cachedPayloadJson = built
    }
    return built
  }

  suspend fun syncWithPeer(peer: PeerDevice, force: Boolean = false) {
    if (!activeSyncingPeers.add(peer.ipAddress)) return

    try {
      // 1. Lightweight /status check first (~180 bytes) before serializing heavy JSON + Base64
      val statusRaw = httpGet("${peer.baseUrl}/status", connectTimeoutMs = 1200, readTimeoutMs = 2000)
      if (!force && statusRaw == null) {
        // Peer is offline or unreachable; skip expensive JSON/Base64 encoding completely
        return
      }

      var remoteRev = -1L
      if (!statusRaw.isNullOrBlank()) {
        try {
          val statusObj = JSONObject(statusRaw)
          val remoteDeviceId = statusObj.optString("deviceId", "")
          remoteRev = statusObj.optLong("dataRevision", -1L)
          if (remoteDeviceId.isNotBlank()) {
            val prevId = lastDeviceIdByIp[peer.ipAddress]
            if (prevId != null && prevId != remoteDeviceId) {
              // Peer restarted with a different deviceId on same IP -> invalidate revision cache
              lastPushedRevByIp.remove(peer.ipAddress)
              lastPulledRevByIp.remove(peer.ipAddress)
            }
            lastDeviceIdByIp[peer.ipAddress] = remoteDeviceId
          }
        } catch (_: Exception) {}
      }

      val localRev = ClinicDataPersistence.getDataRevision(context)
      val needPush = force || lastPushedRevByIp[peer.ipAddress] != localRev
      val needPull = force || remoteRev <= 0L || lastPulledRevByIp[peer.ipAddress] != remoteRev

      if (!needPush && !needPull) {
        // Already up-to-date on both sides
        return
      }

      _syncStatus.value = SyncStatus.SYNCING

      // 2. Push our updated local data only when local revision changed (or forced)
      var didPush = false
      if (needPush) {
        val pushUrl = "${peer.baseUrl}/sync/push"
        val myPayload = getCachedOrBuildLocalPayloadJson(localRev)
        didPush = httpPost(pushUrl, myPayload)
        if (didPush) {
          lastPushedRevByIp[peer.ipAddress] = localRev
        }
      }

      // 3. Pull data from peer only when remote revision changed (or forced / legacy peer)
      var mergeSuccess = false
      var mergeMsg = if (didPush) "Pushed updates" else "No changes"
      if (needPull) {
        val pullUrl = "${peer.baseUrl}/sync/pull"
        val remoteJson = httpGet(pullUrl)
        if (!remoteJson.isNullOrEmpty()) {
          val (ok, msg) = processIncomingSyncPayload(remoteJson)
          mergeSuccess = ok
          mergeMsg = msg
          if (ok && remoteRev > 0L) {
            lastPulledRevByIp[peer.ipAddress] = remoteRev
          }
        }
      }

      _syncStatus.value = SyncStatus.SUCCESS
      _lastSyncTimestamp.value = BurmeseDateUtils.getNowFormatted()
      addLog(
        action = "Peer Sync Completed",
        details = "Synced with ${peer.name} (${peer.ipAddress}). $mergeMsg",
        status = if (mergeSuccess || didPush) "SYNCED" else "OK"
      )
    } catch (e: Exception) {
      Log.e(TAG, "Sync error with peer ${peer.ipAddress}: ${e.message}")
      _syncStatus.value = SyncStatus.ERROR
      addLog("Sync Error", "Failed to connect to ${peer.ipAddress}: ${e.message}", "FAILED")
    } finally {
      activeSyncingPeers.remove(peer.ipAddress)
      if (activeSyncingPeers.isEmpty()) {
        _syncStatus.value = SyncStatus.IDLE
      }
    }
  }

  internal fun httpGet(urlStr: String, connectTimeoutMs: Int = 1500, readTimeoutMs: Int = 3000): String? {
    return try {
      val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
        connectTimeout = connectTimeoutMs
        readTimeout = readTimeoutMs
        requestMethod = "GET"
      }
      if (conn.responseCode == 200) {
        val reader = BufferedReader(InputStreamReader(conn.inputStream))
        val sb = StringBuilder()
        var line: String?
        while (reader.readLine().also { line = it } != null) {
          sb.append(line)
        }
        reader.close()
        conn.disconnect()
        sb.toString()
      } else {
        conn.disconnect()
        null
      }
    } catch (e: Exception) {
      null
    }
  }

  private fun httpPost(urlStr: String, bodyJson: String): Boolean {
    return try {
      val bodyBytes = bodyJson.toByteArray(Charsets.UTF_8)
      val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
        connectTimeout = 1500
        readTimeout = 3000
        requestMethod = "POST"
        doOutput = true
        setFixedLengthStreamingMode(bodyBytes.size)
        setRequestProperty("Content-Type", "application/json; charset=utf-8")
      }
      conn.outputStream.use { out ->
        out.write(bodyBytes)
        out.flush()
      }
      val code = conn.responseCode
      try {
        (if (code in 200..299) conn.inputStream else conn.errorStream)?.close()
      } catch (_: Exception) {}
      conn.disconnect()
      code == 200
    } catch (e: Exception) {
      false
    }
  }

  private fun getLocalDeviceStatusJson(): String {
    return JSONObject().apply {
      put("deviceId", deviceId)
      put("deviceName", deviceName)
      put("role", userRole)
      put("ip", _localIp.value)
      put("timestamp", System.currentTimeMillis())
      put("dataRevision", ClinicDataPersistence.getDataRevision(context))
      put("version", "1.1")
    }.toString()
  }

  fun getLocalDataPayloadJson(): String {
    val deletedPatients = ClinicDataPersistence.loadDeletedPatientIds(context).toList()
    val deletedConsultations = ClinicDataPersistence.loadDeletedConsultationIds(context).toList()
    val deletedInvoices = ClinicDataPersistence.loadDeletedInvoiceIds(context).toList()
    val deletedMedicines = ClinicDataPersistence.loadDeletedMedicineIds(context).toList()
    val patients = (ClinicDataPersistence.loadPatients(context) ?: emptyList())
      .filter { !deletedPatients.contains(it.id) }
    val consultations = (ClinicDataPersistence.loadConsultations(context) ?: emptyList())
      .filter { !deletedConsultations.contains(it.id) && !deletedPatients.contains(it.patientId) }
    val invoices = (ClinicDataPersistence.loadInvoices(context) ?: emptyList())
      .filter { !deletedInvoices.contains(it.id) && !deletedPatients.contains(it.patientId) }
    val medicines = (ClinicDataPersistence.loadMedicines(context) ?: emptyList())
      .filter { !deletedMedicines.contains(it.id) }
    val users = ClinicDataPersistence.loadUsers(context) ?: emptyList()

    val treatmentCards = ClinicDataPersistence.loadTreatmentCards(context) ?: emptyList()
    val vaccines = ClinicDataPersistence.loadVaccines(context) ?: emptyList()
    val auditLogs = ClinicDataPersistence.loadAuditLogs(context) ?: emptyList()
    val payload = SyncDataPayload(
      deviceId = deviceId,
      deviceName = deviceName,
      timestamp = System.currentTimeMillis(),
      patients = patients,
      consultations = consultations,
      invoices = invoices,
      medicines = medicines,
      users = users,
      treatmentCards = treatmentCards,
      vaccines = vaccines,
      auditLogs = auditLogs,
      clinicSettings = ClinicDataPersistence.loadClinicSettings(context),
      deletedPatientIds = deletedPatients,
      deletedConsultationIds = deletedConsultations,
      deletedInvoiceIds = deletedInvoices,
      deletedMedicineIds = deletedMedicines,
      deletedUserIds = ClinicDataPersistence.loadDeletedUserIds(context).toList(),
      deletedTreatmentCardIds = ClinicDataPersistence.loadDeletedTreatmentCardIds(context).toList(),
      deletedLabOrderIds = ClinicDataPersistence.loadDeletedLabOrderIds(context).toList(),
      deletedLabInvoiceIds = ClinicDataPersistence.loadDeletedLabInvoiceIds(context).toList(),
      deletedLabTemplateIds = ClinicDataPersistence.loadDeletedLabTemplateIds(context).toList()
    )
    return payload.toJsonString(context)
  }

  fun processIncomingSyncPayload(jsonStr: String): Pair<Boolean, String> {
    return try {
      val root = JSONObject(jsonStr)
      var anyDataChanged = false
      val remoteDeletedPatientIds = SyncPayloadParser.parseStringList(root.optJSONArray("deletedPatientIds"))
      val remoteDeletedConsultationIds = SyncPayloadParser.parseStringList(root.optJSONArray("deletedConsultationIds"))
      val remoteDeletedInvoiceIds = SyncPayloadParser.parseStringList(root.optJSONArray("deletedInvoiceIds"))
      val remoteDeletedMedicineIds = SyncPayloadParser.parseStringList(root.optJSONArray("deletedMedicineIds"))
      val remoteDeletedUserIds = SyncPayloadParser.parseStringList(root.optJSONArray("deletedUserIds"))

      // Update deleted tombstones locally
      val localDeletedPatientIds = ClinicDataPersistence.loadDeletedPatientIds(context)
      val allDeletedPatientIds = (localDeletedPatientIds + remoteDeletedPatientIds).toMutableSet()
      if (allDeletedPatientIds != localDeletedPatientIds) {
        ClinicDataPersistence.saveDeletedPatientIds(context, allDeletedPatientIds)
        anyDataChanged = true
      }

      val localDeletedConsultationIds = ClinicDataPersistence.loadDeletedConsultationIds(context)
      val allDeletedConsultationIds = (localDeletedConsultationIds + remoteDeletedConsultationIds).toMutableSet()
      if (allDeletedConsultationIds != localDeletedConsultationIds) {
        ClinicDataPersistence.saveDeletedConsultationIds(context, allDeletedConsultationIds)
        anyDataChanged = true
      }

      val localDeletedInvoiceIds = ClinicDataPersistence.loadDeletedInvoiceIds(context)
      val allDeletedInvoiceIds = (localDeletedInvoiceIds + remoteDeletedInvoiceIds).toMutableSet()
      if (allDeletedInvoiceIds != localDeletedInvoiceIds) {
        ClinicDataPersistence.saveDeletedInvoiceIds(context, allDeletedInvoiceIds)
        anyDataChanged = true
      }

      val localDeletedMedicineIds = ClinicDataPersistence.loadDeletedMedicineIds(context)
      val allDeletedMedicineIds = (localDeletedMedicineIds + remoteDeletedMedicineIds).toMutableSet()
      if (allDeletedMedicineIds != localDeletedMedicineIds) {
        ClinicDataPersistence.saveDeletedMedicineIds(context, allDeletedMedicineIds)
        anyDataChanged = true
      }

      val localDeletedUserIds = ClinicDataPersistence.loadDeletedUserIds(context)
      val allDeletedUserIds = (localDeletedUserIds + remoteDeletedUserIds).toMutableSet()
      if (allDeletedUserIds != localDeletedUserIds) {
        ClinicDataPersistence.saveDeletedUserIds(context, allDeletedUserIds)
        anyDataChanged = true
      }

      val remoteDeletedTcIds = mutableListOf<String>()
      val delTcArr = root.optJSONArray("deletedTreatmentCardIds") ?: root.optJSONArray("deleted_treatment_card_ids")
      if (delTcArr != null) {
        for (k in 0 until delTcArr.length()) remoteDeletedTcIds.add(delTcArr.optString(k))
      }
      val localDeletedTcIds = ClinicDataPersistence.loadDeletedTreatmentCardIds(context)
      val allDeletedTcIds = (localDeletedTcIds + remoteDeletedTcIds).toMutableSet()
      if (allDeletedTcIds != localDeletedTcIds) {
        ClinicDataPersistence.saveDeletedTreatmentCardIds(context, allDeletedTcIds)
        anyDataChanged = true
      }

      val remotePatients = SyncPayloadParser.parsePatients(root.optJSONArray("patients"))
      val remoteConsultations = SyncPayloadParser.parseConsultations(root.optJSONArray("consultations"), context)
      val remoteInvoices = SyncPayloadParser.parseInvoices(root.optJSONArray("invoices"))
      val remoteMedicines = SyncPayloadParser.parseMedicines(root.optJSONArray("medicines"))
      val remoteUsers = SyncPayloadParser.parseUsers(root.optJSONArray("users"))

      // Merge Patients (UUID Upsert & status progression)
      val currentPatients = ClinicDataPersistence.loadPatients(context) ?: emptyList()
      // Filter out any locally existing patients that were deleted either locally or remotely!
      val patientMap = currentPatients
        .filter { !allDeletedPatientIds.contains(it.id) }
        .associateBy { it.id }
        .toMutableMap()

      var newPatCount = 0
      remotePatients.forEach { rp ->
        // CRITICAL: Skip any patient that was deleted!
        if (allDeletedPatientIds.contains(rp.id)) {
          return@forEach
        }
        val existing = patientMap[rp.id]
        if (existing == null) {
          patientMap[rp.id] = rp
          newPatCount++
        } else {
          // Status progression: COMPLETED > AT_BILLING > AT_PHARMACY > IN_CONSULTATION > WAITING
          val higherStatus = if (rp.status.ordinal >= existing.status.ordinal) rp.status else existing.status
          val mergedDueDate = when {
            !rp.followUpDueDate.isNullOrBlank() && (existing.followUpDueDate.isNullOrBlank() || rp.followUpDueDate!! > existing.followUpDueDate!!) -> rp.followUpDueDate
            else -> existing.followUpDueDate ?: rp.followUpDueDate
          }
          val mergedFollowUpReason = if (rp.followUpReason.isNotBlank()) rp.followUpReason else existing.followUpReason
          val mergedIsReminderSent = if (mergedDueDate == existing.followUpDueDate && mergedDueDate == rp.followUpDueDate) {
            existing.isReminderSent || rp.isReminderSent
          } else if (mergedDueDate == rp.followUpDueDate) {
            rp.isReminderSent
          } else {
            existing.isReminderSent
          }
          patientMap[rp.id] = existing.copy(
            status = higherStatus,
            vitals = if (rp.vitals != VitalSigns()) rp.vitals else existing.vitals,
            notes = if (rp.notes.isNotBlank()) rp.notes else existing.notes,
            followUpDueDate = mergedDueDate,
            followUpReason = mergedFollowUpReason,
            isReminderSent = mergedIsReminderSent,
            isFollowUp = existing.isFollowUp || rp.isFollowUp
          )
        }
      }
      val mergedPatients = patientMap.values.sortedBy { it.tokenNumber }
      if (mergedPatients != currentPatients) {
        ClinicDataPersistence.savePatients(context, mergedPatients)
        anyDataChanged = true
      }

      // Merge Consultations
      val currentConsultations = ClinicDataPersistence.loadConsultations(context) ?: emptyList()
      val consMap = currentConsultations
        .filter { !allDeletedConsultationIds.contains(it.id) && !allDeletedPatientIds.contains(it.patientId) }
        .associateBy { it.id }
        .toMutableMap()

      var newConsCount = 0
      remoteConsultations.forEach { rc ->
        if (!allDeletedConsultationIds.contains(rc.id) && !allDeletedPatientIds.contains(rc.patientId)) {
          val existing = consMap[rc.id]
          if (existing == null) {
            consMap[rc.id] = rc
            newConsCount++
          } else {
            val incomingIsNewerOrMoreComplete = when {
              rc.updatedAt != existing.updatedAt -> rc.updatedAt > existing.updatedAt
              else -> (rc.attachments.size >= existing.attachments.size && rc.prescriptions.size >= existing.prescriptions.size) ||
                  (rc.timestamp >= existing.timestamp)
            }
            if (incomingIsNewerOrMoreComplete) {
              consMap[rc.id] = rc
            }
          }
        }
      }
      val mergedConsultations = consMap.values.toList()
      if (mergedConsultations != currentConsultations) {
        ClinicDataPersistence.saveConsultations(context, mergedConsultations)
        anyDataChanged = true
      }

      // Merge Treatment Cards
      val currentTreatmentCards = ClinicDataPersistence.loadTreatmentCards(context) ?: emptyList()
      val tcMap = currentTreatmentCards
        .filterNot { allDeletedTcIds.contains(it.id) || allDeletedPatientIds.contains(it.patientId) }
        .associateBy { it.id }
        .toMutableMap()
      val remoteTreatmentCards = SyncPayloadParser.parseTreatmentCards(root.optJSONArray("treatmentCards") ?: root.optJSONArray("treatment_cards"))
      var newTreatmentCount = 0
      remoteTreatmentCards.forEach { rtc ->
        if (!allDeletedPatientIds.contains(rtc.patientId) && !allDeletedTcIds.contains(rtc.id)) {
          val ex = tcMap[rtc.id]
          if (ex == null) {
            tcMap[rtc.id] = rtc
            newTreatmentCount++
          } else {
            tcMap[rtc.id] = mergeTreatmentCards(ex, rtc)
          }
        }
      }
      val mergedTreatmentCards = tcMap.values.toList()
      if (mergedTreatmentCards != currentTreatmentCards) {
        ClinicDataPersistence.saveTreatmentCards(context, mergedTreatmentCards)
        anyDataChanged = true
      }

      // Merge Invoices
      val currentInvoices = ClinicDataPersistence.loadInvoices(context) ?: emptyList()
      val invMap = currentInvoices
        .filter { !allDeletedInvoiceIds.contains(it.id) && !allDeletedPatientIds.contains(it.patientId) }
        .associateBy { it.id }
        .toMutableMap()

      var newInvCount = 0
      remoteInvoices.forEach { ri ->
        if (!allDeletedInvoiceIds.contains(ri.id) && !allDeletedPatientIds.contains(ri.patientId)) {
          val ex = invMap[ri.id]
          if (ex == null) {
            invMap[ri.id] = ri
            newInvCount++
          } else if (ri.updatedAt != ex.updatedAt) {
            if (ri.updatedAt > ex.updatedAt) {
              invMap[ri.id] = ri
            }
          } else if (ri.paymentStatus == "Paid" && ex.paymentStatus != "Paid") {
            invMap[ri.id] = ri
          }
        }
      }
      val mergedInvoices = invMap.values.toList()
      if (mergedInvoices != currentInvoices) {
        ClinicDataPersistence.saveInvoices(context, mergedInvoices)
        anyDataChanged = true
      }

      // Merge Medicines (Batch reconciliation & inventory catalog sync)
      val currentMedicines = ClinicDataPersistence.loadMedicines(context) ?: emptyList()
      val medMap = currentMedicines
        .filter { !allDeletedMedicineIds.contains(it.id) }
        .associateBy { it.id }
        .toMutableMap()
      var newMedCount = 0
      remoteMedicines.forEach { rm ->
        if (allDeletedMedicineIds.contains(rm.id)) {
          return@forEach
        }
        val existing = medMap[rm.id] ?: medMap.values.find { it.name.equals(rm.name, ignoreCase = true) }
        if (existing == null) {
          medMap[rm.id] = rm
          newMedCount++
        } else {
          fun getBatchKey(b: com.example.model.StockBatch): String {
            val bn = b.batchNumber.trim()
            return if (bn.isNotBlank() && !bn.equals("DEFAULT", true) && !bn.equals("RESTORE", true)) {
              "NUM_$bn"
            } else {
              "EXP_${b.expiryDate}_${b.costPricePerUnit}"
            }
          }

          val isRemoteNewer = rm.updatedAt > existing.updatedAt
          val isLocalNewer = existing.updatedAt > rm.updatedAt
          val batchMap = existing.batches.associateBy { getBatchKey(it) }.toMutableMap()
          rm.batches.forEach { rb ->
            val key = getBatchKey(rb)
            val exBatch = batchMap[key]
            if (exBatch == null) {
              batchMap[key] = rb
            } else {
              val effectiveCost = when {
                isRemoteNewer && rb.costPricePerUnit > 0.0 -> rb.costPricePerUnit
                isLocalNewer && exBatch.costPricePerUnit > 0.0 -> exBatch.costPricePerUnit
                rb.costPricePerUnit > 0.0 && exBatch.costPricePerUnit > 0.0 -> if (rb.lastUpdated > exBatch.lastUpdated) rb.costPricePerUnit else exBatch.costPricePerUnit
                rb.costPricePerUnit > 0.0 -> rb.costPricePerUnit
                exBatch.costPricePerUnit > 0.0 -> exBatch.costPricePerUnit
                else -> 0.0
              }
              val effectiveSell = when {
                // Medicine catalog updatedAt reflects intentional price edits; preserve it over routine stock sale lastUpdated
                isRemoteNewer -> rb.sellingPricePerUnit ?: exBatch.sellingPricePerUnit
                isLocalNewer -> exBatch.sellingPricePerUnit ?: rb.sellingPricePerUnit
                (rb.sellingPricePerUnit ?: 0.0) > 0.0 && (exBatch.sellingPricePerUnit ?: 0.0) > 0.0 ->
                  if (rb.lastUpdated > exBatch.lastUpdated) rb.sellingPricePerUnit else exBatch.sellingPricePerUnit
                (rb.sellingPricePerUnit ?: 0.0) > 0.0 -> rb.sellingPricePerUnit
                else -> exBatch.sellingPricePerUnit
              }
              val effectiveSupplier = when {
                !rb.supplierName.isNullOrBlank() && !exBatch.supplierName.isNullOrBlank() ->
                  if (rb.lastUpdated >= exBatch.lastUpdated) rb.supplierName else exBatch.supplierName
                !rb.supplierName.isNullOrBlank() -> rb.supplierName
                else -> exBatch.supplierName
              }
              val winner = if (rb.lastUpdated > exBatch.lastUpdated) {
                rb.copy(costPricePerUnit = effectiveCost, sellingPricePerUnit = effectiveSell, supplierName = effectiveSupplier)
              } else {
                exBatch.copy(costPricePerUnit = effectiveCost, sellingPricePerUnit = effectiveSell, supplierName = effectiveSupplier)
              }
              batchMap[key] = winner
            }
          }
          medMap[existing.id] = existing.copy(
            name = if (isRemoteNewer && rm.name.isNotBlank()) rm.name else existing.name,
            genericName = if (isRemoteNewer && rm.genericName.isNotBlank()) rm.genericName else existing.genericName,
            category = if (isRemoteNewer && rm.category.isNotBlank()) rm.category else existing.category,
            dosageForm = if (isRemoteNewer && rm.dosageForm.isNotBlank()) rm.dosageForm else existing.dosageForm,
            unitType = if (isRemoteNewer && rm.unitType.isNotBlank()) rm.unitType else existing.unitType,
            medicineType = if (isRemoteNewer && rm.medicineType.isNotBlank()) rm.medicineType else existing.medicineType,
            standardDosage = if (isRemoteNewer && rm.standardDosage.isNotBlank()) rm.standardDosage else existing.standardDosage,
            profitMarginPercent = if (isRemoteNewer && rm.profitMarginPercent > 0) rm.profitMarginPercent else existing.profitMarginPercent,
            minStockThreshold = if (isRemoteNewer && rm.minStockThreshold > 0) rm.minStockThreshold else existing.minStockThreshold,
            customSellingPrice = if (isRemoteNewer) rm.customSellingPrice else existing.customSellingPrice,
            batches = batchMap.values.toList(),
            updatedAt = maxOf(rm.updatedAt, existing.updatedAt)
          )
        }
      }
      val mergedMedicines = medMap.values.toList()
      if (mergedMedicines != currentMedicines) {
        ClinicDataPersistence.saveMedicines(context, mergedMedicines)
        anyDataChanged = true
      }

      // Merge Users (Staff accounts created by Admin on any station, filtered by deletedUserIds)
      val currentUsers = ClinicDataPersistence.loadUsers(context) ?: emptyList()
      val userMap = currentUsers
        .filterNot { allDeletedUserIds.contains(it.id) || allDeletedUserIds.contains(it.username.lowercase()) }
        .associateBy { it.id }
        .toMutableMap()
      var newUserCount = 0
      remoteUsers.forEach { ru ->
        if (allDeletedUserIds.contains(ru.id) || allDeletedUserIds.contains(ru.username.lowercase())) {
          return@forEach
        }
        val exUser = userMap[ru.id] ?: userMap.values.find { it.username.equals(ru.username, ignoreCase = true) }
        if (exUser == null) {
          userMap[ru.id] = ru
          newUserCount++
        } else {
          userMap[exUser.id] = exUser.copy(
            fullName = ru.fullName.ifBlank { exUser.fullName },
            role = ru.role,
            pinCode = ru.pinCode,
            passwordHash = ru.passwordHash,
            samaNumber = ru.samaNumber.ifBlank { exUser.samaNumber },
            degree = ru.degree.ifBlank { exUser.degree },
            isActive = ru.isActive
          )
        }
      }
      val mergedUsers = userMap.values.toList()
      if (mergedUsers != currentUsers) {
        ClinicDataPersistence.saveUsers(context, mergedUsers)
        anyDataChanged = true
      }

      // Merge Clinic Settings & Branding
      val remoteSettingsObj = root.optJSONObject("clinicSettings") ?: root.optJSONObject("settings")
      if (remoteSettingsObj != null) {
        val localSettings = ClinicDataPersistence.loadClinicSettings(context)
        val incomingSettings = ClinicDataPersistence.settingsFromJson(remoteSettingsObj, fallback = localSettings)
        
        // Safeguard: Only accept incoming settings if incoming is newer,
        // or if local device is still on uncustomized default!
        val shouldAcceptIncoming = localSettings.isDefault || 
            (incomingSettings.updatedAt > localSettings.updatedAt) ||
            (!incomingSettings.isDefault && localSettings.isDefault)

        if (shouldAcceptIncoming) {
          val finalLogoUri = ClinicDataPersistence.ensureLocalLogoFile(
            context = context,
            logoBase64 = incomingSettings.clinicLogoBase64,
            existingUri = incomingSettings.clinicLogoUri
          )
          val finalSettings = incomingSettings.copy(
            clinicLogoUri = finalLogoUri,
            activeStationName = localSettings.activeStationName.ifBlank { incomingSettings.activeStationName },
            bluetoothPrinterMac = localSettings.bluetoothPrinterMac.ifBlank { incomingSettings.bluetoothPrinterMac },
            preferredThermalPrinterAddress = localSettings.preferredThermalPrinterAddress.ifBlank { incomingSettings.preferredThermalPrinterAddress },
            wifiHubHostIp = localSettings.wifiHubHostIp.ifBlank { incomingSettings.wifiHubHostIp }
          )
          if (finalSettings != localSettings) {
            ClinicDataPersistence.saveClinicSettings(context, finalSettings)
            anyDataChanged = true
          }
        }
      }

      // Merge Expenses (Non-destructive ID-based merge)
      if (root.has("expenses")) {
        val incomingExpenses = SyncPayloadParser.parseExpenses(root.getJSONArray("expenses"))
        val localExpenses = ClinicDataPersistence.loadExpenses(context) ?: emptyList()
        val expMap = localExpenses.associateBy { it.id }.toMutableMap()
        incomingExpenses.forEach { expMap[it.id] = it }
        val mergedExpenses = expMap.values.toList()
        if (mergedExpenses != localExpenses) {
          ClinicDataPersistence.saveExpenses(context, mergedExpenses)
          anyDataChanged = true
        }
      }

      // Merge Lab Orders & Templates & Invoices with Tombstones
      val remoteDelLab = SyncPayloadParser.parseStringList(root.optJSONArray("deletedLabOrderIds"))
      val localDelLab = ClinicDataPersistence.loadDeletedLabOrderIds(context)
      val allDeletedLabIds = (localDelLab + remoteDelLab).toMutableSet()
      if (allDeletedLabIds != localDelLab) {
        ClinicDataPersistence.saveDeletedLabOrderIds(context, allDeletedLabIds)
        anyDataChanged = true
      }

      val remoteDelLabInv = SyncPayloadParser.parseStringList(root.optJSONArray("deletedLabInvoiceIds"))
      val localDelLabInv = ClinicDataPersistence.loadDeletedLabInvoiceIds(context)
      val allDeletedLabInvoiceIds = (localDelLabInv + remoteDelLabInv).toMutableSet()
      if (allDeletedLabInvoiceIds != localDelLabInv) {
        ClinicDataPersistence.saveDeletedLabInvoiceIds(context, allDeletedLabInvoiceIds)
        anyDataChanged = true
      }

      val remoteDelLabTmpl = SyncPayloadParser.parseStringList(root.optJSONArray("deletedLabTemplateIds"))
      val localDelLabTmpl = ClinicDataPersistence.loadDeletedLabTemplateIds(context)
      val allDeletedLabTemplateIds = (localDelLabTmpl + remoteDelLabTmpl).toMutableSet()
      if (allDeletedLabTemplateIds != localDelLabTmpl) {
        ClinicDataPersistence.saveDeletedLabTemplateIds(context, allDeletedLabTemplateIds)
        anyDataChanged = true
      }

      // Merge Lab Orders
      var newLabOrderCount = 0
      if (root.has("labOrders")) {
        val incomingLabOrders = ClinicDataPersistence.parseLabOrders(root.getJSONArray("labOrders").toString())
        val localLabOrders = ClinicDataPersistence.loadLabOrders(context) ?: emptyList()
        val labMap = localLabOrders
          .filterNot { allDeletedLabIds.contains(it.id) || allDeletedPatientIds.contains(it.patientId) }
          .associateBy { it.id }
          .toMutableMap()

        incomingLabOrders.forEach { inc ->
          if (!allDeletedLabIds.contains(inc.id) && !allDeletedPatientIds.contains(inc.patientId)) {
            val ex = labMap[inc.id]
            if (ex == null) {
              labMap[inc.id] = inc
              newLabOrderCount++
            } else {
              val incHasResults = inc.items.any { item -> item.parameters.any { it.result.isNotBlank() } }
              val exHasResults = ex.items.any { item -> item.parameters.any { it.result.isNotBlank() } }
              if (exHasResults && !incHasResults) {
                // Safeguard: Local device already has results entered while incoming has none.
                // Keep local to prevent overwriting entered results with empty order.
              } else if (!exHasResults && incHasResults) {
                // Incoming has results, local does not: accept incoming
                labMap[inc.id] = inc
              } else if (inc.updatedAt > ex.updatedAt) {
                labMap[inc.id] = inc
              } else if (inc.updatedAt == ex.updatedAt) {
                if (incHasResults && !exHasResults) {
                  labMap[inc.id] = inc
                }
              }
            }
          }
        }
        val mergedLabOrders = labMap.values.toList()
        if (mergedLabOrders != localLabOrders) {
          ClinicDataPersistence.saveLabOrders(context, mergedLabOrders)
          anyDataChanged = true
        }
      }

      if (root.has("labTemplates")) {
        val incomingTemplates = ClinicDataPersistence.parseLabTemplates(root.getJSONArray("labTemplates").toString())
        val localTemplates = ClinicDataPersistence.loadLabTemplates(context) ?: emptyList()
        val tMap = localTemplates
          .filterNot { allDeletedLabTemplateIds.contains(it.id) }
          .associateBy { it.id }
          .toMutableMap()
        incomingTemplates.forEach { inc ->
          if (!allDeletedLabTemplateIds.contains(inc.id)) {
            val ex = tMap[inc.id]
            if (ex == null || inc.updatedAt >= ex.updatedAt) {
              tMap[inc.id] = inc
            }
          }
        }
        val mergedTemplates = tMap.values.toList()
        if (mergedTemplates != localTemplates) {
          ClinicDataPersistence.saveLabTemplates(context, mergedTemplates)
          anyDataChanged = true
        }
      }

      if (root.has("labInvoices")) {
        val incomingInvoices = ClinicDataPersistence.parseLabInvoices(root.getJSONArray("labInvoices").toString())
        val localInvoices = ClinicDataPersistence.loadLabInvoices(context) ?: emptyList()
        val invMap = localInvoices
          .filterNot { allDeletedLabInvoiceIds.contains(it.id) || allDeletedPatientIds.contains(it.patientId) }
          .associateBy { it.id }
          .toMutableMap()
        incomingInvoices.forEach { inc ->
          if (!allDeletedLabInvoiceIds.contains(inc.id) && !allDeletedPatientIds.contains(inc.patientId)) {
            invMap[inc.id] = inc
          }
        }
        val mergedLabInvoices = invMap.values.toList()
        if (mergedLabInvoices != localInvoices) {
          ClinicDataPersistence.saveLabInvoices(context, mergedLabInvoices)
          anyDataChanged = true
        }
      }

      // Merge Vaccines
      if (root.has("vaccines")) {
        val incomingVaccines = SyncPayloadParser.parseVaccines(root.optJSONArray("vaccines"))
        val localVaccines = ClinicDataPersistence.loadVaccines(context) ?: emptyList()
        val vacMap = localVaccines
          .filterNot { allDeletedPatientIds.contains(it.patientId) }
          .associateBy { it.id }
          .toMutableMap()
        incomingVaccines.forEach { rv ->
          if (!allDeletedPatientIds.contains(rv.patientId)) {
            val existingVac = vacMap[rv.id]
            vacMap[rv.id] = if (existingVac != null && (existingVac.isReminderSent || rv.isReminderSent)) {
              rv.copy(isReminderSent = existingVac.isReminderSent || rv.isReminderSent)
            } else {
              rv
            }
          }
        }
        val mergedVaccines = vacMap.values.toList()
        if (mergedVaccines != localVaccines) {
          ClinicDataPersistence.saveVaccines(context, mergedVaccines)
          anyDataChanged = true
        }
      }

      // Merge Audit Logs (Union by ID, newest first)
      if (root.has("auditLogs")) {
        val incomingLogs = SyncPayloadParser.parseAuditLogs(root.optJSONArray("auditLogs"))
        val localLogs = ClinicDataPersistence.loadAuditLogs(context) ?: emptyList()
        val logMap = localLogs.associateBy { it.id }.toMutableMap()
        incomingLogs.forEach { log ->
          if (!logMap.containsKey(log.id)) {
            logMap[log.id] = log
          }
        }
        val mergedLogs = logMap.values.sortedByDescending { it.timestamp }.take(2000)
        if (mergedLogs != localLogs) {
          ClinicDataPersistence.saveAuditLogs(context, mergedLogs)
          anyDataChanged = true
        }
      }

      val isFastQueueOnly = root.optBoolean("isFastQueueSync", false)
      if (anyDataChanged) {
        scope.launch(Dispatchers.Main) {
          if (isFastQueueOnly && onPatientsOnlyUpdated != null) {
            onPatientsOnlyUpdated?.invoke()
          } else {
            (onDataUpdatedListener ?: onDataUpdated).invoke()
          }
          if (newPatCount > 0) {
          com.example.util.SoundHelper.playNewPatientIncomingSound(context)
          com.example.service.notification.ClinicNotificationHelper.showGenericClinicNotification(
            context = context,
            channelId = com.example.service.notification.ClinicNotificationHelper.CHANNEL_QUEUE,
            notifId = 2101,
            title = "လူနာအသစ် ($newPatCount) ဦး Sync ဝင်လာပါသည်",
            message = "စောင့်ဆိုင်းခန်း (Patient Queue) တွင် စစ်ဆေးရန် နှိပ်ပါ",
            openTab = 1
          )
        }
        if (newInvCount > 0) {
          com.example.service.notification.ClinicNotificationHelper.showInvoiceNotification(
            context = context,
            title = "ငွေရှင်းပြေစာ အသစ် ($newInvCount) စောင် ဝင်လာပါသည်",
            message = "Cashier & Invoices ကောင်တာတွင် ငွေကောက်ခံရန် နှိပ်ပါ"
          )
        }
        if (newConsCount > 0) {
          com.example.service.notification.ClinicNotificationHelper.showPharmacyNotification(
            context = context,
            title = "ဆေးညွှန်းအသစ် ($newConsCount) ခု ရောက်ရှိပါသည်",
            message = "Pharmacy Dispense တွင် ဆေးထုတ်ပေးရန် စစ်ဆေးပါ"
          )
        }
        if (newTreatmentCount > 0) {
          com.example.service.notification.ClinicNotificationHelper.showTreatmentNotification(
            context = context,
            title = "ဆေးထိုး/ကုသမှု Order အသစ် ($newTreatmentCount) ခု",
            message = "Treatment & Injections စာမျက်နှာတွင် ကြည့်ရှုရန် နှိပ်ပါ"
          )
        }
        if (newLabOrderCount > 0) {
          com.example.service.notification.ClinicNotificationHelper.showLabNotification(
            context = context,
            title = "ဓာတ်ခွဲစစ်ဆေးမှု Order အသစ် ($newLabOrderCount) ခု",
            message = "Lab Investigation တွင် စစ်ဆေးရန် နှိပ်ပါ"
          )
        }
        }
      }

      Pair(true, "Merged +$newPatCount pat, +$newConsCount cons, +$newInvCount inv, +$newMedCount med, +$newUserCount users (Purged: ${allDeletedPatientIds.size})")
    } catch (e: Exception) {
      Log.e(TAG, "Merge error: ${e.message}")
      Pair(false, "Merge error: ${e.message}")
    }
  }

  private fun mergeTreatmentCards(local: TreatmentCard, remote: TreatmentCard): TreatmentCard {
    val isDiscontinued = local.cardStatus == TreatmentStatus.DISCONTINUED ||
                         remote.cardStatus == TreatmentStatus.DISCONTINUED ||
                         local.discontinuedAt.isNotBlank() ||
                         remote.discontinuedAt.isNotBlank()

    val baseCard = if (remote.completedSessionsCount > local.completedSessionsCount) remote else local

    val localSessions = local.sessions.associateBy { it.sessionNumber }
    val remoteSessions = remote.sessions.associateBy { it.sessionNumber }
    val allSessionNumbers = (localSessions.keys + remoteSessions.keys).sorted()

    val mergedSessions = allSessionNumbers.map { sNo ->
      val s1 = localSessions[sNo]
      val s2 = remoteSessions[sNo]
      when {
        s1?.status == TreatmentStatus.COMPLETED -> s1
        s2?.status == TreatmentStatus.COMPLETED -> s2
        isDiscontinued -> (s1 ?: s2)?.copy(status = TreatmentStatus.DISCONTINUED)
          ?: TreatmentSession(sessionNumber = sNo, scheduledDate = "", status = TreatmentStatus.DISCONTINUED)
        s1 != null && s1.status != TreatmentStatus.PENDING -> s1
        s2 != null && s2.status != TreatmentStatus.PENDING -> s2
        else -> s1 ?: s2 ?: TreatmentSession(sessionNumber = sNo, scheduledDate = "")
      }
    }

    val discontinueReason = local.discontinueReason.ifBlank { remote.discontinueReason }
    val discontinuedBy = local.discontinuedBy.ifBlank { remote.discontinuedBy }
    val discontinuedAt = local.discontinuedAt.ifBlank { remote.discontinuedAt }

    val allSessionsFinished = mergedSessions.isNotEmpty() && mergedSessions.all {
      it.status == TreatmentStatus.COMPLETED || it.status == TreatmentStatus.CANCELLED
    }
    val anySessionCompleted = mergedSessions.any { it.status == TreatmentStatus.COMPLETED }
    val mergedStatus = when {
      isDiscontinued -> TreatmentStatus.DISCONTINUED
      allSessionsFinished || local.cardStatus == TreatmentStatus.COMPLETED || remote.cardStatus == TreatmentStatus.COMPLETED -> TreatmentStatus.COMPLETED
      anySessionCompleted || local.cardStatus == TreatmentStatus.IN_PROGRESS || remote.cardStatus == TreatmentStatus.IN_PROGRESS -> TreatmentStatus.IN_PROGRESS
      else -> baseCard.cardStatus
    }
    val mergedInvoiceId = baseCard.consultationInvoiceId?.ifBlank { null }
      ?: local.consultationInvoiceId?.ifBlank { null }
      ?: remote.consultationInvoiceId?.ifBlank { null }
    val mergedConsumables = if (baseCard.consumables.isNotEmpty()) baseCard.consumables
      else if (remote.consumables.isNotEmpty()) remote.consumables
      else local.consumables

    return baseCard.copy(
      cardStatus = mergedStatus,
      consultationInvoiceId = mergedInvoiceId,
      consumables = mergedConsumables,
      discontinueReason = discontinueReason,
      discontinuedBy = discontinuedBy,
      discontinuedAt = discontinuedAt,
      sessions = mergedSessions
    )
  }

  private fun addLog(action: String, details: String, status: String) {
    val entry = SyncAuditEntry(
      timestamp = BurmeseDateUtils.getNowFormatted(),
      peerName = "Wi-Fi Peer",
      peerIp = _localIp.value,
      patientsMerged = 0,
      consultationsMerged = 0,
      invoicesMerged = 0,
      medicinesMerged = 0,
      status = status,
      message = "$action: $details"
    )
    _syncLogs.value = listOf(entry) + _syncLogs.value.take(25)
  }
}
