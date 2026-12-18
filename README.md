# expo-intelligent-eyewear

[![npm version](https://img.shields.io/npm/v/expo-intelligent-eyewear)](https://www.npmjs.com/package/expo-intelligent-eyewear)
[![View downloads on npm](https://img.shields.io/badge/downloads-view%20on%20npm-CB3837)](https://www.npmjs.com/package/expo-intelligent-eyewear)
[![License MIT](https://img.shields.io/badge/license-MIT-blue)](https://github.com/wangkobong/expo-intelligent-eyewear/blob/main/LICENSE)
![Android API 36 and above](https://img.shields.io/badge/Android-API%2036%2B-3DDC84)
![TypeScript](https://img.shields.io/badge/TypeScript-included-3178C6)
![Experimental](https://img.shields.io/badge/status-experimental-orange)

Monitor Google Intelligent Eyewear from a React Native app running on an Android phone. Use the Expo module to show a connection indicator, warn about low battery, or check whether the glasses can display a visual interface. No AI service or API key is required.

[Quick start](#quick-start) · [API reference](#api-reference) · [Emulator setup](#android-xr-emulator-setup) · [Example app](#example-app) · [Troubleshooting](#troubleshooting) · [Changelog](https://github.com/wangkobong/expo-intelligent-eyewear/blob/main/CHANGELOG.md)

## Features

| What you can check | Read once | Subscribe to changes |
| --- | --- | --- |
| [Connection](#connection) to the phone | `getConnectionStateAsync()` | `onConnectionStateChanged` |
| [Battery](#battery) percentage and charging | `getBatteryStateAsync()` | `onBatteryStateChanged` |
| [Device availability](#device-availability) reported by Android XR | `getAvailabilityAsync()` | `onAvailabilityChanged` |
| [Visual UI support](#device-capabilities) on the glasses | `getCapabilitiesAsync()` | Read again on reconnect |

**Experimental.** Version `0.0.2` has been tested with Android emulators. Physical eyewear testing is pending. Pair the glasses separately. This release does not initiate pairing, record audio or video, control speakers, or capture gestures.

## Platform support

| Environment | Behavior |
| --- | --- |
| Android API 36+ with the Android XR Projected service | Native monitoring and capability queries |
| Android API 35 or lower | Returns `unsupported` with reason `osVersion` |
| Android API 36+ without the service | Returns `unsupported` with reason `serviceUnavailable` |
| iOS | Shared imports are safe. Getters return `unsupported` with reason `platform` and revision `0`. No hardware access or events. |
| Web | Unsupported. Keep imports in platform-specific files if your app targets web. |

## Installation

Use an Expo project with a native Android build. **Expo Go cannot load this module.** Install the package in your app directory and rebuild the phone app.

```sh
npm install expo-intelligent-eyewear
npx expo run:android --device
```

Choose the **phone** when the device picker opens. Rebuild after upgrading the package, including when moving from `0.0.1` to `0.0.2`. A Metro reload only updates JavaScript.

The module uses Jetpack Projected `1.0.0-alpha15` and XR Runtime `1.1.0-alpha04`. The example uses Expo SDK 58 and React Native 0.88.1. For a setup without physical glasses, follow [Android XR emulator setup](#android-xr-emulator-setup).

## Quick start

Add this component to an Android screen. It displays the initial connection state and updates automatically when the glasses connect or disconnect.

```tsx
import { useEffect, useState } from 'react';
import { Text } from 'react-native';
import Eyewear, { type ConnectionState } from 'expo-intelligent-eyewear';

export function EyewearStatus() {
  const [state, setState] = useState<ConnectionState | null>(null);
  const [failed, setFailed] = useState(false);

  useEffect(() => {
    let mounted = true;
    const update = (next: ConnectionState) => {
      if (!mounted) return;
      setState(prev => (!prev || next.revision > prev.revision ? next : prev));
    };

    const sub = Eyewear.addListener('onConnectionStateChanged', update);
    Eyewear.getConnectionStateAsync().then(update, () => {
      if (mounted) setFailed(true);
    });

    return () => {
      mounted = false;
      sub.remove();
    };
  }, []);

  if (!state) return <Text>{failed ? 'Check failed' : 'Checking…'}</Text>;
  return <Text>{'reason' in state ? state.reason : state.status}</Text>;
}
```

Subscribe **before** reading to cover changes during the request. Each listener should request its own initial value. A read and an event can arrive out of order, so keep the higher `revision` for that stream. Remove subscriptions when the screen unmounts.

## API reference

The following snippets use `import Eyewear from 'expo-intelligent-eyewear'`. Run the `await` examples inside an async function. The [example screen](https://github.com/wangkobong/expo-intelligent-eyewear/blob/main/example/App.tsx) combines all four queries with listener cleanup.

### Connection

`getConnectionStateAsync(): Promise<ConnectionState>` and `onConnectionStateChanged` report whether Android sees a connected Projected device. A Bluetooth pairing alone does not establish this state.

```ts
const connection = await Eyewear.getConnectionStateAsync();
if (connection.status === 'connected') {
  console.log('Glasses connected');
} else if ('reason' in connection) {
  console.log(connection.reason);
}
```

A successful read can return `{ status: 'connected', revision: 1 }`. When the phone loses the glasses, expect `disconnected`. If the OS or service prevents monitoring, check the [status table](#shared-statuses-and-errors).

### Battery

`getBatteryStateAsync(): Promise<BatteryState>` and `onBatteryStateChanged` report the battery of the **glasses**. The level is an integer from 0 to 100. Zero is a valid reading.

```ts
const battery = await Eyewear.getBatteryStateAsync();
if (battery.status === 'available') {
  const charging = battery.isCharging ? 'charging' : 'not charging';
  console.log(`${battery.batteryLevel}% · ${charging}`);
}
```

A typical reading is `{ status: 'available', batteryLevel: 72, isCharging: false, revision: 2 }`.

Clear the old reading whenever the status leaves `available`. An active subscription releases the battery controller on disconnect and starts a fresh observation on reconnect.

### Device availability

`getAvailabilityAsync(): Promise<DeviceAvailability>` and `onAvailabilityChanged` report the [XR device lifecycle](https://developer.android.com/develop/xr/jetpack-xr-sdk/glasses/check-availability). The glasses can remain connected while inactive.

```ts
const availability = await Eyewear.getAvailabilityAsync();
if (availability.status === 'active') {
  console.log('XR device is active');
} else if (availability.status === 'inactive') {
  console.log('XR device is inactive');
}
```

A result like `{ status: 'active', revision: 3 }` is **not proof that someone is wearing the glasses**. When wear detection is disabled, the service can fall back to connection status. If the lifecycle ends, the module reports `disconnected` and waits for a new connection. Removing the last listener releases the observer once pending reads finish.

### Device capabilities

`getCapabilitiesAsync(): Promise<DeviceCapabilities>` checks [visual UI support](https://developer.android.com/develop/xr/jetpack-xr-sdk/glasses/check-capabilities). Call it on each new connection. Concurrent requests share one lookup.

```ts
const caps = await Eyewear.getCapabilitiesAsync();
if (caps.status === 'available') {
  console.log(caps.supportsVisualUi ? 'Visual UI supported' : 'No visual UI');
} else {
  console.log('Could not determine visual UI support', caps.status);
}
```

The Audio Glasses emulator returned `{ status: 'available', supportsVisualUi: false, revision: 1 }`. The boolean describes an intrinsic feature. It says nothing about the current display power, presentation permissions, microphone, or camera. If the query fails, the field is absent.

### TypeScript types and events

The package exports the four result types and the event map. Narrow by `status` before accessing feature-specific fields. Event callbacks receive the same result type as their matching getter.

```ts
import Eyewear, {
  type BatteryState,
  type DeviceAvailability,
} from 'expo-intelligent-eyewear';

export function startLogging() {
  const battery = Eyewear.addListener('onBatteryStateChanged', (s: BatteryState) => {
    if (s.status === 'available') console.log(s.batteryLevel, s.isCharging);
  });
  const availability = Eyewear.addListener('onAvailabilityChanged', (s: DeviceAvailability) => {
    console.log(s.status);
  });

  return () => {
    battery.remove();
    availability.remove();
  };
}
```

Use `useEffect(startLogging, [])` to log events while mounted. For a screen that needs the current values immediately, also call both getters using the [quick start](#quick-start) pattern.

All results include a numeric `revision`. Compare it only within the same stream and native module instance. Avoid persisting revisions across app launches. See the [exported type definitions](https://github.com/wangkobong/expo-intelligent-eyewear/blob/main/src/IntelligentEyewear.types.ts) for `ConnectionState`, `BatteryState`, `DeviceAvailability`, `DeviceCapabilities`, and `IntelligentEyewearModuleEvents`.

### Shared statuses and errors

| Status | Reason | What to do |
| --- | --- | --- |
| `disconnected` | None | Clear device-specific data. Wait for a connection event before querying capabilities again. |
| `unsupported` | `osVersion` | Use an Android host running API 36 or later. |
| `unsupported` | `serviceUnavailable` | Check that Android XR Projected is available on the host. |
| `unsupported` | `platform` | Hide Android eyewear controls on iOS. |
| `unknown` | `timeout` | The initial five-second wait expired. An active listener can still receive a later update. Retry a one-time query if needed. |
| `unknown` | `observationFailed` | Call the getter again to restart observation. Reconnecting is unnecessary for a retry. |

These states resolve normally. A pending request can reject with `ERR_MODULE_DESTROYED` during native teardown. Ignore late results after unmounting. Battery and availability share the connection monitor, so a screen can unsubscribe from one feature while continuing to use the other.

## Android XR emulator setup

You need **two Android Virtual Devices (AVDs)**. The phone runs React Native and the glasses supply device state. The steps below use the configuration tested with this project. Check [Google’s AVD guide](https://developer.android.com/develop/xr/jetpack-xr-sdk/run/create-avds/glasses) for compatible images if the preview options change.

1. In Android Studio Canary, open **Tools → Device Manager** and create a virtual device.
2. Choose **XR → Audio Glasses**. Install a compatible Intelligent Eyewear image. This project used API 36 on Apple silicon.
3. Create a second device under **Phone**. The tested host was a **Pixel 9 Pro** with **API Canary Preview**, image `canary-20261007`, and the Google Play ARM64 image. A Pixel hardware profile alone does not provide Projected support.
4. Open the glasses device’s **⋮** menu and choose **Pair Glasses**. Select the phone and approve the association requests on its screen.
5. Keep both AVDs running. Install the app on the phone. The Audio Glasses window can say **No display** during normal operation.

## Example app

To work on the library itself, use Node.js 24.24.0 (pinned in [.nvmrc](https://github.com/wangkobong/expo-intelligent-eyewear/blob/main/.nvmrc)), npm, JDK 17, and Android SDK Platform 37. The build SDK and the phone's runtime API level serve different purposes.

```sh
git clone https://github.com/wangkobong/expo-intelligent-eyewear.git
cd expo-intelligent-eyewear
nvm install
nvm use
npm ci
npm run build -- --watch false
npm --prefix example ci
npm run android -- --device
```

Skip the `nvm` commands if you already selected the pinned Node version. The example uses `file:..` to load the local package. The root build generates `build/` before the example installs it. Select the **phone** in the device picker.

**Verify the integration** in *Intelligent Eyewear Example*.

| Action | Expected result |
| --- | --- |
| Launch with paired Audio Glasses | `connected`, battery percentage, availability, and **Visual UI on glasses → Not supported** |
| Stop the glasses AVD while leaving the phone running | `disconnected` and no stale battery reading |
| Restart the paired glasses | After reconnection, the example refreshes without tapping **Check again** |
| Run on an API 35 phone | `unsupported` with reason `osVersion` |

## Troubleshooting

| Symptom | Check |
| --- | --- |
| `Cannot find native module 'IntelligentEyewear'` | Open your native Android build. If you installed or upgraded the package, run `npx expo run:android --device` from your app directory. |
| The app opens in Expo Go | Install and launch the native app on the phone. Expo Go lacks the Kotlin module. |
| `Promise.withResolvers is not a function` | Check `node -v` in the terminal running Metro. For this repo, run `nvm use` at the root and restart Metro. |
| Device Manager has no XR category or Audio Glasses profile | Check the Android Studio Canary version and [XR setup instructions](https://developer.android.com/develop/xr/jetpack-xr-sdk/run/create-avds/glasses). |
| `unsupported` on a recent Android phone | Inspect `reason`. API 36+ alone does not guarantee the Projected service is available. |
| `disconnected` after pairing | Confirm both devices are running and paired, then check the Glasses app on the phone. Use **Check again** after reconnecting. |
| `Requested internal only, but not enough space` | Free internal storage on the target phone or allocate more space to its AVD. |
| A Kotlin change has no effect | Rebuild the example with `npm run android -- --device` from the repository root. |

## Roadmap

Planned investigations include physical device validation, audio input and output, app-accessible gestures, and camera capture and streaming. These depend on SDK support and device testing. They have no scheduled release dates.

## Contributing

[Open an issue](https://github.com/wangkobong/expo-intelligent-eyewear/issues) with the package version, Expo SDK, Android API level, device or emulator images, steps to reproduce, and expected and actual results. Remove credentials and personal data from logs.

For a pull request, keep the change focused and include a regression test for bug fixes. Run these checks from the repository root after setting up the example.

```sh
npm run build -- --watch false
npm run lint
npx tsc --noEmit
npx tsc -p example --noEmit
CI=1 npm test -- --runInBand --watchman=false
```

For native changes, run `./gradlew :expo-intelligent-eyewear:testDebugUnitTest :app:assembleDebug` from `example/android` after generating the Android project. Include the device configuration and what you verified in the pull request. Use `npm run build` in a separate terminal for TypeScript watch mode during development.

## License

[MIT](https://github.com/wangkobong/expo-intelligent-eyewear/blob/main/LICENSE)
