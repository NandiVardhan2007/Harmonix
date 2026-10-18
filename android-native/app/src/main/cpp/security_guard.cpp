#include <jni.h>
#include <unistd.h>
#include <sys/types.h>
#include <sys/socket.h>
#include <netinet/in.h>
#include <arpa/inet.h>
#include <fcntl.h>
#include <stdlib.h>
#include <string.h>
#include <stdio.h>
#include <stdint.h>

/**
 * Native C++ Security Shield for Harmonix.
 *
 * Implements low-level anti-debugging and anti-Frida memory inspection
 * directly via POSIX/Linux syscalls with stripped symbols.
 *
 * All internal functions have hidden visibility, symbols are stripped (-Wl,--strip-all),
 * and string literals are encrypted with runtime-deobfuscated byte arrays.
 */

namespace {

// Runtime XOR key
static volatile uint8_t SHIELD_KEY = 0x7C;

// Prevent compiler from constant-folding XOR loops into .rodata
__attribute__((noinline))
static void deobfuscate(const uint8_t* src, char* dst, size_t len) {
    uint8_t k = SHIELD_KEY;
    for (size_t i = 0; i < len; ++i) {
        dst[i] = (char)(src[i] ^ k);
    }
    dst[len] = '\0';
}

static const uint8_t enc_status[] = {0x53, 0x0C, 0x0E, 0x13, 0x1F, 0x53, 0x0F, 0x19, 0x10, 0x1A, 0x53, 0x0F, 0x08, 0x1D, 0x08, 0x09, 0x0F};
static const uint8_t enc_maps[] = {0x53, 0x0C, 0x0E, 0x13, 0x1F, 0x53, 0x0F, 0x19, 0x10, 0x1A, 0x53, 0x11, 0x1D, 0x0C, 0x0F};
static const uint8_t enc_tracer_pid[] = {0x28, 0x0E, 0x1D, 0x1F, 0x19, 0x0E, 0x2C, 0x15, 0x18, 0x46};
static const uint8_t enc_localhost[] = {0x4D, 0x4E, 0x4B, 0x52, 0x4C, 0x52, 0x4C, 0x52, 0x4D};

static const uint8_t enc_frida_agent[] = {0x1A, 0x0E, 0x15, 0x18, 0x1D, 0x51, 0x1D, 0x1B, 0x19, 0x12, 0x08};
static const uint8_t enc_frida_gadget[] = {0x1A, 0x0E, 0x15, 0x18, 0x1D, 0x51, 0x1B, 0x1D, 0x18, 0x1B, 0x19, 0x08};
static const uint8_t enc_libfrida[] = {0x10, 0x15, 0x1E, 0x1A, 0x0E, 0x15, 0x18, 0x1D};
static const uint8_t enc_libgum_js[] = {0x10, 0x15, 0x1E, 0x1B, 0x09, 0x11, 0x51, 0x16, 0x0F};
static const uint8_t enc_libxposed[] = {0x10, 0x15, 0x1E, 0x04, 0x0C, 0x13, 0x0F, 0x19, 0x18};
static const uint8_t enc_edxposed[] = {0x19, 0x18, 0x04, 0x0C, 0x13, 0x0F, 0x19, 0x18};
static const uint8_t enc_lsposed[] = {0x10, 0x0F, 0x0C, 0x13, 0x0F, 0x19, 0x18};
static const uint8_t enc_cydiasubstrate[] = {0x1F, 0x05, 0x18, 0x15, 0x1D, 0x0F, 0x09, 0x1E, 0x0F, 0x08, 0x0E, 0x1D, 0x08, 0x19};
static const uint8_t enc_libsandhook[] = {0x10, 0x15, 0x1E, 0x0F, 0x1D, 0x12, 0x18, 0x14, 0x13, 0x13, 0x17};
static const uint8_t enc_libpine[] = {0x10, 0x15, 0x1E, 0x0C, 0x15, 0x12, 0x19, 0x52, 0x0F, 0x13};

// 1. Anti-Debugging: Inspect /proc/self/status for TracerPid != 0
__attribute__((visibility("hidden")))
bool check_tracer_pid() {
    char path[32];
    deobfuscate(enc_status, path, sizeof(enc_status));

    FILE* fp = fopen(path, "r");
    if (!fp) return false;

    char prefix[16];
    deobfuscate(enc_tracer_pid, prefix, sizeof(enc_tracer_pid));

    char line[128];
    int tracer_pid = 0;
    while (fgets(line, sizeof(line), fp)) {
        if (strncmp(line, prefix, sizeof(enc_tracer_pid)) == 0) {
            tracer_pid = atoi(&line[sizeof(enc_tracer_pid)]);
            break;
        }
    }
    fclose(fp);
    return (tracer_pid > 0);
}

// 2. Anti-Frida & Memory Hooking: Inspect /proc/self/maps for injected libraries
__attribute__((visibility("hidden")))
bool check_frida_maps() {
    char path[32];
    deobfuscate(enc_maps, path, sizeof(enc_maps));

    FILE* fp = fopen(path, "r");
    if (!fp) return false;

    struct TargetItem {
        const uint8_t* enc;
        size_t len;
    };
    TargetItem targets[] = {
        {enc_frida_agent, sizeof(enc_frida_agent)},
        {enc_frida_gadget, sizeof(enc_frida_gadget)},
        {enc_libfrida, sizeof(enc_libfrida)},
        {enc_libgum_js, sizeof(enc_libgum_js)},
        {enc_libxposed, sizeof(enc_libxposed)},
        {enc_edxposed, sizeof(enc_edxposed)},
        {enc_lsposed, sizeof(enc_lsposed)},
        {enc_cydiasubstrate, sizeof(enc_cydiasubstrate)},
        {enc_libsandhook, sizeof(enc_libsandhook)},
        {enc_libpine, sizeof(enc_libpine)},
    };
    const int count = sizeof(targets) / sizeof(targets[0]);

    char decoded_targets[10][20];
    for (int i = 0; i < count; ++i) {
        deobfuscate(targets[i].enc, decoded_targets[i], targets[i].len);
    }

    char line[512];
    bool detected = false;
    while (fgets(line, sizeof(line), fp) && !detected) {
        for (int i = 0; i < count; ++i) {
            if (strstr(line, decoded_targets[i])) {
                detected = true;
                break;
            }
        }
    }
    fclose(fp);
    return detected;
}

// 3. Anti-Frida: Probe default Frida server ports (27042, 27043)
__attribute__((visibility("hidden")))
bool check_frida_ports() {
    char host[16];
    deobfuscate(enc_localhost, host, sizeof(enc_localhost));

    int ports[] = {27042, 27043};
    for (int p = 0; p < 2; ++p) {
        int sock = socket(AF_INET, SOCK_STREAM, 0);
        if (sock < 0) continue;

        struct timeval tv;
        tv.tv_sec = 0;
        tv.tv_usec = 15000; // 15ms timeout
        setsockopt(sock, SOL_SOCKET, SO_RCVTIMEO, (const char*)&tv, sizeof(tv));
        setsockopt(sock, SOL_SOCKET, SO_SNDTIMEO, (const char*)&tv, sizeof(tv));

        struct sockaddr_in addr;
        memset(&addr, 0, sizeof(addr));
        addr.sin_family = AF_INET;
        addr.sin_port = htons(ports[p]);
        inet_pton(AF_INET, host, &addr.sin_addr);

        int res = connect(sock, (struct sockaddr*)&addr, sizeof(addr));
        close(sock);
        if (res == 0) return true;
    }
    return false;
}

} // namespace

extern "C" JNIEXPORT jint JNICALL
Java_com_nandu_harmonix_data_security_SecurityGuard_nativeVerifyEnvironment(
    JNIEnv* /* env */,
    jclass /* clazz */,
    jboolean /* isDebuggable */
) {
    int threats = 0;
    if (check_tracer_pid()) threats |= 2;
    if (check_frida_maps()) threats |= 4;
    if (check_frida_ports()) threats |= 8;
    return threats;
}
