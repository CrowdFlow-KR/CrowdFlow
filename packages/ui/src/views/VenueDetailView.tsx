import { useRef, useState, type FormEvent } from 'react';
import { Link, useParams } from 'react-router-dom';
import { VenueDetailViewModel, type VenueDetailState } from '@crowdflow/core';
import { useServices } from '../ServicesContext';
import { useScreen, useViewModel } from '../useViewModel';
import { EmptyState, ErrorBanner, Field, Stat, toNumber } from '../components/common';
import { AlertsSection } from './AlertsSection';

export function VenueDetailView() {
  const { venueId = '' } = useParams();
  const { venues, sessionViewModel } = useServices();
  const vm = useScreen(() => new VenueDetailViewModel(venues, venueId), venueId);
  const state = useViewModel(vm);
  const canConfigure = sessionViewModel.canConfigureVenues;
  const { venue, routeCheck } = state;

  if (!venue) {
    return (
      <section className="page">
        <Link to="/venues" className="back">
          ← Venues
        </Link>
        <ErrorBanner message={state.error} />
        {state.loading && <EmptyState>Loading venue…</EmptyState>}
      </section>
    );
  }

  return (
    <section className="page">
      <Link to="/venues" className="back">
        ← Venues
      </Link>
      <header className="page__header">
        <h1>{venue.name}</h1>
        <p>{venue.address || 'No address'}</p>
      </header>

      <div className="stats">
        <Stat label="Venue capacity" value={venue.capacity.toLocaleString()} />
        <Stat label="Left for new zones" value={vm.remainingCapacity.toLocaleString()} />
        <Stat label="Zones / exits" value={`${state.zones.length} / ${state.exits.length}`} />
        <Stat
          label="Evacuation routes"
          tone={routeCheck?.valid ? 'ok' : 'warn'}
          value={vm.routeSummary}
        />
      </div>

      <ErrorBanner message={state.error} />

      <AlertsSection venueId={venue.id} zones={state.zones} />
      <ZonesSection vm={vm} state={state} canConfigure={canConfigure} />
      <ExitsSection vm={vm} state={state} canConfigure={canConfigure} />
      <ConnectionsSection vm={vm} state={state} canConfigure={canConfigure} />
    </section>
  );
}

interface SectionProps {
  vm: VenueDetailViewModel;
  state: VenueDetailState;
  canConfigure: boolean;
}

// Counts the edits made to a form. An add waits for the route check, so on a slow network the user may
// already be typing the next item when it finishes: the form is cleared only if nobody touched it meanwhile.
function useEditCount() {
  const edits = useRef(0);
  return {
    onInput: () => {
      edits.current += 1;
    },
    untouchedSince: () => {
      const at = edits.current;
      return () => edits.current === at;
    },
  };
}

