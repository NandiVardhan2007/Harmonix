const { app, BrowserWindow, ipcMain, dialog, shell, Notification, session, Menu, Tray, nativeImage, globalShortcut } = require('electron');
const path = require('path');
const fs = require('fs');
const http = require('http');
const https = require('https');

// Set application identity for Windows System Media Transport Controls (SMTC) & Control Center
app.name = 'Harmonix';
app.setName('Harmonix');
if (process.platform === 'win32') {
  app.setAppUserModelId('com.harmonix.music');
}

// Enable Chromium features for Windows SMTC and OS MediaSession Service
app.commandLine.appendSwitch('enable-features', 'HardwareMediaKeyHandling,MediaSessionService');
app.commandLine.appendSwitch('autoplay-policy', 'no-user-gesture-required');
app.commandLine.appendSwitch('disable-background-timer-throttling');
app.commandLine.appendSwitch('disable-backgrounding-occluded-windows');
app.commandLine.appendSwitch('disable-renderer-backgrounding');

let mainWindow = null;
let tray = null;
let rpcClient = null;

const isDev = !app.isPackaged && process.env.NODE_ENV !== 'production';

const CHROME_USER_AGENT = 'Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/128.0.0.0 Safari/537.36';

const MIME_TYPES = {
  '.html': 'text/html; charset=utf-8',
  '.js': 'text/javascript; charset=utf-8',
  '.css': 'text/css; charset=utf-8',
  '.json': 'application/json; charset=utf-8',
  '.png': 'image/png',
  '.jpg': 'image/jpeg',
  '.svg': 'image/svg+xml',
  '.ico': 'image/x-icon',
  '.woff2': 'font/woff2',
  '.woff': 'font/woff',
  '.ttf': 'font/ttf',
};

let localServer = null;
let localServerUrl = null;

function startLocalServer(distPath) {
  if (localServerUrl) return Promise.resolve(localServerUrl);

  return new Promise((resolve) => {
    localServer = http.createServer((req, res) => {
      let reqPath = decodeURI(req.url.split('?')[0]);
      if (reqPath === '/' || !path.extname(reqPath)) {
        reqPath = '/index.html';
      }
      const filePath = path.join(distPath, reqPath);
      const ext = path.extname(filePath).toLowerCase();
      const contentType = MIME_TYPES[ext] || 'application/octet-stream';

      fs.readFile(filePath, (err, content) => {
        if (err) {
          fs.readFile(path.join(distPath, 'index.html'), (fallbackErr, indexHtml) => {
            if (fallbackErr) {
              res.writeHead(404);
              res.end('Not found');
            } else {
              res.writeHead(200, { 'Content-Type': 'text/html; charset=utf-8' });
              res.end(indexHtml);
            }
          });
        } else {
          res.writeHead(200, {
            'Content-Type': contentType,
            'Access-Control-Allow-Origin': '*',
          });
          res.end(content);
        }
      });
    });

    // Try port 42800 first, fallback to any available port
    localServer.listen(42800, 'localhost', () => {
      localServerUrl = 'http://localhost:42800';
      resolve(localServerUrl);
    });

    localServer.on('error', () => {
      localServer.listen(0, 'localhost', () => {
        const port = localServer.address().port;
        localServerUrl = `http://localhost:${port}`;
        resolve(localServerUrl);
      });
    });
  });
}

// Discord RPC setup (optional enhancement, fails gracefully if Discord is closed)
const DISCORD_CLIENT_ID = '123456789012345678';
try {
  const DiscordRPC = require('discord-rpc');
  DiscordRPC.register(DISCORD_CLIENT_ID);
  rpcClient = new DiscordRPC.Client({ transport: 'ipc' });
  rpcClient.on('ready', () => {
    console.log('Discord RPC connected successfully');
  });
  rpcClient.login({ clientId: DISCORD_CLIENT_ID }).catch(() => {
    // Discord not running or login rejected — silent fallback
    rpcClient = null;
  });
} catch (e) {
  rpcClient = null;
}

