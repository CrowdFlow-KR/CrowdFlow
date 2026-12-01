import { app, BrowserWindow, ipcMain, net, protocol, safeStorage, shell } from 'electron';
import { existsSync, readFileSync, rmSync, writeFileSync } from 'node:fs';
import path from 'node:path';
import { pathToFileURL } from 'node:url';

// The UI is served from app://crowdflow/, a real origin that auth and venue allow in CORS.
// file:// would send "Origin: null", which no API should trust.
const SCHEME = 'app';
const HOST = 'crowdflow';
const RENDERER_DIR = path.join(__dirname, '..', 'dist', 'renderer');

protocol.registerSchemesAsPrivileged([
  { scheme: SCHEME, privileges: { standard: true, secure: true, supportFetchAPI: true, corsEnabled: true } },
]);

function serveRenderer(): void {
  protocol.handle(SCHEME, (request) => {
    const { host, pathname } = new URL(request.url);
    const file = path.normalize(path.join(RENDERER_DIR, decodeURIComponent(pathname)));
    // Only files inside the renderer build can be read.
    if (host !== HOST || !file.startsWith(RENDERER_DIR + path.sep)) {
      return new Response('Not found', { status: 404 });
    }
    const target = existsSync(file) && pathname !== '/' ? file : path.join(RENDERER_DIR, 'index.html');
    return net.fetch(pathToFileURL(target).toString());
  });
}

// --- Refresh token, encrypted with the OS keychain (DPAPI, Keychain, libsecret) ------------
const tokenFile = () => path.join(app.getPath('userData'), 'session.bin');

function registerTokenStorage(): void {
  ipcMain.handle('token:load', () => {
    if (!existsSync(tokenFile()) || !safeStorage.isEncryptionAvailable()) return null;
    try {
      return safeStorage.decryptString(readFileSync(tokenFile()));
    } catch {
      return null;
    }
  });
  ipcMain.handle('token:save', (_event, token: unknown) => {
    // Without OS encryption the token is not written: the user signs in at each launch.
    if (typeof token !== 'string' || !safeStorage.isEncryptionAvailable()) return;
    writeFileSync(tokenFile(), safeStorage.encryptString(token));
  });
  ipcMain.handle('token:clear', () => rmSync(tokenFile(), { force: true }));
}

function createWindow(): void {
  const window = new BrowserWindow({
    width: 1280,
    height: 820,
    minWidth: 420,
    minHeight: 560,
    title: 'CrowdFlow',
    backgroundColor: '#0e1419',
    autoHideMenuBar: true,
    webPreferences: {
      preload: path.join(__dirname, 'preload.js'),
      contextIsolation: true,
      sandbox: true,
      nodeIntegration: false,
    },
  });

  // Links to other sites open in the default browser, never inside the app.
  window.webContents.setWindowOpenHandler(({ url }) => {
    if (url.startsWith('https://')) void shell.openExternal(url);
    return { action: 'deny' };
  });
  window.webContents.on('will-navigate', (event, url) => {
    if (!url.startsWith(`${SCHEME}://${HOST}/`)) event.preventDefault();
  });

  void window.loadURL(`${SCHEME}://${HOST}/index.html`);
}

app.whenReady().then(() => {
  serveRenderer();
  registerTokenStorage();
  createWindow();
  app.on('activate', () => {
    if (BrowserWindow.getAllWindows().length === 0) createWindow();
  });
});

app.on('window-all-closed', () => {
  if (process.platform !== 'darwin') app.quit();
});
