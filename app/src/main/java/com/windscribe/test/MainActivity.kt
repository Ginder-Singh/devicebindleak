package com.windscribe.test

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.windscribe.test.ui.theme.TestTheme
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            TestTheme {
                Scaffold(modifier = Modifier.fillMaxSize()) { innerPadding ->
                    NetworkTestScreen(
                        modifier = Modifier.padding(innerPadding),
                        nativeNetworkTester = NativeNetworkTester(this)
                    )
                }
            }
        }
    }
}

@Composable
fun NetworkTestScreen(
    modifier: Modifier = Modifier,
    nativeNetworkTester: NativeNetworkTester
) {
    var testResult by remember { mutableStateOf("") }
    var isLoading by remember { mutableStateOf(false) }
    var networkInfo by remember { mutableStateOf("") }
    val coroutineScope = rememberCoroutineScope()
    val scrollState = rememberScrollState()

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(16.dp)
            .verticalScroll(scrollState),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text(
            text = "SO_BINDTODEVICE Test",
            style = MaterialTheme.typography.headlineMedium
        )

        Text(
            text = "Test native socket binding to network interfaces",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Spacer(modifier = Modifier.height(8.dp))

        // Show Native Interface Info Button
        Button(
            onClick = {
                coroutineScope.launch {
                    networkInfo = nativeNetworkTester.getInterfaceInfo()
                }
            },
            modifier = Modifier.fillMaxWidth(),
            enabled = !isLoading
        ) {
            Text("Show Native Interface Info")
        }

        // Test SO_BINDTODEVICE Binding Button
        Button(
            onClick = {
                coroutineScope.launch {
                    isLoading = true
                    testResult = "Testing SO_BINDTODEVICE binding...\n"
                    val result = nativeNetworkTester.testInterfaceBinding(useWifi = true)
                    testResult = result.fold(
                        onSuccess = { response -> "✅ Binding Test Successful\n\n$response" },
                        onFailure = { error -> "❌ Binding Test Failed\n\nError: ${error.message}" }
                    )
                    isLoading = false
                }
            },
            modifier = Modifier.fillMaxWidth(),
            enabled = !isLoading,
            colors = ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.secondary
            )
        ) {
            if (isLoading) {
                CircularProgressIndicator(
                    modifier = Modifier.size(20.dp),
                    color = MaterialTheme.colorScheme.onSecondary
                )
                Spacer(modifier = Modifier.width(8.dp))
            }
            Text("Test SO_BINDTODEVICE Binding")
        }

        // Test VPN Bypass with WiFi
        Button(
            onClick = {
                coroutineScope.launch {
                    isLoading = true
                    testResult = "Testing VPN bypass via WiFi...\nConnecting to icanhazip.com...\n"
                    val result = nativeNetworkTester.testConnectionNative(useWifi = true)
                    testResult = result.fold(
                        onSuccess = { response ->
                            "✅ WiFi Traffic Test Successful\n\n$response\n\n" +
                            "If VPN is active and you see your real IP (not VPN IP),\n" +
                            "then SO_BINDTODEVICE successfully bypassed the VPN!"
                        },
                        onFailure = { error -> "❌ WiFi Traffic Test Failed\n\nError: ${error.message}" }
                    )
                    isLoading = false
                }
            },
            modifier = Modifier.fillMaxWidth(),
            enabled = !isLoading,
            colors = ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.tertiary
            )
        ) {
            if (isLoading) {
                CircularProgressIndicator(
                    modifier = Modifier.size(20.dp),
                    color = MaterialTheme.colorScheme.onTertiary
                )
                Spacer(modifier = Modifier.width(8.dp))
            }
            Text("Send Traffic via WiFi (VPN Bypass Test)")
        }

        // Test VPN Bypass with Cellular
        Button(
            onClick = {
                coroutineScope.launch {
                    isLoading = true
                    testResult = "Testing VPN bypass via Cellular...\nConnecting to icanhazip.com...\n"
                    val result = nativeNetworkTester.testConnectionNative(useWifi = false)
                    testResult = result.fold(
                        onSuccess = { response ->
                            "✅ Cellular Traffic Test Successful\n\n$response\n\n" +
                            "If VPN is active and you see your real IP (not VPN IP),\n" +
                            "then SO_BINDTODEVICE successfully bypassed the VPN!"
                        },
                        onFailure = { error -> "❌ Cellular Traffic Test Failed\n\nError: ${error.message}" }
                    )
                    isLoading = false
                }
            },
            modifier = Modifier.fillMaxWidth(),
            enabled = !isLoading,
            colors = ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.tertiary
            )
        ) {
            if (isLoading) {
                CircularProgressIndicator(
                    modifier = Modifier.size(20.dp),
                    color = MaterialTheme.colorScheme.onTertiary
                )
                Spacer(modifier = Modifier.width(8.dp))
            }
            Text("Send Traffic via Cellular (VPN Bypass Test)")
        }

        Spacer(modifier = Modifier.height(8.dp))

        // Network Info Card
        if (networkInfo.isNotEmpty()) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.secondaryContainer
                )
            ) {
                Text(
                    text = networkInfo,
                    modifier = Modifier.padding(16.dp),
                    style = MaterialTheme.typography.bodyMedium,
                    fontFamily = FontFamily.Monospace
                )
            }
        }

        // Result Card
        if (testResult.isNotEmpty()) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer
                )
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = "Result:",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = testResult,
                        style = MaterialTheme.typography.bodyMedium,
                        fontFamily = FontFamily.Monospace,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
            }
        }
    }
}