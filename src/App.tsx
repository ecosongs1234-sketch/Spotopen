import { useEffect, useMemo, useState } from 'react';
import { ArrowLeft, Play } from 'lucide-react';
import {
  DEFAULT_SETTINGS,
  DEMO_NOTIFICATIONS,
  type PreviewMode,
  type SettingsRoute,
  type SpotNotification,
  type SpotSettings,
} from './types/spot';
import { filterVisibleNotifications } from './utils/spotLogic';
import { loadSettings, saveSettings } from './utils/storage';
import { GalaxyS23Preview } from './components/GalaxyS23Preview';
import { SettingsPanels } from './components/SettingsPanels';
import { ApkExportPanel } from './components/ApkExportPanel';
import { SpotLogo } from './components/SpotLogo';

const ROUTE_TITLES: Record<SettingsRoute, string> = {
  home: 'SpotOpen',
  notifications: '알림',
  gestures: '모션 및 제스처',
  appearance: '표시 방식',
  position: '팝업 크기',
  lockscreen: 'Lockscreen Apps',
  lab: '실험실',
  export: 'APK 빌드 및 소스',
};

const VALID_ROUTES: SettingsRoute[] = [
  'home',
  'notifications',
  'gestures',
  'appearance',
  'position',
  'lockscreen',
  'lab',
  'export',
];

function getInitialRoute(): SettingsRoute {
  try {
    const tab = new URLSearchParams(window.location.search).get('tab');
    if (tab && VALID_ROUTES.includes(tab as SettingsRoute)) {
      return tab as SettingsRoute;
    }
  } catch {
    // Ignore invalid URL environments
  }
  return 'home';
}

