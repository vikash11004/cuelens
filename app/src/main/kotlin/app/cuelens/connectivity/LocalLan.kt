package app.cuelens.connectivity

import android.content.Context
import android.net.*
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.net.wifi.WifiManager
import app.cuelens.domain.LocalEndpoint
import app.cuelens.domain.sameLan
import java.net.*
import java.util.Collections
import java.util.concurrent.ConcurrentHashMap

internal data class Nearby(val name: String, val endpoint: LocalEndpoint)

// Keep address discovery separate from trust. An mDNS name is only a routing hint.
@Suppress("DEPRECATION") // API 29 compatibility, serialized one-service resolutions.
internal class LocalLan(private val context: Context, private val warning: () -> Unit) {
    private val nsd = context.getSystemService(NsdManager::class.java)
    private val cm = context.getSystemService(ConnectivityManager::class.java)
    private val services = ConcurrentHashMap<String, Nearby>()
    private val waiting = LinkedHashMap<String, NsdServiceInfo>()
    private var resolving = false
    private var registration: NsdManager.RegistrationListener? = null
    private var discovery: NsdManager.DiscoveryListener? = null
    private var multicast: WifiManager.MulticastLock? = null
    @Volatile private var closed = false

    fun found() = services.values.toList().sortedBy { it.name }

    private fun wifi(): List<Network> = cm?.allNetworks.orEmpty().filter { network ->
        cm?.getNetworkCapabilities(network)?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true
    }

    // Tethering interfaces can exist without a corresponding Android Network.
    fun addresses(): List<String> {
        val names = wifi().mapNotNull { cm?.getLinkProperties(it)?.interfaceName }
        return Collections.list(NetworkInterface.getNetworkInterfaces()).filter { nic ->
            nic.isUp && (nic.name in names || listOf("wlan", "wifi", "ap", "swlan", "softap", "eth")
                .any { nic.name.startsWith(it) })
        }.sortedBy { if (it.name in names) 0 else 1 }.flatMap { Collections.list(it.inetAddresses) }
            .filter { it is Inet4Address && it.isSiteLocalAddress }.mapNotNull { it.hostAddress }.distinct()
    }

    fun socket(endpoint: LocalEndpoint): Socket {
        val target = InetAddress.getByName(endpoint.ip)
        // Bind only this connection, never the process or camera, including unvalidated Wi-Fi.
        val local = wifi().firstOrNull { network ->
            cm?.getLinkProperties(network)?.routes?.any { !it.isDefaultRoute && it.matches(target) } == true
        }
        if (local != null) return Socket().also { local.bindSocket(it) }
        // An AP host uses the directly attached subnet for its clients.
        val ips = addresses()
        val address = Collections.list(NetworkInterface.getNetworkInterfaces()).flatMap { it.interfaceAddresses }
            .firstOrNull { it.address.hostAddress.orEmpty() in ips &&
                sameLan(it.address, target, it.networkPrefixLength.toInt()) }
        if (address == null) throw NoRouteToHostException()
        return Socket().apply { bind(InetSocketAddress(address.address, 0)) }
    }

    private fun attempt(action: () -> Unit) {
        try { action() } catch (_: RuntimeException) { warning() }
    }

    fun start(port: Int?, pin: String) {
        val manager = nsd ?: return warning()
        attempt {
            multicast = context.applicationContext.getSystemService(WifiManager::class.java)
                ?.createMulticastLock("CueLens discovery")?.apply { acquire() }
        }
        if (port != null) {
            val record = NsdServiceInfo().also {
                it.serviceName = "CueLens-" + pin.take(12)
                it.serviceType = TYPE
                it.port = port
            }
            val listener = object : NsdManager.RegistrationListener {
                override fun onServiceRegistered(info: NsdServiceInfo) = Unit
                override fun onServiceUnregistered(info: NsdServiceInfo) = Unit
                override fun onRegistrationFailed(info: NsdServiceInfo, error: Int) = warning()
                override fun onUnregistrationFailed(info: NsdServiceInfo, error: Int) = warning()
            }
            registration = listener
            attempt { manager.registerService(record, NsdManager.PROTOCOL_DNS_SD, listener) }
        } else {
            val listener = object : NsdManager.DiscoveryListener {
                override fun onDiscoveryStarted(type: String) = Unit
                override fun onDiscoveryStopped(type: String) = Unit
                override fun onStartDiscoveryFailed(type: String, error: Int) = warning()
                override fun onStopDiscoveryFailed(type: String, error: Int) = warning()
                override fun onServiceFound(info: NsdServiceInfo) {
                    if (closed || !info.serviceName.startsWith("CueLens-")) return
                    synchronized(waiting) {
                        if (waiting.size < 24) waiting[info.serviceName] = info
                        resolve()
                    }
                }
                override fun onServiceLost(info: NsdServiceInfo) {
                    services.remove(info.serviceName)
                    synchronized(waiting) { waiting.remove(info.serviceName) }
                }
            }
            discovery = listener
            attempt { manager.discoverServices(TYPE, NsdManager.PROTOCOL_DNS_SD, listener) }
        }
    }

    private fun resolve() {
        if (closed || resolving) return
        val next = waiting.values.firstOrNull() ?: return
        waiting.remove(next.serviceName)
        resolving = true
        fun done() = synchronized(waiting) { resolving = false; resolve() }
        try {
            nsd?.resolveService(next, object : NsdManager.ResolveListener {
                override fun onResolveFailed(info: NsdServiceInfo, error: Int) {
                    warning()
                    done()
                }
                override fun onServiceResolved(info: NsdServiceInfo) {
                    val ip = info.host
                    if (!closed && services.size < 24 && ip is Inet4Address && ip.isSiteLocalAddress &&
                        info.port in 1024..65535) {
                        services[info.serviceName] = Nearby(info.serviceName, LocalEndpoint(ip.hostAddress!!, info.port))
                    }
                    done()
                }
            })
        } catch (_: RuntimeException) {
            warning()
            done()
        }
    }

    fun close() {
        closed = true
        discovery?.let { attempt { nsd?.stopServiceDiscovery(it) } }
        registration?.let { attempt { nsd?.unregisterService(it) } }
        multicast?.let { attempt { if (it.isHeld) it.release() } }
    }

    private companion object { const val TYPE = "_cuelens._tcp." }
}
