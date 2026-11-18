use std::fs;
use std::path::PathBuf;
use serde::{Deserialize, Serialize};
use tauri::AppHandle;
use tauri_plugin_notification::NotificationExt;

#[derive(Deserialize, Debug)]
#[serde(rename_all = "camelCase")]
pub struct DownloadTrackPayload {
    pub title: Option<String>,
    pub artist: Option<String>,
    pub stream_url: Option<String>,
}

#[derive(Deserialize, Debug)]
#[serde(rename_all = "camelCase")]
pub struct DownloadParams {
    pub track: DownloadTrackPayload,
    pub lrc_text: Option<String>,
    pub target_folder: Option<String>,
}

#[derive(Serialize, Debug)]
pub struct DownloadResult {
    pub success: bool,
    pub path: Option<String>,
    pub error: Option<String>,
}

fn sanitize_filename(name: &str) -> String {
    name.chars()
        .map(|c| match c {
            '/' | '\\' | '?' | '%' | '*' | ':' | '|' | '"' | '<' | '>' => '_',
            _ => c,
        })
        .collect()
}

#[tauri::command]
pub async fn download_track(app: AppHandle, params: DownloadParams) -> DownloadResult {
    let stream_url = match &params.track.stream_url {
        Some(url) if !url.trim().is_empty() => url.trim(),
        _ => {
            return DownloadResult {
                success: false,
                path: None,
                error: Some("No stream URL available".to_string()),
            }
        }
    };

    let title = params.track.title.as_deref().unwrap_or("Track");
    let artist = params.track.artist.as_deref().unwrap_or("Unknown");

    let safe_title = sanitize_filename(title);
    let safe_artist = sanitize_filename(artist);
    let base_name = format!("{safe_artist} - {safe_title}");
    let base_name = if base_name.len() > 100 {
        &base_name[..100]
    } else {
        &base_name
    };

    // Determine target directory
    let download_dir = if let Some(target) = &params.target_folder {
        let p = PathBuf::from(target);
        if p.exists() {
            p
        } else {
            directories::UserDirs::new()
                .and_then(|u| u.audio_dir().map(|a| a.join("Harmonix")))
                .unwrap_or_else(|| PathBuf::from("Harmonix"))
        }
    } else {
        directories::UserDirs::new()
            .and_then(|u| u.audio_dir().map(|a| a.join("Harmonix")))
            .unwrap_or_else(|| PathBuf::from("Harmonix"))
    };

    if let Err(e) = fs::create_dir_all(&download_dir) {
        return DownloadResult {
            success: false,
            path: None,
            error: Some(format!("Failed to create download directory: {e}")),
        };
    }

    let audio_path = download_dir.join(format!("{base_name}.m4a"));
    let lrc_path = download_dir.join(format!("{base_name}.lrc"));

    // Download audio stream using reqwest (auto-follows redirects)
    let client = reqwest::Client::builder()
        .user_agent("Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/128.0.0.0 Safari/537.36")
        .build();

    let client = match client {
        Ok(c) => c,
        Err(e) => {
            return DownloadResult {
                success: false,
                path: None,
                error: Some(format!("Failed to create HTTP client: {e}")),
            }
        }
    };

    let response = match client.get(stream_url).send().await {
        Ok(r) => r,
        Err(e) => {
            return DownloadResult {
                success: false,
                path: None,
                error: Some(format!("Network download request failed: {e}")),
            }
        }
    };

    if !response.status().is_success() {
        return DownloadResult {
            success: false,
            path: None,
            error: Some(format!("HTTP error status: {}", response.status())),
        };
    }

    let bytes = match response.bytes().await {
        Ok(b) => b,
        Err(e) => {
            return DownloadResult {
                success: false,
                path: None,
                error: Some(format!("Failed to read stream bytes: {e}")),
            }
        }
    };

    if let Err(e) = fs::write(&audio_path, &bytes) {
        return DownloadResult {
            success: false,
            path: None,
            error: Some(format!("Failed to write audio file: {e}")),
        };
    }

    // Save LRC lyrics if provided
    if let Some(lrc) = &params.lrc_text {
        if !lrc.trim().is_empty() {
            let _ = fs::write(&lrc_path, lrc);
        }
    }

    // Send native desktop notification
    let _ = app
        .notification()
        .builder()
        .title("Download Complete")
        .body(format!("{title} by {artist}"))
        .show();

    DownloadResult {
        success: true,
        path: Some(audio_path.to_string_lossy().to_string()),
        error: None,
    }
}
