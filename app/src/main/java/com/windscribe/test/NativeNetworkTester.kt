package com.windscribe.test

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class NativeNetworkTester(private val context: Context) {

    companion object {
        private const val TAG = "SO_BINDTODEVICE"

        init {
            Log.i(TAG, "[Kotlin:init] Loading native library 'networktester'...")
            try {
                System.loadLibrary("networktester")
                Log.i(TAG, "[Kotlin:init] ✅ Native library loaded successfully")
            } catch (e: UnsatisfiedLinkError) {
                Log.e(TAG, "[Kotlin:init] ❌ Failed to load native library: ${e.message}", e)
                throw e
            }
        }
    }

    /**
     * Native method to test connection through a specific interface
     * Implemented in C++ using SO_BINDTODEVICE
     *
     * @param interfaceName The name of the network interface (e.g., "wlan0", "rmnet_data0")
     * @return The IP address string or error message
     */
    private external fun testConnectionNative(interfaceName: String): String

    /**
     * Native method to test if SO_BINDTODEVICE works for an interface
     *
     * @param interfaceName The name of the network interface
     * @return true if binding succeeds, false otherwise
     */
    private external fun testBindToDevice(interfaceName: String): Boolean

    /**
     * Tests connectivity using native C++ implementation
     * @param useWifi If true, uses WiFi interface. If false, uses cellular interface.
     * @return Result containing the IP address or error
     */
    suspend fun testConnectionNative(useWifi: Boolean = true): Result<String> = withContext(Dispatchers.IO) {
        Log.i(TAG, "[Kotlin:testConnectionNative] ========== START ==========")
        Log.i(TAG, "[Kotlin:testConnectionNative] Network type: ${if (useWifi) "WiFi" else "Cellular"}")

        try {
            Log.d(TAG, "[Kotlin:testConnectionNative] Getting interface name...")
            val interfaceName = getInterfaceName(useWifi)
            if (interfaceName == null) {
                val errorMsg = "Network not available: ${if (useWifi) "WiFi" else "Cellular"}"
                Log.e(TAG, "[Kotlin:testConnectionNative] ❌ $errorMsg")
                return@withContext Result.failure(Exception(errorMsg))
            }
            Log.i(TAG, "[Kotlin:testConnectionNative] ✅ Found interface: $interfaceName")

            Log.d(TAG, "[Kotlin:testConnectionNative] Calling native C++ method...")
            val result = testConnectionNative(interfaceName)
            Log.d(TAG, "[Kotlin:testConnectionNative] Native method returned: $result")

            if (result.startsWith("Error:")) {
                Log.e(TAG, "[Kotlin:testConnectionNative] ❌ Native method returned error")
                Log.i(TAG, "[Kotlin:testConnectionNative] ========== END (FAILED) ==========")
                Result.failure(Exception(result))
            } else {
                Log.i(TAG, "[Kotlin:testConnectionNative] ✅ Success! IP: $result")
                Log.i(TAG, "[Kotlin:testConnectionNative] ========== END (SUCCESS) ==========")
                Result.success("Interface: $interfaceName\nIP: $result")
            }
        } catch (e: Exception) {
            Log.e(TAG, "[Kotlin:testConnectionNative] ❌ Exception: ${e.message}", e)
            Log.i(TAG, "[Kotlin:testConnectionNative] ========== END (EXCEPTION) ==========")
            Result.failure(e)
        }
    }

    /**
     * Tests if binding to a specific interface works
     */
    suspend fun testInterfaceBinding(useWifi: Boolean = true): Result<String> = withContext(Dispatchers.IO) {
        Log.i(TAG, "[Kotlin:testInterfaceBinding] ========== START ==========")
        Log.i(TAG, "[Kotlin:testInterfaceBinding] Network type: ${if (useWifi) "WiFi" else "Cellular"}")

        try {
            Log.d(TAG, "[Kotlin:testInterfaceBinding] Getting interface name...")
            val interfaceName = getInterfaceName(useWifi)
            if (interfaceName == null) {
                val errorMsg = "Network not available: ${if (useWifi) "WiFi" else "Cellular"}"
                Log.e(TAG, "[Kotlin:testInterfaceBinding] ❌ $errorMsg")
                return@withContext Result.failure(Exception(errorMsg))
            }
            Log.i(TAG, "[Kotlin:testInterfaceBinding] ✅ Found interface: $interfaceName")

            Log.d(TAG, "[Kotlin:testInterfaceBinding] Calling native testBindToDevice...")
            val success = testBindToDevice(interfaceName)
            Log.d(TAG, "[Kotlin:testInterfaceBinding] Native method returned: $success")

            if (success) {
                Log.i(TAG, "[Kotlin:testInterfaceBinding] ✅ Successfully bound to interface")
                Log.i(TAG, "[Kotlin:testInterfaceBinding] ========== END (SUCCESS) ==========")
                Result.success("Successfully bound to interface: $interfaceName")
            } else {
                Log.e(TAG, "[Kotlin:testInterfaceBinding] ❌ Failed to bind to interface")
                Log.i(TAG, "[Kotlin:testInterfaceBinding] ========== END (FAILED) ==========")
                Result.failure(Exception("Failed to bind to interface: $interfaceName"))
            }
        } catch (e: Exception) {
            Log.e(TAG, "[Kotlin:testInterfaceBinding] ❌ Exception: ${e.message}", e)
            Log.i(TAG, "[Kotlin:testInterfaceBinding] ========== END (EXCEPTION) ==========")
            Result.failure(e)
        }
    }

    /**
     * Gets the interface name for the specified network type
     */
    private fun getInterfaceName(useWifi: Boolean): String? {
        Log.d(TAG, "[Kotlin:getInterfaceName] Searching for ${if (useWifi) "WiFi" else "Cellular"} interface...")

        val connectivityManager = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val networks = connectivityManager.allNetworks
        Log.d(TAG, "[Kotlin:getInterfaceName] Found ${networks.size} network(s)")

        for (network in networks) {
            val capabilities = connectivityManager.getNetworkCapabilities(network)
            val linkProperties = connectivityManager.getLinkProperties(network)

            capabilities?.let {
                val hasWifi = it.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
                val hasCellular = it.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)
                val hasInternet = it.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                val interfaceName = linkProperties?.interfaceName

                Log.d(TAG, "[Kotlin:getInterfaceName] Network: interface=$interfaceName, " +
                        "wifi=$hasWifi, cellular=$hasCellular, internet=$hasInternet")

                val hasTransport = if (useWifi) hasWifi else hasCellular

                if (hasTransport && hasInternet) {
                    Log.i(TAG, "[Kotlin:getInterfaceName] ✅ Matched interface: $interfaceName")
                    return interfaceName
                }
            }
        }

        Log.w(TAG, "[Kotlin:getInterfaceName] ⚠️ No matching interface found")
        return null
    }

    /**
     * Gets information about available interfaces
     */
    fun getInterfaceInfo(): String {
        Log.d(TAG, "[Kotlin:getInterfaceInfo] Getting system information...")

        val connectivityManager = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val networks = connectivityManager.allNetworks

        val result = StringBuilder()

        // Add kernel version
        val kernelVersion = getKernelVersion()
        result.append("=== System Information ===\n")
        result.append("Kernel Version: $kernelVersion\n")
        result.append("Android Version: ${android.os.Build.VERSION.RELEASE} (API ${android.os.Build.VERSION.SDK_INT})\n")
        result.append("Device: ${android.os.Build.MANUFACTURER} ${android.os.Build.MODEL}\n\n")

        result.append("=== Network Interfaces ===\n\n")

        Log.d(TAG, "[Kotlin:getInterfaceInfo] Found ${networks.size} network(s)")

        for (network in networks) {
            val capabilities = connectivityManager.getNetworkCapabilities(network)
            val linkProperties = connectivityManager.getLinkProperties(network)

            capabilities?.let {
                val type = when {
                    it.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "WiFi"
                    it.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "Cellular"
                    it.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "Ethernet"
                    it.hasTransport(NetworkCapabilities.TRANSPORT_VPN) -> "VPN"
                    else -> "Other"
                }

                val interfaceName = linkProperties?.interfaceName ?: "Unknown"
                result.append("Type: $type\n")
                result.append("Interface: $interfaceName\n")
                result.append("Has Internet: ${it.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)}\n")

                // Add VPN info
                if (it.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) {
                    result.append("⚠️ VPN DETECTED\n")
                }

                result.append("\n")

                Log.d(TAG, "[Kotlin:getInterfaceInfo] Interface: $interfaceName, Type: $type")
            }
        }

        Log.i(TAG, "[Kotlin:getInterfaceInfo] ✅ Interface info generated")
        return result.toString()
    }

    /**
     * Gets the Linux kernel version
     */
    private fun getKernelVersion(): String {
        return try {
            val version = System.getProperty("os.version") ?: "Unknown"
            Log.d(TAG, "[Kotlin:getKernelVersion] Kernel version: $version")
            version
        } catch (e: Exception) {
            Log.e(TAG, "[Kotlin:getKernelVersion] Failed to get kernel version: ${e.message}")
            "Unknown"
        }
    }
}
