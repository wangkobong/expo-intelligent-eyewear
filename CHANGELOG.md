# Changelog

## Unreleased

- Check visual UI support with `getCapabilitiesAsync()` on Android.
- Read device availability with `getAvailabilityAsync()` and subscribe to `onAvailabilityChanged` on Android. The example shows device availability separately from connection and battery.
- Read the glasses' battery percentage and charging status with `getBatteryStateAsync()` and subscribe to `onBatteryStateChanged`.
- Show live battery readings in the Android example. Verified simulated battery and charging changes on the Audio Glasses emulator. Physical eyewear testing is pending.

## 0.0.1

Initial experimental release for Android.

- Read the current Projected device connection state with `getConnectionStateAsync()`.
- Listen for connection changes with `onConnectionStateChanged`.
- Distinguish unavailable monitoring and timeouts from a confirmed disconnection.
- Share Android observation across subscribers and concurrent reads.
- Allow shared iOS imports to return an unsupported result without loading Android code.

Verified with Android emulators. Physical eyewear testing is pending.
