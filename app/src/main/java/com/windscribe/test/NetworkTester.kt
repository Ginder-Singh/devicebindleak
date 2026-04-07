package com.windscribe.test

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.InetSocketAddress
import java.net.Socket
import java.net.URL
import javax.net.SocketFactory

class NetworkTester(private val context: Context) {

    /**
     * Tests connectivity to checkip.windscribe.com using a bound socket
     * @param useWifi If true, binds to WiFi network. If false, binds to cellular network.
     * @return The IP address string returned by checkip.windscribe.com
     */
    suspend fun testConnection(useWifi: Boolean = true): Result<String> = withContext(Dispatchers.IO) {
        try {
            val network = getNetworkByType(useWifi)
                ?: return@withContext Result.failure(
                    Exception("Network not available: ${if (useWifi) "WiFi" else "Cellular"}")
                )

            val result = performHttpRequest(network)
            Result.success(result)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Gets the network interface based on type (WiFi or Cellular)
     */
    private fun getNetworkByType(useWifi: Boolean): Network? {
        val connectivityManager = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val networks = connectivityManager.allNetworks

        for (network in networks) {
            val capabilities = connectivityManager.getNetworkCapabilities(network)
            capabilities?.let {
                val hasTransport = if (useWifi) {
                    it.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
                } else {
                    it.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)
                }

                if (hasTransport && it.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)) {
                    return network
                }
            }
        }
        return null
    }

    /**
     * Performs HTTP request using a socket bound to specific network
     */
    private fun performHttpRequest(network: Network): String {
        val host = "checkip.windscribe.com"
        val port = 80

        // Create socket factory bound to the specific network
        val socketFactory = network.socketFactory
        val socket = socketFactory.createSocket()

        try {
            // Connect to the server
            socket.connect(InetSocketAddress(host, port), 10000)

            // Send HTTP GET request
            val request = buildString {
                append("GET / HTTP/1.1\r\n")
                append("Host: $host\r\n")
                append("Connection: close\r\n")
                append("\r\n")
            }

            socket.getOutputStream().write(request.toByteArray())
            socket.getOutputStream().flush()

            // Read response
            val reader = BufferedReader(InputStreamReader(socket.getInputStream()))
            val response = StringBuilder()
            var line: String?
            var isBody = false

            while (reader.readLine().also { line = it } != null) {
                if (isBody) {
                    response.append(line)
                }
                // Empty line indicates start of body
                if (line?.isEmpty() == true) {
                    isBody = true
                }
            }

            reader.close()
            return response.toString().trim()
        } finally {
            socket.close()
        }
    }

    /**
     * Gets available network interfaces information
     */
    fun getAvailableNetworks(): String {
        val connectivityManager = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val networks = connectivityManager.allNetworks

        val result = StringBuilder()
        result.append("Available Networks:\n\n")

        for (network in networks) {
            val capabilities = connectivityManager.getNetworkCapabilities(network)
            val linkProperties = connectivityManager.getLinkProperties(network)

            capabilities?.let {
                when {
                    it.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> result.append("📶 WiFi")
                    it.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> result.append("📱 Cellular")
                    it.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> result.append("🔌 Ethernet")
                    else -> result.append("🌐 Other")
                }

                result.append("\n")
                result.append("Interface: ${linkProperties?.interfaceName ?: "Unknown"}\n")
                result.append("Has Internet: ${it.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)}\n\n")
            }
        }

        return result.toString()
    }
}
