import IntelligentEyewear, { type ConnectionState } from 'expo-intelligent-eyewear';
import { useEffect, useState } from 'react';
import { Button, StyleSheet, Text, View } from 'react-native';

const descriptions = {
  platform: 'Eyewear monitoring is available only on Android.',
  osVersion: 'Connection monitoring requires Android API 36 or later.',
  serviceUnavailable: 'The Android XR Projected service is unavailable on this phone.',
  timeout: 'Still waiting for the first connection update.',
  observationFailed: 'Monitoring stopped. Try checking again.',
};

export default function App() {
  const [state, setState] = useState<ConnectionState | null>(null);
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
      subscription.remove();
    };
  }, [attempt]);

  return (
    <View style={styles.screen}>
      <Text style={styles.title}>Eyewear connection</Text>
      <Text style={styles.status} accessibilityLiveRegion="polite">
        {error ? 'Check failed' : state?.status ?? 'Checking…'}
      </Text>
      {!error && state && 'reason' in state && <Text>{descriptions[state.reason]}</Text>}
      <Button
        title="Check again"
        disabled={checking}
        onPress={() => {
          setChecking(true);
          setAttempt((value) => value + 1);
        }}
      />
    </View>
  );
}

const styles = StyleSheet.create({
  screen: { flex: 1, justifyContent: 'center', padding: 28, gap: 16, backgroundColor: '#fff' },
  title: { fontSize: 18, color: '#475569' },
  status: { fontSize: 32, fontWeight: '600', color: '#0f172a' },
});
