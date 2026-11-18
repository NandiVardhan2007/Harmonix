use crate::accel::compute_biquad_coefficients;
use serde::Serialize;

#[derive(Serialize, Debug)]
#[serde(rename_all = "camelCase")]
pub struct BiquadResult {
    pub success: bool,
    pub coefficients: Option<[f64; 5]>,
    pub error: Option<String>,
}

#[tauri::command]
pub fn equalizer_calculate_biquad(
    filter_type: i32,
    frequency: f64,
    sample_rate: f64,
    q: f64,
    gain_db: f64,
) -> BiquadResult {
    match compute_biquad_coefficients(filter_type, frequency, sample_rate, q, gain_db) {
        Ok(coeffs) => BiquadResult {
            success: true,
            coefficients: Some(coeffs),
            error: None,
        },
        Err(e) => BiquadResult {
            success: false,
            coefficients: None,
            error: Some(e.to_string()),
        },
    }
}
