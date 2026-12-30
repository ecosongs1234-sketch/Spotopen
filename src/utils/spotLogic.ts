import {
  DEFAULT_SETTINGS,
  GALAXY_S23_PLUS_SPECS,
  type SpotNotification,
  type SpotSettings,
} from '../types/spot';

export interface IslandDimensions {
  widthPx: number;
  heightPx: number;
  offsetXPx: number;
  offsetYPx: number;
  borderRadiusPx: number;
  maxExpandedWidthPct: number;
}

export function clamp(value: number, min: number, max: number): number {
  return Math.min(max, Math.max(min, value));
}

export function computeIslandDimensions(
  settings: SpotSettings,
  expanded: boolean,
  hasActiveNotification: boolean,
): IslandDimensions {
  const baseCollapsedW = hasActiveNotification ? 156 : 36;
  const baseCollapsedH = hasActiveNotification ? 34 : 26;
  const collapsedW = clamp(baseCollapsedW + Math.round(settings.widthDelta * 0.65), 26, 260);
  const collapsedH = clamp(baseCollapsedH + Math.round(settings.heightDelta * 0.8), 22, 68);

  const widthPx = expanded ? 304 : collapsedW;
  const heightPx = expanded
    ? clamp(120 + Math.round(settings.heightDelta * 0.9), 96, 172)
    : collapsedH;
  const offsetXPx = clamp(settings.offsetX, -120, 120);
  const offsetYPx = settings.notchStyle ? 0 : clamp(settings.offsetY, 0, 80);

  const maxRadius = expanded ? 34 : Math.round(heightPx / 2);
  const borderRadiusPx = settings.notchStyle
    ? Math.max(8, Math.round((settings.cornerRadiusPct / 100) * 28))
    : Math.max(6, Math.round((settings.cornerRadiusPct / 100) * maxRadius));

  return {
    widthPx,
    heightPx,
    offsetXPx,
    offsetYPx,
    borderRadiusPx,
    maxExpandedWidthPct: clamp(settings.maxWidthPct, 65, 100),
  };
}

export function resolveIslandSurfaceColor(
  settings: SpotSettings,
  notification: SpotNotification | null,
): string {
  if (!notification || settings.colorMode === 'default') {
    return settings.defaultColor || '#090A0C';
  }
  if (settings.colorMode === 'app') {
    const app = settings.apps.find((a) => a.id === notification.appId);
    return app?.customColor || notification.accentColor;
  }
  // 'auto': subtle tinted dark solid derived from category without gradients
  switch (notification.category) {
    case 'music':
      return '#13221A';
    case 'timer':
      return '#151D2B';
    case 'nav':
      return '#13202A';
    case 'charging':
      return '#14231A';
    case 'call':
      return '#14241C';
    case 'message':
    default:
      return '#1E1D15';
  }
}

export function formatNotificationText(
  notification: SpotNotification,
  settings: SpotSettings,
): { title: string; body: string; masked: boolean } {
  if (settings.hideSensitiveContent && notification.sensitive) {
    return {
      title: notification.appName,
      body: '민감한 콘텐츠 숨김 (탭하여 앱에서 확인)',
      masked: true,
    };
  }
  return {
    title: notification.title,
    body: notification.body,
    masked: false,
  };
}

export function filterVisibleNotifications(
  notifications: SpotNotification[],
  settings: SpotSettings,
): SpotNotification[] {
  if (!settings.enabled) return [];

  const filtered = notifications.filter((item) => {
    if (item.appId === 'system') {
      return settings.systemEvents.some((ev) => ev.enabled && ev.id === item.category);
    }
    const app = settings.apps.find((a) => a.id === item.appId);
    if (app && !app.enabled) return false;
    if (settings.ignorePersistent && item.persistent && item.category !== 'music' && item.category !== 'timer' && item.category !== 'call') {
      return false;
    }
    if (settings.hideSensitiveContent && item.sensitive) {
      // Kept visible but masked by formatNotificationText so user knows an OTP arrived
      return true;
    }
    return true;
  });

  const ordered = settings.reverseOrder ? [...filtered].reverse() : filtered;

  if (settings.notificationCountMode === 'recent') {
    return ordered.slice(0, 1);
  }
  return ordered;
}

export function resetPositionSettings(settings: SpotSettings): SpotSettings {
  return {
    ...settings,
    anchor: 'center',
    offsetX: GALAXY_S23_PLUS_SPECS.defaultOffsetX,
    offsetY: GALAXY_S23_PLUS_SPECS.defaultOffsetY,
    widthDelta: GALAXY_S23_PLUS_SPECS.defaultWidthDelta,
    heightDelta: GALAXY_S23_PLUS_SPECS.defaultHeightDelta,
    cornerRadiusPct: GALAXY_S23_PLUS_SPECS.defaultCornerRadiusPct,
    maxWidthPct: GALAXY_S23_PLUS_SPECS.defaultMaxWidthPct,
  };
}

export function mergeStoredSettings(raw: unknown): SpotSettings {
  if (!raw || typeof raw !== 'object') return DEFAULT_SETTINGS;
  const candidate = raw as Partial<SpotSettings>;
  return {
    ...DEFAULT_SETTINGS,
    ...candidate,
    apps: Array.isArray(candidate.apps) && candidate.apps.length > 0 ? candidate.apps : DEFAULT_SETTINGS.apps,
    systemEvents:
      Array.isArray(candidate.systemEvents) && candidate.systemEvents.length > 0
        ? candidate.systemEvents
        : DEFAULT_SETTINGS.systemEvents,
  };
}
