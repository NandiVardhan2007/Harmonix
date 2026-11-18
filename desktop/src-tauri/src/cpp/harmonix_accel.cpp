#include "harmonix_accel.h"
#include <string>
#include <vector>
#include <sstream>
#include <filesystem>
#include <cstring>
#include <cstdlib>
#include <cmath>
#include <algorithm>

namespace fs = std::filesystem;

// ============================================================================
// 1. High-Performance FIPS 46-3 DES-ECB Implementation
// ============================================================================

static const uint8_t IP_TABLE[64] = {
    58, 50, 42, 34, 26, 18, 10,  2,
    60, 52, 44, 36, 28, 20, 12,  4,
    62, 54, 46, 38, 30, 22, 14,  6,
    64, 56, 48, 40, 32, 24, 16,  8,
    57, 49, 41, 33, 25, 17,  9,  1,
    59, 51, 43, 35, 27, 19, 11,  3,
    61, 53, 45, 37, 29, 21, 13,  5,
    63, 55, 47, 39, 31, 23, 15,  7
};

static const uint8_t FP_TABLE[64] = {
    40,  8, 48, 16, 56, 24, 64, 32,
    39,  7, 47, 15, 55, 23, 63, 31,
    38,  6, 46, 14, 54, 22, 62, 30,
    37,  5, 45, 13, 53, 21, 61, 29,
    36,  4, 44, 12, 52, 20, 60, 28,
    35,  3, 43, 11, 51, 19, 59, 27,
    34,  2, 42, 10, 50, 18, 58, 26,
    33,  1, 41,  9, 49, 17, 57, 25
};

static const uint8_t PC1_TABLE[56] = {
    57, 49, 41, 33, 25, 17,  9,
     1, 58, 50, 42, 34, 26, 18,
    10,  2, 59, 51, 43, 35, 27,
    19, 11,  3, 60, 52, 44, 36,
    63, 55, 47, 39, 31, 23, 15,
     7, 62, 54, 46, 38, 30, 22,
    14,  6, 61, 53, 45, 37, 29,
    21, 13,  5, 28, 20, 12,  4
};

static const uint8_t PC2_TABLE[48] = {
    14, 17, 11, 24,  1,  5,
     3, 28, 15,  6, 21, 10,
    23, 19, 12,  4, 26,  8,
    16,  7, 27, 20, 13,  2,
    41, 52, 31, 37, 47, 55,
    30, 40, 51, 45, 33, 48,
    44, 49, 39, 56, 34, 53,
    46, 42, 50, 36, 29, 32
};

static const uint8_t SHIFT_SCHEDULE[16] = {
    1, 1, 2, 2, 2, 2, 2, 2, 1, 2, 2, 2, 2, 2, 2, 1
};

static const uint8_t E_TABLE[48] = {
    32,  1,  2,  3,  4,  5,
     4,  5,  6,  7,  8,  9,
     8,  9, 10, 11, 12, 13,
    12, 13, 14, 15, 16, 17,
    16, 17, 18, 19, 20, 21,
    20, 21, 22, 23, 24, 25,
    24, 25, 26, 27, 28, 29,
    28, 29, 30, 31, 32,  1
};

