#include <jni.h>
#include <string>
#include <sys/socket.h>
#include <netinet/in.h>
#include <arpa/inet.h>
#include <unistd.h>
#include <net/if.h>
#include <android/log.h>
#include <cstring>

#define LOG_TAG "SO_BINDTODEVICE"
#define LOGD(...) __android_log_print(ANDROID_LOG_DEBUG, LOG_TAG, __VA_ARGS__)
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, LOG_TAG, __VA_ARGS__)
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, LOG_TAG, __VA_ARGS__)

/**
 * Binds socket to a specific network interface using SO_BINDTODEVICE
 * Similar to the C code provided, but for Android
 */
int bindToInterface(int socket_fd, const char* interface_name) {
    LOGD("[bindToInterface] Starting bind to interface: %s", interface_name);
    LOGD("[bindToInterface] Socket FD: %d", socket_fd);

    if (setsockopt(socket_fd, SOL_SOCKET, SO_BINDTODEVICE,
                   interface_name, strlen(interface_name)) < 0) {
        LOGE("[bindToInterface] SO_BINDTODEVICE failed for interface %s: errno=%d, %s",
             interface_name, errno, strerror(errno));
        return -1;
    }
    LOGI("[bindToInterface] ✅ Successfully bound socket %d to interface: %s", socket_fd, interface_name);
    return 0;
}

/**
 * Creates a socket, binds it to an interface, and performs HTTP request
 * to checkip.windscribe.com
 */
std::string testConnectionWithInterface(const char* interface_name) {
    LOGI("[testConnectionWithInterface] ========== START TEST ==========");
    LOGI("[testConnectionWithInterface] Target interface: %s", interface_name);

    LOGD("[testConnectionWithInterface] Creating socket...");
    int sock = socket(AF_INET, SOCK_STREAM, 0);
    if (sock < 0) {
        LOGE("[testConnectionWithInterface] ❌ Failed to create socket: errno=%d, %s", errno, strerror(errno));
        return std::string("Error: Failed to create socket - ") + strerror(errno);
    }
    LOGD("[testConnectionWithInterface] ✅ Socket created successfully: FD=%d", sock);

    // Bind to specific interface
    LOGD("[testConnectionWithInterface] Attempting to bind socket to interface...");
    if (bindToInterface(sock, interface_name) < 0) {
        LOGE("[testConnectionWithInterface] ❌ Bind to interface failed!");
        close(sock);
        return std::string("Error: Failed to bind to interface ") + interface_name + " - " + strerror(errno);
    }

    // Set socket timeout
    LOGD("[testConnectionWithInterface] Setting socket timeouts (10s)...");
    struct timeval timeout;
    timeout.tv_sec = 10;
    timeout.tv_usec = 0;
    setsockopt(sock, SOL_SOCKET, SO_RCVTIMEO, &timeout, sizeof(timeout));
    setsockopt(sock, SOL_SOCKET, SO_SNDTIMEO, &timeout, sizeof(timeout));

    // Connect to icanhazip.com - supports plain HTTP without redirect
    struct sockaddr_in server_addr;
    memset(&server_addr, 0, sizeof(server_addr));
    server_addr.sin_family = AF_INET;
    server_addr.sin_port = htons(80);
    // icanhazip.com IP: 104.16.184.241 (one of Cloudflare IPs)
    inet_pton(AF_INET, "104.16.184.241", &server_addr.sin_addr);

    LOGI("[testConnectionWithInterface] Connecting to icanhazip.com (104.16.184.241:80) via %s...", interface_name);
    if (connect(sock, (struct sockaddr*)&server_addr, sizeof(server_addr)) < 0) {
        LOGE("[testConnectionWithInterface] ❌ Failed to connect: errno=%d, %s", errno, strerror(errno));
        close(sock);
        return std::string("Error: Failed to connect - ") + strerror(errno);
    }
    LOGI("[testConnectionWithInterface] ✅ Connected successfully via %s", interface_name);

    // Send HTTP GET request
    const char* request =
        "GET / HTTP/1.1\r\n"
        "Host: icanhazip.com\r\n"
        "User-Agent: SO_BINDTODEVICE-Test\r\n"
        "Connection: close\r\n"
        "\r\n";

    LOGD("[testConnectionWithInterface] Sending HTTP GET request...");
    ssize_t sent = send(sock, request, strlen(request), 0);
    if (sent < 0) {
        LOGE("[testConnectionWithInterface] ❌ Failed to send request: errno=%d, %s", errno, strerror(errno));
        close(sock);
        return std::string("Error: Failed to send request - ") + strerror(errno);
    }
    LOGD("[testConnectionWithInterface] ✅ Sent %zd bytes", sent);

    // Read response
    LOGD("[testConnectionWithInterface] Reading HTTP response...");
    char buffer[4096];
    std::string response;
    ssize_t bytes_received;
    int total_bytes = 0;

    while ((bytes_received = recv(sock, buffer, sizeof(buffer) - 1, 0)) > 0) {
        buffer[bytes_received] = '\0';
        response += buffer;
        total_bytes += bytes_received;
        LOGD("[testConnectionWithInterface] Received %zd bytes (total: %d)", bytes_received, total_bytes);
    }

    LOGI("[testConnectionWithInterface] ✅ Received total %d bytes", total_bytes);
    close(sock);

    // Extract body from HTTP response (after \r\n\r\n)
    LOGD("[testConnectionWithInterface] Parsing HTTP response...");
    LOGD("[testConnectionWithInterface] Full response (first 400 chars): %.400s", response.c_str());

    size_t body_pos = response.find("\r\n\r\n");
    if (body_pos != std::string::npos) {
        std::string body = response.substr(body_pos + 4);
        LOGD("[testConnectionWithInterface] Raw body after headers: '%s'", body.c_str());
        LOGD("[testConnectionWithInterface] Body length: %zu bytes", body.length());

        // Trim whitespace
        size_t start = body.find_first_not_of(" \t\r\n");
        size_t end = body.find_last_not_of(" \t\r\n");

        LOGD("[testConnectionWithInterface] After trimming: start=%zu, end=%zu", start, end);

        if (start != std::string::npos && end != std::string::npos) {
            std::string result = body.substr(start, end - start + 1);
            LOGI("[testConnectionWithInterface] ✅ Parsed IP: '%s'", result.c_str());
            LOGI("[testConnectionWithInterface] ========== END TEST (SUCCESS) ==========");
            return result;
        }

        // If trimming resulted in empty string, return raw body
        if (body.length() > 0) {
            LOGI("[testConnectionWithInterface] ⚠️ Trimming resulted in empty, returning raw body: '%s'", body.c_str());
            LOGI("[testConnectionWithInterface] ========== END TEST (SUCCESS) ==========");
            return body;
        }
    } else {
        LOGE("[testConnectionWithInterface] ❌ Could not find \\r\\n\\r\\n separator");
    }

    LOGE("[testConnectionWithInterface] ❌ Failed to parse HTTP response");
    LOGE("[testConnectionWithInterface] Response (first 200 chars): %.200s", response.c_str());
    LOGI("[testConnectionWithInterface] ========== END TEST (FAILED) ==========");
    return "Error: Failed to parse HTTP response";
}

