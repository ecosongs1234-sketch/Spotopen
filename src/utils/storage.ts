import { DEFAULT_SETTINGS, type SpotSettings } from '../types/spot';
import { mergeStoredSettings } from './spotLogic';

const STORAGE_KEY = 'spotopen_s23_plus_settings_v1';

export function loadSettings(): SpotSettings {
  try {
    const raw = window.localStorage.getItem(STORAGE_KEY);
    if (!raw) return DEFAULT_SETTINGS;
    return mergeStoredSettings(JSON.parse(raw));
  } catch {
    return DEFAULT_SETTINGS;
  }
}

export function saveSettings(settings: SpotSettings): void {
  try {
    window.localStorage.setItem(STORAGE_KEY, JSON.stringify(settings));
  } catch {
    // Ignore storage quota errors in restricted sandboxes
  }
}
