import { NativeModule, requireNativeModule } from 'expo';

import type {
  BatteryState,
  ConnectionState,
  IntelligentEyewearModuleEvents,
} from './IntelligentEyewear.types';

declare class IntelligentEyewearModule extends NativeModule<IntelligentEyewearModuleEvents> {
  getBatteryStateAsync(): Promise<BatteryState>;
  getConnectionStateAsync(): Promise<ConnectionState>;
}

export default requireNativeModule<IntelligentEyewearModule>('IntelligentEyewear');
