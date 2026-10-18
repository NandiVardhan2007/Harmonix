#include <jni.h>
#include <unistd.h>
#include <sys/ptrace.h>
#include <sys/types.h>
#include <sys/socket.h>
#include <netinet/in.h>
#include <arpa/inet.h>
#include <fcntl.h>
#include <signal.h>
#include <stdlib.h>
#include <string.h>
#include <stdio.h>
#include <stdint.h>

/**
 * Native C++ Security Shield for Harmonix.
 *
 * Implements low-level anti-debugging, anti-Frida memory inspection,
 * ptrace anti-attachment, and root probing directly via POSIX/Linux syscalls.
 *
 * All internal functions have hidden visibility, symbols are stripped (-Wl,--strip-all),
 * and all string literals are encrypted with runtime-deobfuscated byte arrays to prevent
 * static reverse engineering via `strings` or Ghidra/IDA Pro.
 */

namespace {

// Runtime XOR key
static volatile uint8_t SHIELD_KEY = 0x6B;

// Prevent compiler from constant-folding XOR loops into .rodata
__attribute__((noinline))
static void deobfuscate(const uint8_t* src, char* dst, size_t len) {
    uint8_t k = SHIELD_KEY;
    for (size_t i = 0; i < len; ++i) {
        dst[i] = (char)(src[i] ^ k);
    }
    dst[len] = '\0';
}

static const uint8_t enc_status[] = {0x44, 0x1B, 0x19, 0x04, 0x08, 0x44, 0x18, 0x0E, 0x07, 0x0D, 0x44, 0x18, 0x1F, 0x0A, 0x1F, 0x1E, 0x18};
static const uint8_t enc_maps[] = {0x44, 0x1B, 0x19, 0x04, 0x08, 0x44, 0x18, 0x0E, 0x07, 0x0D, 0x44, 0x06, 0x0A, 0x1B, 0x18};
static const uint8_t enc_tracer_pid[] = {0x3F, 0x19, 0x0A, 0x08, 0x0E, 0x19, 0x3B, 0x02, 0x0F, 0x51};
static const uint8_t enc_localhost[] = {0x5A, 0x59, 0x5C, 0x45, 0x5B, 0x45, 0x5B, 0x45, 0x5A};

static const uint8_t enc_su1[] = {0x44, 0x18, 0x12, 0x18, 0x1F, 0x0E, 0x06, 0x44, 0x09, 0x02, 0x05, 0x44, 0x18, 0x1E};
static const uint8_t enc_su2[] = {0x44, 0x18, 0x12, 0x18, 0x1F, 0x0E, 0x06, 0x44, 0x13, 0x09, 0x02, 0x05, 0x44, 0x18, 0x1E};
static const uint8_t enc_magisk[] = {0x44, 0x0F, 0x0A, 0x1F, 0x0A, 0x44, 0x0A, 0x0F, 0x09, 0x44, 0x06, 0x0A, 0x0C, 0x02, 0x18, 0x00};
static const uint8_t enc_su3[] = {0x44, 0x18, 0x09, 0x02, 0x05, 0x44, 0x18, 0x1E};

static const uint8_t enc_frida[] = {0x0D, 0x19, 0x02, 0x0F, 0x0A};
static const uint8_t enc_gadget[] = {0x0C, 0x0A, 0x0F, 0x0C, 0x0E, 0x1F};
static const uint8_t enc_gum_js[] = {0x0C, 0x1E, 0x06, 0x46, 0x01, 0x18};
static const uint8_t enc_xposed[] = {0x13, 0x1B, 0x04, 0x18, 0x0E, 0x0F};
static const uint8_t enc_edxposed[] = {0x0E, 0x0F, 0x13, 0x1B, 0x04, 0x18, 0x0E, 0x0F};
static const uint8_t enc_lsposed[] = {0x07, 0x18, 0x1B, 0x04, 0x18, 0x0E, 0x0F};
static const uint8_t enc_substrate[] = {0x18, 0x1E, 0x09, 0x18, 0x1F, 0x19, 0x0A, 0x1F, 0x0E};
static const uint8_t enc_sandhook[] = {0x18, 0x0A, 0x05, 0x0F, 0x03, 0x04, 0x04, 0x00};
static const uint8_t enc_pine[] = {0x1B, 0x02, 0x05, 0x0E};

// 1. Anti-Debugging: ptrace self-attach check
__attribute__((visibility("hidden")))
bool check_ptrace() {
    long ret = ptrace(PTRACE_TRACEME, 0, 1, 0);
    return (ret < 0);
}

// 2. Anti-Debugging: Inspect /proc/self/status for TracerPid != 0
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

// 3. Anti-Frida & Memory Hooking: Inspect /proc/self/maps for injected libraries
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
        {enc_frida, sizeof(enc_frida)},
        {enc_gadget, sizeof(enc_gadget)},
        {enc_gum_js, sizeof(enc_gum_js)},
        {enc_xposed, sizeof(enc_xposed)},
        {enc_edxposed, sizeof(enc_edxposed)},
        {enc_lsposed, sizeof(enc_lsposed)},
        {enc_substrate, sizeof(enc_substrate)},
        {enc_sandhook, sizeof(enc_sandhook)},
        {enc_pine, sizeof(enc_pine)},
    };
    const int count = sizeof(targets) / sizeof(targets[0]);

    char decoded_targets[9][16];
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

// 4. Anti-Frida: Probe default Frida server ports (27042, 27043)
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
        tv.tv_usec = 25000; // 25ms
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

// 5. Root & System Tampering: Probe su/magisk binaries
__attribute__((visibility("hidden")))
bool check_root() {
    struct PathItem {
        const uint8_t* enc;
        size_t len;
    };
    PathItem paths[] = {
        {enc_su1, sizeof(enc_su1)},
        {enc_su2, sizeof(enc_su2)},
        {enc_magisk, sizeof(enc_magisk)},
        {enc_su3, sizeof(enc_su3)},
    };
    char buf[32];
    for (int i = 0; i < 4; ++i) {
        deobfuscate(paths[i].enc, buf, paths[i].len);
        if (access(buf, F_OK) == 0) return true;
    }
    return false;
}

} // namespace

extern "C" JNIEXPORT jint JNICALL
Java_com_nandu_harmonix_data_security_SecurityGuard_nativeVerifyEnvironment(
    JNIEnv* /* env */,
    jclass /* clazz */,
    jboolean isDebuggable
) {
    int threats = 0;
    if (check_ptrace()) threats |= 1;
    if (check_tracer_pid()) threats |= 2;
    if (check_frida_maps()) threats |= 4;
    if (check_frida_ports()) threats |= 8;
    if (check_root()) threats |= 16;

    if (threats != 0 && !isDebuggable) {
        kill(getpid(), SIGKILL);
        exit(1);
    }
    return threats;
}
