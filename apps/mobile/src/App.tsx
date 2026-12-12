import { useEffect, useState } from 'react';
import { ActivityIndicator, Pressable, Text, View, useColorScheme } from 'react-native';
import { DarkTheme, DefaultTheme, NavigationContainer } from '@react-navigation/native';
import { createNativeStackNavigator } from '@react-navigation/native-stack';
import { SafeAreaProvider } from 'react-native-safe-area-context';
import { StatusBar } from 'expo-status-bar';
import type { Services } from '@crowdflow/core';
import { createMobileServices } from './services';
import { ServicesContext, useServices, useViewModel } from './viewModel';
import { useTheme } from './theme';
import { LoginScreen } from './screens/LoginScreen';
import { VenueListScreen } from './screens/VenueListScreen';
import { VenueDetailScreen } from './screens/VenueDetailScreen';
import { UsersScreen } from './screens/UsersScreen';

export type StackParams = {
  Venues: undefined;
  Venue: { venueId: string; name: string };
  Users: undefined;
};

const Stack = createNativeStackNavigator<StackParams>();

/** Native app (React Native): same models and view models as web and desktop, native views. */
export default function App({ services: injected }: { services?: Services }) {
  const [services] = useState(() => injected ?? createMobileServices());
  return (
    <SafeAreaProvider>
      <ServicesContext.Provider value={services}>
        <Root />
      </ServicesContext.Provider>
    </SafeAreaProvider>
  );
}

function Root() {
  const { sessionViewModel } = useServices();
  const { status, notice } = useViewModel(sessionViewModel);
  const scheme = useColorScheme();
  const t = useTheme();

  useEffect(() => {
    void sessionViewModel.start();
  }, [sessionViewModel]);

  if (status === 'loading') {
    return (
      <View style={{ flex: 1, alignItems: 'center', justifyContent: 'center', backgroundColor: t.bg }}>
        <ActivityIndicator color={t.accent} accessibilityLabel="Loading CrowdFlow" />
      </View>
    );
  }

  if (status === 'signedOut') {
    return (
      <>
        <StatusBar style="auto" />
        <LoginScreen notice={notice} />
      </>
    );
  }

  const base = scheme === 'dark' ? DarkTheme : DefaultTheme;
  return (
    <NavigationContainer
      theme={{ ...base, colors: { ...base.colors, primary: t.accent, background: t.bg, card: t.surface, text: t.text, border: t.border } }}
    >
      <StatusBar style="auto" />
      <Stack.Navigator>
        <Stack.Screen
          name="Venues"
          component={VenueListScreen}
          options={({ navigation }) => ({
            title: 'CrowdFlow',
            headerRight: () => (
              <View style={{ flexDirection: 'row', gap: 16 }}>
                {sessionViewModel.canManageUsers && (
                  <HeaderLink label="Users" onPress={() => navigation.navigate('Users')} />
                )}
                <HeaderLink label="Sign out" onPress={() => void sessionViewModel.logout()} />
              </View>
            ),
          })}
        />
        <Stack.Screen name="Venue" component={VenueDetailScreen} options={({ route }) => ({ title: route.params.name })} />
        {sessionViewModel.canManageUsers && <Stack.Screen name="Users" component={UsersScreen} />}
      </Stack.Navigator>
    </NavigationContainer>
  );
}

function HeaderLink({ label, onPress }: { label: string; onPress: () => void }) {
  const t = useTheme();
  return (
    <Pressable accessibilityRole="button" accessibilityLabel={label} onPress={onPress} hitSlop={8}>
      <Text style={{ color: t.accent, fontSize: 16, fontWeight: '600' }}>{label}</Text>
    </Pressable>
  );
}
