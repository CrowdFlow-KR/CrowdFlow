import { useState } from 'react';
import { Alert, Text, View } from 'react-native';
import type { NativeStackScreenProps } from '@react-navigation/native-stack';
import { VenueDetailViewModel, type VenueDetailState } from '@crowdflow/core';
import { Banner, Button, Card, Choice, Field, Muted, Pill, Row, Screen, toNumber } from '../components';
import { useTheme } from '../theme';
import { useScreen, useServices, useViewModel } from '../viewModel';
import type { StackParams } from '../App';

export function VenueDetailScreen({ route, navigation }: NativeStackScreenProps<StackParams, 'Venue'>) {
  const { venueId } = route.params;
  const { venues, sessionViewModel } = useServices();
  const vm = useScreen(() => new VenueDetailViewModel(venues, venueId), venueId);
  const state = useViewModel(vm);
  const canConfigure = sessionViewModel.canConfigureVenues;
  const t = useTheme();
  const { venue, routeCheck } = state;

  const confirmDelete = () =>
    Alert.alert('Delete venue', `Delete ${venue?.name}? Its zones, exits and connections are deleted too.`, [
      { text: 'Cancel', style: 'cancel' },
      {
        text: 'Delete',
        style: 'destructive',
        onPress: () => void venues.remove(venueId).then(() => navigation.goBack()),
      },
    ]);

  if (!venue) {
    return (
      <Screen>
        <Banner message={state.error} />
        {state.loading && <Muted>Loading venue…</Muted>}
      </Screen>
    );
  }

  return (
    <Screen>
      <Card>
        <Text style={{ color: t.muted }}>{venue.address || 'No address'}</Text>
        <Stat label="Venue capacity" value={String(venue.capacity)} />
        <Stat label="Left for new zones" value={String(vm.remainingCapacity)} />
        <Pill
          tone={routeCheck?.valid ? 'ok' : 'warn'}
          text={routeCheck?.valid ? 'Every zone reaches an exit' : `${routeCheck?.zonesWithoutExit.length ?? 0} zones without exit`}
        />
      </Card>

      <Banner message={state.error} />

      <Card title="Zones">
        {state.zones.length === 0 ? (
          <Muted>No zones yet.</Muted>
        ) : (
          state.zones.map((zone) => (
            <Row
              key={zone.id}
              title={zone.name}
              subtitle={`${zone.capacity} people · ${zone.areaSquareMeters} m² · alert at ${zone.alertOccupancy}`}
              right={vm.isZoneWithoutExit(zone.id) ? <Pill tone="warn" text="No exit path" /> : <Pill tone="ok" text="OK" />}
            />
          ))
        )}
        {canConfigure && <NewZoneForm vm={vm} saving={state.saving} />}
      </Card>

      <Card title="Exits">
        {state.exits.length === 0 ? (
          <Muted>No exits yet.</Muted>
        ) : (
          state.exits.map((exit) => (
            <Row key={exit.id} title={exit.name} subtitle={vm.zoneName(exit.zoneId)} right={<Pill text={`${exit.capacityPerMinute}/min`} />} />
          ))
        )}
        {canConfigure && state.zones.length > 0 && <NewExitForm vm={vm} state={state} />}
      </Card>

      <Card title="Connections">
        {state.connections.length === 0 ? (
          <Muted>No connections yet.</Muted>
        ) : (
          state.connections.map((c) => (
            <Row
              key={c.id}
              title={`${vm.zoneName(c.fromZoneId)} ↔ ${vm.zoneName(c.toZoneId)}`}
              subtitle={`${c.distanceMeters} m · ${c.widthMeters} m wide`}
            />
          ))
        )}
        {canConfigure && state.zones.length > 1 && <NewConnectionForm vm={vm} state={state} />}
      </Card>

      {canConfigure && <Button title="Delete venue" kind="danger" onPress={confirmDelete} />}
    </Screen>
  );
}

function Stat({ label, value }: { label: string; value: string }) {
  const t = useTheme();
  return (
    <View style={{ flexDirection: 'row', justifyContent: 'space-between' }}>
      <Text style={{ color: t.muted }}>{label}</Text>
      <Text style={{ color: t.text, fontWeight: '700', fontVariant: ['tabular-nums'] }}>{value}</Text>
    </View>
  );
}

function NewZoneForm({ vm, saving }: { vm: VenueDetailViewModel; saving: boolean }) {
  const [name, setName] = useState('');
  const [capacity, setCapacity] = useState('');
  const [area, setArea] = useState('');
  const [threshold, setThreshold] = useState('80');

  const submit = async () => {
    const ok = await vm.addZone({
      name,
      capacity: toNumber(capacity),
      areaSquareMeters: toNumber(area),
      alertThresholdPercent: toNumber(threshold),
    });
    if (ok) {
      setName('');
      setCapacity('');
      setArea('');
    }
  };

  return (
    <View style={{ gap: 10, paddingTop: 8 }}>
      <Field label="Zone name" value={name} onChangeText={setName} />
      <Field label="Zone capacity" value={capacity} onChangeText={setCapacity} keyboardType="number-pad" />
      <Field label="Area (m²)" value={area} onChangeText={setArea} keyboardType="decimal-pad" />
      <Field label="Alert %" value={threshold} onChangeText={setThreshold} keyboardType="number-pad" />
      <Button title="Add zone" busy={saving} disabled={saving} onPress={() => void submit()} />
    </View>
  );
}

function zoneOptions(state: VenueDetailState) {
  return state.zones.map((zone) => ({ value: zone.id, label: zone.name }));
}

function NewExitForm({ vm, state }: { vm: VenueDetailViewModel; state: VenueDetailState }) {
  const [zoneId, setZoneId] = useState('');
  const [name, setName] = useState('');
  const [perMinute, setPerMinute] = useState('');

  const submit = async () => {
    if (await vm.addExit({ zoneId, name, capacityPerMinute: toNumber(perMinute) })) {
      setName('');
      setPerMinute('');
    }
  };

  return (
    <View style={{ gap: 10, paddingTop: 8 }}>
      <Choice label="Exit zone" options={zoneOptions(state)} value={zoneId} onChange={setZoneId} />
      <Field label="Exit name" value={name} onChangeText={setName} />
      <Field label="People per minute" value={perMinute} onChangeText={setPerMinute} keyboardType="number-pad" />
      <Button title="Add exit" busy={state.saving} disabled={state.saving} onPress={() => void submit()} />
    </View>
  );
}

function NewConnectionForm({ vm, state }: { vm: VenueDetailViewModel; state: VenueDetailState }) {
  const [from, setFrom] = useState('');
  const [to, setTo] = useState('');
  const [distance, setDistance] = useState('');
  const [width, setWidth] = useState('');

  const submit = async () => {
    const ok = await vm.addConnection({
      fromZoneId: from,
      toZoneId: to,
      distanceMeters: toNumber(distance),
      widthMeters: toNumber(width),
    });
    if (ok) {
      setDistance('');
      setWidth('');
    }
  };

  return (
    <View style={{ gap: 10, paddingTop: 8 }}>
      <Choice label="From" options={zoneOptions(state)} value={from} onChange={setFrom} />
      <Choice label="To" options={zoneOptions(state)} value={to} onChange={setTo} />
      <Field label="Distance (m)" value={distance} onChangeText={setDistance} keyboardType="decimal-pad" />
      <Field label="Width (m)" value={width} onChangeText={setWidth} keyboardType="decimal-pad" />
      <Button title="Connect" busy={state.saving} disabled={state.saving} onPress={() => void submit()} />
    </View>
  );
}
