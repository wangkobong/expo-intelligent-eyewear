# Changelog

## 0.0.1

Initial experimental release for Android.

- Read the current Projected device connection state with `getConnectionStateAsync()`.
- Listen for connection changes with `onConnectionStateChanged`.
- Distinguish unavailable monitoring and timeouts from a confirmed disconnection.
- Share Android observation across subscribers and concurrent reads.
- Allow shared iOS imports to return an unsupported result without loading Android code.

Verified with Android emulators. Physical eyewear testing is pending.
