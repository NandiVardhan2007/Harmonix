use std::fs;
use tauri::{AppHandle, Manager};
use uuid::Uuid;

const SESSION_FILE: &str = "harmonix_session_id.txt";

#[tauri::command]
pub fn auth_get_persistent_session_id(app: AppHandle) -> Result<String, String> {
    let app_dir = app
        .path()
        .app_data_dir()
        .map_err(|e| e.to_string())?;

    fs::create_dir_all(&app_dir).map_err(|e| e.to_string())?;
    let session_path = app_dir.join(SESSION_FILE);

    if session_path.exists() {
        if let Ok(content) = fs::read_to_string(&session_path) {
            let trimmed = content.trim();
            if trimmed.len() > 5 {
                return Ok(trimmed.to_string());
            }
        }
    }

    let new_id = format!("hx_desk_{}", &Uuid::new_v4().simple().to_string()[..16]);
    fs::write(&session_path, &new_id).map_err(|e| e.to_string())?;
    Ok(new_id)
}

#[tauri::command]
pub fn auth_reset_persistent_session_id(app: AppHandle) -> Result<String, String> {
    let app_dir = app
        .path()
        .app_data_dir()
        .map_err(|e| e.to_string())?;

    fs::create_dir_all(&app_dir).map_err(|e| e.to_string())?;
    let session_path = app_dir.join(SESSION_FILE);

    let new_id = format!("hx_desk_{}", &Uuid::new_v4().simple().to_string()[..16]);
    fs::write(&session_path, &new_id).map_err(|e| e.to_string())?;
    Ok(new_id)
}
