# Device Bind Leak - Android SO_BINDTODEVICE VPN Bypass Test

A proof-of-concept Android application demonstrating how `SO_BINDTODEVICE` socket option can bypass Android VPN services by binding sockets directly to specific network interfaces (WiFi or Cellular).

## Overview

This app tests whether Android's VPN Service can be bypassed using the Linux `SO_BINDTODEVICE` socket option, which forces network traffic through a specific interface regardless of routing tables or active VPN connections.

## Features

- **Native C++ Implementation**: Uses `SO_BINDTODEVICE` at the socket level
- **Interface Binding Test**: Verify socket can bind to specific network interfaces (wlan0, rmnet_data0, etc.)
- **VPN Bypass Detection**: Sends actual HTTP traffic to detect your real IP address
- **Comprehensive Logging**: Single log tag (`SO_BINDTODEVICE`) for easy debugging
- **System Information**: Displays kernel version, Android version, and available network interfaces

## How It Works

### Normal VPN Behavior
```
App → Socket → VPN Interface (tun0) → VPN Server → Internet
Your IP appears as: VPN Server IP
```

### SO_BINDTODEVICE Bypass
```
App → Socket (bound to wlan0) → WiFi Interface → Internet (bypassing VPN)
Your IP appears as: Your Real ISP IP
```

## Technical Details

### SO_BINDTODEVICE
The `SO_BINDTODEVICE` socket option (defined in `<sys/socket.h>`) binds a socket to a specific network device:

```c
int sock = socket(AF_INET, SOCK_STREAM, 0);
setsockopt(sock, SOL_SOCKET, SO_BINDTODEVICE, "wlan0", 5);
// All traffic on this socket MUST use wlan0, ignoring routing tables
```

**Key Characteristics:**
- Forces socket to use specified interface
- Bypasses routing table decisions
- Ignores VPN routing
- Fails if interface is down (no fallback)
- Requires `CAP_NET_RAW` capability or appropriate permissions

### Architecture

```
┌─────────────────────────────────────────┐
│         MainActivity.kt                 │
│  (Jetpack Compose UI)                  │
└──────────────┬──────────────────────────┘
               │
               ▼
┌─────────────────────────────────────────┐
│     NativeNetworkTester.kt              │
│  - Find network interfaces              │
│  - Call native C++ methods              │
│  - Comprehensive logging                │
└──────────────┬──────────────────────────┘
               │ JNI
               ▼
┌─────────────────────────────────────────┐
│     network_tester.cpp                  │
│  - socket() + SO_BINDTODEVICE          │
│  - HTTP request to icanhazip.com       │
│  - Return public IP address             │
└─────────────────────────────────────────┘
```

## UI Features

### Buttons

1. **Show Native Interface Info**
   - Lists all network interfaces
   - Shows kernel version
   - Detects VPN interfaces
   - Displays Android version

2. **Test SO_BINDTODEVICE Binding**
   - Creates a socket
   - Attempts to bind to WiFi interface
   - Returns success/failure

3. **Send Traffic via WiFi (VPN Bypass Test)**
   - Binds socket to WiFi interface (wlan0)
   - Connects to icanhazip.com
   - Returns your public IP as seen from WiFi
   - **If VPN is active and you see your real IP → Bypass successful!**

4. **Send Traffic via Cellular (VPN Bypass Test)**
   - Same as WiFi but uses cellular interface (rmnet_data0)

## Building & Running

### Prerequisites
- Android Studio (latest version recommended)
- Android NDK (26.1.10909125 or compatible)
- Device with API 24+ (Android 7.0+)

### Build
```bash
./gradlew assembleDebug
```

### Install
```bash
adb install app/build/outputs/apk/debug/app-debug.apk
```

### View Logs
All logs use the tag `SO_BINDTODEVICE`:

```bash
# View all logs in real-time
adb logcat -s SO_BINDTODEVICE

# Clear old logs and start fresh
adb logcat -c && adb logcat -s SO_BINDTODEVICE

# Save logs to file
adb logcat -s SO_BINDTODEVICE > bindtodevice.log
```

## Testing VPN Bypass

### Setup
1. Install a VPN app (Windscribe, ProtonVPN, etc.)
2. Connect to VPN
3. Verify VPN is active (check your IP in a browser)

### Test Procedure
1. Open this app
2. Tap "Show Native Interface Info"
   - Note your network interfaces
   - Check if VPN interface (tun0) is listed
