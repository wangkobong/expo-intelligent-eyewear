/** Revisions increase within a native module instance. Ignore older results. */
export type ConnectionState = { revision: number } & (
  | { status: 'connected' }
  | { status: 'disconnected' }
  | { status: 'unsupported'; reason: 'osVersion' | 'serviceUnavailable' }
  | { status: 'unknown'; reason: 'timeout' | 'observationFailed' }
);

export type IntelligentEyewearModuleEvents = {
  onConnectionStateChanged: (state: ConnectionState) => void;
};
