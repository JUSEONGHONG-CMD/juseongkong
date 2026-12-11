/* 인스타 편집기 — 윈도우 앱. 편집기(index.html)를 app:// 주소로 띄우고, 저장은 내 PC의 사진·동영상·문서 폴더의 '인스타편집기' 폴더에 바로 함 */
const { app, BrowserWindow, protocol, net, ipcMain, shell, Menu, dialog } = require('electron');
const path = require('node:path'), fs = require('node:fs'), url = require('node:url');

protocol.registerSchemesAsPrivileged([{ scheme: 'app', privileges: { standard: true, secure: true, supportFetchAPI: true, stream: true } }]);
if (!app.requestSingleInstanceLock()) { app.quit(); }

const FOLDER = '인스타편집기';
function dirFor(name) {
  const e = (String(name).split('.').pop() || '').toLowerCase();
  const base = ['mp4', 'mov', 'webm'].includes(e) ? app.getPath('videos')
    : ['jpg', 'jpeg', 'png', 'webp', 'gif'].includes(e) ? app.getPath('pictures')
    : app.getPath('documents');
  return path.join(base, FOLDER);
}
function uniquePath(dir, name) {
  name = String(name).replace(/[\\/:*?"<>|\x00-\x1f]/g, '_').slice(0, 150) || 'file';
  const ext = path.extname(name), stem = name.slice(0, name.length - ext.length);
  let p = path.join(dir, name), i = 1;
  while (fs.existsSync(p)) p = path.join(dir, `${stem} (${i++})${ext}`);
  return p;
}
const jobs = new Map(); let nextId = 1;
ipcMain.handle('save-begin', (_e, name) => {
  const dir = dirFor(name); fs.mkdirSync(dir, { recursive: true });
  const p = uniquePath(dir, name), tmp = p + '.part', fd = fs.openSync(tmp, 'w');
  const id = nextId++; jobs.set(id, { fd, p, tmp }); return id;
});
ipcMain.handle('save-chunk', (_e, id, bytes) => { const j = jobs.get(id); if (!j) return false; fs.writeSync(j.fd, Buffer.from(bytes)); return true; });
ipcMain.handle('save-end', (_e, id) => { const j = jobs.get(id); if (!j) return null; jobs.delete(id); fs.closeSync(j.fd); fs.renameSync(j.tmp, j.p); return j.p; });
ipcMain.handle('save-cancel', (_e, id) => { const j = jobs.get(id); if (!j) return; jobs.delete(id); try { fs.closeSync(j.fd); fs.unlinkSync(j.tmp); } catch (e) {} });
ipcMain.handle('show-file', (_e, p) => { if (p && fs.existsSync(p)) shell.showItemInFolder(p); });

let win;
function create() {
  win = new BrowserWindow({
    width: 1400, height: 900, minWidth: 720, minHeight: 560, backgroundColor: '#141417', autoHideMenuBar: true,
    icon: path.join(__dirname, 'icon.png'),
    webPreferences: { preload: path.join(__dirname, 'preload.js'), contextIsolation: true, sandbox: true, spellcheck: false }
  });
  win.webContents.setWindowOpenHandler(({ url: u }) => { if (/^https?:/.test(u)) shell.openExternal(u); return { action: 'deny' }; });
  win.webContents.on('will-navigate', (e, u) => { if (!u.startsWith('app://')) { e.preventDefault(); if (/^https?:/.test(u)) shell.openExternal(u); } });
  /* 닫기 전에 편집기가 지금 작업을 저장할 시간을 줌 */
  let closing = false;
  win.on('close', e => {
    if (closing) return; e.preventDefault(); closing = true;
    win.webContents.executeJavaScript("dispatchEvent(new Event('pagehide'));new Promise(r=>setTimeout(r,700))", true)
      .catch(() => {}).finally(() => win.destroy());
  });
  win.loadURL('app://editor/index.html');
}
app.on('second-instance', () => { if (win) { if (win.isMinimized()) win.restore(); win.focus(); } });
/* 윈도우: 처음 켤 때 바탕화면·시작 메뉴에 바로가기를 만들고, 폴더를 옮기면 바로가기도 새 위치로 고침 (지운 바로가기는 다시 만들지 않음) */
function shortcuts() {
  if (process.platform !== 'win32') return;
  try {
    app.setAppUserModelId('com.instaeditor.app');
    const opt = { target: process.execPath, cwd: path.dirname(process.execPath), icon: path.join(__dirname, 'icon.ico'), iconIndex: 0, description: '인스타 편집기', appUserModelId: 'com.instaeditor.app' };
    const links = [path.join(app.getPath('desktop'), '인스타편집기.lnk'), path.join(app.getPath('appData'), 'Microsoft', 'Windows', 'Start Menu', 'Programs', '인스타편집기.lnk')];
    const mark = path.join(app.getPath('userData'), 'shortcuts-made');
    const first = !fs.existsSync(mark);
    for (const l of links) {
      if (first) shell.writeShortcutLink(l, 'create', opt);
      else if (fs.existsSync(l)) { const cur = (() => { try { return shell.readShortcutLink(l).target; } catch (e) { return ''; } })(); if (cur !== opt.target) shell.writeShortcutLink(l, 'replace', opt); }
    }
    if (first) fs.writeFileSync(mark, '1');
  } catch (e) {}
}
app.whenReady().then(() => {
  Menu.setApplicationMenu(null);
  shortcuts();
  protocol.handle('app', req => {
    const { pathname } = new URL(req.url);
    const f = path.join(__dirname, 'www', path.normalize(decodeURIComponent(pathname)).replace(/^([\\/]\.\.)+/, ''));
    if (!f.startsWith(path.join(__dirname, 'www'))) return new Response('no', { status: 404 });
    return net.fetch(url.pathToFileURL(f).toString());
  });
  create();
});
app.on('window-all-closed', () => app.quit());
