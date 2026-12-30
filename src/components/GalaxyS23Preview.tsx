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
  const effectiveBg =
    settings.colorMode === 'default' && settings.defaultColor === '#090A0C'
      ? '#000000'
      : surfaceColor;
  const isNotchFlush = settings.notchStyle && !isLandscape;
  const earSize = 12;
  const notchDropPx = isNotchFlush ? Math.min(28, Math.max(0, settings.offsetY)) : 0;
  const collapsedContentH = Math.max(isNotchFlush ? 28 : 24, dims.heightPx);
  const collapsedHeightPx = isNotchFlush
    ? notchDropPx + collapsedContentH + 8
    : collapsedContentH;
  const expandedMinHeightPx = Math.max(96, dims.heightPx + (isNotchFlush ? notchDropPx + 8 : 0));

  return (
    <section
      aria-label="갤럭시 S23+ 실시간 미리보기"
      className="flex flex-col items-center gap-3.5"
    >
      {/* Mode switcher — flat segmented control */}
      <div className="flex items-center gap-1 rounded-lg bg-[#1A1D21] border border-[#272B31] p-1">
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
            className={`px-3 py-1.5 text-xs font-medium rounded-md transition-colors duration-150 whitespace-nowrap shrink-0 cursor-pointer ${
              previewMode === tab.id
                ? 'bg-[#5B9FD3] text-[#0B1520]'
                : 'text-[#9AA3AE] hover:text-[#F2F4F7]'
            }`}
          >
            {tab.label}
          </button>
        ))}
      </div>

      {/* Galaxy S23+ Flat Hardware Frame (zero gradients) */}
      <div
        className={`relative bg-[#0B0D10] border-2 border-[#343A44] rounded-[36px] p-2 transition-all duration-200 ${
          isLandscape ? 'w-full max-w-[500px] aspect-[19.5/9]' : 'w-[308px] max-w-full aspect-[19.5/36.5]'
        }`}
      >
        <div className="relative h-full w-full overflow-hidden rounded-[28px] bg-[#14171B] flex flex-col">
          {/* Physical front camera punch-hole */}
          {!isLandscape && (
            <span
              aria-hidden="true"
              className={`pointer-events-none absolute left-1/2 top-[16px] z-30 -translate-x-1/2 h-[14px] w-[14px] rounded-full bg-[#050607] border border-[#1E2228] transition-opacity ${durationClass} ${
                expanded && activeNotification ? 'opacity-0' : 'opacity-100'
              }`}
            />
          )}

          {/* Status bar */}
          <div
            className={`relative z-10 flex items-center justify-between px-4 pt-3 text-[11px] font-medium text-[#E5E9EF] tabular-nums transition-opacity ${durationClass}`}
          >
            <span
              className={`transition-all ${durationClass}`}
              style={{
                transform:
                  settings.interactiveStatusBar && expanded && activeNotification
                    ? 'translateX(-6px) scale(0.92)'
                    : 'none',
                opacity: settings.interactiveStatusBar && expanded && activeNotification ? 0 : 1,
              }}
            >
              20:38
            </span>

            <div
              className={`flex items-center gap-1 transition-all ${durationClass}`}
              style={{
                transform:
                  settings.interactiveStatusBar && expanded && activeNotification
                    ? 'translateX(6px) scale(0.92)'
                    : 'none',
                opacity: settings.interactiveStatusBar && expanded && activeNotification ? 0 : 1,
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
                paddingTop: isLandscape ? '6px' : `${Math.max(0, settings.notchStyle ? 0 : dims.offsetYPx - 2)}px`,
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
                      expanded
                        ? Math.min(isNotchFlush ? 256 : 272, isLandscape ? 270 : 272)
                        : activeNotification
                          ? isNotchFlush
                            ? Math.max(92, Math.min(124, dims.widthPx - 32))
                            : Math.max(96, Math.min(144, dims.widthPx - 24))
                          : dims.widthPx
                    }px`,
                    height: expanded ? undefined : `${collapsedHeightPx}px`,
                    minHeight: `${expanded ? expandedMinHeightPx : collapsedHeightPx}px`,
                    backgroundColor: effectiveBg,
                    borderRadius: isNotchFlush
                      ? `0 0 ${dims.borderRadiusPx}px ${dims.borderRadiusPx}px`
                      : settings.notchStyle
                        ? `0 0 ${dims.borderRadiusPx}px ${dims.borderRadiusPx}px`
                        : `${dims.borderRadiusPx}px`,
                    maxWidth: `${dims.maxExpandedWidthPct}%`,
                  }}
                  className={`relative text-left text-[#F2F4F7] transition-all ${durationClass} ${
                    isNotchFlush
                      ? 'border-0'
                      : 'border border-[#2A2F36]'
                  }`}
                >
                  {/* Seamless concave outer shoulder ears + top bezel bridge for Notch Mode */}
                  {isNotchFlush && (
                    <>
                      <span
                        aria-hidden="true"
                        className="pointer-events-none absolute -top-[2px] -left-[1px] -right-[1px] h-[3px]"
                        style={{ backgroundColor: effectiveBg }}
                      />
                      <svg
                        data-testid="notch-ear-left"
                        aria-hidden="true"
                        width={earSize}
                        height={earSize}
                        viewBox={`0 0 ${earSize} ${earSize}`}
                        className="pointer-events-none absolute top-0 -left-[12px] block"
                      >
                        <path
                          d={`M0,0 L${earSize},0 L${earSize},${earSize} A${earSize},${earSize} 0 0,0 0,0 Z`}
                          fill={effectiveBg}
                        />
                      </svg>
                      <svg
                        data-testid="notch-ear-right"
                        aria-hidden="true"
                        width={earSize}
                        height={earSize}
                        viewBox={`0 0 ${earSize} ${earSize}`}
                        className="pointer-events-none absolute top-0 -right-[12px] block"
                      >
                        <path
                          d={`M0,0 L${earSize},0 A${earSize},${earSize} 0 0,0 0,${earSize} Z`}
                          fill={effectiveBg}
                        />
                      </svg>
                    </>
                  )}

                  {!activeNotification ? (
                    <button
                      type="button"
                      aria-label="가상 펀치홀"
                      onClick={onToggleExpand}
                      className="block h-full w-full cursor-pointer rounded-[inherit] focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-[#5B9FD3]"
                    />
                  ) : !expanded ? (
                    /* Collapsed dynamicSpot 3-zone pill flanking the S23+ punch-hole */
                    <button
                      type="button"
                      aria-label="팝업 확장"
                      onClick={onToggleExpand}
                      style={{
                        paddingTop: isNotchFlush ? `${notchDropPx + 4}px` : undefined,
                        paddingBottom: isNotchFlush ? '5px' : undefined,
                        paddingLeft: isNotchFlush ? '11px' : undefined,
                        paddingRight: isNotchFlush ? '11px' : undefined,
                      }}
                      className="w-full h-full flex items-center justify-between px-2 py-1 cursor-pointer focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-[#5B9FD3] rounded-[inherit]"
                    >
                      <span
                        className={`flex shrink-0 items-center justify-center rounded-full ${
                          dims.heightPx <= 28 ? 'h-4 w-4' : 'h-5 w-5'
                        }`}
                        style={{ backgroundColor: `${activeNotification.accentColor}26` }}
                      >
                        {settings.iconSource === 'small_icon' ? (
                          <Bell className="w-3 h-3 text-[#5B9FD3]" aria-hidden="true" />
                        ) : (
                          renderCategoryIcon(activeNotification.category, activeNotification.accentColor)
                        )}
                      </span>

                      {/* Center gap reserved for Galaxy S23+ punch-hole camera */}
                      <span className="flex-1 min-w-[24px]" aria-hidden="true" />

                      {activeNotification.category === 'music' && settings.showVisualizer ? (
                        <div className="flex items-end gap-[2px] h-3 shrink-0 pr-0.5" aria-hidden="true">
                          <span className={`w-[2.5px] rounded-sm bg-[#3BA56A] ${isPlayingMusic ? 'eq-bar h-3' : 'h-1.5'}`} />
                          <span className={`w-[2.5px] rounded-sm bg-[#3BA56A] ${isPlayingMusic ? 'eq-bar h-3' : 'h-2'}`} />
                          <span className={`w-[2.5px] rounded-sm bg-[#3BA56A] ${isPlayingMusic ? 'eq-bar h-3' : 'h-1'}`} />
                          <span className={`w-[2.5px] rounded-sm bg-[#3BA56A] ${isPlayingMusic ? 'eq-bar h-3' : 'h-2'}`} />
                        </div>
                      ) : activeNotification.category === 'timer' ? (
                        <span className="font-mono text-[10px] font-medium text-[#5B9FD3] tabular-nums shrink-0 pr-0.5">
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
                    /* Expanded card */
                    <div
                      className="flex flex-col gap-2.5 px-3.5 py-3"
                      style={{ paddingTop: isNotchFlush ? `${notchDropPx + 14}px` : undefined }}
                    >
                      <div className="flex items-start justify-between gap-2">
                        <button
                          type="button"
                          aria-label="팝업 축소"
                          onClick={onToggleExpand}
                          className="flex items-center gap-2.5 min-w-0 flex-1 text-left cursor-pointer focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-[#5B9FD3] rounded-md"
                        >
                          <div className="flex h-8 w-8 shrink-0 items-center justify-center rounded-lg bg-[#22262C] border border-[#2F353E]">
                            {renderCategoryIcon(activeNotification.category, activeNotification.accentColor)}
                          </div>
                          <div className="min-w-0">
                            <div className="text-[13px] font-semibold text-[#F2F4F7] truncate">
                              {formatted?.title}
                            </div>
                            <div className="text-[11px] text-[#9AA3AE] flex items-center gap-1.5">
                              <span>{activeNotification.appName}</span>
                              <span aria-hidden="true">·</span>
                              <span className="tabular-nums">{activeNotification.timestamp}</span>
                            </div>
                          </div>
                        </button>
                        <button
                          type="button"
                          aria-label="알림 닫기"
                          onClick={onDismissActive}
                          className="flex h-7 w-7 shrink-0 items-center justify-center rounded-full bg-[#22262C] text-[#9AA3AE] hover:text-[#F2F4F7] cursor-pointer"
                        >
                          <X className="w-3.5 h-3.5" />
                        </button>
                      </div>

                      <p
                        className="text-[12px] leading-relaxed text-[#D8DEE6] break-words"
                        style={{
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
                          <span className="font-mono text-[10px] text-[#9AA3AE] tabular-nums">
                            {activeNotification.meta}
                          </span>
                          <div className="flex items-center gap-1">
                            <button
                              type="button"
                              aria-label="이전 곡"
                              onClick={(e) => {
                                e.stopPropagation();
                                onCycleNext();
                              }}
                              className="flex h-8 w-8 items-center justify-center rounded-full hover:bg-[#22262C] text-[#F2F4F7] cursor-pointer"
                            >
                              <SkipBack className="w-4 h-4" />
                            </button>
                            <button
                              type="button"
                              aria-label={isPlayingMusic ? '일시정지' : '재생'}
                              onClick={(e) => {
                                e.stopPropagation();
                                onToggleMusicPlay();
                              }}
                              className="flex h-8 w-8 items-center justify-center rounded-full bg-[#5B9FD3] text-[#0B1520] cursor-pointer"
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
                              className="flex h-8 w-8 items-center justify-center rounded-full hover:bg-[#22262C] text-[#F2F4F7] cursor-pointer"
                            >
                              <SkipForward className="w-4 h-4" />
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
                            className="flex-1 rounded-lg bg-[#22262C] border border-[#2F353E] py-1.5 text-[11px] font-medium text-[#F2F4F7] hover:bg-[#2B3139] cursor-pointer"
                          >
                            다음 알림
                          </button>
                          <button
                            type="button"
                            onClick={(e) => {
                              e.stopPropagation();
                              onDismissActive();
                            }}
                            className="flex-1 rounded-lg bg-[#5B9FD3] py-1.5 text-[11px] font-medium text-[#0B1520] hover:bg-[#72B0DE] cursor-pointer"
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
                    className={`absolute flex shrink-0 items-center justify-center rounded-full border border-[#2A2F36] cursor-pointer ${
                      isNotchFlush
                        ? 'left-[calc(100%+8px)] top-1.5 h-[26px] w-[26px]'
                        : 'left-[calc(100%+6px)] h-[28px] w-[28px]'
                    }`}
                    style={{
                      backgroundColor: effectiveBg,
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
                <Lock className="w-5 h-5 mx-auto mb-3 text-[#7A8491]" aria-hidden="true" />
                <div className="text-[46px] font-semibold tracking-tight text-[#F2F4F7] leading-none tabular-nums">
                  20:38
                </div>
                <div className="mt-2 text-xs text-[#9AA3AE]">12월 29일 화요일</div>
              </div>
            ) : previewMode === 'landscape' ? (
              <div className="text-xs leading-relaxed text-[#9AA3AE] px-4">
                {settings.labAutoHideLandscape
                  ? '실험실: 가로 전체 화면(유튜브·게임)에서는 팝업이 자동 숨김됩니다.'
                  : settings.landscapeAtCamera
                    ? '가로 모드에서 전면 카메라 위치에 팝업이 고정됩니다.'
                    : '가로 모드 카메라 자동 정렬이 꺼져 있습니다.'}
              </div>
            ) : (
              <div className="w-full space-y-5">
                <div className="text-left px-1">
                  <div className="text-[28px] font-semibold text-[#F2F4F7] tabular-nums leading-none">
                    20:38
                  </div>
                  <div className="mt-1.5 text-[11px] text-[#9AA3AE]">
                    {GALAXY_S23_PLUS_SPECS.model} · {GALAXY_S23_PLUS_SPECS.widthPx}×{GALAXY_S23_PLUS_SPECS.heightPx}
                  </div>
                </div>
                {/* Simple flat app icon grid */}
                <div className="grid grid-cols-4 gap-3 px-0.5">
                  {[
                    { label: '카톡', Icon: MessageSquare },
                    { label: '음악', Icon: Music },
                    { label: '시계', Icon: Clock },
                    { label: '지도', Icon: MapPin },
                    { label: '전화', Icon: Phone },
                    { label: '메시지', Icon: Bell },
                    { label: '카메라', Icon: Camera },
                    { label: '설정', Icon: Settings },
                  ].map(({ label, Icon }) => (
                    <div key={label} className="flex flex-col items-center gap-1.5">
                      <div className="flex h-10 w-10 items-center justify-center rounded-xl bg-[#1D2127] border border-[#2A2F36] text-[#8E98A6]">
                        <Icon className="w-4 h-4" aria-hidden="true" />
                      </div>
                      <span className="text-[10px] text-[#9AA3AE]">{label}</span>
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
                <div className="mb-1.5 text-[10px] text-[#5B9FD3]">
                  Samsung Now Bar 충돌 방지 켜짐
                </div>
              )}
              <div
                data-testid="lockscreen-apps-bar"
                className="flex items-center justify-between gap-2 rounded-full bg-[#1E2228] border border-[#2F353E] px-3 text-[#F2F4F7]"
                style={{
                  width: `${settings.lockscreenWidthPct}%`,
                  minWidth: '170px',
                  height: `${Math.max(36, Math.round(settings.lockscreenHeightDp * 0.72))}px`,
                }}
              >
                <div className="flex items-center gap-2 min-w-0">
                  <span className="flex h-6 w-6 shrink-0 items-center justify-center rounded-full bg-[#5B9FD3] text-[#0B1520]">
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
                  <span className="truncate text-[11px] font-medium">
                    {settings.lockscreenMusic ? 'Night Drive' : '실시간 활동'}
                  </span>
                </div>
                <div className="flex items-center gap-1 shrink-0 text-[#9AA3AE]">
                  <SkipBack className="w-3 h-3" aria-hidden="true" />
                  <Play className="w-3 h-3 text-[#F2F4F7]" aria-hidden="true" />
                  <SkipForward className="w-3 h-3" aria-hidden="true" />
                </div>
              </div>
            </div>
          )}

          {/* Home gesture bar */}
          <div className="pb-2 pt-1 flex justify-center">
            <span className="h-1 w-24 rounded-full bg-[#3A414C]" aria-hidden="true" />
          </div>
        </div>
      </div>

      {/* Quick test notification buttons */}
      <div className="w-full max-w-[308px]">
        <div className="text-[12px] text-[#9AA3AE] mb-2">
          팝업 테스트 (상단 팝업을 눌러 확장/축소)
        </div>
        <div className="grid grid-cols-3 gap-2">
          {(
            [
              { id: 'message', label: '메시지' },
              { id: 'music', label: '음악' },
              { id: 'timer', label: '타이머' },
              { id: 'otp', label: 'OTP 보안' },
              { id: 'nav', label: '내비' },
              { id: 'charging', label: '충전' },
            ] as const
          ).map((btn) => (
            <button
              key={btn.id}
              type="button"
              onClick={() => onTriggerNotification(btn.id)}
              className="rounded-lg bg-[#1A1D21] border border-[#2A2F36] py-2 px-2 text-xs font-medium text-[#F2F4F7] hover:bg-[#22262C] hover:border-[#5B9FD3] transition-colors duration-150 whitespace-nowrap cursor-pointer"
            >
              {btn.label}
            </button>
          ))}
        </div>
      </div>

      {/* Calibrated specs metadata (unboxed, clean) */}
      <div className="flex flex-wrap items-center justify-center gap-x-2 gap-y-1 text-[12px] text-[#9AA3AE] tabular-nums">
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
