import {
  BatteryCharging,
  Bell,
  Camera,
  Clock,
  Lock,
  MapPin,
  MessageSquare,
  Mic,
  Music,
  Navigation,
  Pause,
  Phone,
  Play,
  Settings,
  SkipBack,
  SkipForward,
  Wifi,
  X,
} from 'lucide-react';
import {
  GALAXY_S23_PLUS_SPECS,
  type PreviewMode,
  type SpotNotification,
  type SpotSettings,
} from '../types/spot';
import {
  computeIslandDimensions,
  formatNotificationText,
  resolveIslandSurfaceColor,
} from '../utils/spotLogic';

interface GalaxyS23PreviewProps {
  settings: SpotSettings;
  activeNotification: SpotNotification | null;
  secondaryNotification: SpotNotification | null;
  expanded: boolean;
  isPlayingMusic: boolean;
  previewMode: PreviewMode;
  onPreviewModeChange: (mode: PreviewMode) => void;
  onToggleExpand: () => void;
  onDismissActive: () => void;
  onCycleNext: () => void;
  onToggleMusicPlay: () => void;
  onTriggerNotification: (category: SpotNotification['category'] | 'otp') => void;
}

function renderCategoryIcon(category: SpotNotification['category'], color: string) {
  const props = { className: 'w-4 h-4 shrink-0', style: { color } };
  switch (category) {
    case 'music':
      return <Music {...props} />;
    case 'timer':
      return <Clock {...props} />;
    case 'nav':
      return <Navigation {...props} />;
    case 'charging':
      return <BatteryCharging {...props} />;
    case 'call':
    case 'message':
    default:
      return <MessageSquare {...props} />;
  }
}

