/** Revisions increase within a native module instance. Ignore older results. */
export type ConnectionState = { revision: number } & (
  | { status: 'connected' }
  | { status: 'disconnected' }
  | { status: 'unsupported'; reason: 'osVersion' | 'serviceUnavailable' | 'platform' }
  | { status: 'unknown'; reason: 'timeout' | 'observationFailed' }
);

/** Battery level is an integer percentage (0–100). Revisions are local to this stream. */
export type BatteryState =
  | { status: 'available'; batteryLevel: number; isCharging: boolean; revision: number }
  | Exclude<ConnectionState, { status: 'connected' }>;

/** XR lifecycle availability. An active device may have wear detection disabled. */
export type DeviceAvailability =
  | { status: 'active' | 'inactive'; revision: number }
  | Exclude<ConnectionState, { status: 'connected' }>;

/** Intrinsic device features. Recheck after reconnecting to a different device. */
export type DeviceCapabilities =
  | { status: 'available'; supportsVisualUi: boolean; revision: number }
  | Exclude<ConnectionState, { status: 'connected' }>;

export type IntelligentEyewearModuleEvents = {
  onAvailabilityChanged: (state: DeviceAvailability) => void;
  onBatteryStateChanged: (state: BatteryState) => void;
  onConnectionStateChanged: (state: ConnectionState) => void;
};
