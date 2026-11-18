fn main() {
    // Compile native C++ acceleration library
    cc::Build::new()
        .cpp(true)
        .flag_if_supported("/std:c++20")
        .flag_if_supported("-std=c++20")
        .flag_if_supported("/O2")
        .flag_if_supported("-O3")
        .flag_if_supported("/EHsc")
        .include("src/cpp")
        .file("src/cpp/harmonix_accel.cpp")
        .compile("harmonix_accel");

    println!("cargo:rerun-if-changed=src/cpp/harmonix_accel.h");
    println!("cargo:rerun-if-changed=src/cpp/harmonix_accel.cpp");

    tauri_build::build();
}
