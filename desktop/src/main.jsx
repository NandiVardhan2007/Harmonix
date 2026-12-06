import React from 'react';
import ReactDOM from 'react-dom/client';
import App from './App';
import { ThemeProvider } from './context/ThemeContext';
import { PlayerProvider } from './context/PlayerContext';
import { AuthProvider } from './context/AuthContext';
import { initDesktopBridge } from './services/desktopBridge';
import './index.css';

// Initialize native Rust/Tauri & C++ accelerated bridge before registering auth callbacks.
initDesktopBridge().finally(() => {
  ReactDOM.createRoot(document.getElementById('root')).render(
    <React.StrictMode>
      <AuthProvider>
        <ThemeProvider>
          <PlayerProvider>
            <App />
          </PlayerProvider>
        </ThemeProvider>
      </AuthProvider>
    </React.StrictMode>
  );
});
