export type SettingsRoute =
  | 'home'
  | 'notifications'
  | 'gestures'
  | 'appearance'
  | 'position'
  | 'lockscreen'
  | 'lab'
  | 'export';

export type PreviewMode = 'home' | 'lockscreen' | 'landscape';

export type AnchorPosition = 'left' | 'center' | 'right';
export type NotificationCountMode = 'recent' | 'all';
export type IconSourceMode = 'contact_or_art' | 'app_icon' | 'small_icon';
export type ColorMode = 'default' | 'auto' | 'app';
export type NotificationCategory = 'message' | 'music' | 'timer' | 'call' | 'nav' | 'charging';

export type CollapsedGestureAction = 'toggle_expand' | 'open_app' | 'dismiss' | 'next_track';
export type ExpandedGestureAction = 'copy_text' | 'dismiss' | 'next_notification' | 'quick_reply';

export interface SpotAppItem {
  id: string;
  name: string;
  packageName: string;
  category: '메신저' | '미디어' | '통화·유틸' | '내비게이션';
  enabled: boolean;
  customColor: string;
}

export interface SystemEventItem {
  id: 'charging' | 'bluetooth' | 'silent' | 'hotspot';
  label: string;
  enabled: boolean;
}

export interface SpotSettings {
  enabled: boolean;

  // Notifications
  apps: SpotAppItem[];
  systemEvents: SystemEventItem[];
  notificationCountMode: NotificationCountMode;
  hideWhenScreenOff: boolean;
  ignorePersistent: boolean;
  ignoreInDnd: boolean;
  hideSensitiveContent: boolean;

  // Motion & Gestures (General)
  allowTwoPopups: boolean;
  autoExpandMessages: boolean;
  hideWhenAppOpen: boolean;
  landscapeAtCamera: boolean;
  alwaysShowCutout: boolean;
  liveActivities: boolean;
  showOnLockscreen: boolean;
  collapsedTap: CollapsedGestureAction;
  collapsedLongPress: CollapsedGestureAction;
  collapsedSwipe: CollapsedGestureAction;
  expandedLongPress: ExpandedGestureAction;
  expandedSwipeLeft: ExpandedGestureAction;
  expandedSwipeRight: ExpandedGestureAction;
  expandedQuickReply: boolean;

  // Appearance
  notchStyle: boolean;
  showBackgroundActions: boolean;
  fastAnimation: boolean;
  premiumAnimation: boolean;
  interactiveStatusBar: boolean;
  reverseOrder: boolean;
  showImages: boolean;
  maxTextLines: number;
  defaultColor: string;
  colorMode: ColorMode;
  showVisualizer: boolean;
  showMusicControls: boolean;
  iconSource: IconSourceMode;

  // Position & Size (calibrated for Galaxy S23+ 1080x2340, 393dpi)
  anchor: AnchorPosition;
  offsetX: number;
  offsetY: number;
  widthDelta: number;
  heightDelta: number;
  cornerRadiusPct: number;
  maxWidthPct: number;

  // Lockscreen Apps
  lockscreenAppsEnabled: boolean;
  lockscreenMusic: boolean;
  lockscreenTimer: boolean;
  lockscreenVoice: boolean;
  lockscreenNav: boolean;
  lockscreenAutoLayout: boolean;
  lockscreenBottomMarginDp: number;
  lockscreenWidthPct: number;
  lockscreenHeightDp: number;
  samsungNowBarCompat: boolean;

  // 실험실 (글로벌 구글 리뷰 개선 기능)
  labBurnInShift: boolean;
  labAutoHideLandscape: boolean;
  labSpamCooldownSec: number;
  labPassThroughIdle: boolean;
  labEcoBatterySaver: boolean;
  labAutoCollapseSec: number;
  labStrictPrivacy: boolean;
}

export interface SpotNotification {
  id: string;
  appId: string;
  appName: string;
  category: NotificationCategory;
  title: string;
  body: string;
  timestamp: string;
  sensitive?: boolean;
  persistent?: boolean;
  accentColor: string;
  meta?: string;
}

export const GALAXY_S23_PLUS_SPECS = {
  model: 'Galaxy S23+',
  modelCode: 'SM-S916N',
  widthPx: 1080,
  heightPx: 2340,
  dpi: 393,
  aspectRatio: '19.5:9',
  cameraCutoutDp: 24,
  defaultStatusBarDp: 34,
  defaultOffsetX: 0,
  defaultOffsetY: 11,
  defaultWidthDelta: 0,
  defaultHeightDelta: 0,
  defaultCornerRadiusPct: 60,
  defaultMaxWidthPct: 96,
} as const;

export const DEFAULT_APPS: SpotAppItem[] = [
  { id: 'kakaotalk', name: '카카오톡', packageName: 'com.kakao.talk', category: '메신저', enabled: true, customColor: '#FBC02D' },
  { id: 'messages', name: '삼성 메시지', packageName: 'com.samsung.android.messaging', category: '메신저', enabled: true, customColor: '#1E88E5' },
  { id: 'spotify', name: 'Spotify', packageName: 'com.spotify.music', category: '미디어', enabled: true, customColor: '#E53935' },
  { id: 'ytmusic', name: 'YouTube Music', packageName: 'com.google.android.apps.youtube.music', category: '미디어', enabled: true, customColor: '#E53935' },
  { id: 'clock', name: '시계 (타이머)', packageName: 'com.sec.android.app.clockpackage', category: '통화·유틸', enabled: true, customColor: '#1E88E5' },
  { id: 'phone', name: '전화', packageName: 'com.samsung.android.dialer', category: '통화·유틸', enabled: true, customColor: '#1E88E5' },
  { id: 'tmap', name: 'TMAP', packageName: 'com.skt.tmap.ku', category: '내비게이션', enabled: true, customColor: '#1E88E5' },
  { id: 'naver_map', name: '네이버 지도', packageName: 'com.nhn.android.nmap', category: '내비게이션', enabled: true, customColor: '#FBC02D' },
];

