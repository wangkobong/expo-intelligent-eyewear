# expo-intelligent-eyewear

An Android-first Expo module for React Native apps that use Google Intelligent Eyewear.

**Experimental · Android only.** Monitor connection, battery, and device availability, and check whether the glasses support a visual interface. Pair the glasses separately. The module does not start pairing, identify the wearer, or access the camera or microphone.

## Install

In an Expo project, install the package and rebuild the Android app. Expo Go does not include the native module.

```sh
npm install expo-intelligent-eyewear
npx expo run:android
```

Monitoring requires Android API 36 or later and an available Android XR Projected service. The Android implementation uses Jetpack Projected 1.0.0-alpha15 and XR Runtime 1.1.0-alpha04.

## Monitor a connection

```tsx
import { useEffect, useState } from 'react';
import { Text } from 'react-native';
import IntelligentEyewear, { type ConnectionState } from 'expo-intelligent-eyewear';

export function EyewearStatus() {
  const [state, setState] = useState<ConnectionState | null>(null);
  const [failed, setFailed] = useState(false);

  useEffect(() => {
    let active = true;
    const update = (next: ConnectionState) => {
      if (!active) return;
      setState(prev => !prev || next.revision > prev.revision ? next : prev);
    };
    const subscription = IntelligentEyewear.addListener('onConnectionStateChanged', update);
    IntelligentEyewear.getConnectionStateAsync().then(update, () => {
      if (active) setFailed(true);
    });
    return () => {
      active = false;
      subscription.remove();
    };
  }, []);

  return <Text>{state?.status ?? (failed ? 'Check failed' : 'Checking…')}</Text>;
}
```

- `getConnectionStateAsync(): Promise<ConnectionState>` reads the latest observed result or waits for the first one. Concurrent requests share a single observation. A pending request can reject with `ERR_MODULE_DESTROYED` during teardown.
- `onConnectionStateChanged` delivers the first result of a new observation and subsequent changes. If battery monitoring already has a connection result, the first connection listener receives it immediately. Additional listeners should also request the current state. Subscribe before reading to avoid missing an update.
- `revision` orders results within one module instance. Keep the newest result when an event and a read arrive out of order. Do not persist this number across app starts.

| Status | Reason | Meaning |
| --- | --- | --- |
| `connected` | — | Android reports a connected Projected device. |
| `disconnected` | — | Android reports no connected Projected device. |
| `unsupported` | `osVersion` or `serviceUnavailable` | The OS is below API 36 or the Projected service is unavailable. |
| `unsupported` | `platform` | On iOS, Metro resolves a fallback for shared imports. It returns revision 0 and emits no events. |
| `unknown` | `timeout` | No initial update arrived within five seconds. An active subscription continues to wait. |
| `unknown` | `observationFailed` | Monitoring stopped. Call the getter again to retry. |

The library has no iOS hardware implementation or web support.

## Monitor the glasses battery

If you are upgrading from `0.0.1`, rebuild your Android app to include the new native APIs.

- `getBatteryStateAsync(): Promise<BatteryState>` reads the latest battery state or waits for the first reading. The initial five-second timeout includes the time spent checking the connection.
- Subscribe to `onBatteryStateChanged` before reading. Both APIs return the same state shape. Compare battery revisions only with other battery revisions.
- When `status === 'available'`, `batteryLevel` is an integer percentage from 0 to 100 and `isCharging` is a boolean. A level of 0 is valid.
- Clear the last reading on `disconnected`, `unsupported`, or `unknown`. The reasons match the connection table above. After a timeout, keep the subscription active to receive a late reading.

Battery subscribers share the connection monitor. Disconnecting releases the battery controller. Reconnecting starts a new observation automatically. Remove the subscription when the screen unmounts, as shown in [the example](example/App.tsx).

## Monitor device availability

Subscribe to `onAvailabilityChanged` before calling `getAvailabilityAsync(): Promise<DeviceAvailability>`. Keep the highest availability revision and remove the subscription on unmount, as shown in [the example](example/App.tsx).

