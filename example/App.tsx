import IntelligentEyewear, {
  type BatteryState,
  type ConnectionState,
  type DeviceAvailability,
  type DeviceCapabilities,
} from 'expo-intelligent-eyewear';
import { useEffect, useState } from 'react';
import { Button, ScrollView, StyleSheet, Text, View } from 'react-native';

const descriptions = {
  platform: 'Eyewear monitoring is available only on Android.',
  osVersion: 'Connection monitoring requires Android API 36 or later.',
  serviceUnavailable: 'The Android XR Projected service is unavailable on this phone.',
  timeout: 'Still waiting for the first connection update.',
  observationFailed: 'Monitoring stopped. Try checking again.',
};

function VisualUiSupport() {
  const [result, setResult] = useState<DeviceCapabilities | null>(null);
  const [failed, setFailed] = useState(false);

  useEffect(() => {
    let active = true;
    IntelligentEyewear.getCapabilitiesAsync().then(
      (next) => {
        if (active) setResult(next);
      },
      () => {
        if (active) setFailed(true);
      }
    );
    return () => {
      active = false;
    };
  }, []);

  let label = 'Checking…';
  if (result?.status === 'available') {
    label = result.supportsVisualUi ? 'Supported' : 'Not supported';
  } else if (result || failed) {
    label = 'Could not check';
  }
  return (
    <View style={styles.section}>
      <Text style={styles.title}>Visual UI on glasses</Text>
      <Text style={styles.reading} accessibilityLiveRegion="polite">
        {label}
      </Text>
    </View>
  );
}

export default function App() {
  const [state, setState] = useState<ConnectionState | null>(null);
  const [battery, setBattery] = useState<BatteryState | null>(null);
  const [availability, setAvailability] = useState<DeviceAvailability | null>(null);
  const [attempt, setAttempt] = useState(0);
  const [error, setError] = useState(false);
  const [checking, setChecking] = useState(true);

  useEffect(() => {
    let active = true;
    const apply = (next: ConnectionState) => {
      if (!active) return;
      setError(false);
      setState((prev) => (!prev || next.revision > prev.revision ? next : prev));
    };

    // Subscribe before reading so a change during the request cannot be missed.
    const subscription = IntelligentEyewear.addListener('onConnectionStateChanged', apply);
    const applyBattery = (next: BatteryState) => {
      if (!active) return;
      setBattery((prev) => (!prev || next.revision > prev.revision ? next : prev));
    };
    const batterySubscription = IntelligentEyewear.addListener(
      'onBatteryStateChanged',
      applyBattery
    );
    IntelligentEyewear.getBatteryStateAsync().then(applyBattery, () => {
      if (active)
        setBattery(
          (prev) => prev ?? { status: 'unknown', reason: 'observationFailed', revision: 0 }
        );
    });
    const applyAvailability = (next: DeviceAvailability) => {
      if (!active) return;
      setAvailability((prev) => (!prev || next.revision > prev.revision ? next : prev));
    };
    const availabilitySubscription = IntelligentEyewear.addListener(
      'onAvailabilityChanged',
      applyAvailability
    );
    IntelligentEyewear.getAvailabilityAsync().then(applyAvailability, () => {
      if (active)
        setAvailability(
          (prev) => prev ?? { status: 'unknown', reason: 'observationFailed', revision: 0 }
        );
    });
    IntelligentEyewear.getConnectionStateAsync()
      .then(apply)
      .catch(() => {
        if (active) setError(true);
      })
      .finally(() => {
        if (active) setChecking(false);
      });

    return () => {
      active = false;
      availabilitySubscription.remove();
      batterySubscription.remove();
      subscription.remove();
    };
  }, [attempt]);

  return (
    <ScrollView contentContainerStyle={styles.screen}>
      <Text style={styles.title}>Eyewear connection</Text>
      <Text style={styles.status} accessibilityLiveRegion="polite">
        {error ? 'Check failed' : (state?.status ?? 'Checking…')}
      </Text>
      {!error && state && 'reason' in state && <Text>{descriptions[state.reason]}</Text>}
      {!error && state?.status === 'connected' && (
        <View style={styles.section}>
          <Text style={styles.title}>Glasses battery</Text>
          <Text style={styles.reading} accessibilityLiveRegion="polite">
            {battery?.status === 'available'
              ? `${battery.batteryLevel}% · ${battery.isCharging ? 'Charging' : 'Not charging'}`
              : battery?.status === 'unknown' || battery?.status === 'unsupported'
                ? 'Battery unavailable'
                : 'Waiting for battery…'}
          </Text>
        </View>
      )}
      {!error && state?.status === 'connected' && (
        <View style={styles.section}>
          <Text style={styles.title}>Device availability</Text>
          <Text style={styles.reading} accessibilityLiveRegion="polite">
            {availability?.status === 'active'
              ? 'Active'
              : availability?.status === 'inactive'
                ? 'Inactive'
                : !availability
                  ? 'Checking…'
                  : 'Device availability unavailable'}
          </Text>
        </View>
      )}
      {!error && state?.status === 'connected' && (
        <VisualUiSupport key={`${state.revision}-${attempt}`} />
      )}
      <Button
        title="Check again"
        disabled={checking}
        onPress={() => {
          setChecking(true);
          setBattery(null);
          setAvailability(null);
          setAttempt((value) => value + 1);
        }}
      />
    </ScrollView>
  );
}

const styles = StyleSheet.create({
  screen: { flexGrow: 1, justifyContent: 'center', padding: 28, gap: 16, backgroundColor: '#fff' },
  section: { gap: 6, paddingVertical: 16, borderTopWidth: 1, borderColor: '#e2e8f0' },
  reading: { fontSize: 21, fontWeight: '500', color: '#0f172a' },
  title: { fontSize: 18, color: '#475569' },
  status: { fontSize: 32, fontWeight: '600', color: '#0f172a' },
});
