import { type NativeModule, requireNativeModule } from 'expo';

import type { IntelligentEyewearAPI, IntelligentEyewearModuleEvents } from './IntelligentEyewear.types';

type IntelligentEyewearModule = InstanceType<typeof NativeModule<IntelligentEyewearModuleEvents>> &
  IntelligentEyewearAPI;

export default requireNativeModule<IntelligentEyewearModule>('IntelligentEyewear');
