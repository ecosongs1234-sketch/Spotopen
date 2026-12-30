# SpotOpen (Galaxy S23+ / All Features Free)

그라데이션 없는 심플한 플랫 디자인과 **전체 기능 무료(광고·결제·잠금 없음)**로 제작된 Android Dynamic Island 클론 프로젝트입니다.
대상 기기 기준: **Samsung Galaxy S23+ (SM-S916N, 1080x2340, 393dpi, 중앙 펀치홀)**

## 방법 1. GitHub Actions로 PC 설치 없이 APK 자동 빌드
1. GitHub에 새 저장소(Repository)를 만들고 이 ZIP의 모든 파일을 업로드합니다.
2. 저장소의 **Actions** 탭 → **Build SpotOpen APK** 워크플로를 선택하고 **Run workflow**를 실행합니다.
3. 빌드가 끝나면 하단 **Artifacts**에서 `SpotOpen-S23Plus-debug-apk`를 내려받아 압축 해제 후 `.apk` 파일을 갤럭시 S23+로 전송해 설치합니다.

## 방법 2. Android Studio에서 직접 APK 빌드
1. Android Studio(Ladybug 이상)에서 이 폴더를 엽니다.
2. Gradle Sync 완료 후 상단 메뉴 **Build → Build Bundle(s) / APK(s) → Build APK(s)** 클릭.
3. 생성 위치: `app/build/outputs/apk/debug/app-debug.apk`

## 갤럭시 S23+ 초기 권한 설정 (최초 1회)
1. **알림 접근 권한**: 설정 → 애플리케이션 → 특별한 접근 → 알림 접근 → SpotOpen 허용
2. **접근성 서비스 (상태표시줄 오버레이)**: 설정 → 접근성 → 설치된 앱 → SpotOpen 켜기
3. **배터리 사용량 최적화 제외**: 설정 → 애플리케이션 → SpotOpen → 배터리 → **제한 없음** (One UI 백그라운드 종료 방지)
4. **One UI Now Bar 충돌 시**: Lockscreen Apps 사용 중 삼성 Now Bar와 위치가 겹치면 앱 설정에서 `Samsung Now Bar 호환`을 켜세요.

## 현재 웹 시뮬레이터에서 내보낸 기본 설정값
```json
{
  "deviceTarget": "Galaxy S23+ (SM-S916N, 1080x2340, 393dpi)",
  "offsetXDp": 0,
  "offsetYDp": 11,
  "widthDeltaDp": 0,
  "heightDeltaDp": 0,
  "cornerRadiusPct": 60,
  "maxWidthPct": 96,
  "notchStyle": false,
  "allowTwoPopups": true,
  "autoExpandMessages": false,
  "hideSensitiveContent": true,
  "hideWhenScreenOff": true,
  "ignoreInDnd": false,
  "showOnLockscreen": true,
  "lockscreenAppsEnabled": true,
  "lockscreenBottomMarginDp": 34,
  "lockscreenWidthPct": 58,
  "lockscreenHeightDp": 54,
  "samsungNowBarCompat": false,
  "colorMode": "default",
  "defaultColor": "#090A0C",
  "maxTextLines": 5,
  "showVisualizer": true,
  "showMusicControls": true,
  "iconSource": "contact_or_art"
}
```
