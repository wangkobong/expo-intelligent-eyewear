import { NativeModule, requireNativeModule } from 'expo';

import type {
  BatteryState,
  ConnectionState,
  IntelligentEyewearModuleEvents,
  DeviceAvailability,
} from './IntelligentEyewear.types';

declare class IntelligentEyewearModule extends NativeModule<IntelligentEyewearModuleEvents> {
  getAvailabilityAsync(): Promise<DeviceAvailability>;
  getBatteryStateAsync(): Promise<BatteryState>;
  getConnectionStateAsync(): Promise<ConnectionState>;
}

export default requireNativeModule<IntelligentEyewearModule>('IntelligentEyewear');
