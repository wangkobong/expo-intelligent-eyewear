import IntelligentEyewear from '../src';

test('shared imports on iOS are safe without the Android native module', async () => {
  const listener = jest.fn();
  const subscription = IntelligentEyewear.addListener('onConnectionStateChanged', listener);
  await expect(IntelligentEyewear.getConnectionStateAsync()).resolves.toEqual({
    status: 'unsupported',
    reason: 'platform',
    revision: 0,
  });
  expect(listener).not.toHaveBeenCalled();
  subscription.remove();
});

test('battery reads on iOS report unsupported without loading Android code', async () => {
  const listener = jest.fn();
  const subscription = IntelligentEyewear.addListener('onBatteryStateChanged', listener);
  await expect(IntelligentEyewear.getBatteryStateAsync()).resolves.toEqual({
    status: 'unsupported',
    reason: 'platform',
    revision: 0,
  });
  expect(listener).not.toHaveBeenCalled();
  subscription.remove();
});

test('device availability reads on iOS report unsupported without loading Android code', async () => {
  const listener = jest.fn();
  const subscription = IntelligentEyewear.addListener('onAvailabilityChanged', listener);
  await expect(IntelligentEyewear.getAvailabilityAsync()).resolves.toEqual({
    status: 'unsupported',
    reason: 'platform',
    revision: 0,
  });
  expect(listener).not.toHaveBeenCalled();
  subscription.remove();
});

test('iOS reports unsupported without claiming the glasses lack a display', async () => {
  await expect(IntelligentEyewear.getCapabilitiesAsync()).resolves.toEqual({
    status: 'unsupported',
    reason: 'platform',
    revision: 0,
  });
});
