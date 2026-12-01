import { useColorScheme } from 'react-native';

// Same palette as the web (packages/ui/src/styles.css), light and dark.
const light = {
  bg: '#f4f6f8',
  surface: '#ffffff',
  surface2: '#eef1f4',
  text: '#17212b',
  muted: '#5b6875',
  border: '#d9dfe5',
  accent: '#0f766e',
  accentText: '#ffffff',
  okBg: '#dcfce7',
  okText: '#166534',
  warnBg: '#fef3c7',
  warnText: '#92400e',
  danger: '#b42318',
  dangerBg: '#fee4e2',
};

const dark: typeof light = {
  bg: '#0e1419',
  surface: '#161e25',
  surface2: '#1d2730',
  text: '#e6edf3',
  muted: '#93a1ae',
  border: '#2a3640',
  accent: '#2dd4bf',
  accentText: '#04201d',
  okBg: '#12352a',
  okText: '#86efac',
  warnBg: '#3b2a0c',
  warnText: '#fcd34d',
  danger: '#f97066',
  dangerBg: '#3d1714',
};

export type Theme = typeof light;

export function useTheme(): Theme {
  return useColorScheme() === 'dark' ? dark : light;
}
