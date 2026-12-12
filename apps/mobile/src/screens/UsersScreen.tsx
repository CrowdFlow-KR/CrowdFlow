import { useState } from 'react';
import { Pressable, Text, View } from 'react-native';
import { ROLES, ROLE_LABELS, UserAdminViewModel, type Role, type User } from '@crowdflow/core';
import { Banner, Button, Card, Field, Muted, Screen } from '../components';
import { useTheme } from '../theme';
import { useScreen, useServices, useViewModel } from '../viewModel';

export function UsersScreen() {
  const { users, sessionViewModel } = useServices();
  const currentUserId = sessionViewModel.getState().user?.id ?? '';
  const vm = useScreen(() => new UserAdminViewModel(users, currentUserId), currentUserId);
  const state = useViewModel(vm);

  return (
    <Screen>
      <Banner message={state.error} />
      <Card title="Users">
        {state.users.length === 0 ? (
          <Muted>{state.loading ? 'Loading users…' : 'No users.'}</Muted>
        ) : (
          state.users.map((user) => <UserItem key={user.id} user={user} vm={vm} saving={state.saving} />)
        )}
      </Card>
      <NewUserForm vm={vm} saving={state.saving} />
    </Screen>
  );
}

function UserItem({ user, vm, saving }: { user: User; vm: UserAdminViewModel; saving: boolean }) {
  const t = useTheme();
  const self = vm.isSelf(user.id);
  const toggle = (role: Role) =>
    void vm.setRoles(user.id, user.roles.includes(role) ? user.roles.filter((r) => r !== role) : [...user.roles, role]);

  return (
    <View style={{ gap: 8, paddingVertical: 12, borderBottomWidth: 1, borderBottomColor: t.border, opacity: user.active ? 1 : 0.55 }}>
      <Text style={{ color: t.text, fontWeight: '600', fontSize: 16 }}>{user.fullName}</Text>
      <Text style={{ color: t.muted }}>{user.email}</Text>
      <RoleChips
        owner={user.email}
        roles={user.roles}
        onToggle={toggle}
        isDisabled={(role) => saving || (self && role === 'SUPER_ADMIN')}
      />
      {self ? (
        <Text style={{ color: t.muted }}>This is you</Text>
      ) : (
        <Button
          title={user.active ? `Disable ${user.email}` : `Enable ${user.email}`}
          kind={user.active ? 'danger' : 'ghost'}
          disabled={saving}
          onPress={() => void vm.setActive(user.id, !user.active)}
        />
      )}
    </View>
  );
}

function RoleChips(props: { owner: string; roles: Role[]; onToggle: (role: Role) => void; isDisabled: (role: Role) => boolean }) {
  const t = useTheme();
  return (
    <View style={{ flexDirection: 'row', flexWrap: 'wrap', gap: 8 }}>
      {ROLES.map((role) => {
        const checked = props.roles.includes(role);
        const disabled = props.isDisabled(role);
        return (
          <Pressable
            key={role}
            accessibilityRole="checkbox"
            accessibilityState={{ checked, disabled }}
            accessibilityLabel={`${ROLE_LABELS[role]} for ${props.owner}`}
            disabled={disabled}
            onPress={() => props.onToggle(role)}
            style={{
              borderWidth: 1,
              borderRadius: 999,
              paddingHorizontal: 12,
              paddingVertical: 6,
              borderColor: checked ? t.accent : t.border,
              backgroundColor: checked ? t.surface2 : t.surface,
              opacity: disabled ? 0.6 : 1,
            }}
          >
            <Text style={{ color: checked ? t.accent : t.text }}>{ROLE_LABELS[role]}</Text>
          </Pressable>
        );
      })}
    </View>
  );
}

function NewUserForm({ vm, saving }: { vm: UserAdminViewModel; saving: boolean }) {
  const [fullName, setFullName] = useState('');
  const [email, setEmail] = useState('');
  const [password, setPassword] = useState('');
  const [roles, setRoles] = useState<Role[]>(['EMERGENCY_OPERATOR']);

  const submit = async () => {
    if (await vm.create({ email, fullName, password, roles })) {
      setFullName('');
      setEmail('');
      setPassword('');
      setRoles(['EMERGENCY_OPERATOR']);
    }
  };

  return (
    <Card title="New user">
      <Field label="Full name" value={fullName} onChangeText={setFullName} />
      <Field label="New user email" value={email} onChangeText={setEmail} autoCapitalize="none" keyboardType="email-address" />
      <Field label="Temporary password" value={password} onChangeText={setPassword} secureTextEntry />
      <RoleChips
        owner="the new user"
        roles={roles}
        onToggle={(role) => setRoles(roles.includes(role) ? roles.filter((r) => r !== role) : [...roles, role])}
        isDisabled={() => false}
      />
      <Button title="Create user" busy={saving} disabled={saving} onPress={() => void submit()} />
    </Card>
  );
}
