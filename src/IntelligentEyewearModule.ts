import { NativeModule, requireNativeModule } from 'expo';

import type { ConnectionState, IntelligentEyewearModuleEvents } from './IntelligentEyewear.types';

declare class IntelligentEyewearModule extends NativeModule<IntelligentEyewearModuleEvents> {
  getConnectionStateAsync(): Promise<ConnectionState>;
}

export default requireNativeModule<IntelligentEyewearModule>('IntelligentEyewear');
