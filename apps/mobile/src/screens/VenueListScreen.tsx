import { useState } from 'react';
import type { NativeStackScreenProps } from '@react-navigation/native-stack';
import { VenueListViewModel } from '@crowdflow/core';
import { Banner, Button, Card, Field, Muted, Pill, Row, Screen, toNumber } from '../components';
import { useScreen, useServices, useViewModel } from '../viewModel';
import type { StackParams } from '../App';

export function VenueListScreen({ navigation }: NativeStackScreenProps<StackParams, 'Venues'>) {
  const { venues, sessionViewModel } = useServices();
  const vm = useScreen(() => new VenueListViewModel(venues), 'venues');
  const state = useViewModel(vm);
  const canConfigure = sessionViewModel.canConfigureVenues;

  return (
    <Screen>
      <Banner message={state.error} />
      <Card title="Venues">
        {state.venues.length === 0 ? (
          <Muted>{state.loading ? 'Loading venues…' : 'No venues yet.'}</Muted>
        ) : (
          state.venues.map((venue) => (
            <Row
              key={venue.id}
              title={venue.name}
              subtitle={venue.address || 'No address'}
              right={<Pill text={`${venue.capacity} people`} />}
              onPress={() => navigation.navigate('Venue', { venueId: venue.id, name: venue.name })}
            />
          ))
        )}
      </Card>
      {canConfigure && <NewVenueForm vm={vm} saving={state.saving} />}
    </Screen>
  );
}

function NewVenueForm({ vm, saving }: { vm: VenueListViewModel; saving: boolean }) {
  const [name, setName] = useState('');
  const [address, setAddress] = useState('');
  const [capacity, setCapacity] = useState('');

  const submit = async () => {
    if (await vm.create({ name, address, capacity: toNumber(capacity) })) {
      setName('');
      setAddress('');
      setCapacity('');
    }
  };

  return (
    <Card title="New venue">
      <Field label="Name" value={name} onChangeText={setName} />
      <Field label="Address" value={address} onChangeText={setAddress} />
      <Field label="Capacity" value={capacity} onChangeText={setCapacity} keyboardType="number-pad" />
      <Button title="Create venue" busy={saving} disabled={saving} onPress={() => void submit()} />
    </Card>
  );
}