extern "C" {

/**
 * JNI function to test connection through a specific interface
 *
 * @param env JNI environment
 * @param thiz The object instance (unused)
 * @param interfaceName Name of the network interface (e.g., "wlan0", "rmnet_data0")
 * @return String result containing the IP address or error message
 */
JNIEXPORT jstring JNICALL
Java_com_windscribe_test_NativeNetworkTester_testConnectionNative(
        JNIEnv* env,
        jobject /* thiz */,
        jstring interfaceName) {

    LOGI("[JNI:testConnectionNative] Called from Java");

    const char* interface_name = env->GetStringUTFChars(interfaceName, nullptr);
    if (interface_name == nullptr) {
        LOGE("[JNI:testConnectionNative] ❌ Invalid interface name from Java");
        return env->NewStringUTF("Error: Invalid interface name");
    }

    LOGI("[JNI:testConnectionNative] Interface name from Java: %s", interface_name);
    std::string result = testConnectionWithInterface(interface_name);

    env->ReleaseStringUTFChars(interfaceName, interface_name);

    LOGI("[JNI:testConnectionNative] Returning result to Java: %s", result.c_str());
    return env->NewStringUTF(result.c_str());
}

/**
 * JNI function to test if SO_BINDTODEVICE works
 *
 * @param env JNI environment
 * @param thiz The object instance (unused)
 * @param interfaceName Name of the network interface to test
 * @return true if binding succeeds, false otherwise
 */
JNIEXPORT jboolean JNICALL
Java_com_windscribe_test_NativeNetworkTester_testBindToDevice(
        JNIEnv* env,
        jobject /* thiz */,
        jstring interfaceName) {

    LOGI("[JNI:testBindToDevice] ========== START BIND TEST ==========");

    const char* interface_name = env->GetStringUTFChars(interfaceName, nullptr);
    if (interface_name == nullptr) {
        LOGE("[JNI:testBindToDevice] ❌ Invalid interface name from Java");
        return JNI_FALSE;
    }

    LOGI("[JNI:testBindToDevice] Interface name from Java: %s", interface_name);

    LOGD("[JNI:testBindToDevice] Creating test socket...");
    int sock = socket(AF_INET, SOCK_STREAM, 0);
    if (sock < 0) {
        LOGE("[JNI:testBindToDevice] ❌ Failed to create socket: errno=%d, %s", errno, strerror(errno));
        env->ReleaseStringUTFChars(interfaceName, interface_name);
        return JNI_FALSE;
    }
    LOGD("[JNI:testBindToDevice] ✅ Socket created: FD=%d", sock);

    int result = bindToInterface(sock, interface_name);
    close(sock);

    env->ReleaseStringUTFChars(interfaceName, interface_name);

    if (result == 0) {
        LOGI("[JNI:testBindToDevice] ========== END BIND TEST (SUCCESS) ==========");
    } else {
        LOGE("[JNI:testBindToDevice] ========== END BIND TEST (FAILED) ==========");
    }

    return (result == 0) ? JNI_TRUE : JNI_FALSE;
}

} // extern "C"