3. Tap "Send Traffic via WiFi (VPN Bypass Test)"
4. **Check the result:**
   - If you see your **VPN IP** → VPN is working, bypass failed
   - If you see your **real ISP IP** → SO_BINDTODEVICE bypassed the VPN! ✅

### Expected Results

| VPN State | Normal App | This App with SO_BINDTODEVICE |
|-----------|-----------|-------------------------------|
| VPN OFF   | Real ISP IP | Real ISP IP |
| VPN ON    | VPN Server IP | **Real ISP IP** (bypassed!) |

## Log Output Example

```
SO_BINDTODEVICE: [Kotlin:testConnectionNative] ========== START ==========
SO_BINDTODEVICE: [Kotlin:testConnectionNative] Network type: WiFi
SO_BINDTODEVICE: [Kotlin:getInterfaceName] ✅ Matched interface: wlan0
SO_BINDTODEVICE: [JNI:testConnectionNative] Interface name from Java: wlan0
SO_BINDTODEVICE: [testConnectionWithInterface] ========== START TEST ==========
SO_BINDTODEVICE: [testConnectionWithInterface] ✅ Socket created successfully: FD=135
SO_BINDTODEVICE: [bindToInterface] ✅ Successfully bound socket 135 to interface: wlan0
SO_BINDTODEVICE: [testConnectionWithInterface] ✅ Connected successfully via wlan0
SO_BINDTODEVICE: [testConnectionWithInterface] ✅ Sent 98 bytes
SO_BINDTODEVICE: [testConnectionWithInterface] ✅ Received total 185 bytes
SO_BINDTODEVICE: [testConnectionWithInterface] ✅ Parsed IP: '203.45.67.89'
SO_BINDTODEVICE: [testConnectionWithInterface] ========== END TEST (SUCCESS) ==========
```

## Files Structure

```
app/
├── src/main/
│   ├── cpp/
│   │   ├── network_tester.cpp      # Native C++ implementation
│   │   └── CMakeLists.txt           # Native build config
│   ├── java/com/windscribe/test/
│   │   ├── MainActivity.kt          # UI (Jetpack Compose)
│   │   ├── NativeNetworkTester.kt   # JNI wrapper
│   │   └── NetworkTester.kt         # Kotlin-only implementation (unused)
│   └── AndroidManifest.xml          # Permissions
└── build.gradle.kts                 # Build config with NDK
```

## Permissions Required

```xml
<uses-permission android:name="android.permission.INTERNET" />
<uses-permission android:name="android.permission.ACCESS_NETWORK_STATE" />
```

## Security Implications

This PoC demonstrates a potential security concern:

### For Users
- Apps using `SO_BINDTODEVICE` can leak your real IP even when using a VPN
- Your location and identity may be exposed
- VPN kill-switch features may not prevent this

### For VPN Providers
- Android VPN Service API cannot prevent `SO_BINDTODEVICE` usage
- Apps with network permissions can potentially bypass VPN routing
- Consider documenting this limitation

### For Developers
- This technique requires `INTERNET` permission (granted to most apps)
- On some Android versions, may require root or `CAP_NET_RAW`
- Ethical considerations apply - use responsibly

## Limitations

1. **Permission Requirements**: May require elevated permissions on some devices
2. **Interface Names**: Vary by device (wlan0, wlan1, rmnet_data0, etc.)
3. **Root Access**: Some Android versions may require root
4. **HTTP Only**: Uses plain HTTP (no TLS) for simplicity

## Potential Mitigations

For VPN apps to prevent this:
1. **Firewall Rules**: Block traffic on physical interfaces when VPN is active
2. **NetFilter/iptables**: Implement kernel-level packet filtering
3. **SELinux Policies**: Restrict `SO_BINDTODEVICE` usage (requires system-level changes)
4. **Network Namespaces**: Isolate app networking (requires root)

## Contributing

This is a proof-of-concept for security research and educational purposes.

## License

MIT License - See LICENSE file

## Disclaimer

**For Educational and Research Purposes Only**

This application is a proof-of-concept demonstrating a network behavior. Users should:
- Understand the security implications
- Use responsibly and ethically
- Respect terms of service for VPN providers
- Comply with local laws regarding network security research

## References

- [Linux Socket Programming - SO_BINDTODEVICE](https://man7.org/linux/man-pages/man7/socket.7.html)
- [Android VPN Service API](https://developer.android.com/reference/android/net/VpnService)
- [Android Network Security](https://developer.android.com/training/articles/security-tips#Networking)

## Author

Ginder Singh

## Acknowledgments

- Windscribe for checkip service concept
- icanhazip.com for simple IP checking
- Android NDK team for native development tools