export function GalaxyS23Preview({
  settings,
  activeNotification,
  secondaryNotification,
  expanded,
  isPlayingMusic,
  previewMode,
  onPreviewModeChange,
  onToggleExpand,
  onDismissActive,
  onCycleNext,
  onToggleMusicPlay,
  onTriggerNotification,
}: GalaxyS23PreviewProps) {
  const showPopup =
    settings.enabled &&
    (previewMode !== 'lockscreen' || settings.showOnLockscreen) &&
    !(previewMode === 'landscape' && settings.labAutoHideLandscape) &&
    (activeNotification !== null || settings.alwaysShowCutout);

  const dims = computeIslandDimensions(settings, expanded && !!activeNotification, !!activeNotification);
  const surfaceColor = resolveIslandSurfaceColor(settings, activeNotification);
  const formatted = activeNotification
    ? formatNotificationText(activeNotification, settings)
    : null;

  const anchorJustify =
    settings.anchor === 'left'
      ? 'justify-start pl-4'
      : settings.anchor === 'right'
        ? 'justify-end pr-4'
        : 'justify-center';

  const durationClass = settings.fastAnimation ? 'duration-150' : 'duration-200';
  const showDualPill =
    settings.allowTwoPopups &&
    !expanded &&
    !!activeNotification &&
    !!secondaryNotification &&
    showPopup;

  const isLandscape = previewMode === 'landscape';
  const isExpandedCard = expanded && !!activeNotification;
  const effectiveBg =
    settings.colorMode === 'default' && (settings.defaultColor === '#090A0C' || !settings.defaultColor)
      ? '#000000'
      : surfaceColor;
  const isLightSurface = effectiveBg.toUpperCase() === '#FFFFFF' || effectiveBg.toUpperCase() === '#FBC02D';
  const textInk = isLightSurface ? '#000000' : '#FFFFFF';
  // Concave ears ONLY when collapsed in Notch Mode; expanded Notch turns into a rounded card flush at top!
  const isNotchCollapsed = settings.notchStyle && !isLandscape && !isExpandedCard;
  const isNotchExpanded = settings.notchStyle && !isLandscape && isExpandedCard;
  const earSize = 12;
  const notchDropPx = isNotchCollapsed ? Math.min(28, Math.max(0, settings.offsetY)) : 0;
  const collapsedContentH = Math.max(isNotchCollapsed ? 28 : 24, dims.heightPx);
  const collapsedHeightPx = isNotchCollapsed
    ? notchDropPx + collapsedContentH + 8
    : collapsedContentH;
  const expandedMinHeightPx = Math.max(96, dims.heightPx);

  return (
    <section
      aria-label="갤럭시 S23+ 실시간 미리보기"
      className="flex flex-col items-center gap-3.5"
    >
      {/* Mode switcher — strictly black, white, primary blue */}
      <div className="flex items-center gap-1 rounded-lg bg-[#000000] border border-[#FFFFFF] p-1">
        {(
          [
            { id: 'home', label: '홈 화면' },
            { id: 'lockscreen', label: '잠금 화면' },
            { id: 'landscape', label: '가로 모드' },
          ] as const
        ).map((tab) => (
          <button
            key={tab.id}
            type="button"
            onClick={() => onPreviewModeChange(tab.id)}
            className={`px-3 py-1.5 text-xs font-bold rounded-md transition-colors duration-150 whitespace-nowrap shrink-0 cursor-pointer ${
              previewMode === tab.id
                ? 'bg-[#1E88E5] text-[#FFFFFF]'
                : 'text-[#FFFFFF] hover:text-[#FBC02D]'
            }`}
          >
            {tab.label}
          </button>
        ))}
      </div>

      {/* Galaxy S23+ Flat Hardware Frame (strictly black & white) */}
      <div
        className={`relative bg-[#000000] border-2 border-[#FFFFFF] rounded-[36px] p-2 transition-all duration-200 ${
          isLandscape ? 'w-full max-w-[500px] aspect-[19.5/9]' : 'w-[308px] max-w-full aspect-[19.5/36.5]'
        }`}
      >
        <div className="relative h-full w-full overflow-hidden rounded-[28px] bg-[#000000] flex flex-col">
          {/* Physical front camera punch-hole */}
          {!isLandscape && (
            <span
              aria-hidden="true"
              className={`pointer-events-none absolute left-1/2 top-[16px] z-30 -translate-x-1/2 h-[14px] w-[14px] rounded-full bg-[#000000] border border-[#FFFFFF]/50 transition-opacity ${durationClass} ${
                isExpandedCard ? 'opacity-0' : 'opacity-100'
              }`}
            />
          )}

          {/* Status bar */}
          <div
            className={`relative z-10 flex items-center justify-between px-4 pt-3 text-[11px] font-semibold text-[#FFFFFF] tabular-nums transition-opacity ${durationClass}`}
          >
            <span
              className={`transition-all ${durationClass}`}
              style={{
                transform:
                  settings.interactiveStatusBar && isExpandedCard
                    ? 'translateX(-6px) scale(0.92)'
                    : 'none',
                opacity: settings.interactiveStatusBar && isExpandedCard ? 0 : 1,
              }}
            >
              20:38
            </span>

            <div
              className={`flex items-center gap-1 transition-all ${durationClass}`}
              style={{
                transform:
                  settings.interactiveStatusBar && isExpandedCard
                    ? 'translateX(6px) scale(0.92)'
                    : 'none',
                opacity: settings.interactiveStatusBar && isExpandedCard ? 0 : 1,
              }}
            >
              {!showDualPill && <Wifi className="w-3 h-3" aria-hidden="true" />}
              {!showDualPill && <span>5G</span>}
              <span>84%</span>
            </div>
          </div>

          {/* Dynamic Island Overlay Layer */}
          {showPopup && (
            <div
              className={`absolute left-0 right-0 z-20 flex items-start ${anchorJustify} ${
                isLandscape ? 'top-2' : 'top-0'
              }`}
              style={{
                paddingTop: isLandscape
                  ? '6px'
                  : settings.notchStyle
                    ? '0px'
                    : `${Math.max(0, dims.offsetYPx - 2)}px`,
              }}
            >
              <div
                className="relative flex items-center justify-center transition-transform"
                style={{
                  transform: `translateX(${isLandscape && settings.landscapeAtCamera ? 0 : dims.offsetXPx}px)`,
                }}
              >
                <div
                  data-testid="dynamic-island-pill"
                  style={{
                    width: `${
                      isExpandedCard
                        ? Math.min(isNotchExpanded ? 264 : 272, isLandscape ? 270 : 264)
                        : activeNotification
                          ? isNotchCollapsed
                            ? Math.max(92, Math.min(124, dims.widthPx - 32))
                            : Math.max(96, Math.min(144, dims.widthPx - 24))
                          : dims.widthPx
                    }px`,
                    height: isExpandedCard ? undefined : `${collapsedHeightPx}px`,
                    minHeight: `${isExpandedCard ? expandedMinHeightPx : collapsedHeightPx}px`,
                    backgroundColor: effectiveBg,
                    color: textInk,
                    borderRadius: isNotchCollapsed
                      ? `0 0 ${dims.borderRadiusPx}px ${dims.borderRadiusPx}px`
                      : `${isNotchExpanded ? Math.max(20, dims.borderRadiusPx) : dims.borderRadiusPx}px`,
                    maxWidth: `${dims.maxExpandedWidthPct}%`,
                  }}
                  className={`relative text-left transition-all ${durationClass} ${
                    isNotchCollapsed
                      ? 'border-x border-b border-t-0 border-[#FFFFFF]'
                      : 'border border-[#FFFFFF]'
                  }`}
                >
                  {/* Concave shoulder ears ONLY while collapsed in Notch Mode */}
                  {isNotchCollapsed && (
                    <>
                      <span
                        aria-hidden="true"
                        className="pointer-events-none absolute -top-[2px] -left-[1px] -right-[1px] h-[3px]"
                        style={{ backgroundColor: effectiveBg }}
                      />
                      <span
                        aria-hidden="true"
                        className="pointer-events-none absolute top-0 -left-[1px] w-[2px]"
                        style={{ height: `${earSize}px`, backgroundColor: effectiveBg }}
                      />
                      <span
                        aria-hidden="true"
                        className="pointer-events-none absolute top-0 -right-[1px] w-[2px]"
                        style={{ height: `${earSize}px`, backgroundColor: effectiveBg }}
                      />
                      <svg
                        data-testid="notch-ear-left"
                        aria-hidden="true"
                        width={earSize}
                        height={earSize}
                        viewBox={`0 0 ${earSize} ${earSize}`}
                        className="pointer-events-none absolute top-0 -left-[12px] block overflow-visible"
                      >
                        <path
                          d={`M0,0 L${earSize},0 L${earSize},${earSize} A${earSize},${earSize} 0 0,0 0,0 Z`}
                          fill={effectiveBg}
                        />
                        <path
                          d={`M0,0.5 A${earSize},${earSize} 0 0,1 ${earSize - 0.5},${earSize}`}
                          fill="none"
                          stroke="#FFFFFF"
                          strokeWidth="1"
                        />
                      </svg>
                      <svg
                        data-testid="notch-ear-right"
                        aria-hidden="true"
                        width={earSize}
                        height={earSize}
                        viewBox={`0 0 ${earSize} ${earSize}`}
                        className="pointer-events-none absolute top-0 -right-[12px] block overflow-visible"
                      >
                        <path
                          d={`M0,0 L${earSize},0 A${earSize},${earSize} 0 0,0 0,${earSize} Z`}
                          fill={effectiveBg}
                        />
                        <path
                          d={`M0.5,${earSize} A${earSize},${earSize} 0 0,1 ${earSize},0.5`}
                          fill="none"
                          stroke="#FFFFFF"
                          strokeWidth="1"
                        />
                      </svg>
                    </>
                  )}

                  {!activeNotification ? (
                    <button
                      type="button"
                      aria-label="가상 펀치홀"
                      onClick={onToggleExpand}
                      className="block h-full w-full cursor-pointer rounded-[inherit] focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-[#1E88E5]"
                    />
                  ) : !expanded ? (
                    /* Collapsed dynamicSpot 3-zone pill flanking the S23+ punch-hole */
                    <button
                      type="button"
                      aria-label="팝업 확장"
                      onClick={onToggleExpand}
                      style={{
                        paddingTop: isNotchCollapsed ? `${notchDropPx + 4}px` : undefined,
                        paddingBottom: isNotchCollapsed ? '5px' : undefined,
                        paddingLeft: isNotchCollapsed ? '11px' : undefined,
                        paddingRight: isNotchCollapsed ? '11px' : undefined,
                      }}
                      className="w-full h-full flex items-center justify-between px-2 py-1 cursor-pointer focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-[#1E88E5] rounded-[inherit]"
                    >
                      <span
                        className={`flex shrink-0 items-center justify-center rounded-full border border-[#FFFFFF]/30 ${
                          dims.heightPx <= 28 ? 'h-4 w-4' : 'h-5 w-5'
                        }`}
                        style={{ backgroundColor: '#000000' }}
                      >
                        {settings.iconSource === 'small_icon' ? (
                          <Bell className="w-3 h-3 text-[#1E88E5]" aria-hidden="true" />
                        ) : (
                          renderCategoryIcon(activeNotification.category, activeNotification.accentColor)
                        )}
                      </span>

                      <span className="flex-1 min-w-[24px]" aria-hidden="true" />

                      {activeNotification.category === 'music' && settings.showVisualizer ? (
                        <div className="flex items-end gap-[2px] h-3 shrink-0 pr-0.5" aria-hidden="true">
                          <span className={`w-[2.5px] rounded-sm bg-[#FBC02D] ${isPlayingMusic ? 'eq-bar h-3' : 'h-1.5'}`} />
                          <span className={`w-[2.5px] rounded-sm bg-[#FBC02D] ${isPlayingMusic ? 'eq-bar h-3' : 'h-2'}`} />
                          <span className={`w-[2.5px] rounded-sm bg-[#FBC02D] ${isPlayingMusic ? 'eq-bar h-3' : 'h-1'}`} />
                          <span className={`w-[2.5px] rounded-sm bg-[#FBC02D] ${isPlayingMusic ? 'eq-bar h-3' : 'h-2'}`} />
                        </div>
                      ) : activeNotification.category === 'timer' ? (
                        <span className="font-mono text-[10px] font-bold text-[#1E88E5] tabular-nums shrink-0 pr-0.5">
                          12:40
                        </span>
                      ) : (
                        <span
                          className="h-2 w-2 rounded-full shrink-0 mr-0.5"
                          style={{ backgroundColor: activeNotification.accentColor }}
                          aria-hidden="true"
                        />
                      )}
                    </button>
                  ) : (
                    /* Expanded card: tapping header redirects & clears notification; invisible 44px circle around X */
                    <div className="flex flex-col gap-2.5 px-3.5 py-3">
                      <div className="flex items-center justify-between gap-2">
                        <button
                          type="button"
                          aria-label="알림 열고 지우기"
                          onClick={onDismissActive}
                          className="flex items-center gap-2.5 min-w-0 flex-1 text-left cursor-pointer focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-[#1E88E5] rounded-md"
                        >
                          <div className="flex h-8 w-8 shrink-0 items-center justify-center rounded-lg bg-[#000000] border border-[#FFFFFF]">
                            {renderCategoryIcon(activeNotification.category, activeNotification.accentColor)}
                          </div>
                          <div className="min-w-0">
                            <div className="text-[13px] font-bold truncate" style={{ color: textInk }}>
                              {formatted?.title}
                            </div>
                            <div className="text-[11px] flex items-center gap-1.5 opacity-75" style={{ color: textInk }}>
                              <span>{activeNotification.appName}</span>
                              <span aria-hidden="true">·</span>
                              <span className="tabular-nums">{activeNotification.timestamp}</span>
                            </div>
                          </div>
                        </button>

                        {/* Invisible 44px circular touch zone wrapping the visible 28px red X badge */}
                        <button
                          type="button"
                          aria-label="알림 닫기"
                          onClick={onDismissActive}
                          data-testid="expanded-close-hit"
                          className="relative -m-2 flex h-11 w-11 shrink-0 items-center justify-center rounded-full bg-transparent cursor-pointer focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-[#E53935]"
                        >
                          <span className="flex h-7 w-7 items-center justify-center rounded-full bg-[#E53935] text-[#FFFFFF]">
                            <X className="w-3.5 h-3.5" aria-hidden="true" />
                          </span>
                        </button>
                      </div>

                      <p
                        className="text-[12px] leading-relaxed break-words"
                        style={{
                          color: textInk,
                          display: '-webkit-box',
                          WebkitLineClamp: settings.maxTextLines,
                          WebkitBoxOrient: 'vertical',
                          overflow: 'hidden',
                        }}
                      >
                        {formatted?.body}
                      </p>

                      {activeNotification.category === 'music' && settings.showMusicControls && (
                        <div className="flex items-center justify-between pt-1">
                          <span className="font-mono text-[10px] opacity-80 tabular-nums" style={{ color: textInk }}>
                            {activeNotification.meta}
                          </span>
                          <div className="flex items-center gap-2">
                            <button
                              type="button"
                              aria-label="이전 곡"
                              onClick={(e) => {
                                e.stopPropagation();
                                onCycleNext();
                              }}
                              className="flex h-8 w-8 items-center justify-center rounded-full border border-[#FFFFFF] bg-[#000000] text-[#FFFFFF] hover:bg-[#E53935] hover:border-[#E53935] cursor-pointer"
                            >
                              <SkipBack className="w-3.5 h-3.5" />
                            </button>
                            <button
                              type="button"
                              aria-label={isPlayingMusic ? '일시정지' : '재생'}
                              onClick={(e) => {
                                e.stopPropagation();
                                onToggleMusicPlay();
                              }}
                              className="flex h-9 w-9 items-center justify-center rounded-full bg-[#1E88E5] text-[#FFFFFF] cursor-pointer"
                            >
                              {isPlayingMusic ? <Pause className="w-4 h-4" /> : <Play className="w-4 h-4" />}
                            </button>
                            <button
                              type="button"
                              aria-label="다음 곡"
                              onClick={(e) => {
                                e.stopPropagation();
                                onCycleNext();
                              }}
                              className="flex h-8 w-8 items-center justify-center rounded-full border border-[#FFFFFF] bg-[#000000] text-[#FFFFFF] hover:bg-[#E53935] hover:border-[#E53935] cursor-pointer"
                            >
                              <SkipForward className="w-3.5 h-3.5" />
                            </button>
                          </div>
                        </div>
                      )}

                      {settings.showBackgroundActions && activeNotification.category !== 'music' && (
                        <div className="flex items-center gap-2 pt-0.5">
                          <button
                            type="button"
                            onClick={(e) => {
                              e.stopPropagation();
                              onCycleNext();
                            }}
                            className="flex-1 rounded-full bg-[#000000] border border-[#FFFFFF] py-1.5 text-[11px] font-bold text-[#FFFFFF] hover:bg-[#FBC02D] hover:border-[#FBC02D] hover:text-[#000000] cursor-pointer"
                          >
                            다음 알림
                          </button>
                          <button
                            type="button"
                            onClick={(e) => {
                              e.stopPropagation();
                              onDismissActive();
                            }}
                            className="flex-1 rounded-full bg-[#1E88E5] py-1.5 text-[11px] font-bold text-[#FFFFFF] hover:bg-[#E53935] cursor-pointer"
                          >
                            {activeNotification.category === 'message' && settings.expandedQuickReply
                              ? '확인'
                              : '닫기'}
                          </button>
                        </div>
                      )}
                    </div>
                  )}
                </div>

                {/* Secondary dual popup bubble */}
                {showDualPill && secondaryNotification && (
                  <button
                    type="button"
                    aria-label={`두 번째 알림 보기: ${secondaryNotification.title}`}
                    onClick={onCycleNext}
                    className={`absolute flex shrink-0 items-center justify-center rounded-full border border-[#FFFFFF] cursor-pointer ${
                      isNotchCollapsed
                        ? 'left-[calc(100%+8px)] top-1.5 h-[26px] w-[26px]'
                        : 'left-[calc(100%+6px)] h-[28px] w-[28px]'
                    }`}
                    style={{
                      backgroundColor: '#000000',
                    }}
                  >
                    {renderCategoryIcon(secondaryNotification.category, secondaryNotification.accentColor)}
                  </button>
                )}
              </div>
            </div>
          )}

          {/* Screen body */}
          <div className="flex-1 flex flex-col items-center justify-center px-5 text-center select-none">
            {previewMode === 'lockscreen' ? (
              <div className="mt-4">
                <Lock className="w-5 h-5 mx-auto mb-3 text-[#FBC02D]" aria-hidden="true" />
                <div className="text-[46px] font-bold tracking-tight text-[#FFFFFF] leading-none tabular-nums">
                  20:38
                </div>
                <div className="mt-2 text-xs text-[#FFFFFF]/75">12월 29일 화요일</div>
              </div>
            ) : previewMode === 'landscape' ? (
              <div className="text-xs leading-relaxed text-[#FFFFFF] px-4">
                {settings.labAutoHideLandscape
                  ? '실험실: 가로 전체 화면(유튜브·게임)에서는 팝업이 자동 숨김됩니다.'
                  : settings.landscapeAtCamera
                    ? '가로 모드에서 전면 카메라 위치에 팝업이 고정됩니다.'
                    : '가로 모드 카메라 자동 정렬이 꺼져 있습니다.'}
              </div>
            ) : (
              <div className="w-full space-y-5">
                <div className="text-left px-1">
                  <div className="text-[28px] font-bold text-[#FFFFFF] tabular-nums leading-none">
                    20:38
                  </div>
                  <div className="mt-1.5 text-[11px] text-[#FBC02D]">
                    {GALAXY_S23_PLUS_SPECS.model} · {GALAXY_S23_PLUS_SPECS.widthPx}×{GALAXY_S23_PLUS_SPECS.heightPx}
                  </div>
                </div>
                {/* Simple flat app icon grid */}
                <div className="grid grid-cols-4 gap-3 px-0.5">
                  {[
                    { label: '카톡', Icon: MessageSquare, color: '#FBC02D' },
                    { label: '음악', Icon: Music, color: '#E53935' },
                    { label: '시계', Icon: Clock, color: '#1E88E5' },
                    { label: '지도', Icon: MapPin, color: '#1E88E5' },
                    { label: '전화', Icon: Phone, color: '#FBC02D' },
                    { label: '메시지', Icon: Bell, color: '#E53935' },
                    { label: '카메라', Icon: Camera, color: '#FFFFFF' },
                    { label: '설정', Icon: Settings, color: '#FFFFFF' },
                  ].map(({ label, Icon, color }) => (
                    <div key={label} className="flex flex-col items-center gap-1.5">
                      <div className="flex h-10 w-10 items-center justify-center rounded-xl bg-[#000000] border border-[#FFFFFF]">
                        <Icon className="w-4 h-4" style={{ color }} aria-hidden="true" />
                      </div>
                      <span className="text-[10px] text-[#FFFFFF]">{label}</span>
                    </div>
                  ))}
                </div>
              </div>
            )}
          </div>

          {/* Lockscreen Apps Live Activity bar */}
          {previewMode === 'lockscreen' && settings.lockscreenAppsEnabled && (
            <div
              className="w-full flex flex-col items-center px-4"
              style={{ paddingBottom: `${Math.min(54, Math.max(12, settings.lockscreenBottomMarginDp * 0.6))}px` }}
            >
              {settings.samsungNowBarCompat && (
                <div className="mb-1.5 text-[10px] text-[#FBC02D]">
                  Samsung Now Bar 충돌 방지 켜짐
                </div>
              )}
              <div
                data-testid="lockscreen-apps-bar"
                className="flex items-center justify-between gap-2 rounded-full bg-[#000000] border border-[#FFFFFF] px-3 text-[#FFFFFF]"
                style={{
                  width: `${settings.lockscreenWidthPct}%`,
                  minWidth: '170px',
                  height: `${Math.max(36, Math.round(settings.lockscreenHeightDp * 0.72))}px`,
                }}
              >
                <div className="flex items-center gap-2 min-w-0">
                  <span className="flex h-6 w-6 shrink-0 items-center justify-center rounded-full bg-[#1E88E5] text-[#FFFFFF]">
                    {settings.lockscreenMusic ? (
                      <Music className="w-3.5 h-3.5" />
                    ) : settings.lockscreenTimer ? (
                      <Clock className="w-3.5 h-3.5" />
                    ) : settings.lockscreenVoice ? (
                      <Mic className="w-3.5 h-3.5" />
                    ) : (
                      <Navigation className="w-3.5 h-3.5" />
                    )}
                  </span>
                  <span className="truncate text-[11px] font-semibold">
                    {settings.lockscreenMusic ? 'Night Drive' : '실시간 활동'}
                  </span>
                </div>
                <div className="flex items-center gap-1 shrink-0 text-[#FFFFFF]">
                  <SkipBack className="w-3 h-3" aria-hidden="true" />
                  <Play className="w-3 h-3 text-[#FBC02D]" aria-hidden="true" />
                  <SkipForward className="w-3 h-3" aria-hidden="true" />
                </div>
              </div>
            </div>
          )}

          {/* Home gesture bar */}
          <div className="pb-2 pt-1 flex justify-center">
            <span className="h-1 w-24 rounded-full bg-[#FFFFFF]" aria-hidden="true" />
          </div>
        </div>
      </div>

      {/* Quick test notification buttons (primary colors) */}
      <div className="w-full max-w-[308px]">
        <div className="text-[12px] text-[#FFFFFF]/75 mb-2">
          팝업 테스트 (상단 팝업을 눌러 확장 · 헤더 탭 시 열기/삭제)
        </div>
        <div className="grid grid-cols-3 gap-2">
          {(
            [
              { id: 'message', label: '메시지', border: 'hover:bg-[#FBC02D] hover:text-[#000000] hover:border-[#FBC02D]' },
              { id: 'music', label: '음악', border: 'hover:bg-[#E53935] hover:text-[#FFFFFF] hover:border-[#E53935]' },
              { id: 'timer', label: '타이머', border: 'hover:bg-[#1E88E5] hover:text-[#FFFFFF] hover:border-[#1E88E5]' },
              { id: 'otp', label: 'OTP 보안', border: 'hover:bg-[#E53935] hover:text-[#FFFFFF] hover:border-[#E53935]' },
              { id: 'nav', label: '내비', border: 'hover:bg-[#1E88E5] hover:text-[#FFFFFF] hover:border-[#1E88E5]' },
              { id: 'charging', label: '충전', border: 'hover:bg-[#FBC02D] hover:text-[#000000] hover:border-[#FBC02D]' },
            ] as const
          ).map((btn) => (
            <button
              key={btn.id}
              type="button"
              onClick={() => onTriggerNotification(btn.id)}
              className={`rounded-lg bg-[#000000] border border-[#FFFFFF] py-2 px-2 text-xs font-bold text-[#FFFFFF] transition-colors duration-150 whitespace-nowrap cursor-pointer ${btn.border}`}
            >
              {btn.label}
            </button>
          ))}
        </div>
      </div>

      {/* Calibrated specs metadata */}
      <div className="flex flex-wrap items-center justify-center gap-x-2 gap-y-1 text-[12px] text-[#FFFFFF]/75 tabular-nums">
        <span>{GALAXY_S23_PLUS_SPECS.modelCode}</span>
        <span aria-hidden="true">·</span>
        <span>
          {GALAXY_S23_PLUS_SPECS.widthPx}×{GALAXY_S23_PLUS_SPECS.heightPx}
        </span>
        <span aria-hidden="true">·</span>
        <span>{GALAXY_S23_PLUS_SPECS.dpi}dpi</span>
        <span aria-hidden="true">·</span>
        <span>
          X {settings.offsetX} / Y {settings.notchStyle ? 0 : settings.offsetY}px
        </span>
      </div>
    </section>
  );
}
