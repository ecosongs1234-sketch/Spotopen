import {
  Bell,
  ChevronDown,
  ChevronLeft,
  ChevronRight,
  ChevronUp,
  Download,
  FlaskConical,
  Maximize2,
  MessageSquare,
  Minimize2,
  MoveHorizontal,
  Paintbrush,
  RotateCcw,
  Settings,
  Smartphone,
} from 'lucide-react';
import {
  GALAXY_S23_PLUS_SPECS,
  type AnchorPosition,
  type CollapsedGestureAction,
  type ColorMode,
  type ExpandedGestureAction,
  type IconSourceMode,
  type SettingsRoute,
  type SpotSettings,
} from '../types/spot';
import { resetPositionSettings } from '../utils/spotLogic';
import {
  NavRow,
  RadioRow,
  SectionLabel,
  SettingCard,
  StepperSlider,
  ToggleRow,
} from './Controls';

interface SettingsPanelsProps {
  route: SettingsRoute;
  settings: SpotSettings;
  onNavigate: (route: SettingsRoute) => void;
  onUpdate: (patch: Partial<SpotSettings>) => void;
  onResetAll: () => void;
  onToggleApp: (appId: string, enabled: boolean) => void;
  onToggleSystemEvent: (eventId: 'charging' | 'bluetooth' | 'silent' | 'hotspot', enabled: boolean) => void;
}

const FLAT_SWATCHES = ['#000000', '#121215', '#2EA067', '#E07A3A', '#3B82F6', '#8B6BD6'];

