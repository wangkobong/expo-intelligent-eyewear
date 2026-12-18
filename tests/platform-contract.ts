import type { EventEmitter, NativeModule } from 'expo';

import type { IntelligentEyewearAPI, IntelligentEyewearModuleEvents } from '../src';
import type native from '../src/IntelligentEyewearModule';
import type ios from '../src/IntelligentEyewearModule.ios';

// Check both directions so an extra platform-only method also fails the type check.
type Assert<T extends true> = T;
type PublicAPI<T, Base> = Omit<T, Exclude<keyof Base, 'addListener'>>;

type NativeAPI = PublicAPI<typeof native, InstanceType<typeof NativeModule>>;
type IOSAPI = PublicAPI<typeof ios, EventEmitter>;

export type PlatformContract = [
  Assert<NativeAPI extends IntelligentEyewearAPI ? true : false>,
  Assert<IOSAPI extends IntelligentEyewearAPI ? true : false>,
  Assert<IntelligentEyewearAPI extends NativeAPI ? true : false>,
  Assert<IntelligentEyewearAPI extends IOSAPI ? true : false>,
];

// The default export must remain a typed instance, including Expo's event methods.
export type NativeEvents = Assert<
  typeof native extends EventEmitter<IntelligentEyewearModuleEvents> ? true : false
>;
