import type { EventEmitter } from 'expo';

type UnavailableState = { revision: number } & (
  | { status: 'disconnected' }
  | { status: 'unsupported'; reason: 'osVersion' | 'serviceUnavailable' | 'platform' }
  | { status: 'unknown'; reason: 'timeout' | 'observationFailed' }
);

/** Revisions increase within a native module instance. Ignore older results. */
export type ConnectionState = { status: 'connected'; revision: number } | UnavailableState;

/** Battery level is an integer percentage (0–100). Revisions are local to this stream. */
export type BatteryState =
  | { status: 'available'; batteryLevel: number; isCharging: boolean; revision: number }
  | UnavailableState;

/** XR lifecycle availability. An active device may have wear detection disabled. */
export type DeviceAvailability =
  | { status: 'active' | 'inactive'; revision: number }
  | UnavailableState;

/** Intrinsic device features. Recheck after reconnecting to a different device. */
export type DeviceCapabilities =
  | { status: 'available'; supportsVisualUi: boolean; revision: number }
  | UnavailableState;

export type IntelligentEyewearModuleEvents = {
  onAvailabilityChanged: (state: DeviceAvailability) => void;
  onBatteryStateChanged: (state: BatteryState) => void;
  onConnectionStateChanged: (state: ConnectionState) => void;
};

/** Public methods and subscriptions shared by the native module and platform fallbacks. */
export interface IntelligentEyewearAPI
  extends Pick<EventEmitter<IntelligentEyewearModuleEvents>, 'addListener'> {
  getCapabilitiesAsync(): Promise<DeviceCapabilities>;
  getAvailabilityAsync(): Promise<DeviceAvailability>;
  getBatteryStateAsync(): Promise<BatteryState>;
  getConnectionStateAsync(): Promise<ConnectionState>;
}
