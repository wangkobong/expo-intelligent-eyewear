# expo-intelligent-eyewear

An Android-first Expo module for React Native apps that use Google Intelligent Eyewear.

**Experimental Android API.** The example reads the connection state of Projected eyewear and listens for changes. Testing with paired glasses is pending. The module does not initiate pairing or access the camera or microphone.

## Run the Android example

Use Node.js 24.24.0 (pinned in [`.nvmrc`](.nvmrc)), npm, JDK 17, and Android Studio with Android SDK Platform 37. Start an Android emulator or connect an Android phone with USB debugging enabled. The current example has run on a Pixel 9 Pro emulator with API 35.

From the repository root, run the following commands. If you manage Node.js without nvm, select the pinned version and skip the first two lines.

```sh
nvm install
nvm use
npm ci
npm --prefix example ci
npm run android
```

The root install compiles the TypeScript package into `build/`. The example installs it from `file:..`, so changes can be tested locally. The last command builds and installs the Android app and starts Metro. Expo Go does not include this project's Kotlin module.

### Check the native integration

Open **Intelligent Eyewear Example** and look for **Eyewear connection**. Tap **Check again** to retry. On API 35 and below, expect `unsupported`. Connection monitoring requires API 36 or later and the Android XR Projected service. Follow the [Android XR emulator guide](https://developer.android.com/develop/xr/jetpack-xr-sdk/run/create-avds/glasses) to pair a compatible phone with virtual glasses.

Subscribe to `onConnectionStateChanged` before calling `getConnectionStateAsync()`. Both deliver a `ConnectionState`. Keep the result with the highest `revision` for the current module instance and call `subscription.remove()` when the screen unmounts. See [the example](example/App.tsx) for the complete lifecycle.

| Status | Meaning |
| --- | --- |
| `connected`, `disconnected` | The SDK reported the presence or absence of a connected Projected device. |
| `unsupported` | The OS version or Projected service prevents monitoring. |
| `unknown` | The first update took longer than five seconds or monitoring failed. A timed-out listener can still receive a later update. |

Android is the only registered platform. iOS and web are currently unsupported.

## Development

The example uses Expo SDK 58 and React Native 0.88.1. Follow a call from [the example screen](example/App.tsx) through [the TypeScript module](src/IntelligentEyewearModule.ts) to [the Kotlin implementation](android/src/main/java/expo/modules/intelligenteyewear/IntelligentEyewearModule.kt).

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
