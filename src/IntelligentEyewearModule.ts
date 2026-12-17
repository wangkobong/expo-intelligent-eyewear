import { NativeModule, requireNativeModule } from 'expo';

import type {
  BatteryState,
  ConnectionState,
  DeviceAvailability,
  DeviceCapabilities,
  IntelligentEyewearModuleEvents,
} from './IntelligentEyewear.types';

declare class IntelligentEyewearModule extends NativeModule<IntelligentEyewearModuleEvents> {
  getCapabilitiesAsync(): Promise<DeviceCapabilities>;
  getAvailabilityAsync(): Promise<DeviceAvailability>;
  getBatteryStateAsync(): Promise<BatteryState>;
  getConnectionStateAsync(): Promise<ConnectionState>;
}

export default requireNativeModule<IntelligentEyewearModule>('IntelligentEyewear');