export default function App() {
  const [settings, setSettings] = useState<SpotSettings>(() => loadSettings());
  const [route, setRoute] = useState<SettingsRoute>(() => getInitialRoute());
  const [previewMode, setPreviewMode] = useState<PreviewMode>('home');
  const [queue, setQueue] = useState<SpotNotification[]>(DEMO_NOTIFICATIONS.slice(0, 3));
  const [expanded, setExpanded] = useState(false);
  const [isPlayingMusic, setIsPlayingMusic] = useState(true);
  const [cycleIndex, setCycleIndex] = useState(0);

  useEffect(() => {
    saveSettings(settings);
  }, [settings]);

  const visibleQueue = useMemo(
    () => filterVisibleNotifications(queue, settings),
    [queue, settings],
  );

  const activeNotification = visibleQueue[0] ?? null;
  const secondaryNotification = visibleQueue[1] ?? null;

  const updateSettings = (patch: Partial<SpotSettings>) => {
    setSettings((prev) => ({ ...prev, ...patch }));
  };

  const handleResetAll = () => {
    setSettings(DEFAULT_SETTINGS);
    setQueue(DEMO_NOTIFICATIONS.slice(0, 3));
    setExpanded(false);
    setPreviewMode('home');
  };

  const handleToggleApp = (appId: string, enabled: boolean) => {
    setSettings((prev) => ({
      ...prev,
      apps: prev.apps.map((app) => (app.id === appId ? { ...app, enabled } : app)),
    }));
  };

  const handleToggleSystemEvent = (
    eventId: 'charging' | 'bluetooth' | 'silent' | 'hotspot',
    enabled: boolean,
  ) => {
    setSettings((prev) => ({
      ...prev,
      systemEvents: prev.systemEvents.map((ev) => (ev.id === eventId ? { ...ev, enabled } : ev)),
    }));
  };

  const handleTriggerNotification = (kind: SpotNotification['category'] | 'otp') => {
    const match =
      kind === 'otp'
        ? DEMO_NOTIFICATIONS.find((n) => n.sensitive)
        : DEMO_NOTIFICATIONS.find((n) => n.category === kind && !n.sensitive);

    if (!match) return;
    setQueue((prev) => [match, ...prev.filter((item) => item.id !== match.id)]);
    if (settings.autoExpandMessages && match.category === 'message') {
      setExpanded(true);
    }
    if (!settings.enabled) {
      updateSettings({ enabled: true });
    }
  };

  const handlePlaySample = () => {
    const next = DEMO_NOTIFICATIONS[cycleIndex % DEMO_NOTIFICATIONS.length];
    setCycleIndex((i) => i + 1);
    setQueue((prev) => [next, ...prev.filter((item) => item.id !== next.id)]);
    setExpanded(true);
    if (!settings.enabled) {
      updateSettings({ enabled: true });
    }
  };

  const handleDismissActive = () => {
    if (!activeNotification) return;
    setQueue((prev) => prev.filter((item) => item.id !== activeNotification.id));
    setExpanded(false);
  };

  const handleCycleNext = () => {
    if (queue.length < 2) return;
    setQueue((prev) => {
      const [first, ...rest] = prev;
      return [...rest, first];
    });
  };

  const handleNavigate = (nextRoute: SettingsRoute) => {
    setRoute(nextRoute);
    if (nextRoute === 'lockscreen') {
      setPreviewMode('lockscreen');
    } else if (previewMode === 'lockscreen' && nextRoute !== 'export') {
      setPreviewMode('home');
    }
  };

  return (
    <div className="min-h-screen bg-[#000000] text-[#FFFFFF] flex flex-col">
      {/* Flat solid top bar — strictly black, white, primary colors */}
      <header className="sticky top-0 z-30 h-16 bg-[#000000] border-b border-[#FFFFFF] px-5 lg:px-10 flex items-center justify-between gap-6">
        <div className="flex items-center gap-3 min-w-0">
          {route !== 'home' ? (
            <button
              type="button"
              onClick={() => handleNavigate('home')}
              aria-label="메인 설정으로 돌아가기"
              className="flex h-9 w-9 shrink-0 items-center justify-center rounded-lg border border-[#FFFFFF] hover:bg-[#1E88E5] hover:border-[#1E88E5] text-[#FFFFFF] transition-colors cursor-pointer"
            >
              <ArrowLeft className="w-5 h-5" />
            </button>
          ) : (
            <SpotLogo size={30} />
          )}
          <h1 className="text-[19px] font-bold tracking-tight text-[#FFFFFF] whitespace-nowrap truncate">
            {ROUTE_TITLES[route]}
          </h1>
        </div>

        <nav className="hidden md:flex items-center gap-6 text-[13.5px] font-semibold text-[#FFFFFF]">
          {(
            [
              { id: 'home', label: '설정' },
              { id: 'position', label: '위치 · 크기' },
              { id: 'lockscreen', label: '잠금 화면' },
              { id: 'lab', label: '실험실' },
              { id: 'export', label: 'APK 빌드' },
            ] as const
          ).map((link) => (
            <button
              key={link.id}
              type="button"
              onClick={() => handleNavigate(link.id)}
              className={`whitespace-nowrap shrink-0 py-1 border-b-2 transition-colors cursor-pointer ${
                route === link.id
                  ? link.id === 'lab'
                    ? 'border-[#FBC02D] text-[#FBC02D]'
                    : link.id === 'export'
                      ? 'border-[#E53935] text-[#E53935]'
                      : 'border-[#1E88E5] text-[#1E88E5]'
                  : 'border-transparent hover:text-[#FBC02D]'
              }`}
            >
              {link.label}
            </button>
          ))}
        </nav>

        <button
          type="button"
          onClick={handlePlaySample}
          aria-label="알림 테스트 실행"
          className="flex items-center gap-1.5 px-3.5 py-2 rounded-lg bg-[#1E88E5] hover:bg-[#E53935] text-[#FFFFFF] text-[13px] font-bold whitespace-nowrap shrink-0 transition-colors cursor-pointer"
        >
          <Play className="w-3.5 h-3.5 fill-current" aria-hidden="true" />
          테스트
        </button>
      </header>

      {/* Main desktop 2-column workspace (generous breathing room) */}
      <main className="flex-1 w-full max-w-6xl mx-auto px-5 lg:px-10 py-7 lg:py-10">
        <div className="grid grid-cols-1 lg:grid-cols-[360px_minmax(0,1fr)] gap-10 lg:gap-12 items-start">
          {/* Left column: Sticky Galaxy S23+ interactive preview */}
          <div className="lg:sticky lg:top-[92px] flex justify-center">
            <GalaxyS23Preview
              settings={settings}
              activeNotification={activeNotification}
              secondaryNotification={secondaryNotification}
              expanded={expanded}
              isPlayingMusic={isPlayingMusic}
              previewMode={previewMode}
              onPreviewModeChange={setPreviewMode}
              onToggleExpand={() => {
                if (activeNotification) {
                  setExpanded((v) => !v);
                } else {
                  handlePlaySample();
                }
              }}
              onDismissActive={handleDismissActive}
              onCycleNext={handleCycleNext}
              onToggleMusicPlay={() => setIsPlayingMusic((v) => !v)}
              onTriggerNotification={handleTriggerNotification}
            />
          </div>

          {/* Right column: Full free settings or APK export panel */}
          <div className={`min-w-0 pb-10 ${route === 'export' ? 'order-first lg:order-none' : ''}`}>
            {route === 'export' ? (
              <ApkExportPanel settings={settings} />
            ) : (
              <SettingsPanels
                route={route}
                settings={settings}
                onNavigate={handleNavigate}
                onUpdate={updateSettings}
                onResetAll={handleResetAll}
                onToggleApp={handleToggleApp}
                onToggleSystemEvent={handleToggleSystemEvent}
              />
            )}
          </div>
        </div>
      </main>
    </div>
  );
}
