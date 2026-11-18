use crate::accel::scan_local_directory_native;
use serde_json::Value;
use std::path::PathBuf;

#[tauri::command]
pub fn scan_local_directory(folder_path: Option<String>) -> Result<Value, String> {
    let dir = match folder_path {
        Some(ref p) if !p.trim().is_empty() => PathBuf::from(p),
        _ => directories::UserDirs::new()
            .and_then(|u| u.audio_dir().map(|a| a.to_path_buf()))
            .unwrap_or_else(|| PathBuf::from(".")),
    };

    let dir_str = dir.to_string_lossy();
    let json_str = scan_local_directory_native(&dir_str).map_err(|e| e.to_string())?;

    let parsed: Value = serde_json::from_str(&json_str).map_err(|e| e.to_string())?;
    Ok(parsed)
}
