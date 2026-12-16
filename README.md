# expo-intelligent-eyewear

An Android-first Expo module for React Native apps that use Google Intelligent Eyewear.

**Early development.** The Android example demonstrates calls and events between TypeScript and Kotlin. Eyewear connectivity and hardware access are still planned. You can run the example without glasses.

The first hardware milestone is to report whether glasses are connected and notify the app when that changes. The module will handle device access and resource cleanup. Apps will choose their own AI providers and manage conversation state.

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

1. Open **Module API Example**. **Constants** should show the value of π and **Functions** should show `Hello world! 👋`.
2. Tap **Set value**. The app passes `Hello from JS!` to Kotlin via `setValueAsync()`.
3. Look for the same text under **Events**. It comes back through the native `onChange` event.

These sample exports are temporary. Android is the only registered platform. iOS and web are currently unsupported.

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