export function SettingsPanels({
  route,
  settings,
  onNavigate,
  onUpdate,
  onResetAll,
  onToggleApp,
  onToggleSystemEvent,
}: SettingsPanelsProps) {
  if (route === 'home') {
    const enabledAppsCount = settings.apps.filter((a) => a.enabled).length;
    return (
      <div className="space-y-1">
        <SectionLabel>설정</SectionLabel>
        <SettingCard>
          <ToggleRow
            icon={<MessageSquare className="w-5 h-5" />}
            title="알림 팝업"
            subtitle={settings.enabled ? '작동 중 · 모든 기능 무료 활성화' : '사용 중지됨'}
            checked={settings.enabled}
            onChange={(enabled) => onUpdate({ enabled })}
          />
          <NavRow
            icon={<Bell className="w-5 h-5" />}
            title="알림"
            subtitle={`허용 앱 ${enabledAppsCount}개 · 시스템 이벤트 · OTP 필터`}
            onClick={() => onNavigate('notifications')}
          />
          <NavRow
            icon={<Settings className="w-5 h-5" />}
            title="일반 · 모션 및 제스처"
            subtitle="두 개의 팝업 · 자동 확장 · 가로 모드 · 제스처"
            onClick={() => onNavigate('gestures')}
          />
          <NavRow
            icon={<Paintbrush className="w-5 h-5" />}
            title="표시 방식"
            subtitle="노치 · 애니메이션 · 색상 · 뮤직 · 아이콘"
            onClick={() => onNavigate('appearance')}
          />
          <NavRow
            icon={<MoveHorizontal className="w-5 h-5" />}
            title="위치 및 크기"
            subtitle={`갤럭시 S23+ 기준 · X ${settings.offsetX}px / Y ${settings.offsetY}px / 곡률 ${settings.cornerRadiusPct}%`}
            onClick={() => onNavigate('position')}
          />
          <NavRow
            icon={<Smartphone className="w-5 h-5" />}
            title="Lockscreen Apps"
            subtitle="잠금 화면의 실시간 활동 · Samsung Now Bar 호환"
            onClick={() => onNavigate('lockscreen')}
          />
          <NavRow
            icon={<FlaskConical className="w-5 h-5" />}
            title="실험실"
            subtitle="글로벌 구글 리뷰 불만 개선 (번인 방지 · 도배 방지 · 가로 숨김)"
            onClick={() => onNavigate('lab')}
          />
        </SettingCard>

        <SectionLabel>APK 빌드 및 관리</SectionLabel>
        <SettingCard>
          <NavRow
            icon={<Download className="w-5 h-5" />}
            title="Android APK 빌드 · 소스 ZIP"
            subtitle="Kotlin 전체 소스 + GitHub Actions 자동 빌드 워크플로"
            onClick={() => onNavigate('export')}
          />
          <button
            type="button"
            onClick={onResetAll}
            className="w-full flex items-center gap-3.5 px-5 py-4 min-h-[62px] text-left hover:bg-[#1E1E22] transition-colors cursor-pointer"
          >
            <RotateCcw className="w-5 h-5 text-[#E05252] shrink-0" aria-hidden="true" />
            <div>
              <div className="text-[15px] font-medium text-[#FFFFFF]">모든 설정 초기화</div>
              <div className="text-[13px] text-[#A1A1AA]">갤럭시 S23+ 기본 좌표 및 옵션으로 복원</div>
            </div>
          </button>
        </SettingCard>
      </div>
    );
  }

  if (route === 'notifications') {
    return (
      <div className="space-y-1">
        <SectionLabel>알림 허용 앱</SectionLabel>
        <SettingCard>
          {settings.apps.map((app) => (
            <ToggleRow
              key={app.id}
              title={app.name}
              subtitle={`${app.category} · ${app.packageName}`}
              checked={app.enabled}
              onChange={(checked) => onToggleApp(app.id, checked)}
            />
          ))}
        </SettingCard>

        <SectionLabel>시스템 이벤트</SectionLabel>
        <SettingCard>
          {settings.systemEvents.map((ev) => (
            <ToggleRow
              key={ev.id}
              title={ev.label}
              checked={ev.enabled}
              onChange={(checked) => onToggleSystemEvent(ev.id, checked)}
            />
          ))}
        </SettingCard>

        <SectionLabel>알림 개수</SectionLabel>
        <SettingCard>
          <RadioRow
            title="최근 알림 보기"
            subtitle="가장 최근에 도착한 알림 1개만 표시합니다."
            selected={settings.notificationCountMode === 'recent'}
            onSelect={() => onUpdate({ notificationCountMode: 'recent' })}
          />
          <RadioRow
            title="모든 알림 보기"
            subtitle="여러 알림을 큐에 쌓아 전환하며 확인합니다."
            selected={settings.notificationCountMode === 'all'}
            onSelect={() => onUpdate({ notificationCountMode: 'all' })}
          />
        </SettingCard>

        <SectionLabel>미표시 알림 필터</SectionLabel>
        <SettingCard>
          <ToggleRow
            title="화면 꺼짐"
            subtitle="화면이 꺼져 있을 때 알림을 표시하지 않습니다."
            checked={settings.hideWhenScreenOff}
            onChange={(hideWhenScreenOff) => onUpdate({ hideWhenScreenOff })}
          />
          <ToggleRow
            title="제거할 수 없는 알림 무시"
            subtitle="음악, 타이머, 통화를 제외한 상주 알림을 무시합니다."
            checked={settings.ignorePersistent}
            onChange={(ignorePersistent) => onUpdate({ ignorePersistent })}
          />
          <ToggleRow
            title="방해 금지 모드 활성화"
            subtitle="방해 금지 모드가 켜져 있을 때 팝업을 숨깁니다."
            checked={settings.ignoreInDnd}
            onChange={(ignoreInDnd) => onUpdate({ ignoreInDnd })}
          />
          <ToggleRow
            title="민감한 콘텐츠 (OTP) 숨김"
            subtitle="인증번호 등 보안 알림 내용을 팝업에서 가립니다."
            checked={settings.hideSensitiveContent}
            onChange={(hideSensitiveContent) => onUpdate({ hideSensitiveContent })}
          />
        </SettingCard>

        <SectionLabel>중복 팝업 방지 (One UI)</SectionLabel>
        <div className="rounded-2xl bg-[#121215] border border-[#2A2A30] p-5 text-[13px] text-[#A1A1AA] leading-relaxed">
          갤럭시 S23+ 설정 → 알림 → 알림 팝업 스타일 → 앱별 팝업 알림을 끄거나 간단한 팝업 알림을 비활성화하면 이중 팝업을 방지할 수 있습니다.
        </div>
      </div>
    );
  }

  if (route === 'gestures') {
    const collapsedOptions: { id: CollapsedGestureAction; label: string }[] = [
      { id: 'toggle_expand', label: '팝업 확장 또는 축소' },
      { id: 'open_app', label: '앱 열기' },
      { id: 'dismiss', label: '밀어서 지우기' },
      { id: 'next_track', label: '다음 곡 / 다음 알림' },
    ];
    const expandedOptions: { id: ExpandedGestureAction; label: string }[] = [
      { id: 'copy_text', label: '전화번호 · 이메일 · 코드 복사' },
      { id: 'dismiss', label: '알림 지우기' },
      { id: 'next_notification', label: '다음 알림 보기' },
      { id: 'quick_reply', label: '빠른 답장 열기' },
    ];

    return (
      <div className="space-y-1">
        <SectionLabel>팝업</SectionLabel>
        <SettingCard>
          <ToggleRow
            title="두 개의 팝업 허용"
            subtitle="알림이 여러 개 있으면 두 번째 알림도 옆에 원형으로 표시합니다."
            checked={settings.allowTwoPopups}
            onChange={(allowTwoPopups) => onUpdate({ allowTwoPopups })}
          />
          <ToggleRow
            title="메시지 알림 자동 확장"
            subtitle="메시지 알림 도착 시 자동으로 확장해서 보여줍니다."
            checked={settings.autoExpandMessages}
            onChange={(autoExpandMessages) => onUpdate({ autoExpandMessages })}
          />
        </SettingCard>

        <SectionLabel>팝업 설정</SectionLabel>
        <SettingCard>
          <ToggleRow
            title="앱 표시 중 팝업 숨기기"
            subtitle="같은 앱이 화면에 열려 있는 경우 팝업을 숨깁니다."
            checked={settings.hideWhenAppOpen}
            onChange={(hideWhenAppOpen) => onUpdate({ hideWhenAppOpen })}
          />
          <ToggleRow
            title="가로 모드에서 카메라 위치에 표시"
            subtitle="가로 화면에서도 S23+ 전면 카메라 위치에 맞춥니다."
            checked={settings.landscapeAtCamera}
            onChange={(landscapeAtCamera) => onUpdate({ landscapeAtCamera })}
          />
          <ToggleRow
            title="항상 보이기"
            subtitle="알림이 없어도 가상 펀치홀을 항상 표시합니다."
            checked={settings.alwaysShowCutout}
            onChange={(alwaysShowCutout) => onUpdate({ alwaysShowCutout })}
          />
          <ToggleRow
            title="라이브 액티비티"
            subtitle="음악·타이머·내비 등 진행 중인 활동을 작은 팝업으로 유지합니다."
            checked={settings.liveActivities}
            onChange={(liveActivities) => onUpdate({ liveActivities })}
          />
          <ToggleRow
            title="잠금 화면에 표시"
            subtitle="잠금 화면에서도 상단 팝업을 표시합니다."
            checked={settings.showOnLockscreen}
            onChange={(showOnLockscreen) => onUpdate({ showOnLockscreen })}
          />
        </SettingCard>

        <SectionLabel>모션 및 제스처 · 축소된 팝업</SectionLabel>
        <SettingCard>
          <SelectRow
            label="한 번 탭하기"
            value={settings.collapsedTap}
            options={collapsedOptions}
            onChange={(v) => onUpdate({ collapsedTap: v })}
          />
          <SelectRow
            label="길게 누르기"
            value={settings.collapsedLongPress}
            options={collapsedOptions}
            onChange={(v) => onUpdate({ collapsedLongPress: v })}
          />
          <SelectRow
            label="왼쪽 / 오른쪽으로 밀기"
            value={settings.collapsedSwipe}
            options={collapsedOptions}
            onChange={(v) => onUpdate({ collapsedSwipe: v })}
          />
        </SettingCard>

        <SectionLabel>모션 및 제스처 · 확장된 팝업</SectionLabel>
        <SettingCard>
          <SelectRow
            label="길게 누르기"
            value={settings.expandedLongPress}
            options={expandedOptions}
            onChange={(v) => onUpdate({ expandedLongPress: v })}
          />
          <SelectRow
            label="왼쪽으로 밀기"
            value={settings.expandedSwipeLeft}
            options={expandedOptions}
            onChange={(v) => onUpdate({ expandedSwipeLeft: v })}
          />
          <SelectRow
            label="오른쪽으로 밀기"
            value={settings.expandedSwipeRight}
            options={expandedOptions}
            onChange={(v) => onUpdate({ expandedSwipeRight: v })}
          />
          <ToggleRow
            title="빠른 답장 버튼 표시"
            subtitle="확장된 메시지 팝업에서 빠른 확인/답장 버튼을 표시합니다."
            checked={settings.expandedQuickReply}
            onChange={(expandedQuickReply) => onUpdate({ expandedQuickReply })}
          />
        </SettingCard>
      </div>
    );
  }

  if (route === 'appearance') {
    const colorModes: { id: ColorMode; label: string; desc: string }[] = [
      { id: 'default', label: '기본 색상', desc: '아래에서 고른 단일 플랫 색상을 사용합니다.' },
      { id: 'auto', label: '색상 자동 선택', desc: '카테고리별 저채도 다크 플랫 색상을 적용합니다.' },
      { id: 'app', label: '앱 색상', desc: '각 앱 고유의 단색을 배경에 적용합니다.' },
    ];
    const iconModes: { id: IconSourceMode; label: string }[] = [
      { id: 'contact_or_art', label: '연락처 또는 음악 커버 이미지 사용' },
      { id: 'app_icon', label: '앱 아이콘 사용' },
      { id: 'small_icon', label: '작은 알림 아이콘 사용' },
    ];

    return (
      <div className="space-y-1">
        <SectionLabel>팝업 형태</SectionLabel>
        <SettingCard>
          <ToggleRow
            title="노치로 표현하기"
            subtitle="플로팅 형태 대신 상단 프레임에 붙은 노치 형태로 보여줍니다."
            checked={settings.notchStyle}
            onChange={(notchStyle) => onUpdate({ notchStyle })}
          />
          <ToggleRow
            title="배경 액션 버튼 표시"
            subtitle="확장 팝업 하단에 빠른 액션 버튼을 표시합니다."
            checked={settings.showBackgroundActions}
            onChange={(showBackgroundActions) => onUpdate({ showBackgroundActions })}
          />
        </SettingCard>

        <SectionLabel>애니메이션</SectionLabel>
        <SettingCard>
          <ToggleRow
            title="빠른 애니메이션"
            subtitle="확장 및 축소 전환을 150ms로 더 빠르게 반응합니다."
            checked={settings.fastAnimation}
            onChange={(fastAnimation) => onUpdate({ fastAnimation })}
          />
          <ToggleRow
            title="부드러운 전환 애니메이션"
            subtitle="알림 추가·제거 시 탄성 있는 전환을 사용합니다."
            checked={settings.premiumAnimation}
            onChange={(premiumAnimation) => onUpdate({ premiumAnimation })}
          />
          <ToggleRow
            title="인터랙티브 상태 표시줄"
            subtitle="팝업이 확장되면 시계와 아이콘이 양옆으로 비켜납니다."
            checked={settings.interactiveStatusBar}
            onChange={(interactiveStatusBar) => onUpdate({ interactiveStatusBar })}
          />
        </SettingCard>

        <SectionLabel>메시지</SectionLabel>
        <SettingCard>
          <ToggleRow
            title="알림 역순 정렬"
            subtitle="오래된 메시지를 상단에 먼저 표시합니다."
            checked={settings.reverseOrder}
            onChange={(reverseOrder) => onUpdate({ reverseOrder })}
          />
          <ToggleRow
            title="이미지 보이기"
            subtitle="팝업 알림에 첨부 이미지/썸네일을 표시합니다."
            checked={settings.showImages}
            onChange={(showImages) => onUpdate({ showImages })}
          />
          <StepperSlider
            id="max-text-lines"
            label="최대 텍스트 라인"
            value={settings.maxTextLines}
            min={1}
            max={8}
            unit="줄"
            leftIcon={<Minimize2 className="w-4 h-4" />}
            rightIcon={<Maximize2 className="w-4 h-4" />}
            onChange={(maxTextLines) => onUpdate({ maxTextLines })}
          />
        </SettingCard>

        <SectionLabel>색상 (그라데이션 없는 단일 플랫)</SectionLabel>
        <SettingCard>
          {colorModes.map((mode) => (
            <RadioRow
              key={mode.id}
              title={mode.label}
              subtitle={mode.desc}
              selected={settings.colorMode === mode.id}
              onSelect={() => onUpdate({ colorMode: mode.id })}
            />
          ))}
          <div className="px-5 py-4 flex items-center justify-between gap-3">
            <span className="text-[13px] font-medium text-[#FFFFFF]">기본 배경 단색</span>
            <div className="flex items-center gap-2">
              {FLAT_SWATCHES.map((hex) => (
                <button
                  key={hex}
                  type="button"
                  aria-label={`배경색 ${hex} 선택`}
                  onClick={() => onUpdate({ defaultColor: hex, colorMode: 'default' })}
                  className={`h-7 w-7 rounded-full border-2 cursor-pointer transition-transform ${
                    settings.defaultColor === hex
                      ? 'border-[#3B82F6] scale-110'
                      : 'border-[#3A3A42]'
                  }`}
                  style={{ backgroundColor: hex }}
                />
              ))}
            </div>
          </div>
        </SettingCard>

        <SectionLabel>뮤직</SectionLabel>
        <SettingCard>
          <ToggleRow
            title="비주얼라이저"
            subtitle="음악 재생 중 단색 이퀄라이저 막대를 표시합니다."
            checked={settings.showVisualizer}
            onChange={(showVisualizer) => onUpdate({ showVisualizer })}
          />
          <ToggleRow
            title="뮤직 컨트롤"
            subtitle="확장 팝업에서 이전·재생/일시정지·다음 곡을 제어합니다."
            checked={settings.showMusicControls}
            onChange={(showMusicControls) => onUpdate({ showMusicControls })}
          />
        </SettingCard>

        <SectionLabel>아이콘</SectionLabel>
        <SettingCard>
          {iconModes.map((m) => (
            <RadioRow
              key={m.id}
              title={m.label}
              selected={settings.iconSource === m.id}
              onSelect={() => onUpdate({ iconSource: m.id })}
            />
          ))}
        </SettingCard>
      </div>
    );
  }

  if (route === 'position') {
    const anchors: { id: AnchorPosition; label: string }[] = [
      { id: 'left', label: '왼쪽' },
      { id: 'center', label: '중앙 (S23+)' },
      { id: 'right', label: '오른쪽' },
    ];
    return (
      <div className="space-y-1">
        <SectionLabel>팝업 기본 위치</SectionLabel>
        <div className="rounded-2xl bg-[#121215] border border-[#2A2A30] p-1.5 grid grid-cols-3 gap-1">
          {anchors.map((a) => (
            <button
              key={a.id}
              type="button"
              onClick={() => onUpdate({ anchor: a.id })}
              className={`py-2.5 rounded-xl text-[13px] font-semibold transition-colors cursor-pointer ${
                settings.anchor === a.id
                  ? 'bg-[#3B82F6] text-[#FFFFFF]'
                  : 'text-[#A1A1AA] hover:text-[#FFFFFF] hover:bg-[#1E1E22]'
              }`}
            >
              {a.label}
            </button>
          ))}
        </div>

        <SectionLabel>크기 및 위치 변경 ({GALAXY_S23_PLUS_SPECS.model})</SectionLabel>
        <SettingCard>
          <StepperSlider
            id="offset-x"
            label="팝업 가로 위치"
            value={settings.offsetX}
            min={-90}
            max={90}
            unit="px"
            leftIcon={<ChevronLeft className="w-4 h-4" />}
            rightIcon={<ChevronRight className="w-4 h-4" />}
            onChange={(offsetX) => onUpdate({ offsetX })}
          />
          <StepperSlider
            id="offset-y"
            label="팝업 세로 위치"
            subtitle={settings.notchStyle ? '노치 모드에서는 상단 베젤에 붙은 채 내부 위치가 내려갑니다.' : undefined}
            value={settings.offsetY}
            min={0}
            max={64}
            unit="px"
            leftIcon={<ChevronUp className="w-4 h-4" />}
            rightIcon={<ChevronDown className="w-4 h-4" />}
            onChange={(offsetY) => onUpdate({ offsetY })}
          />
          <StepperSlider
            id="width-delta"
            label="팝업 가로 크기"
            value={settings.widthDelta}
            min={-120}
            max={120}
            unit="px"
            leftIcon={<Minimize2 className="w-4 h-4" />}
            rightIcon={<Maximize2 className="w-4 h-4" />}
            onChange={(widthDelta) => onUpdate({ widthDelta })}
          />
          <StepperSlider
            id="height-delta"
            label="팝업 세로 크기"
            value={settings.heightDelta}
            min={-20}
            max={30}
            unit="px"
            leftIcon={<Minimize2 className="w-4 h-4" />}
            rightIcon={<Maximize2 className="w-4 h-4" />}
            onChange={(heightDelta) => onUpdate({ heightDelta })}
          />
          <button
            type="button"
            onClick={() => onUpdate(resetPositionSettings(settings))}
            className="w-full px-5 py-4 text-left text-[14px] font-medium text-[#E05252] hover:bg-[#1E1E22] transition-colors cursor-pointer"
          >
            S23+ 기본값으로 초기화
          </button>
        </SettingCard>

        <SectionLabel>일반</SectionLabel>
        <SettingCard>
          <StepperSlider
            id="corner-radius"
            label="모서리 곡률"
            value={settings.cornerRadiusPct}
            min={10}
            max={100}
            unit="%"
            leftIcon={<Minimize2 className="w-4 h-4" />}
            rightIcon={<Maximize2 className="w-4 h-4" />}
            onChange={(cornerRadiusPct) => onUpdate({ cornerRadiusPct })}
          />
          <StepperSlider
            id="max-width"
            label="팝업 최대 너비"
            subtitle="확장된 팝업"
            value={settings.maxWidthPct}
            min={65}
            max={100}
            unit="%"
            leftIcon={<Minimize2 className="w-4 h-4" />}
            rightIcon={<Maximize2 className="w-4 h-4" />}
            onChange={(maxWidthPct) => onUpdate({ maxWidthPct })}
          />
        </SettingCard>
      </div>
    );
  }

  if (route === 'lab') {
    return (
      <div className="space-y-1">
        <div className="rounded-2xl bg-[#121215] border border-[#2A2A30] p-5 text-[13.5px] leading-relaxed text-[#D4D4D8]">
          미국·한국·유럽 등 글로벌 Google Play·Reddit·삼성 커뮤니티 리뷰에서 기존 dynamicSpot의 아쉬운 점으로 반복 언급된 문제들을 직접 해결한 실험실 기능입니다.
        </div>

        <SectionLabel>화면 보호 · 방해 방지</SectionLabel>
        <SettingCard>
          <ToggleRow
            title="AMOLED 번인 방지 (픽셀 시프트)"
            subtitle="장시간 같은 픽셀에 알약이 고정되어 소자가 열화되지 않도록 ±1dp 미세 이동합니다."
            checked={settings.labBurnInShift}
            onChange={(labBurnInShift) => onUpdate({ labBurnInShift })}
          />
          <ToggleRow
            title="유튜브 · 게임 가로 전체 화면 자동 숨김"
            subtitle="가로 화면에서 팝업이 영상 컨트롤이나 게임 버튼을 가리는 문제를 막습니다."
            checked={settings.labAutoHideLandscape}
            onChange={(labAutoHideLandscape) => onUpdate({ labAutoHideLandscape })}
          />
          <ToggleRow
            title="대기 중 상단 터치 통과"
            subtitle="알림이 없을 때 펀치홀 영역을 터치해도 상태표시줄과 뒤로가기 버튼이 정상 작동합니다."
            checked={settings.labPassThroughIdle}
            onChange={(labPassThroughIdle) => onUpdate({ labPassThroughIdle })}
          />
        </SettingCard>

        <SectionLabel>알림 피로도 · 배터리 최적화</SectionLabel>
        <SettingCard>
          <ToggleRow
            title="저전력 절전 모드 (배터리 20% 이하)"
            subtitle="배터리 부족 시 이퀄라이저 애니메이션 주기를 늦춰 백그라운드 소모를 줄입니다."
            checked={settings.labEcoBatterySaver}
            onChange={(labEcoBatterySaver) => onUpdate({ labEcoBatterySaver })}
          />
          <StepperSlider
            id="lab-spam-cooldown"
            label="단톡방 도배 방지 쿨다운"
            subtitle="같은 앱 연속 알림 시 재확장하지 않고 조용히 내용만 갱신합니다."
            value={settings.labSpamCooldownSec}
            min={0}
            max={15}
            unit="초"
            leftIcon={<Minimize2 className="w-4 h-4" />}
            rightIcon={<Maximize2 className="w-4 h-4" />}
            onChange={(labSpamCooldownSec) => onUpdate({ labSpamCooldownSec })}
          />
          <StepperSlider
            id="lab-auto-collapse"
            label="확장 팝업 자동 닫힘 타이머"
            subtitle="0초로 두면 사용자가 직접 밀어서 접습니다."
            value={settings.labAutoCollapseSec}
            min={0}
            max={10}
            unit="초"
            leftIcon={<Minimize2 className="w-4 h-4" />}
            rightIcon={<Maximize2 className="w-4 h-4" />}
            onChange={(labAutoCollapseSec) => onUpdate({ labAutoCollapseSec })}
          />
        </SettingCard>

        <SectionLabel>보안 · 오프라인 신뢰성</SectionLabel>
        <SettingCard>
          <ToggleRow
            title="강화 프라이버시 보호"
            subtitle="OTP뿐 아니라 비밀번호 · 계좌 · 카드번호가 포함된 알림을 자동으로 가립니다."
            checked={settings.labStrictPrivacy}
            onChange={(labStrictPrivacy) => onUpdate({ labStrictPrivacy })}
          />
          <div className="px-5 py-4 text-[13px] leading-relaxed text-[#A1A1AA]">
            Android APK는 <span className="font-mono font-semibold text-[#8B6BD6]">INTERNET</span> 권한을 전혀 요청하지 않으며, <span className="font-mono font-semibold text-[#8B6BD6]">canRetrieveWindowContent=false</span>로 화면 내용을 읽지 않습니다.
          </div>
        </SettingCard>
      </div>
    );
  }

  // route === 'lockscreen'
  return (
    <div className="space-y-1">
      <SectionLabel>일반</SectionLabel>
      <SettingCard>
        <ToggleRow
          title="Lockscreen Apps"
          subtitle="잠금 화면 하단에 실시간 활동 바를 표시합니다."
          checked={settings.lockscreenAppsEnabled}
          onChange={(lockscreenAppsEnabled) => onUpdate({ lockscreenAppsEnabled })}
        />
      </SettingCard>

      <SectionLabel>활동</SectionLabel>
      <SettingCard>
        <ToggleRow
          title="음악"
          checked={settings.lockscreenMusic}
          onChange={(lockscreenMusic) => onUpdate({ lockscreenMusic })}
        />
        <ToggleRow
          title="타이머 및 스톱워치"
          checked={settings.lockscreenTimer}
          onChange={(lockscreenTimer) => onUpdate({ lockscreenTimer })}
        />
        <ToggleRow
          title="음성 녹음"
          checked={settings.lockscreenVoice}
          onChange={(lockscreenVoice) => onUpdate({ lockscreenVoice })}
        />
        <ToggleRow
          title="내비게이션"
          checked={settings.lockscreenNav}
          onChange={(lockscreenNav) => onUpdate({ lockscreenNav })}
        />
      </SettingCard>

      <SectionLabel>위치 및 크기</SectionLabel>
      <SettingCard>
        <ToggleRow
          title="자동 배치"
          subtitle="위치와 크기를 갤럭시 S23+ 기준으로 자동 설정합니다."
          checked={settings.lockscreenAutoLayout}
          onChange={(lockscreenAutoLayout) => onUpdate({ lockscreenAutoLayout })}
        />
        <StepperSlider
          id="lock-margin"
          label="아래쪽 가장자리와의 거리"
          value={settings.lockscreenBottomMarginDp}
          min={12}
          max={90}
          unit="dp"
          leftIcon={<ChevronDown className="w-4 h-4" />}
          rightIcon={<ChevronUp className="w-4 h-4" />}
          onChange={(lockscreenBottomMarginDp) =>
            onUpdate({ lockscreenBottomMarginDp, lockscreenAutoLayout: false })
          }
        />
        <StepperSlider
          id="lock-width"
          label="너비"
          value={settings.lockscreenWidthPct}
          min={40}
          max={92}
          unit="%"
          leftIcon={<Minimize2 className="w-4 h-4" />}
          rightIcon={<Maximize2 className="w-4 h-4" />}
          onChange={(lockscreenWidthPct) =>
            onUpdate({ lockscreenWidthPct, lockscreenAutoLayout: false })
          }
        />
        <StepperSlider
          id="lock-height"
          label="높이"
          value={settings.lockscreenHeightDp}
          min={40}
          max={80}
          unit="dp"
          leftIcon={<Minimize2 className="w-4 h-4" />}
          rightIcon={<Maximize2 className="w-4 h-4" />}
          onChange={(lockscreenHeightDp) =>
            onUpdate({ lockscreenHeightDp, lockscreenAutoLayout: false })
          }
        />
      </SettingCard>

      <SectionLabel>Samsung Now Bar 호환</SectionLabel>
      <SettingCard>
        <ToggleRow
          title="Samsung Now Bar 충돌 방지"
          subtitle="One UI Now Bar가 같은 위치에 있을 때 안내 및 간격 조정을 활성화합니다."
          checked={settings.samsungNowBarCompat}
          onChange={(samsungNowBarCompat) => onUpdate({ samsungNowBarCompat })}
        />
      </SettingCard>

      <SectionLabel>도움말</SectionLabel>
      <div className="rounded-2xl bg-[#121215] border border-[#2A2A30] p-5 text-[13px] text-[#A1A1AA] leading-relaxed space-y-1">
        <p>탭: 펼치기</p>
        <p>위로 끌어올렸다 놓기: 다음 활동</p>
        <p>아래로 스와이프: 화면이 다시 켜질 때까지 숨기기</p>
        <p>펼친 상태에서 옆으로 스와이프: 삭제</p>
        <p>펼친 상태에서 바깥쪽 탭: 접기</p>
      </div>
    </div>
  );
}

interface SelectRowProps<T extends string> {
  label: string;
  value: T;
  options: { id: T; label: string }[];
  onChange: (next: T) => void;
}

function SelectRow<T extends string>({ label, value, options, onChange }: SelectRowProps<T>) {
  return (
    <div className="flex items-center justify-between gap-4 px-5 py-4 min-h-[62px]">
      <label className="text-[14px] font-medium text-[#FFFFFF] shrink-0">{label}</label>
      <select
        aria-label={label}
        value={value}
        onChange={(e) => onChange(e.target.value as T)}
        className="rounded-lg bg-[#1E1E22] border border-[#3A3A42] px-3 py-2 text-[13px] font-medium text-[#FFFFFF] focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-[#3B82F6] cursor-pointer"
      >
        {options.map((opt) => (
          <option key={opt.id} value={opt.id} className="bg-[#121215] text-[#FFFFFF]">
            {opt.label}
          </option>
        ))}
      </select>
    </div>
  );
}
