import { useMemo } from 'react';
import { KeyboardAvoidingView, Platform, StyleSheet, Text, View } from 'react-native';
import { LoginViewModel } from '@crowdflow/core';
import { Banner, Button, Card, Field } from '../components';
import { useTheme } from '../theme';
import { useServices, useViewModel } from '../viewModel';

export function LoginScreen({ notice }: { notice: string | null }) {
  const { session, sessionViewModel } = useServices();
  const vm = useMemo(() => new LoginViewModel(session, (user) => sessionViewModel.signedIn(user)), [session, sessionViewModel]);
  const state = useViewModel(vm);
  const t = useTheme();

  return (
    <KeyboardAvoidingView
      behavior={Platform.OS === 'ios' ? 'padding' : undefined}
      style={[styles.root, { backgroundColor: t.bg }]}
    >
      <View style={styles.inner}>
        <Text style={[styles.brand, { color: t.text }]}>CrowdFlow</Text>
        <Text style={{ color: t.muted, marginBottom: 8 }}>Sign in to manage venues and monitor crowds.</Text>
        <Card>
          {notice && !state.error ? <Banner message={notice} tone="info" /> : null}
          <Banner message={state.error} />
          <Field
            label="Email"
            value={state.email}
            onChangeText={(value) => vm.setEmail(value)}
            autoCapitalize="none"
            autoComplete="email"
            keyboardType="email-address"
            textContentType="username"
          />
          <Field
            label="Password"
            value={state.password}
            onChangeText={(value) => vm.setPassword(value)}
            secureTextEntry
            textContentType="password"
            onSubmitEditing={() => void vm.submit()}
          />
          <Button title="Sign in" busy={state.submitting} disabled={!vm.canSubmit} onPress={() => void vm.submit()} />
        </Card>
      </View>
    </KeyboardAvoidingView>
  );
}

const styles = StyleSheet.create({
  root: { flex: 1, justifyContent: 'center' },
  inner: { padding: 20, gap: 8 },
  brand: { fontSize: 28, fontWeight: '800' },
});
