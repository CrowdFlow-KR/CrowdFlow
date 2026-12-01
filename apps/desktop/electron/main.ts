import {
  app,
  BrowserWindow,
  dialog,
  ipcMain,
  Menu,
  net,
  protocol,
  safeStorage,
  shell,
  type MenuItemConstructorOptions,
} from 'electron';
import { existsSync, readFileSync, rmSync, writeFileSync } from 'node:fs';
import path from 'node:path';
import { pathToFileURL } from 'node:url';

// The UI is served from app://crowdflow/, a real origin that auth and venue allow in CORS.
// file:// would send 'Origin: null', which no API should trust.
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

// --- Window ---------------------------------------------------------------------
let mainWindow: BrowserWindow | null = null;
const windowStateFile = () => path.join(app.getPath('userData'), 'window.json');

interface WindowState {
  width: number;
  height: number;
  x?: number;
  y?: number;
  maximized?: boolean;
}

function loadWindowState(): WindowState {
  try {
    return { width: 1280, height: 820, ...JSON.parse(readFileSync(windowStateFile(), 'utf8')) };
  } catch {
    return { width: 1280, height: 820 };
  }
}

function saveWindowState(window: BrowserWindow): void {
  const state: WindowState = { ...window.getNormalBounds(), maximized: window.isMaximized() };
  writeFileSync(windowStateFile(), JSON.stringify(state));
}

function createWindow(): void {
  const state = loadWindowState();
  const window = new BrowserWindow({
    ...state,
    minWidth: 420,
    minHeight: 560,
    title: 'CrowdFlow',
    backgroundColor: '#0e1419',
    show: false,
    webPreferences: {
      preload: path.join(__dirname, 'preload.js'),
      contextIsolation: true,
      sandbox: true,
      nodeIntegration: false,
      devTools: !app.isPackaged,
    },
  });
  mainWindow = window;
  if (state.maximized) window.maximize();
  window.once('ready-to-show', () => window.show());
  window.on('close', () => saveWindowState(window));
  window.on('closed', () => {
    mainWindow = null;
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

/** Screens are routes of the UI (hash router): the menu only changes the hash. */
function goTo(route: string): void {
  void mainWindow?.webContents.executeJavaScript(`window.location.hash = ${JSON.stringify('#' + route)}`);
}

// --- Native menu with keyboard shortcuts --------------------------------------------
function buildMenu(): void {
  const isMac = process.platform === 'darwin';
  const template: MenuItemConstructorOptions[] = [
    ...(isMac ? [{ role: 'appMenu' as const }] : []),
    {
      label: '&Go',
      submenu: [
        { label: 'Venues', accelerator: 'CmdOrCtrl+1', click: () => goTo('/venues') },
        { label: 'Users', accelerator: 'CmdOrCtrl+2', click: () => goTo('/users') },
        { type: 'separator' },
        { label: 'Back', accelerator: 'Alt+Left', click: () => mainWindow?.webContents.navigationHistory.goBack() },
        { label: 'Forward', accelerator: 'Alt+Right', click: () => mainWindow?.webContents.navigationHistory.goForward() },
        ...(isMac ? [] : [{ type: 'separator' as const }, { role: 'quit' as const }]),
      ],
    },
    { role: 'editMenu' },
    {
      label: '&View',
      submenu: [
        { role: 'reload' },
        { role: 'resetZoom' },
        { role: 'zoomIn' },
        { role: 'zoomOut' },
        { type: 'separator' },
        { role: 'togglefullscreen' },
        ...(app.isPackaged ? [] : [{ role: 'toggleDevTools' as const }]),
      ],
    },
    { role: 'windowMenu' },
    {
      role: 'help',
      submenu: [
        {
          label: 'About CrowdFlow',
          click: () =>
            void dialog.showMessageBox({
              type: 'info',
              title: 'About CrowdFlow',
              message: `CrowdFlow ${app.getVersion()}`,
              detail: 'Crowd monitoring and evacuation support for large venues.',
            }),
        },
      ],
    },
  ];
  Menu.setApplicationMenu(Menu.buildFromTemplate(template));
}

// One instance only: a second launch focuses the window that is already open.
if (!app.requestSingleInstanceLock()) {
  app.quit();
} else {
  app.on('second-instance', () => {
    if (!mainWindow) return;
    if (mainWindow.isMinimized()) mainWindow.restore();
    mainWindow.focus();
  });

  app.whenReady().then(() => {
    serveRenderer();
    registerTokenStorage();
    buildMenu();
    createWindow();
    app.on('activate', () => {
      if (BrowserWindow.getAllWindows().length === 0) createWindow();
    });
  });
}

app.on('window-all-closed', () => {
  if (process.platform !== 'darwin') app.quit();
});
