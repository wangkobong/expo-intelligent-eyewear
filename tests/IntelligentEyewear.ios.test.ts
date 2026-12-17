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
