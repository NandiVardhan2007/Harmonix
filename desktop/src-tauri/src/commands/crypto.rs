use crate::accel::decrypt_saavn_url;
use serde::{Deserialize, Serialize};

#[derive(Serialize, Deserialize, Debug)]
#[serde(rename_all = "camelCase")]
pub struct DecryptResult {
    pub success: bool,
    pub url: Option<String>,
    pub error: Option<String>,
}

#[tauri::command]
pub fn crypto_decrypt_saavn(encrypted_url: String, bitrate: Option<String>) -> DecryptResult {
    let rate = bitrate.as_deref().unwrap_or("320");
    match decrypt_saavn_url(&encrypted_url, rate) {
        Ok(url) => DecryptResult {
            success: true,
            url: Some(url),
            error: None,
        },
        Err(e) => DecryptResult {
            success: false,
            url: None,
            error: Some(e.to_string()),
        },
    }
}

#[tauri::command]
pub fn crypto_decrypt_batch(items: Vec<(String, Option<String>)>) -> Vec<DecryptResult> {
    items
        .into_iter()
        .map(|(enc, bit)| crypto_decrypt_saavn(enc, bit))
        .collect()
}
