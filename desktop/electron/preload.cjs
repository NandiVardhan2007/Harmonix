const { contextBridge, ipcRenderer } = require('electron');

contextBridge.exposeInMainWorld('harmonixDesktop', {
  // Auth & Session
  getPersistentSessionId: () => ipcRenderer.invoke('auth:getPersistentSessionId'),
  resetPersistentSessionId: () => ipcRenderer.invoke('auth:resetPersistentSessionId'),

  // Window controls
  minimize: () => ipcRenderer.invoke('window:minimize'),
  maximize: () => ipcRenderer.invoke('window:maximize'),
  close: () => ipcRenderer.invoke('window:close'),
  isMaximized: () => ipcRenderer.invoke('window:isMaximized'),
  onMaximizedChange: (callback) => {
    const handler = (event, isMax) => callback(isMax);
    ipcRenderer.on('window:maximized-change', handler);
    return () => ipcRenderer.removeListener('window:maximized-change', handler);
  },
  getPlatform: () => process.platform,
  setAppLogo: (logoFile) => ipcRenderer.invoke('app:setLogo', logoFile),

  // Dialogs
  chooseFolder: () => ipcRenderer.invoke('dialog:chooseFolder'),

  // Downloads
  downloadTrack: (params) => ipcRenderer.invoke('download:track', params),

  // Updates
  checkForUpdates: () => ipcRenderer.invoke('update:check'),
  downloadUpdate: (downloadUrl) => ipcRenderer.invoke('update:download', downloadUrl),
  installUpdate: (filePath) => ipcRenderer.invoke('update:install', filePath),
  openReleasePage: (url) => ipcRenderer.invoke('update:openReleasePage', url),
  onUpdateProgress: (callback) => {
    const handler = (event, data) => callback(data);
    ipcRenderer.on('update:download-progress', handler);
    return () => ipcRenderer.removeListener('update:download-progress', handler);
  },

  // Local music
  scanLocalDirectory: (folderPath) => ipcRenderer.invoke('local:scanDirectory', folderPath),

  // OS Media Keys (Play/Pause, Next, Prev, Stop)
  onMediaKey: (callback) => {
    const handler = (event, action) => callback(action);
    ipcRenderer.on('media-key', handler);
    return () => ipcRenderer.removeListener('media-key', handler);
  },
});
