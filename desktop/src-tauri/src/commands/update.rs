use serde::{Deserialize, Serialize};
use std::fs::File;
use std::io::Write;
use std::path::PathBuf;
use std::process::Command;
use tauri::{AppHandle, Emitter};

const GITHUB_REPO_OWNER: &str = "NandiVardhan2007";
const GITHUB_REPO_NAME: &str = "Harmonix-Releases";

#[derive(Serialize, Debug)]
#[serde(rename_all = "camelCase")]
pub struct UpdateCheckResult {
    pub success: bool,
    pub has_update: bool,
    pub current_version: String,
    pub latest_version: String,
    pub title: String,
    pub release_notes: String,
    pub html_url: String,
    pub published_at: Option<String>,
    pub download_url: String,
    pub file_name: String,
    pub file_size: u64,
    pub error: Option<String>,
}

#[derive(Deserialize, Debug)]
struct GitHubAsset {
    name: String,
    browser_download_url: String,
    size: u64,
}

#[derive(Deserialize, Debug)]
struct GitHubRelease {
    tag_name: String,
    name: Option<String>,
    body: Option<String>,
    html_url: String,
    published_at: Option<String>,
    assets: Vec<GitHubAsset>,
}

#[derive(Serialize, Clone)]
#[serde(rename_all = "camelCase")]
pub struct DownloadProgressEvent {
    pub percent: u32,
    pub transferred: u64,
    pub total: u64,
}

fn compare_versions(v1: &str, v2: &str) -> i32 {
    let parse_parts = |v: &str| -> Vec<u32> {
        v.trim_start_matches('v')
            .split('.')
            .map(|s| s.parse::<u32>().unwrap_or(0))
            .collect()
    };

    let p1 = parse_parts(v1);
    let p2 = parse_parts(v2);

    let max_len = p1.len().max(p2.len());
    for i in 0..max_len {
        let num1 = p1.get(i).copied().unwrap_or(0);
        let num2 = p2.get(i).copied().unwrap_or(0);
        if num1 > num2 {
            return 1;
        }
        if num1 < num2 {
            return -1;
        }
    }
    0
}

#[tauri::command]
pub async fn check_for_updates() -> UpdateCheckResult {
    let current_version = env!("CARGO_PKG_VERSION").to_string();
    let api_url = format!(
        "https://api.github.com/repos/{GITHUB_REPO_OWNER}/{GITHUB_REPO_NAME}/releases/latest"
    );

    let client = reqwest::Client::builder()
        .user_agent("Harmonix-Desktop-App")
        .build();

    let client = match client {
        Ok(c) => c,
        Err(e) => {
            return UpdateCheckResult {
                success: false,
                has_update: false,
                current_version: current_version.clone(),
                latest_version: current_version,
                title: String::new(),
                release_notes: String::new(),
                html_url: String::new(),
                published_at: None,
                download_url: String::new(),
                file_name: String::new(),
                file_size: 0,
                error: Some(e.to_string()),
            }
        }
    };

    let response = match client
        .get(&api_url)
        .header("Accept", "application/vnd.github.v3+json")
        .send()
        .await
    {
        Ok(res) if res.status().is_success() => res,
        Ok(res) => {
            return UpdateCheckResult {
                success: false,
                has_update: false,
                current_version: current_version.clone(),
                latest_version: current_version,
                title: String::new(),
                release_notes: String::new(),
                html_url: String::new(),
                published_at: None,
                download_url: String::new(),
                file_name: String::new(),
                file_size: 0,
                error: Some(format!("GitHub API status: {}", res.status())),
            }
        }
        Err(e) => {
            return UpdateCheckResult {
                success: false,
                has_update: false,
                current_version: current_version.clone(),
                latest_version: current_version,
                title: String::new(),
                release_notes: String::new(),
                html_url: String::new(),
                published_at: None,
                download_url: String::new(),
                file_name: String::new(),
                file_size: 0,
                error: Some(e.to_string()),
            }
        }
    };

    let release: GitHubRelease = match response.json().await {
        Ok(rel) => rel,
        Err(e) => {
            return UpdateCheckResult {
                success: false,
                has_update: false,
                current_version: current_version.clone(),
                latest_version: current_version,
                title: String::new(),
                release_notes: String::new(),
                html_url: String::new(),
                published_at: None,
                download_url: String::new(),
                file_name: String::new(),
                file_size: 0,
                error: Some(e.to_string()),
            }
        }
    };

    let latest_tag = release.tag_name.trim().trim_start_matches('v');
    let has_update = compare_versions(latest_tag, &current_version) > 0;

    let target_asset = release.assets.iter().find(|a| {
        #[cfg(target_os = "windows")]
        {
            a.name.ends_with(".exe") && (a.name.contains("Setup") || a.name.starts_with("Harmonix"))
        }
        #[cfg(target_os = "linux")]
        {
            a.name.ends_with(".AppImage") || a.name.ends_with(".deb")
        }
        #[cfg(not(any(target_os = "windows", target_os = "linux")))]
        {
            a.name.ends_with(".zip") || a.name.ends_with(".dmg")
        }
    });

    let (download_url, file_name, file_size) = match target_asset {
        Some(a) => (a.browser_download_url.clone(), a.name.clone(), a.size),
        None => (String::new(), String::new(), 0),
    };

    UpdateCheckResult {
        success: true,
        has_update,
        current_version,
        latest_version: latest_tag.to_string(),
        title: release.name.unwrap_or_else(|| format!("Harmonix v{latest_tag}")),
        release_notes: release.body.unwrap_or_else(|| "New features and performance improvements.".to_string()),
        html_url: release.html_url,
        published_at: release.published_at,
        download_url,
        file_name,
        file_size,
        error: None,
    }
}

