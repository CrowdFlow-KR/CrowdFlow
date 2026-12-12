import { useState, type FormEvent } from 'react';
import { AlertsViewModel, type Zone } from '@crowdflow/core';
import { useServices } from '../ServicesContext';
import { useScreen, useViewModel } from '../useViewModel';
import { EmptyState, ErrorBanner, Field, toNumber } from '../components/common';

/** Live alerts of a venue. Every role may report a head count, acknowledge and resolve (ADR-10). */
export function AlertsSection({ venueId, zones }: { venueId: string; zones: Zone[] }) {
  const { alerts } = useServices();
  const vm = useScreen(() => new AlertsViewModel(alerts, venueId), venueId);
  const state = useViewModel(vm);
  const [zoneId, setZoneId] = useState('');
  const [count, setCount] = useState('');

  const submit = async (event: FormEvent) => {
    event.preventDefault();
    if (await vm.reportOccupancy(zoneId, toNumber(count))) setCount('');
  };

  return (
    <section className="card section" aria-labelledby="alerts-title">
      <h2 id="alerts-title">Crowd alerts</h2>
      <p className="section__lead">
        Report how many people are in a zone. Over its alert threshold an alert opens and the notification service sends it.
      </p>
      <ErrorBanner message={state.error} />
      {zones.length > 0 && (
        <form className="inline-form" onSubmit={submit} noValidate aria-label="Head count">
          <Field label="Zone">
            <select value={zoneId} onChange={(e) => setZoneId(e.target.value)}>
              <option value="">Choose a zone</option>
              {zones.map((zone) => (
                <option key={zone.id} value={zone.id}>
                  {zone.name}
                </option>
              ))}
            </select>
          </Field>
          <Field label="People counted">
            <input inputMode="numeric" value={count} onChange={(e) => setCount(e.target.value)} />
          </Field>
          <button className="button button--primary" type="submit" disabled={state.saving}>
            Report
          </button>
        </form>
      )}
      {state.lastReport && (
        <p className="field__hint" role="status">
          {state.lastReport}
        </p>
      )}
      <div className="section__actions">
        <button className="button button--ghost" type="button" onClick={() => void vm.load()} disabled={state.loading}>
          Refresh alerts
        </button>
      </div>
      {state.alerts.length === 0 ? (
        <EmptyState>{state.loading ? 'Loading alerts…' : 'No active alerts.'}</EmptyState>
      ) : (
        <ul className="list" aria-label="Active alerts">
          {state.alerts.map((alert) => (
            <li key={alert.id} className="list__item">
              <span className="list__main">
                <strong>{alert.zoneName}</strong>
                <span>
                  {alert.occupancy.toLocaleString()} of {alert.capacity.toLocaleString()} people ·{' '}
                  {alert.status === 'ACKNOWLEDGED' ? `Acknowledged by ${alert.acknowledgedBy}` : 'Open'} ·{' '}
                  {AlertsViewModel.notificationLabel(alert)}
                </span>
              </span>
              <span className={`pill${alert.severity === 'CRITICAL' ? ' pill--warn' : ''}`}>{alert.severity}</span>
              {alert.status === 'OPEN' && (
                <button className="button button--ghost" type="button" disabled={state.saving} onClick={() => void vm.acknowledge(alert.id)}>
                  Acknowledge
                </button>
              )}
              <button className="button button--ghost" type="button" disabled={state.saving} onClick={() => void vm.resolve(alert.id)}>
                Resolve
              </button>
            </li>
          ))}
        </ul>
      )}
    </section>
  );
}
