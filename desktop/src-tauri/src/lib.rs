pub mod accel;
pub mod commands;
pub mod error;

use tauri::Manager;
use tracing_subscriber::{layer::SubscriberExt, util::SubscriberInitExt};

pub fn run() {
    tracing_subscriber::registry()
        .with(
            tracing_subscriber::EnvFilter::try_from_default_env()
                .unwrap_or_else(|_| "info,harmonix_desktop=debug".into()),
        )
        .with(tracing_subscriber::fmt::layer())
        .init();

    tracing::info!("Initializing Harmonix Desktop (Rust & C++ Accelerated Engine)");

    let mut builder = tauri::Builder::default();
    #[cfg(desktop)]
    {
        builder = builder.plugin(tauri_plugin_single_instance::init(|app, _args, _cwd| {
            if let Some(window) = app.get_webview_window("main") {
                let _ = window.set_focus();
            }
        }));
    }

    builder
        .plugin(tauri_plugin_dialog::init())
        .plugin(tauri_plugin_fs::init())
        .plugin(tauri_plugin_notification::init())
        .plugin(tauri_plugin_shell::init())
        .plugin(tauri_plugin_process::init())
        .plugin(tauri_plugin_http::init())
        .plugin(tauri_plugin_deep_link::init())
        .invoke_handler(tauri::generate_handler![
            // Window controls
            commands::window_minimize,
            commands::window_maximize,
            commands::window_close,
            commands::window_is_maximized,
            // Persistent session / auth
            // Offline track downloader
            commands::download_track,
            // C++ native local audio scanner
            commands::scan_local_directory,
            // C++ SIMD DES-ECB crypto acceleration
            commands::crypto_decrypt_saavn,
            commands::crypto_decrypt_batch,
            // C++ digital audio biquad DSP
            commands::equalizer_calculate_biquad,
            // Auto-updater
            commands::check_for_updates,
            commands::download_update,
            commands::install_update,
            commands::open_release_page,
        ])
        .setup(|app| {
            if let Some(window) = app.get_webview_window("main") {
                tracing::info!("Main webview window established");
                let _ = window.show();
            }
            Ok(())
        })
        .run(tauri::generate_context!())
        .expect("error while running Harmonix desktop application");
}