// Ensure single instance
const gotTheLock = app.requestSingleInstanceLock();
if (!gotTheLock) {
  app.quit();
} else {
  app.on('second-instance', () => {
    if (mainWindow) {
      if (mainWindow.isMinimized()) mainWindow.restore();
      mainWindow.focus();
    }
  });
}

async function createWindow() {
  const iconPath = path.join(__dirname, '../assets/icon.png');
  mainWindow = new BrowserWindow({
    title: 'Harmonix',
    width: 1280,
    height: 820,
    minWidth: 960,
    minHeight: 640,
    frame: false,
    autoHideMenuBar: true,
    backgroundColor: '#121212',
    icon: fs.existsSync(iconPath) ? iconPath : undefined,
    show: false,
    webPreferences: {
      preload: path.join(__dirname, 'preload.cjs'),
      nodeIntegration: false,
      contextIsolation: true,
      webSecurity: false, // Required for cross-origin audio streaming & direct media playback
      backgroundThrottling: false, // Prevents OS/Chromium from suspending SMTC and audio in background
    },
  });
  mainWindow.setTitle('Harmonix');

  // Set User-Agent so Google OAuth popup never blocks the client with disallowed_useragent
  mainWindow.webContents.setUserAgent(CHROME_USER_AGENT);

  // Set User-Agent on any child windows (such as OAuth popups)
  mainWindow.webContents.on('did-create-window', (childWindow) => {
    childWindow.webContents.setUserAgent(CHROME_USER_AGENT);
  });

  // Inject browser headers on all JioSaavn and CDN calls so they never return 403 Forbidden
  session.defaultSession.webRequest.onBeforeSendHeaders((details, callback) => {
    const requestHeaders = Object.assign({}, details.requestHeaders);
    if (details.url.includes('jiosaavn.com') || details.url.includes('saavn')) {
      requestHeaders['User-Agent'] = 'Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/128.0.0.0 Safari/537.36';
      requestHeaders['Referer'] = 'https://www.jiosaavn.com/';
      requestHeaders['Origin'] = 'https://www.jiosaavn.com';
      requestHeaders['Accept'] = 'application/json, text/plain, */*';
      requestHeaders['Sec-Fetch-Site'] = 'same-origin';
      requestHeaders['Sec-Fetch-Mode'] = 'cors';
      requestHeaders['Sec-Fetch-Dest'] = 'empty';
    }
    callback({ requestHeaders });
  });

  // Inject unrestricted CORS headers on all requests to ensure Web Audio API never blocks CDNs
  session.defaultSession.webRequest.onHeadersReceived((details, callback) => {
    const responseHeaders = Object.assign({}, details.responseHeaders);
    responseHeaders['access-control-allow-origin'] = ['*'];
    responseHeaders['access-control-allow-headers'] = ['*'];
    responseHeaders['access-control-allow-methods'] = ['GET, HEAD, POST, OPTIONS'];
    callback({ responseHeaders });
  });

  mainWindow.once('ready-to-show', () => {
    mainWindow.show();
  });

  // Load dev server or production local HTTP server
  // Serving from http://localhost:42800 is ESSENTIAL for Firebase Auth popup flows
  // because Firebase rejects file:/// with "The requested action is invalid".
  if (isDev && process.env.VITE_DEV_SERVER_URL) {
    mainWindow.loadURL(process.env.VITE_DEV_SERVER_URL);
  } else {
    const distPath = path.join(__dirname, '../dist');
    if (fs.existsSync(distPath)) {
      const serverUrl = await startLocalServer(distPath);
      mainWindow.loadURL(serverUrl);
    } else {
      mainWindow.loadURL('http://localhost:5173');
    }
  }

  // Handle window popups (Firebase Auth / Google OAuth vs external browser links)
  mainWindow.webContents.setWindowOpenHandler(({ url }) => {
    // Keep Firebase Auth and Google OAuth inside Electron child popup with window.opener intact
    const isAuthUrl =
      url.includes('firebaseapp.com') ||
      url.includes('accounts.google.com') ||
      url.includes('google.com/o/oauth2') ||
      url.includes('apis.google.com') ||
      url.includes('github.com/login/oauth');

    if (isAuthUrl) {
      return {
        action: 'allow',
        overrideBrowserWindowOptions: {
          width: 520,
          height: 680,
          autoHideMenuBar: true,
          webPreferences: {
            nodeIntegration: false,
            contextIsolation: true,
          },
        },
      };
    }

    // For generic external documentation or web links, open in system browser
    if (url.startsWith('http://') || url.startsWith('https://')) {
      shell.openExternal(url);
      return { action: 'deny' };
    }
    return { action: 'allow' };
  });

  mainWindow.on('maximize', () => {
    if (mainWindow && !mainWindow.isDestroyed()) {
      mainWindow.webContents.send('window:maximized-change', true);
    }
  });

  mainWindow.on('unmaximize', () => {
    if (mainWindow && !mainWindow.isDestroyed()) {
      mainWindow.webContents.send('window:maximized-change', false);
    }
  });

  mainWindow.on('closed', () => {
    mainWindow = null;
  });
}

