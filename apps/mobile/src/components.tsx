import type { ReactNode } from 'react';
import { ActivityIndicator, Pressable, ScrollView, StyleSheet, Text, TextInput, View, type TextInputProps } from 'react-native';
import { useTheme } from './theme';

export function Screen({ children }: { children: ReactNode }) {
  const t = useTheme();
  return (
    <ScrollView
      style={{ backgroundColor: t.bg }}
      contentContainerStyle={styles.screen}
      keyboardShouldPersistTaps="handled"
    >
      {children}
    </ScrollView>
  );
}

export function Card({ title, children }: { title?: string; children: ReactNode }) {
  const t = useTheme();
  return (
    <View style={[styles.card, { backgroundColor: t.surface, borderColor: t.border }]}>
      {title && <Text style={[styles.cardTitle, { color: t.text }]} accessibilityRole="header">{title}</Text>}
      {children}
    </View>
  );
}

export function Field({ label, ...input }: TextInputProps & { label: string }) {
  const t = useTheme();
  return (
    <View style={styles.field}>
      <Text style={[styles.label, { color: t.text }]}>{label}</Text>
      <TextInput
        accessibilityLabel={label}
        placeholderTextColor={t.muted}
        style={[styles.input, { color: t.text, borderColor: t.border, backgroundColor: t.surface }]}
        {...input}
      />
    </View>
  );
}

export function Button(props: { title: string; onPress: () => void; disabled?: boolean; kind?: 'primary' | 'ghost' | 'danger'; busy?: boolean }) {
  const t = useTheme();
  const kind = props.kind ?? 'primary';
  const primary = kind === 'primary';
  return (
    <Pressable
      accessibilityRole="button"
      accessibilityLabel={props.title}
      accessibilityState={{ disabled: !!props.disabled }}
      disabled={props.disabled}
      onPress={props.onPress}
      style={({ pressed }) => [
        styles.button,
        primary
          ? { backgroundColor: t.accent }
          : { backgroundColor: 'transparent', borderWidth: 1, borderColor: t.border },
        (pressed || props.disabled) && { opacity: 0.6 },
      ]}
    >
      {props.busy ? (
        <ActivityIndicator color={primary ? t.accentText : t.text} />
      ) : (
        <Text style={[styles.buttonText, { color: primary ? t.accentText : kind === 'danger' ? t.danger : t.text }]}>
          {props.title}
        </Text>
      )}
    </Pressable>
  );
}

export function Banner({ message, tone = 'error' }: { message: string | null; tone?: 'error' | 'info' }) {
  const t = useTheme();
  if (!message) return null;
  return (
    <View
      accessibilityRole="alert"
      style={[styles.banner, { backgroundColor: tone === 'error' ? t.dangerBg : t.surface2 }]}
    >
      <Text style={{ color: tone === 'error' ? t.danger : t.text }}>{message}</Text>
    </View>
  );
}

export function Pill({ text, tone }: { text: string; tone?: 'ok' | 'warn' }) {
  const t = useTheme();
  const bg = tone === 'ok' ? t.okBg : tone === 'warn' ? t.warnBg : t.surface2;
  const fg = tone === 'ok' ? t.okText : tone === 'warn' ? t.warnText : t.muted;
  return (
    <View style={[styles.pill, { backgroundColor: bg }]}>
      <Text style={{ color: fg, fontSize: 12 }}>{text}</Text>
    </View>
  );
}

export function Row({ title, subtitle, right, onPress }: { title: string; subtitle?: string; right?: ReactNode; onPress?: () => void }) {
  const t = useTheme();
  return (
    <Pressable
      onPress={onPress}
      disabled={!onPress}
      accessibilityRole={onPress ? 'button' : undefined}
      style={({ pressed }) => [styles.row, { borderBottomColor: t.border }, pressed && { opacity: 0.7 }]}
    >
      <View style={{ flex: 1 }}>
        <Text style={[styles.rowTitle, { color: t.text }]}>{title}</Text>
        {subtitle ? <Text style={{ color: t.muted }}>{subtitle}</Text> : null}
      </View>
      {right}
    </Pressable>
  );
}

export function Muted({ children }: { children: ReactNode }) {
  const t = useTheme();
  return <Text style={{ color: t.muted, paddingVertical: 8 }}>{children}</Text>;
}

export function Choice<T extends string>(props: { label: string; options: { value: T; label: string }[]; value: T | ''; onChange: (v: T) => void }) {
  const t = useTheme();
  return (
    <View style={styles.field}>
      <Text style={[styles.label, { color: t.text }]}>{props.label}</Text>
      <View style={styles.chips}>
        {props.options.map((option) => {
          const selected = option.value === props.value;
          return (
            <Pressable
              key={option.value}
              accessibilityRole="radio"
              accessibilityState={{ selected }}
              accessibilityLabel={`${props.label}: ${option.label}`}
              onPress={() => props.onChange(option.value)}
              style={[styles.chip, { borderColor: selected ? t.accent : t.border, backgroundColor: selected ? t.surface2 : t.surface }]}
            >
              <Text style={{ color: selected ? t.accent : t.text }}>{option.label}</Text>
            </Pressable>
          );
        })}
      </View>
    </View>
  );
}

/** An empty or invalid field becomes NaN so the view model rejects it (same as the web). */
export function toNumber(value: string): number {
  return value.trim() === '' ? Number.NaN : Number(value.replace(',', '.'));
}

const styles = StyleSheet.create({
  screen: { padding: 16, gap: 16, paddingBottom: 48 },
  card: { borderWidth: 1, borderRadius: 12, padding: 16, gap: 12 },
  cardTitle: { fontSize: 17, fontWeight: '700' },
  field: { gap: 6 },
  label: { fontSize: 13, fontWeight: '600' },
  input: { minHeight: 44, borderWidth: 1, borderRadius: 8, paddingHorizontal: 12, fontSize: 16 },
  button: { minHeight: 44, borderRadius: 8, alignItems: 'center', justifyContent: 'center', paddingHorizontal: 16 },
  buttonText: { fontSize: 16, fontWeight: '600' },
  banner: { padding: 12, borderRadius: 8 },
  pill: { paddingHorizontal: 10, paddingVertical: 3, borderRadius: 999, alignSelf: 'flex-start' },
  row: { flexDirection: 'row', alignItems: 'center', gap: 12, paddingVertical: 12, borderBottomWidth: StyleSheet.hairlineWidth },
  rowTitle: { fontSize: 16, fontWeight: '600' },
  chips: { flexDirection: 'row', flexWrap: 'wrap', gap: 8 },
  chip: { borderWidth: 1, borderRadius: 999, paddingHorizontal: 12, paddingVertical: 8 },
});