#[tauri::command]
pub async fn download_update(app: AppHandle, download_url: String) -> Result<String, String> {
    if download_url.is_empty() {
        return Err("Download URL is empty".to_string());
    }

    let temp_dir = std::env::temp_dir();
    let file_name = download_url
        .split('?')
        .next()
        .and_then(|u| u.rsplit('/').next())
        .unwrap_or("Harmonix-Update.exe");
    let file_path: PathBuf = temp_dir.join(file_name);

    let client = reqwest::Client::builder()
        .user_agent("Harmonix-Desktop-App")
        .build()
        .map_err(|e| e.to_string())?;

    let mut response = client
        .get(&download_url)
        .send()
        .await
        .map_err(|e| e.to_string())?;

    let total = response.content_length().unwrap_or(0);
    let mut file = File::create(&file_path).map_err(|e| e.to_string())?;
    let mut transferred = 0u64;

    while let Some(chunk) = response.chunk().await.map_err(|e| e.to_string())? {
        file.write_all(&chunk).map_err(|e| e.to_string())?;
        transferred += chunk.len() as u64;

        if total > 0 {
            let percent = ((transferred as f64 / total as f64) * 100.0) as u32;
            let _ = app.emit(
                "update:download-progress",
                DownloadProgressEvent {
                    percent: percent.min(100),
                    transferred,
                    total,
                },
            );
        }
    }

    Ok(file_path.to_string_lossy().to_string())
}

#[tauri::command]
pub fn install_update(file_path: String) -> Result<(), String> {
    let path = PathBuf::from(&file_path);
    if !path.exists() {
        return Err("Installer file not found".to_string());
    }

    #[cfg(target_os = "windows")]
    {
        Command::new(&path)
            .args(["--updated", "/S", "--force-run"])
            .spawn()
            .map_err(|e| e.to_string())?;
    }

    #[cfg(target_os = "linux")]
    {
        if file_path.ends_with(".AppImage") {
            use std::os::unix::fs::PermissionsExt;
            let _ = std::fs::set_permissions(&path, std::fs::Permissions::from_mode(0o755));
            Command::new(&path).spawn().map_err(|e| e.to_string())?;
        } else if file_path.ends_with(".deb") {
            Command::new("xdg-open")
                .arg(&path)
                .spawn()
                .map_err(|e| e.to_string())?;
        }
    }

    std::process::exit(0);
}

#[tauri::command]
pub fn open_release_page(url: String) -> Result<(), String> {
    if url.starts_with("http://") || url.starts_with("https://") {
        #[cfg(target_os = "windows")]
        {
            let _ = Command::new("cmd").args(["/C", "start", "", &url]).spawn();
        }
        #[cfg(target_os = "linux")]
        {
            let _ = Command::new("xdg-open").arg(&url).spawn();
        }
        #[cfg(target_os = "macos")]
        {
            let _ = Command::new("open").arg(&url).spawn();
        }
    }
    Ok(())
}
