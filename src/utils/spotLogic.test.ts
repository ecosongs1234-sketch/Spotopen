import test from 'node:test';
import assert from 'node:assert/strict';
import {
  DEFAULT_SETTINGS,
  DEMO_NOTIFICATIONS,
  GALAXY_S23_PLUS_SPECS,
} from '../types/spot';
import {
  computeIslandDimensions,
  filterVisibleNotifications,
  formatNotificationText,
  mergeStoredSettings,
  resetPositionSettings,
  resolveIslandSurfaceColor,
} from './spotLogic';

test('computeIslandDimensions anchors notch style to top edge (offsetY = 0)', () => {
  const settings = { ...DEFAULT_SETTINGS, notchStyle: true, offsetY: 28 };
  const dims = computeIslandDimensions(settings, false, true);
  assert.equal(dims.offsetYPx, 0);
});

test('computeIslandDimensions clamps extreme offsets for Galaxy S23+ safety', () => {
  const settings = { ...DEFAULT_SETTINGS, offsetX: 999, offsetY: -40 };
  const dims = computeIslandDimensions(settings, false, true);
  assert.equal(dims.offsetXPx, 120);
  assert.equal(dims.offsetYPx, 0);
});

test('formatNotificationText masks sensitive OTP messages when enabled', () => {
  const otp = DEMO_NOTIFICATIONS.find((n) => n.sensitive)!;
  const masked = formatNotificationText(otp, { ...DEFAULT_SETTINGS, hideSensitiveContent: true });
  assert.equal(masked.masked, true);
  assert.ok(!masked.body.includes('482910'));

  const visible = formatNotificationText(otp, { ...DEFAULT_SETTINGS, hideSensitiveContent: false });
  assert.equal(visible.masked, false);
  assert.ok(visible.body.includes('482910'));
});

test('filterVisibleNotifications respects master switch, recent mode, and reverseOrder', () => {
  assert.deepEqual(
    filterVisibleNotifications(DEMO_NOTIFICATIONS, { ...DEFAULT_SETTINGS, enabled: false }),
    [],
  );

  const recentOnly = filterVisibleNotifications(DEMO_NOTIFICATIONS, {
    ...DEFAULT_SETTINGS,
    notificationCountMode: 'recent',
  });
  assert.equal(recentOnly.length, 1);

  const reversed = filterVisibleNotifications(DEMO_NOTIFICATIONS, {
    ...DEFAULT_SETTINGS,
    notificationCountMode: 'all',
    reverseOrder: true,
  });
  assert.equal(reversed[0].id, DEMO_NOTIFICATIONS[DEMO_NOTIFICATIONS.length - 1].id);
});

test('resolveIslandSurfaceColor supports default, auto, and app modes with solid colors', () => {
  const music = DEMO_NOTIFICATIONS.find((n) => n.category === 'music')!;
  assert.equal(resolveIslandSurfaceColor({ ...DEFAULT_SETTINGS, colorMode: 'default' }, music), '#090A0C');
  assert.equal(resolveIslandSurfaceColor({ ...DEFAULT_SETTINGS, colorMode: 'app' }, music), '#3BA56A');
  const autoColor = resolveIslandSurfaceColor({ ...DEFAULT_SETTINGS, colorMode: 'auto' }, music);
  assert.match(autoColor, /^#[0-9A-Fa-f]{6}$/);
});

test('resetPositionSettings restores calibrated Galaxy S23+ coordinates', () => {
  const modified = {
    ...DEFAULT_SETTINGS,
    anchor: 'left' as const,
    offsetX: 44,
    offsetY: 52,
    widthDelta: -80,
    heightDelta: 20,
    cornerRadiusPct: 12,
    maxWidthPct: 70,
  };
  const reset = resetPositionSettings(modified);
  assert.equal(reset.anchor, 'center');
  assert.equal(reset.offsetX, GALAXY_S23_PLUS_SPECS.defaultOffsetX);
  assert.equal(reset.offsetY, GALAXY_S23_PLUS_SPECS.defaultOffsetY);
  assert.equal(reset.cornerRadiusPct, GALAXY_S23_PLUS_SPECS.defaultCornerRadiusPct);
});

test('mergeStoredSettings preserves defaults on partial or corrupt input', () => {
  assert.deepEqual(mergeStoredSettings(null), DEFAULT_SETTINGS);
  const merged = mergeStoredSettings({ enabled: false, maxTextLines: 3 });
  assert.equal(merged.enabled, false);
  assert.equal(merged.maxTextLines, 3);
  assert.equal(merged.apps.length, DEFAULT_SETTINGS.apps.length);
});