function registerMediaKeys() {
  try {
    globalShortcut.register('MediaPlayPause', () => {
      if (mainWindow && !mainWindow.isDestroyed()) {
        mainWindow.webContents.send('media-key', 'play-pause');
      }
    });
    globalShortcut.register('MediaNextTrack', () => {
      if (mainWindow && !mainWindow.isDestroyed()) {
        mainWindow.webContents.send('media-key', 'next');
      }
    });
    globalShortcut.register('MediaPreviousTrack', () => {
      if (mainWindow && !mainWindow.isDestroyed()) {
        mainWindow.webContents.send('media-key', 'prev');
      }
    });
    globalShortcut.register('MediaStop', () => {
      if (mainWindow && !mainWindow.isDestroyed()) {
        mainWindow.webContents.send('media-key', 'stop');
      }
    });
  } catch (err) {
    console.warn('Media keys registration warning:', err);
  }
}

app.whenReady().then(async () => {
  await createWindow();
  registerMediaKeys();

  app.on('activate', async () => {
    if (BrowserWindow.getAllWindows().length === 0) await createWindow();
  });
});

app.on('will-quit', () => {
  try {
    globalShortcut.unregisterAll();
  } catch (e) {}
});

app.on('window-all-closed', () => {
  if (process.platform !== 'darwin') app.quit();
});

// Window controls IPC
ipcMain.handle('window:minimize', () => {
  if (mainWindow) mainWindow.minimize();
});

ipcMain.handle('window:maximize', () => {
  if (mainWindow) {
    if (mainWindow.isMaximized()) {
      mainWindow.unmaximize();
    } else {
      mainWindow.maximize();
    }
  }
});

ipcMain.handle('window:close', () => {
  if (mainWindow) mainWindow.close();
});

ipcMain.handle('window:isMaximized', () => {
  return mainWindow ? mainWindow.isMaximized() : false;
});

// Persistent Session ID (guarantees session remains identical across updates & port changes)
ipcMain.handle('auth:getPersistentSessionId', () => {
  try {
    const crypto = require('crypto');
    const sessionFile = path.join(app.getPath('userData'), 'harmonix_session_id.txt');
    if (fs.existsSync(sessionFile)) {
      const sid = fs.readFileSync(sessionFile, 'utf8').trim();
      if (sid && sid.length > 5) return sid;
    }
    const newSid = `hx_desk_${crypto.randomBytes(8).toString('hex')}`;
    fs.writeFileSync(sessionFile, newSid, 'utf8');
    return newSid;
  } catch (err) {
    return null;
  }
});

ipcMain.handle('auth:resetPersistentSessionId', () => {
  try {
    const crypto = require('crypto');
    const sessionFile = path.join(app.getPath('userData'), 'harmonix_session_id.txt');
    const newSid = `hx_desk_${crypto.randomBytes(8).toString('hex')}`;
    fs.writeFileSync(sessionFile, newSid, 'utf8');
    return newSid;
  } catch (err) {
    return null;
  }
});

