package com.example.sync

import android.content.Context
import android.net.wifi.WifiManager
import android.os.PowerManager
import android.util.Log
import kotlinx.coroutines.*
import org.json.JSONObject
import java.net.*
import java.util.Enumeration

class WifiNetworkHelper(
  private val context: Context,
  private val onPeerDiscovered: (PeerDevice) -> Unit
) {
  private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
  private val powerManager = context.applicationContext.getSystemService(Context.POWER_SERVICE) as? PowerManager
  private var multicastLock: WifiManager.MulticastLock? = null
  @Volatile private var isListening = false
  private var listenSocket: DatagramSocket? = null
  @Volatile private var burstUntilMillis: Long = 0L

  /** Callback supplied by sync manager so steady beacons throttle down once peers are known. */
  var hasActivePeersProvider: () -> Boolean = { false }

  companion object {
    const val BROADCAST_PORT = 8889
    const val HTTP_SYNC_PORT = 8888
    private const val TAG = "WifiNetworkHelper"
    private const val STEADY_HEARTBEAT_MS = 45_000L
    private const val SCREEN_OFF_CHECK_MS = 15_000L
  }

  private fun isDeviceInteractive(): Boolean = powerManager?.isInteractive != false

  fun triggerDiscoveryBurst(durationMs: Long = 18_000L) {
    burstUntilMillis = System.currentTimeMillis() + durationMs
    if (isDeviceInteractive()) {
      acquireMulticastLock()
    }
  }

  fun startDiscovery(myDeviceId: String, myDeviceName: String, myRole: String) {
    burstUntilMillis = System.currentTimeMillis() + 20_000L
    if (isDeviceInteractive()) {
      acquireMulticastLock()
    }
    startUdpListener(myDeviceId)
    startUdpBroadcaster(myDeviceId, myDeviceName, myRole)
  }

  fun stopDiscovery() {
    isListening = false
    try {
      listenSocket?.close()
    } catch (_: Exception) {}
    scope.cancel()
    releaseMulticastLock()
  }

  @Synchronized
  private fun acquireMulticastLock() {
    try {
      if (multicastLock?.isHeld == true) return
      val wifi = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
      multicastLock = (multicastLock ?: wifi?.createMulticastLock("ShweKhitClinicMulticastLock"))?.apply {
        setReferenceCounted(false)
        if (!isHeld) acquire()
      }
    } catch (e: Exception) {
      Log.e(TAG, "Failed to acquire multicast lock: ${e.message}")
    }
  }

  @Synchronized
  private fun releaseMulticastLock() {
    try {
      if (multicastLock?.isHeld == true) {
        multicastLock?.release()
      }
    } catch (_: Exception) {}
  }

  fun getLocalIpAddress(): String {
    try {
      val interfaces: Enumeration<NetworkInterface> = NetworkInterface.getNetworkInterfaces()
      while (interfaces.hasMoreElements()) {
        val iface = interfaces.nextElement()
        if (iface.isLoopback || !iface.isUp) continue
        val addresses: Enumeration<InetAddress> = iface.inetAddresses
        while (addresses.hasMoreElements()) {
          val addr = addresses.nextElement()
          if (!addr.isLoopbackAddress && addr is Inet4Address) {
            val ip = addr.hostAddress ?: ""
            if (ip.isNotEmpty() && !ip.startsWith("127.")) {
              return ip
            }
          }
        }
      }
    } catch (e: Exception) {
      Log.e(TAG, "Error getting local IP: ${e.message}")
    }
    return "127.0.0.1"
  }

  private fun startUdpListener(myDeviceId: String) {
    if (isListening) return
    isListening = true

    scope.launch {
      try {
        val socket = DatagramSocket(null).apply {
          reuseAddress = true
          bind(InetSocketAddress(BROADCAST_PORT))
        }
        listenSocket = socket
        val buffer = ByteArray(2048)

        while (isActive && isListening) {
          val packet = DatagramPacket(buffer, buffer.size)
          try {
            socket.receive(packet)
            val jsonStr = String(packet.data, 0, packet.length)
            val json = JSONObject(jsonStr)

            val remoteId = json.optString("id")
            val remoteName = json.optString("name", "Clinic Device")
            val remotePort = json.optInt("port", HTTP_SYNC_PORT)
            val remoteRole = json.optString("role", "CLINIC_CLIENT")
            val remoteIp = packet.address.hostAddress ?: ""

            // Ignore beacon from self
            if (remoteId.isNotEmpty() && remoteId != myDeviceId && remoteIp.isNotEmpty()) {
              val peer = PeerDevice(
                id = remoteId,
                name = remoteName,
                ipAddress = remoteIp,
                port = remotePort,
                role = remoteRole,
                lastSeenMillis = System.currentTimeMillis(),
                isConnected = true
              )
              withContext(Dispatchers.Main) {
                onPeerDiscovered(peer)
              }
            }
          } catch (e: Exception) {
            if (!isListening) break
          }
        }
      } catch (e: Exception) {
        Log.e(TAG, "UDP Listener error: ${e.message}")
      }
    }
  }

  private fun startUdpBroadcaster(myDeviceId: String, myDeviceName: String, myRole: String) {
    scope.launch {
      val broadcastIp = getBroadcastAddress()
      var burstCount = 0
      while (isActive) {
        if (!isDeviceInteractive()) {
          // Pause multicast radio & beacons while screen is off to save battery
          releaseMulticastLock()
          delay(SCREEN_OFF_CHECK_MS)
          continue
        }

        val inBurstMode = System.currentTimeMillis() < burstUntilMillis || !hasActivePeersProvider()
        if (inBurstMode) {
          acquireMulticastLock()
        } else {
          // Peers are already discovered; release MulticastLock so Wi-Fi chip can sleep
          releaseMulticastLock()
        }

        try {
          val myIp = getLocalIpAddress()
          if (myIp != "127.0.0.1") {
            val beaconJson = JSONObject().apply {
              put("id", myDeviceId)
              put("name", myDeviceName)
              put("port", HTTP_SYNC_PORT)
              put("role", myRole)
              put("ip", myIp)
              put("time", System.currentTimeMillis())
            }.toString()

            val bytes = beaconJson.toByteArray()
            DatagramSocket().use { socket ->
              socket.broadcast = true

              // Send to standard broadcast
              val packet = DatagramPacket(bytes, bytes.size, broadcastIp, BROADCAST_PORT)
              socket.send(packet)

              // Also send to 255.255.255.255 for subnet coverage
              val universalPacket = DatagramPacket(
                bytes,
                bytes.size,
                InetAddress.getByName("255.255.255.255"),
                BROADCAST_PORT
              )
              socket.send(universalPacket)
            }
          }
        } catch (e: Exception) {
          Log.e(TAG, "Broadcast error: ${e.message}")
        }
        if (burstCount < 3) {
          burstCount++
          delay(500) // Fast initial discovery burst
        } else if (inBurstMode) {
          delay(3500) // Active discovery window
        } else {
          delay(STEADY_HEARTBEAT_MS) // Low-power steady heartbeat once peers are connected
        }
      }
    }
  }

  private fun getBroadcastAddress(): InetAddress {
    try {
      val interfaces: Enumeration<NetworkInterface> = NetworkInterface.getNetworkInterfaces()
      while (interfaces.hasMoreElements()) {
        val iface = interfaces.nextElement()
        if (iface.isLoopback || !iface.isUp) continue
        for (interfaceAddress in iface.interfaceAddresses) {
          val broadcast = interfaceAddress.broadcast
          if (broadcast != null) return broadcast
        }
      }
    } catch (_: Exception) {}
    return InetAddress.getByName("255.255.255.255")
  }
}