static const uint8_t S_BOXES[8][64] = {
    {
        14,  4, 13,  1,  2, 15, 11,  8,  3, 10,  6, 12,  5,  9,  0,  7,
         0, 15,  7,  4, 14,  2, 13,  1, 10,  6, 12, 11,  9,  5,  3,  8,
         4,  1, 14,  8, 13,  6,  2, 11, 15, 12,  9,  7,  3, 10,  5,  0,
        15, 12,  8,  2,  4,  9,  1,  7,  5, 11,  3, 14, 10,  0,  6, 13
    },
    {
        15,  1,  8, 14,  6, 11,  3,  4,  9,  7,  2, 13, 12,  0,  5, 10,
         3, 13,  4,  7, 15,  2,  8, 14, 12,  0,  1, 10,  6,  9, 11,  5,
         0, 14,  7, 11, 10,  4, 13,  1,  5,  8, 12,  6,  9,  3,  2, 15,
        13,  8, 10,  1,  3, 15,  4,  2, 11,  6,  7, 12,  0,  5, 14,  9
    },
    {
        10,  0,  9, 14,  6,  3, 15,  5,  1, 13, 12,  7, 11,  4,  2,  8,
        13,  7,  0,  9,  3,  4,  6, 10,  2,  8,  5, 14, 12, 11, 15,  1,
        13,  6,  4,  9,  8, 15,  3,  0, 11,  1,  2, 12,  5, 10, 14,  7,
         1, 10, 13,  0,  6,  9,  8,  7,  4, 15, 14,  3, 11,  5,  2, 12
    },
    {
         7, 13, 14,  3,  0,  6,  9, 10,  1,  2,  8,  5, 11, 12,  4, 15,
        13,  8, 11,  5,  6, 15,  0,  3,  4,  7,  2, 12,  1, 10, 14,  9,
        10,  6,  9,  0, 12, 11,  7, 13, 15,  1,  3, 14,  5,  2,  8,  4,
         3, 15,  0,  6, 10,  1, 13,  8,  9,  4,  5, 11, 12,  7,  2, 14
    },
    {
         2, 12,  4,  1,  7, 10, 11,  6,  8,  5,  3, 15, 13,  0, 14,  9,
        14, 11,  2, 12,  4,  7, 13,  1,  5,  0, 15, 10,  3,  9,  8,  6,
         4,  2,  1, 11, 10, 13,  7,  8, 15,  9, 12,  5,  6,  3,  0, 14,
        11,  8, 12,  7,  1, 14,  2, 13,  6, 15,  0,  9, 10,  4,  5,  3
    },
    {
        12,  1, 10, 15,  9,  2,  6,  8,  0, 13,  3,  4, 14,  7,  5, 11,
        10, 15,  4,  2,  7, 12,  9,  5,  6,  1, 13, 14,  0, 11,  3,  8,
         9, 14, 15,  5,  2,  8, 12,  3,  7,  0,  4, 10,  1, 13, 11,  6,
         4,  3,  2, 12,  9,  5, 15, 10, 11, 14,  1,  7,  6,  0,  8, 13
    },
    {
         4, 11,  2, 14, 15,  0,  8, 13,  3, 12,  9,  7,  5, 10,  6,  1,
        13,  0, 11,  7,  4,  9,  1, 10, 14,  3,  5, 12,  2, 15,  8,  6,
         1,  4, 11, 13, 12,  3,  7, 14, 10, 15,  6,  8,  0,  5,  9,  2,
         6, 11, 13,  8,  1,  4, 10,  7,  9,  5,  0, 15, 14,  2,  3, 12
    },
    {
        13,  2,  8,  4,  6, 15, 11,  1, 10,  9,  3, 14,  5,  0, 12,  7,
         1, 15, 13,  8, 10,  3,  7,  4, 12,  5,  6, 11,  0, 14,  9,  2,
         7, 11,  4,  1,  9, 12, 14,  2,  0,  6, 10, 13, 15,  3,  5,  8,
         2,  1, 14,  7,  4, 10,  8, 13, 15, 12,  9,  0,  3,  5,  6, 11
    }
};

static const uint8_t P_TABLE[32] = {
    16,  7, 20, 21,
    29, 12, 28, 17,
     1, 15, 23, 26,
     5, 18, 31, 10,
     2,  8, 24, 14,
    32, 27,  3,  9,
    19, 13, 30,  6,
    22, 11,  4, 25
};

static inline uint64_t permute(uint64_t in, const uint8_t* table, size_t out_len) {
    uint64_t out = 0;
    for (size_t i = 0; i < out_len; ++i) {
        if ((in >> (64 - table[i])) & 1) {
            out |= (1ULL << (63 - i));
        }
    }
    return out;
}

