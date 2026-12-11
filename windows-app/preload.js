const { contextBridge, ipcRenderer } = require('electron');
contextBridge.exposeInMainWorld('PCSave', {
  begin: n => ipcRenderer.invoke('save-begin', n),
  chunk: (id, u8) => ipcRenderer.invoke('save-chunk', id, u8),
  end: id => ipcRenderer.invoke('save-end', id),
  cancel: id => ipcRenderer.invoke('save-cancel', id),
  show: p => ipcRenderer.invoke('show-file', p)
});
