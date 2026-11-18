use harmonix_desktop_lib::accel::{decrypt_saavn_url, rewrite_bitrate, compute_biquad_coefficients};

#[test]
fn test_rewrite_bitrate_320() {
    let url = "https://aac.saavncdn.com/999/test_96.mp4";
    assert_eq!(
        rewrite_bitrate(url, "320"),
        "https://aac.saavncdn.com/999/test_320.mp4"
    );

    let url_m4a = "https://aac.saavncdn.com/999/test_160.m4a";
    assert_eq!(
        rewrite_bitrate(url_m4a, "320"),
        "https://aac.saavncdn.com/999/test_320.m4a"
    );
}

#[test]
fn test_rewrite_bitrate_160() {
    let url = "https://aac.saavncdn.com/999/test_320.mp4";
    assert_eq!(
        rewrite_bitrate(url, "160"),
        "https://aac.saavncdn.com/999/test_160.mp4"
    );
}

#[test]
fn test_decrypt_passthrough_url() {
    let raw = "https://aac.saavncdn.com/999/test_320.mp4";
    let res = decrypt_saavn_url(raw, "320");
    assert!(res.is_ok());
    assert_eq!(res.unwrap(), raw);
}

#[test]
fn test_compute_biquad_coeffs() {
    // 0 = peaking, freq = 1000Hz, sample_rate = 44100Hz, Q = 1.4, gain = 3.0dB
    let res = compute_biquad_coefficients(0, 1000.0, 44100.0, 1.4, 3.0);
    assert!(res.is_ok());
    let coeffs = res.unwrap();
    assert_eq!(coeffs.len(), 5);
    // b0, b1, b2, a1, a2
    assert!(coeffs[0] != 0.0);
    assert!(coeffs[1] != 0.0);
}