// File Dialog IPC
ipcMain.handle('dialog:chooseFolder', async () => {
  if (!mainWindow) return null;
  const result = await dialog.showOpenDialog(mainWindow, {
    properties: ['openDirectory', 'createDirectory'],
  });
  if (result.canceled || !result.filePaths.length) return null;
  return result.filePaths[0];
});

// Download Track IPC
ipcMain.handle('download:track', async (event, { track, lrcText, targetFolder }) => {
  try {
    const downloadDir = targetFolder && fs.existsSync(targetFolder)
      ? targetFolder
      : path.join(app.getPath('music'), 'Harmonix');

    if (!fs.existsSync(downloadDir)) {
      fs.mkdirSync(downloadDir, { recursive: true });
    }

    // Clean filename
    const safeTitle = (track.title || 'Track').replace(/[/\\?%*:|"<>]/g, '_');
    const safeArtist = (track.artist || 'Unknown').replace(/[/\\?%*:|"<>]/g, '_');
    const baseName = `${safeArtist} - ${safeTitle}`.slice(0, 100);
    const audioPath = path.join(downloadDir, `${baseName}.m4a`);
    const lrcPath = path.join(downloadDir, `${baseName}.lrc`);

    if (!track.streamUrl) {
      return { success: false, error: 'No stream URL available' };
    }

    // Save audio file
    await new Promise((resolve, reject) => {
      const fileStream = fs.createWriteStream(audioPath);
      const client = track.streamUrl.startsWith('https') ? https : http;

      const request = client.get(track.streamUrl, (response) => {
        if (response.statusCode >= 300 && response.statusCode < 400 && response.headers.location) {
          // Handle redirect
          const redirectClient = response.headers.location.startsWith('https') ? https : http;
          redirectClient.get(response.headers.location, (redRes) => {
            redRes.pipe(fileStream);
            fileStream.on('finish', () => {
              fileStream.close();
              resolve();
            });
          }).on('error', reject);
        } else {
          response.pipe(fileStream);
          fileStream.on('finish', () => {
            fileStream.close();
            resolve();
          });
        }
      });
      request.on('error', (err) => {
        fs.unlink(audioPath, () => {});
        reject(err);
      });
    });

    // Save LRC if present
    if (lrcText && lrcText.trim().length > 0) {
      fs.writeFileSync(lrcPath, lrcText, 'utf8');
    }

    // Show native notification
    if (Notification.isSupported()) {
      new Notification({
        title: 'Download Complete',
        body: `${track.title} by ${track.artist}`,
        silent: true,
      }).show();
    }

    return { success: true, path: audioPath };
  } catch (err) {
    return { success: false, error: err.message };
  }
});

// Scan Local Music IPC
ipcMain.handle('local:scanDirectory', async (event, folderPath) => {
  try {
    const dir = folderPath || app.getPath('music');
    if (!fs.existsSync(dir)) return [];

    const files = fs.readdirSync(dir);
    const musicExtensions = ['.mp3', '.m4a', '.aac', '.flac', '.wav', '.ogg'];
    const tracks = [];

    for (const file of files) {
      const ext = path.extname(file).toLowerCase();
      if (musicExtensions.includes(ext)) {
        const fullPath = path.join(dir, file);
        const nameWithoutExt = path.basename(file, ext);
        const parts = nameWithoutExt.split(' - ');
        const artist = parts.length > 1 ? parts[0].trim() : 'Local Artist';
        const title = parts.length > 1 ? parts.slice(1).join(' - ').trim() : nameWithoutExt.trim();

        tracks.push({
          id: `local_${Buffer.from(fullPath).toString('base64').slice(0, 24)}`,
          title: title,
          artist: artist,
          album: 'Local Music',
          imageUrl: null,
          streamUrl: `file://${fullPath.replace(/\\/g, '/')}`,
          source: 'local',
          durationMs: null,
          localPath: fullPath,
        });
      }
    }
    return tracks;
  } catch (err) {
    return [];
  }
});

// Discord RPC Activity IPC
ipcMain.handle('discord:setActivity', (event, { track, isPlaying }) => {
  if (!rpcClient) return;
  try {
    if (!track || !isPlaying) {
      rpcClient.clearActivity().catch(() => {});
      return;
    }

    rpcClient.setActivity({
      details: track.title,
      state: track.artist,
      startTimestamp: Date.now(),
      largeImageKey: 'harmonix_logo',
      largeImageText: 'Harmonix Music',
      instance: false,
    }).catch(() => {});
  } catch (e) {}
});

// ==========================================
// Auto-Updater & GitHub Release Checker IPC
// ==========================================
// Check public releases repo: NandiVardhan2007/Harmonix-Releases
const GITHUB_REPO_OWNER = 'NandiVardhan2007';
const GITHUB_REPO_NAME = 'Harmonix-Releases';

function compareVersions(v1, v2) {
  const p1 = (v1 || '').replace(/^v/, '').split('.').map(n => parseInt(n, 10) || 0);
  const p2 = (v2 || '').replace(/^v/, '').split('.').map(n => parseInt(n, 10) || 0);
  for (let i = 0; i < Math.max(p1.length, p2.length); i++) {
    const num1 = p1[i] || 0;
    const num2 = p2[i] || 0;
    if (num1 > num2) return 1;
    if (num1 < num2) return -1;
  }
  return 0;
}

let downloadedInstallerPath = null;

// Check for latest GitHub release
ipcMain.handle('update:check', async () => {
  try {
    const currentVersion = app.getVersion();
    const apiUrl = `https://api.github.com/repos/${GITHUB_REPO_OWNER}/${GITHUB_REPO_NAME}/releases/latest`;

    const releaseData = await new Promise((resolve, reject) => {
      const req = https.get(apiUrl, {
        headers: {
          'User-Agent': 'Harmonix-Desktop-App',
          'Accept': 'application/vnd.github.v3+json',
        },
      }, (res) => {
        let body = '';
        res.on('data', chunk => body += chunk);
        res.on('end', () => {
          if (res.statusCode >= 200 && res.statusCode < 300) {
            try {
              resolve(JSON.parse(body));
            } catch (e) {
              reject(e);
            }
          } else {
            reject(new Error(`GitHub API returned status ${res.statusCode}`));
          }
        });
      });
      req.on('error', reject);
    });

    const latestTag = (releaseData.tag_name || '').trim();
    const cleanTag = latestTag.replace(/^v/, '');
    const hasUpdate = compareVersions(cleanTag, currentVersion) > 0;

    let downloadUrl = '';
    let fileName = '';
    let fileSize = 0;

    if (Array.isArray(releaseData.assets)) {
      let targetAsset = null;

      if (process.platform === 'win32') {
        targetAsset =
          releaseData.assets.find(a => a.name === 'Harmonix-Setup.exe') ||
          releaseData.assets.find(a => a.name && a.name.includes('Setup') && a.name.endsWith('.exe')) ||
          releaseData.assets.find(a => a.name && a.name.endsWith('.exe'));
      } else if (process.platform === 'linux') {
        targetAsset =
          releaseData.assets.find(a => a.name === 'Harmonix-Linux.AppImage') ||
          releaseData.assets.find(a => a.name && a.name.endsWith('.AppImage')) ||
          releaseData.assets.find(a => a.name === 'Harmonix-Linux.deb') ||
          releaseData.assets.find(a => a.name && a.name.endsWith('.deb')) ||
          releaseData.assets.find(a => a.name && a.name.endsWith('.tar.gz'));
      } else {
        targetAsset =
          releaseData.assets.find(a => a.name && (a.name.endsWith('.dmg') || a.name.endsWith('.zip')));
      }

      if (targetAsset) {
        downloadUrl = targetAsset.browser_download_url;
        fileName = targetAsset.name;
        fileSize = targetAsset.size;
      }
    }

    return {
      success: true,
      hasUpdate,
      currentVersion,
      latestVersion: cleanTag,
      title: releaseData.name || `Harmonix v${cleanTag}`,
      releaseNotes: releaseData.body || 'New features and performance improvements.',
      htmlUrl: releaseData.html_url || `https://github.com/${GITHUB_REPO_OWNER}/${GITHUB_REPO_NAME}/releases/latest`,
      publishedAt: releaseData.published_at,
      downloadUrl,
      fileName,
      fileSize,
    };
  } catch (err) {
    console.warn('Update check error:', err);
    return {
      success: false,
      hasUpdate: false,
      currentVersion: app.getVersion(),
      error: err.message,
    };
  }
});

// Download release installer .exe with progress
ipcMain.handle('update:download', async (event, downloadUrl) => {
  if (!downloadUrl) throw new Error('Missing download URL');

  return new Promise((resolve, reject) => {
    const tempDir = app.getPath('temp');
    const fileName = path.basename(downloadUrl.split('?')[0]) || 'Harmonix-Update.exe';
    const filePath = path.join(tempDir, fileName);
    downloadedInstallerPath = filePath;

    const fileStream = fs.createWriteStream(filePath);

    function executeDownload(targetUrl) {
      https.get(targetUrl, {
        headers: { 'User-Agent': 'Harmonix-Desktop-App' },
      }, (res) => {
        // Handle HTTP redirect (e.g., from github.com to S3 object storage)
        if (res.statusCode >= 300 && res.statusCode < 400 && res.headers.location) {
          executeDownload(res.headers.location);
          return;
        }

        if (res.statusCode !== 200) {
          fileStream.close();
          fs.unlink(filePath, () => {});
          reject(new Error(`Download failed with status ${res.statusCode}`));
          return;
        }

        const totalBytes = parseInt(res.headers['content-length'] || '0', 10);
        let downloadedBytes = 0;

        res.on('data', (chunk) => {
          downloadedBytes += chunk.length;
          fileStream.write(chunk);
          if (totalBytes > 0 && mainWindow) {
            const progress = (downloadedBytes / totalBytes) * 100;
            mainWindow.webContents.send('update:download-progress', {
              percent: Math.min(100, Math.round(progress)),
              transferred: downloadedBytes,
              total: totalBytes,
            });
          }
        });

        res.on('end', () => {
          fileStream.end(() => {
            resolve({ success: true, filePath });
          });
        });

        res.on('error', (err) => {
          fileStream.close();
          fs.unlink(filePath, () => {});
          reject(err);
        });
      }).on('error', (err) => {
        fileStream.close();
        fs.unlink(filePath, () => {});
        reject(err);
      });
    }

    executeDownload(downloadUrl);
  });
});

// Run downloaded update installer and quit
ipcMain.handle('update:install', async (event, customFilePath) => {
  const targetPath = customFilePath || downloadedInstallerPath;
  if (!targetPath || !fs.existsSync(targetPath)) {
    throw new Error('Downloaded installer file not found.');
  }

  const { spawn } = require('child_process');

  if (process.platform === 'linux') {
    if (targetPath.endsWith('.AppImage')) {
      try {
        fs.chmodSync(targetPath, 0o755);
      } catch (e) {}
      const child = spawn(targetPath, [], {
        detached: true,
        stdio: 'ignore',
      });
      child.unref();

      setTimeout(() => {
        app.quit();
      }, 500);
      return { success: true };
    } else if (targetPath.endsWith('.deb')) {
      shell.openPath(targetPath);
      return { success: true };
    }
  }

  // Windows installer
  // Pass --updated and /S for seamless in-place upgrade over existing installation
  const child = spawn(targetPath, ['--updated', '/S', '--force-run'], {
    detached: true,
    stdio: 'ignore',
  });
  child.unref();

  setTimeout(() => {
    app.quit();
  }, 500);

  return { success: true };
});

// Open external release page
ipcMain.handle('update:openReleasePage', (event, url) => {
  if (url && (url.startsWith('https://') || url.startsWith('http://'))) {
    shell.openExternal(url);
  }
});