function ZonesSection({ vm, state, canConfigure }: SectionProps) {
  const [name, setName] = useState('');
  const [capacity, setCapacity] = useState('');
  const [area, setArea] = useState('');
  const [threshold, setThreshold] = useState('80');
  const edits = useEditCount();

  const submit = async (event: FormEvent) => {
    event.preventDefault();
    const untouched = edits.untouchedSince();
    const ok = await vm.addZone({
      name,
      capacity: toNumber(capacity),
      areaSquareMeters: toNumber(area),
      alertThresholdPercent: toNumber(threshold),
    });
    if (ok && untouched()) {
      setName('');
      setCapacity('');
      setArea('');
    }
  };

  return (
    <section className="card section" aria-labelledby="zones-title">
      <h2 id="zones-title">Zones</h2>
      {state.zones.length === 0 ? (
        <EmptyState>No zones yet.</EmptyState>
      ) : (
        <div className="table-wrap">
          <table>
            <thead>
              <tr>
                <th>Zone</th>
                <th className="num">Capacity</th>
                <th className="num">Area m²</th>
                <th className="num">Max people/m²</th>
                <th className="num">Alert at</th>
                <th>Route</th>
              </tr>
            </thead>
            <tbody>
              {state.zones.map((zone) => (
                <tr key={zone.id}>
                  <td>{zone.name}</td>
                  <td className="num">{zone.capacity}</td>
                  <td className="num">{zone.areaSquareMeters}</td>
                  <td className="num">{zone.maxDensity}</td>
                  <td className="num">
                    {zone.alertOccupancy} ({zone.alertThresholdPercent}%)
                  </td>
                  <td>
                    {vm.isZoneWithoutExit(zone.id) ? (
                      <span className="pill pill--warn">No path to an exit</span>
                    ) : (
                      <span className="pill pill--ok">OK</span>
                    )}
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}
      {canConfigure && (
        <form className="inline-form" onSubmit={submit} onInput={edits.onInput} noValidate aria-label="New zone">
          <Field label="Zone name">
            <input value={name} onChange={(e) => setName(e.target.value)} />
          </Field>
          <Field label="Capacity">
            <input inputMode="numeric" value={capacity} onChange={(e) => setCapacity(e.target.value)} />
          </Field>
          <Field label="Area (m²)">
            <input inputMode="decimal" value={area} onChange={(e) => setArea(e.target.value)} />
          </Field>
          <Field label="Alert %">
            <input inputMode="numeric" value={threshold} onChange={(e) => setThreshold(e.target.value)} />
          </Field>
          <button className="button button--primary" type="submit" disabled={state.saving}>
            Add zone
          </button>
        </form>
      )}
    </section>
  );
}

function ExitsSection({ vm, state, canConfigure }: SectionProps) {
  const [zoneId, setZoneId] = useState('');
  const [name, setName] = useState('');
  const [perMinute, setPerMinute] = useState('');
  const edits = useEditCount();

  const submit = async (event: FormEvent) => {
    event.preventDefault();
    const untouched = edits.untouchedSince();
    if ((await vm.addExit({ zoneId, name, capacityPerMinute: toNumber(perMinute) })) && untouched()) {
      setName('');
      setPerMinute('');
    }
  };

  return (
    <section className="card section" aria-labelledby="exits-title">
      <h2 id="exits-title">Exits</h2>
      {state.exits.length === 0 ? (
        <EmptyState>No exits yet.</EmptyState>
      ) : (
        <ul className="list">
          {state.exits.map((exit) => (
            <li key={exit.id} className="list__item">
              <span className="list__main">
                <strong>{exit.name}</strong>
                <span>{vm.zoneName(exit.zoneId)}</span>
              </span>
              <span className="pill">{exit.capacityPerMinute} people/min</span>
            </li>
          ))}
        </ul>
      )}
      {canConfigure && state.zones.length > 0 && (
        <form className="inline-form" onSubmit={submit} onInput={edits.onInput} noValidate aria-label="New exit">
          <ZoneSelect label="Zone" zones={state.zones} value={zoneId} onChange={setZoneId} />
          <Field label="Exit name">
            <input value={name} onChange={(e) => setName(e.target.value)} />
          </Field>
          <Field label="People per minute">
            <input inputMode="numeric" value={perMinute} onChange={(e) => setPerMinute(e.target.value)} />
          </Field>
          <button className="button button--primary" type="submit" disabled={state.saving}>
            Add exit
          </button>
        </form>
      )}
    </section>
  );
}

function ConnectionsSection({ vm, state, canConfigure }: SectionProps) {
  const [from, setFrom] = useState('');
  const [to, setTo] = useState('');
  const [distance, setDistance] = useState('');
  const [width, setWidth] = useState('');
  const edits = useEditCount();

  const submit = async (event: FormEvent) => {
    event.preventDefault();
    const untouched = edits.untouchedSince();
    const ok = await vm.addConnection({
      fromZoneId: from,
      toZoneId: to,
      distanceMeters: toNumber(distance),
      widthMeters: toNumber(width),
    });
    if (ok && untouched()) {
      setDistance('');
      setWidth('');
    }
  };

  return (
    <section className="card section" aria-labelledby="connections-title">
      <h2 id="connections-title">Connections between zones</h2>
      <p className="section__lead">People can walk both ways. Every zone must reach an exit through them.</p>
      {state.connections.length === 0 ? (
        <EmptyState>No connections yet.</EmptyState>
      ) : (
        <ul className="list">
          {state.connections.map((c) => (
            <li key={c.id} className="list__item">
              <span className="list__main">
                <strong>
                  {vm.zoneName(c.fromZoneId)} ↔ {vm.zoneName(c.toZoneId)}
                </strong>
              </span>
              <span className="pill">
                {c.distanceMeters} m · {c.widthMeters} m wide
              </span>
            </li>
          ))}
        </ul>
      )}
      {canConfigure && state.zones.length > 1 && (
        <form className="inline-form" onSubmit={submit} onInput={edits.onInput} noValidate aria-label="New connection">
          <ZoneSelect label="From" zones={state.zones} value={from} onChange={setFrom} />
          <ZoneSelect label="To" zones={state.zones} value={to} onChange={setTo} />
          <Field label="Distance (m)">
            <input inputMode="decimal" value={distance} onChange={(e) => setDistance(e.target.value)} />
          </Field>
          <Field label="Width (m)">
            <input inputMode="decimal" value={width} onChange={(e) => setWidth(e.target.value)} />
          </Field>
          <button className="button button--primary" type="submit" disabled={state.saving}>
            Connect
          </button>
        </form>
      )}
    </section>
  );
}

function ZoneSelect(props: {
  label: string;
  zones: VenueDetailState['zones'];
  value: string;
  onChange: (value: string) => void;
}) {
  return (
    <Field label={props.label}>
      <select value={props.value} onChange={(e) => props.onChange(e.target.value)}>
        <option value="">Choose a zone</option>
        {props.zones.map((zone) => (
          <option key={zone.id} value={zone.id}>
            {zone.name}
          </option>
        ))}
      </select>
    </Field>
  );
}
