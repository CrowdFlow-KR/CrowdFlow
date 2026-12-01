import { useState, type FormEvent } from 'react';
import { Link } from 'react-router-dom';
import { VenueListViewModel } from '@crowdflow/core';
import { useServices } from '../ServicesContext';
import { useScreen, useViewModel } from '../useViewModel';
import { EmptyState, ErrorBanner, Field, toNumber } from '../components/common';

export function VenueListView() {
  const { venues, sessionViewModel } = useServices();
  const vm = useScreen(() => new VenueListViewModel(venues), 'venues');
  const state = useViewModel(vm);
  const canConfigure = sessionViewModel.canConfigureVenues;

  return (
    <section className="page">
      <header className="page__header">
        <h1>Venues</h1>
        <p>Places monitored by CrowdFlow, with their total capacity.</p>
      </header>
      <ErrorBanner message={state.error} />
      <div className={canConfigure ? 'split' : undefined}>
        <div className="card">
          {state.loading && state.venues.length === 0 ? (
            <EmptyState>Loading venues…</EmptyState>
          ) : state.venues.length === 0 ? (
            <EmptyState>No venues yet.{canConfigure && ' Create the first one with the form.'}</EmptyState>
          ) : (
            <ul className="list">
              {state.venues.map((venue) => (
                <li key={venue.id} className="list__item">
                  <Link to={`/venues/${venue.id}`} className="list__main">
                    <strong>{venue.name}</strong>
                    <span>{venue.address || 'No address'}</span>
                  </Link>
                  <span className="pill">{venue.capacity.toLocaleString()} people</span>
                  {canConfigure && (
                    <button
                      type="button"
                      className="button button--ghost button--danger"
                      aria-label={`Delete ${venue.name}`}
                      onClick={() => void vm.remove(venue.id)}
                    >
                      Delete
                    </button>
                  )}
                </li>
              ))}
            </ul>
          )}
        </div>
        {canConfigure && <NewVenueForm vm={vm} saving={state.saving} />}
      </div>
    </section>
  );
}

function NewVenueForm({ vm, saving }: { vm: VenueListViewModel; saving: boolean }) {
  const [name, setName] = useState('');
  const [address, setAddress] = useState('');
  const [capacity, setCapacity] = useState('');

  const submit = async (event: FormEvent) => {
    event.preventDefault();
    if (await vm.create({ name, address, capacity: toNumber(capacity) })) {
      setName('');
      setAddress('');
      setCapacity('');
    }
  };

  return (
    <form className="card form" onSubmit={submit} noValidate aria-label="New venue">
      <h2>New venue</h2>
      <Field label="Name">
        <input value={name} onChange={(e) => setName(e.target.value)} />
      </Field>
      <Field label="Address">
        <input value={address} onChange={(e) => setAddress(e.target.value)} />
      </Field>
      <Field label="Capacity" hint="Maximum people in the whole venue">
        <input inputMode="numeric" value={capacity} onChange={(e) => setCapacity(e.target.value)} />
      </Field>
      <button className="button button--primary" type="submit" disabled={saving}>
        Create venue
      </button>
    </form>
  );
}