export const DEFAULT_SYSTEM_EVENTS: SystemEventItem[] = [
  { id: 'charging', label: '충전 시작 및 완충 알림', enabled: true },
  { id: 'bluetooth', label: '블루투스 기기 연결', enabled: true },
  { id: 'silent', label: '무음 / 진동 모드 전환', enabled: true },
  { id: 'hotspot', label: '모바일 핫스팟 활성', enabled: false },
];

export const DEFAULT_SETTINGS: SpotSettings = {
  enabled: true,

  apps: DEFAULT_APPS,
  systemEvents: DEFAULT_SYSTEM_EVENTS,
  notificationCountMode: 'all',
  hideWhenScreenOff: true,
  ignorePersistent: true,
  ignoreInDnd: false,
  hideSensitiveContent: true,

  allowTwoPopups: true,
  autoExpandMessages: false,
  hideWhenAppOpen: true,
  landscapeAtCamera: true,
  alwaysShowCutout: true,
  liveActivities: true,
  showOnLockscreen: true,
  collapsedTap: 'toggle_expand',
  collapsedLongPress: 'open_app',
  collapsedSwipe: 'dismiss',
  expandedLongPress: 'copy_text',
  expandedSwipeLeft: 'dismiss',
  expandedSwipeRight: 'next_notification',
  expandedQuickReply: true,

  notchStyle: false,
  showBackgroundActions: true,
  fastAnimation: false,
  premiumAnimation: true,
  interactiveStatusBar: true,
  reverseOrder: false,
  showImages: true,
  maxTextLines: 5,
  defaultColor: '#000000',
  colorMode: 'default',
  showVisualizer: true,
  showMusicControls: true,
  iconSource: 'contact_or_art',

  anchor: 'center',
  offsetX: GALAXY_S23_PLUS_SPECS.defaultOffsetX,
  offsetY: GALAXY_S23_PLUS_SPECS.defaultOffsetY,
  widthDelta: GALAXY_S23_PLUS_SPECS.defaultWidthDelta,
  heightDelta: GALAXY_S23_PLUS_SPECS.defaultHeightDelta,
  cornerRadiusPct: GALAXY_S23_PLUS_SPECS.defaultCornerRadiusPct,
  maxWidthPct: GALAXY_S23_PLUS_SPECS.defaultMaxWidthPct,

  lockscreenAppsEnabled: true,
  lockscreenMusic: true,
  lockscreenTimer: true,
  lockscreenVoice: true,
  lockscreenNav: true,
  lockscreenAutoLayout: true,
  lockscreenBottomMarginDp: 34,
  lockscreenWidthPct: 58,
  lockscreenHeightDp: 54,
  samsungNowBarCompat: false,

  labBurnInShift: true,
  labAutoHideLandscape: true,
  labSpamCooldownSec: 5,
  labPassThroughIdle: true,
  labEcoBatterySaver: true,
  labAutoCollapseSec: 5,
  labStrictPrivacy: true,
};

export const DEMO_NOTIFICATIONS: SpotNotification[] = [
  {
    id: 'n-msg-1',
    appId: 'kakaotalk',
    appName: '카카오톡',
    category: 'message',
    title: '김민수',
    body: '오늘 저녁 7시에 강남역 10번 출구에서 볼까? 늦으면 메시지 줘.',
    timestamp: '20:38',
    accentColor: '#FBC02D',
    meta: '방금 전',
  },
  {
    id: 'n-music-1',
    appId: 'spotify',
    appName: 'Spotify',
    category: 'music',
    title: 'Night Drive',
    body: 'Sora Kim · Late Transit',
    timestamp: '20:36',
    accentColor: '#E53935',
    meta: '01:42 / 03:28',
  },
  {
    id: 'n-timer-1',
    appId: 'clock',
    appName: '시계',
    category: 'timer',
    title: '집중 타이머',
    body: '25분 집중 세션 진행 중',
    timestamp: '20:35',
    persistent: true,
    accentColor: '#1E88E5',
    meta: '12:40 남음',
  },
  {
    id: 'n-otp-1',
    appId: 'messages',
    appName: '삼성 메시지',
    category: 'message',
    title: '인증번호 안내',
    body: '본인확인 인증번호 [482910]를 입력해 주세요.',
    timestamp: '20:34',
    sensitive: true,
    accentColor: '#1E88E5',
    meta: '보안 알림',
  },
  {
    id: 'n-nav-1',
    appId: 'tmap',
    appName: 'TMAP',
    category: 'nav',
    title: '테헤란로 우회전',
    body: '320m 앞 우회전 · 도착 예정 20:54',
    timestamp: '20:32',
    accentColor: '#1E88E5',
    meta: '8.4km',
  },
  {
    id: 'n-charging-1',
    appId: 'system',
    appName: '시스템',
    category: 'charging',
    title: '초고속 충전 중',
    body: '배터리 78% · 완충까지 약 24분',
    timestamp: '20:30',
    accentColor: '#FBC02D',
    meta: '45W',
  },
];