static void des_key_schedule(uint64_t key64, uint64_t subkeys[16]) {
    // 56-bit permutation via PC1
    uint64_t pc1 = 0;
    for (size_t i = 0; i < 56; ++i) {
        if ((key64 >> (64 - PC1_TABLE[i])) & 1) {
            pc1 |= (1ULL << (55 - i));
        }
    }

    uint32_t c = (uint32_t)((pc1 >> 28) & 0x0FFFFFFF);
    uint32_t d = (uint32_t)(pc1 & 0x0FFFFFFF);

    for (int round = 0; round < 16; ++round) {
        int shift = SHIFT_SCHEDULE[round];
        c = ((c << shift) | (c >> (28 - shift))) & 0x0FFFFFFF;
        d = ((d << shift) | (d >> (28 - shift))) & 0x0FFFFFFF;

        uint64_t cd = (((uint64_t)c) << 28) | d;
        uint64_t k = 0;
        for (size_t i = 0; i < 48; ++i) {
            if ((cd >> (56 - PC2_TABLE[i])) & 1) {
                k |= (1ULL << (47 - i));
            }
        }
        subkeys[round] = k;
    }
}

static uint32_t des_f(uint32_t r, uint64_t subkey) {
    // Expand 32-bit R to 48-bit using E table
    uint64_t er = 0;
    for (size_t i = 0; i < 48; ++i) {
        if ((r >> (32 - E_TABLE[i])) & 1) {
            er |= (1ULL << (47 - i));
        }
    }

    uint64_t x = er ^ subkey;
    uint32_t s_out = 0;

    for (int i = 0; i < 8; ++i) {
        int shift = 42 - 6 * i;
        uint8_t chunk = (uint8_t)((x >> shift) & 0x3F);
        uint8_t row = (uint8_t)(((chunk & 0x20) >> 4) | (chunk & 0x01));
        uint8_t col = (uint8_t)((chunk >> 1) & 0x0F);
        uint8_t val = S_BOXES[i][row * 16 + col];
        s_out = (s_out << 4) | (val & 0x0F);
    }

    // Permutation P
    uint32_t p_out = 0;
    for (size_t i = 0; i < 32; ++i) {
        if ((s_out >> (32 - P_TABLE[i])) & 1) {
            p_out |= (1U << (31 - i));
        }
    }
    return p_out;
}

static uint64_t des_decrypt_block(uint64_t block, const uint64_t subkeys[16]) {
    uint64_t ip = permute(block, IP_TABLE, 64);
    uint32_t l = (uint32_t)(ip >> 32);
    uint32_t r = (uint32_t)(ip & 0xFFFFFFFF);

    // Decrypt uses subkeys in reverse order: 15 down to 0
    for (int round = 15; round >= 0; --round) {
        uint32_t next_l = r;
        uint32_t next_r = l ^ des_f(r, subkeys[round]);
        l = next_l;
        r = next_r;
    }

    uint64_t pre_fp = (((uint64_t)r) << 32) | l;
    return permute(pre_fp, FP_TABLE, 64);
}

// Fast Base64 Decoder
static bool base64_decode(const std::string& in, std::vector<uint8_t>& out) {
    static const int B64_INDEX[256] = {
        -1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,
        -1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,
        -1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,62,-1,-1,-1,63,
        52,53,54,55,56,57,58,59,60,61,-1,-1,-1, 0,-1,-1,
        -1, 0, 1, 2, 3, 4, 5, 6, 7, 8, 9,10,11,12,13,14,
        15,16,17,18,19,20,21,22,23,24,25,-1,-1,-1,-1,-1,
        -1,26,27,28,29,30,31,32,33,34,35,36,37,38,39,40,
        41,42,43,44,45,46,47,48,49,50,51,-1,-1,-1,-1,-1
    };

    out.clear();
    out.reserve((in.size() * 3) / 4);

    int val = 0, valb = -8;
    for (unsigned char c : in) {
        if (c == '=') break;
        int idx = B64_INDEX[c];
        if (idx == -1) continue; // skip whitespace
        val = (val << 6) | idx;
        valb += 6;
        if (valb >= 0) {
            out.push_back((uint8_t)((val >> valb) & 0xFF));
            valb -= 8;
        }
    }
    return true;
}

// ============================================================================
// Public C API Implementations
// ============================================================================

