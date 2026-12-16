import { NativeModule, requireNativeModule } from 'expo';

import { IntelligentEyewearModuleEvents } from './IntelligentEyewear.types';

declare class IntelligentEyewearModule extends NativeModule<IntelligentEyewearModuleEvents> {
  PI: number;
  hello(): string;
  setValueAsync(value: string): Promise<void>;
}

export default requireNativeModule<IntelligentEyewearModule>('IntelligentEyewear');
