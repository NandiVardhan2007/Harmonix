cmake_minimum_required(VERSION 3.22.1)
project("harmonix_security")

add_library(
    harmonix_security
    SHARED
    security_guard.cpp
)

find_library(log-lib log)

target_link_libraries(
    harmonix_security
    ${log-lib}
)

# Strip all symbols, enable O3, hide symbols by default
target_compile_options(
    harmonix_security
    PRIVATE
    -O3
    -fvisibility=hidden
    -fvisibility-inlines-hidden
    -fdata-sections
    -ffunction-sections
)

target_link_options(
    harmonix_security
    PRIVATE
    -Wl,--gc-sections
    -Wl,--strip-all
    -Wl,--exclude-libs,ALL
)

# ── Audiophile Native Audio Engine (AutoMix & 15-Band Parametric EQ) ───
add_library(
    harmonix_audio
    SHARED
    audio_bridge.cpp
    automix/LinkwitzRileyCrossover.cpp
    eq/ParametricEq.cpp
)

target_link_libraries(
    harmonix_audio
    ${log-lib}
)

target_compile_options(
    harmonix_audio
    PRIVATE
    -O3
    -std=c++20
)