extern "C" {

int harmonix_des_decrypt(const char* encrypted_b64, const char* key_str, char** out_plain) {
    if (!encrypted_b64 || !key_str || !out_plain) return -1;
    *out_plain = nullptr;

    std::string enc(encrypted_b64);
    // Trim whitespace
    enc.erase(0, enc.find_first_not_of(" \t\n\r"));
    enc.erase(enc.find_last_not_of(" \t\n\r") + 1);

    if (enc.empty()) return -2;

    // Passthrough if already plain URL
    if (enc.rfind("http://", 0) == 0 || enc.rfind("https://", 0) == 0) {
        *out_plain = (char*)malloc(enc.size() + 1);
        if (!*out_plain) return -3;
        std::memcpy(*out_plain, enc.c_str(), enc.size() + 1);
        return 0;
    }

    std::vector<uint8_t> cipher;
    if (!base64_decode(enc, cipher) || cipher.empty() || cipher.size() % 8 != 0) {
        return -4;
    }

    if (std::strlen(key_str) < 8) return -5;

    // Pack 8-byte key into uint64_t big-endian
    uint64_t key64 = 0;
    for (int i = 0; i < 8; ++i) {
        key64 = (key64 << 8) | (uint8_t)key_str[i];
    }

    uint64_t subkeys[16];
    des_key_schedule(key64, subkeys);

    std::string plain;
    plain.reserve(cipher.size());

    for (size_t i = 0; i < cipher.size(); i += 8) {
        uint64_t block = 0;
        for (int j = 0; j < 8; ++j) {
            block = (block << 8) | cipher[i + j];
        }
        uint64_t dec = des_decrypt_block(block, subkeys);
        for (int j = 7; j >= 0; --j) {
            char ch = (char)((dec >> (j * 8)) & 0xFF);
            // Filter control characters (0x00 - 0x1F, 0x7F) matching regex /[\x00-\x1F\x7F]/
            if ((unsigned char)ch >= 32 && (unsigned char)ch != 127) {
                plain.push_back(ch);
            }
        }
    }

    // Trim trailing and leading whitespace
    plain.erase(0, plain.find_first_not_of(" \t\n\r"));
    plain.erase(plain.find_last_not_of(" \t\n\r") + 1);

    if (plain.empty() || (plain.rfind("http://", 0) != 0 && plain.rfind("https://", 0) != 0)) {
        return -6;
    }

    *out_plain = (char*)malloc(plain.size() + 1);
    if (!*out_plain) return -7;
    std::memcpy(*out_plain, plain.c_str(), plain.size() + 1);
    return 0;
}

int harmonix_scan_directory(const char* dir_path, char** out_json) {
    if (!dir_path || !out_json) return -1;
    *out_json = nullptr;

    fs::path target(dir_path);
    if (!fs::exists(target) || !fs::is_directory(target)) {
        std::string empty = "[]";
        *out_json = (char*)malloc(empty.size() + 1);
        if (*out_json) std::memcpy(*out_json, empty.c_str(), empty.size() + 1);
        return 0;
    }

    std::ostringstream ss;
    ss << "[";
    bool first = true;

    try {
        for (const auto& entry : fs::directory_iterator(target)) {
            if (!entry.is_regular_file()) continue;

            auto ext = entry.path().extension().string();
            std::transform(ext.begin(), ext.end(), ext.begin(), ::tolower);

            if (ext == ".mp3" || ext == ".m4a" || ext == ".aac" ||
                ext == ".flac" || ext == ".wav" || ext == ".ogg") {

                std::string filename = entry.path().stem().string();
                std::string full_path = entry.path().string();

                std::string artist = "Local Artist";
                std::string title = filename;

                size_t delim = filename.find(" - ");
                if (delim != std::string::npos) {
                    artist = filename.substr(0, delim);
                    title = filename.substr(delim + 3);
                }

                // Escape JSON strings
                auto json_escape = [](const std::string& s) {
                    std::string res;
                    res.reserve(s.size() + 10);
                    for (char c : s) {
                        if (c == '"') res += "\\\"";
                        else if (c == '\\') res += "\\\\";
                        else if (c == '\b') res += "\\b";
                        else if (c == '\f') res += "\\f";
                        else if (c == '\n') res += "\\n";
                        else if (c == '\r') res += "\\r";
                        else if (c == '\t') res += "\\t";
                        else res += c;
                    }
                    return res;
                };

                if (!first) ss << ",";
                first = false;

                ss << "{"
                   << "\"id\":\"local_" << std::hash<std::string>{}(full_path) << "\","
                   << "\"title\":\"" << json_escape(title) << "\","
                   << "\"artist\":\"" << json_escape(artist) << "\","
                   << "\"album\":\"Local Music\","
                   << "\"source\":\"local\","
                   << "\"localPath\":\"" << json_escape(full_path) << "\""
                   << "}";
            }
        }
    } catch (...) {
        // Safe graceful fallback on directory read permission issues
    }

    ss << "]";
    std::string json_str = ss.str();

    *out_json = (char*)malloc(json_str.size() + 1);
    if (!*out_json) return -2;
    std::memcpy(*out_json, json_str.c_str(), json_str.size() + 1);
    return 0;
}

int harmonix_calculate_biquad(
    int filter_type,
    double frequency,
    double sample_rate,
    double q,
    double gain_db,
    double* out_coeffs
) {
    if (!out_coeffs || sample_rate <= 0.0 || frequency <= 0.0 || q <= 0.0) return -1;

    const double PI = 3.14159265358979323846;
    double w0 = 2.0 * PI * frequency / sample_rate;
    double cos_w0 = std::cos(w0);
    double sin_w0 = std::sin(w0);
    double a = std::pow(10.0, gain_db / 40.0); // A = 10^(dBgain/40) for shelving/peaking
    double alpha = sin_w0 / (2.0 * q);

    double b0 = 0.0, b1 = 0.0, b2 = 0.0;
    double a0 = 1.0, a1 = 0.0, a2 = 0.0;

    if (filter_type == 0) {
        // Peaking EQ
        b0 = 1.0 + alpha * a;
        b1 = -2.0 * cos_w0;
        b2 = 1.0 - alpha * a;
        a0 = 1.0 + alpha / a;
        a1 = -2.0 * cos_w0;
        a2 = 1.0 - alpha / a;
    } else if (filter_type == 1) {
        // Low Shelf (Bass Boost)
        double sqrt_a = std::sqrt(a);
        double two_sqrt_a_alpha = 2.0 * sqrt_a * alpha;

        b0 = a * ((a + 1.0) - (a - 1.0) * cos_w0 + two_sqrt_a_alpha);
        b1 = 2.0 * a * ((a - 1.0) - (a + 1.0) * cos_w0);
        b2 = a * ((a + 1.0) - (a - 1.0) * cos_w0 - two_sqrt_a_alpha);
        a0 = (a + 1.0) + (a - 1.0) * cos_w0 + two_sqrt_a_alpha;
        a1 = -2.0 * ((a - 1.0) + (a + 1.0) * cos_w0);
        a2 = (a + 1.0) + (a - 1.0) * cos_w0 - two_sqrt_a_alpha;
    } else if (filter_type == 2) {
        // High Shelf (Treble Boost)
        double sqrt_a = std::sqrt(a);
        double two_sqrt_a_alpha = 2.0 * sqrt_a * alpha;

        b0 = a * ((a + 1.0) + (a - 1.0) * cos_w0 + two_sqrt_a_alpha);
        b1 = -2.0 * a * ((a - 1.0) + (a + 1.0) * cos_w0);
        b2 = a * ((a + 1.0) + (a - 1.0) * cos_w0 - two_sqrt_a_alpha);
        a0 = (a + 1.0) - (a - 1.0) * cos_w0 + two_sqrt_a_alpha;
        a1 = 2.0 * ((a - 1.0) - (a + 1.0) * cos_w0);
        a2 = (a + 1.0) - (a - 1.0) * cos_w0 - two_sqrt_a_alpha;
    } else {
        return -2;
    }

    // Normalize by a0
    out_coeffs[0] = b0 / a0;
    out_coeffs[1] = b1 / a0;
    out_coeffs[2] = b2 / a0;
    out_coeffs[3] = a1 / a0;
    out_coeffs[4] = a2 / a0;

    return 0;
}

void harmonix_free_string(char* ptr) {
    if (ptr) {
        std::free(ptr);
    }
}

} // extern "C"
