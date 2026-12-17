import { EventEmitter } from 'expo';

import type {
  BatteryState,
  ConnectionState,
  DeviceAvailability,
  DeviceCapabilities,
  IntelligentEyewearModuleEvents,
} from './IntelligentEyewear.types';

class UnsupportedEyewearModule extends EventEmitter<IntelligentEyewearModuleEvents> {
  async getCapabilitiesAsync(): Promise<DeviceCapabilities> {
    return { status: 'unsupported', reason: 'platform', revision: 0 };
  }

  async getAvailabilityAsync(): Promise<DeviceAvailability> {
    return { status: 'unsupported', reason: 'platform', revision: 0 };
  }

  async getBatteryStateAsync(): Promise<BatteryState> {
    return { status: 'unsupported', reason: 'platform', revision: 0 };
  }

  async getConnectionStateAsync(): Promise<ConnectionState> {
    return { status: 'unsupported', reason: 'platform', revision: 0 };
  }
}

export default new UnsupportedEyewearModule();