| Status | Meaning |
| --- | --- |
| `active` | The XR device lifecycle is active. |
| `inactive` | The XR device is connected but inactive. |
| `disconnected` | The device or its XR service disconnected. Monitoring resumes on a new connection. |
| `unsupported` or `unknown` | No reliable availability reading is available. See the connection reasons above. |

The Android implementation observes the [XR device lifecycle](https://developer.android.com/develop/xr/jetpack-xr-sdk/glasses/check-availability). When wear detection is disabled, the service can fall back to connection status. Do not use `active` as proof that someone is wearing the glasses.

If lifecycle setup fails, the module reports `unknown` with reason `observationFailed`. Call `getAvailabilityAsync()` again to retry without reconnecting. Remove the subscription when finished. The module releases its lifecycle observer once no listeners or pending reads remain.

## Check device capabilities

Call `getCapabilitiesAsync(): Promise<DeviceCapabilities>` after connecting and repeat the check on reconnect. Concurrent calls share one lookup.

```ts
const result = await IntelligentEyewear.getCapabilitiesAsync();
if (result.status === 'available') {
  console.log(result.supportsVisualUi ? 'Visual UI supported' : 'No visual UI');
}
```

`supportsVisualUi` reports the device's [visual UI capability](https://developer.android.com/develop/xr/jetpack-xr-sdk/glasses/check-capabilities). It does not indicate whether the display is currently on or whether your app can present content right now. A value of `false` says nothing about audio or camera support.

For `disconnected`, `unsupported`, or `unknown`, the field is absent. Use the connection table above to interpret the reason. Capabilities are a snapshot and have no change event. Compare revisions only between capability results.

## Verification

The example uses Expo SDK 58 and React Native 0.88.1. A Pixel 9 Pro API 35 emulator reported `unsupported`. On a Pixel 9 Pro XR host (Canary 20261007) paired with an Audio Glasses API 36 emulator, the screen updated automatically on disconnect and reconnect. The Audio Glasses emulator reported no visual UI support. The example also showed battery changes and active device availability. Physical eyewear testing is pending.

## Run the Android example

Use Node.js 24.24.0 (pinned in [`.nvmrc`](.nvmrc)), npm, JDK 17, and Android Studio with Android SDK Platform 37. Start an Android emulator or connect an Android phone with USB debugging enabled.

From the repository root, run the following commands. If you manage Node.js without nvm, select the pinned version and skip the first two lines.

```sh
nvm install
nvm use
npm ci
npm run build -- --watch false
npm --prefix example ci
npm run android
```

The build command compiles the TypeScript package into `build/`. The example installs it from `file:..`, so changes can be tested locally. The last command builds and installs the Android app and starts Metro. Expo Go does not include this project's Kotlin module.

### Check the native integration

Open **Intelligent Eyewear Example** and look for **Eyewear connection**. Tap **Check again** to retry. On API 35 and below, expect `unsupported`. Connection monitoring requires API 36 or later and the Android XR Projected service. Follow the [Android XR emulator guide](https://developer.android.com/develop/xr/jetpack-xr-sdk/run/create-avds/glasses) to pair a compatible phone with virtual glasses.

## Development

Follow a call from [the example screen](example/App.tsx) through [the TypeScript module](src/IntelligentEyewearModule.ts) to [the Kotlin implementation](android/src/main/java/expo/modules/intelligenteyewear/IntelligentEyewearModule.kt).

Run these commands from the repository root.

| Command | Purpose |
| --- | --- |
| `npm run build` | Compile the library and watch for TypeScript changes in an interactive terminal. |
| `npm run android` | Rebuild the example after Kotlin or native dependency changes. |
| `npm run lint` | Lint the library source. |
| `npx tsc --noEmit` | Type-check the library. |
| `npx tsc -p example --noEmit` | Type-check the example against the compiled package. |

If Metro exits with `Promise.withResolvers is not a function`, check `node -v` in the terminal running Metro. Run `nvm use` from the repository root and restart with `npm run android`.

## License

[MIT](LICENSE)
