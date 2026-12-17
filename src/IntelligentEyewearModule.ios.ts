import { EventEmitter } from 'expo';

import type { ConnectionState, IntelligentEyewearModuleEvents } from './IntelligentEyewear.types';

class UnsupportedEyewearModule extends EventEmitter<IntelligentEyewearModuleEvents> {
  async getConnectionStateAsync(): Promise<ConnectionState> {
    return { status: 'unsupported', reason: 'platform', revision: 0 };
  }
}

export default new UnsupportedEyewearModule();
