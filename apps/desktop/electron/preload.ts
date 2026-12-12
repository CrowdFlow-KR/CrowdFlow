import { contextBridge, ipcRenderer } from 'electron';

// The only bridge between the page and Node: three calls for the refresh token, nothing else.
contextBridge.exposeInMainWorld('crowdflow', {
  tokenStorage: {
    load: (): Promise<string | null> => ipcRenderer.invoke('token:load'),
    save: (refreshToken: string): Promise<void> => ipcRenderer.invoke('token:save', refreshToken),
    clear: (): Promise<void> => ipcRenderer.invoke('token:clear'),
  },
});
