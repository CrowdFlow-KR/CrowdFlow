import type { AlertRepository } from '../model/repositories';
import type { Alert } from '../model/types';
import { ViewModel, messageOf } from './ViewModel';

export interface AlertsState {
  alerts: Alert[];
  /** Result of the last head count, shown next to the form. */
  lastReport: string | null;
  loading: boolean;
  saving: boolean;
  error: string | null;
}

/** Live alerts of one venue: report a head count per zone, then acknowledge and resolve (RF-12, RF-13). */
export class AlertsViewModel extends ViewModel<AlertsState> {
  constructor(
    private readonly alerts: AlertRepository,
    private readonly venueId: string,
  ) {
    super({ alerts: [], lastReport: null, loading: false, saving: false, error: null });
  }

  async load(): Promise<void> {
    this.setState({ loading: true, error: null });
    try {
      this.setState({ alerts: await this.alerts.active(this.venueId), loading: false });
    } catch (error) {
      this.setState({ loading: false, error: messageOf(error) });
    }
  }

  reportOccupancy(zoneId: string, occupancy: number): Promise<boolean> {
    let problem: string | null = null;
    if (!zoneId) problem = 'Choose the zone you counted.';
    else if (!Number.isInteger(occupancy) || occupancy < 0) problem = 'The head count is a whole number from 0.';
    return this.run(problem, async () => {
      const alert = await this.alerts.reportOccupancy({ venueId: this.venueId, zoneId, occupancy });
      if (!alert) {
        this.setState({ lastReport: 'Under the alert threshold: no alert.' });
        return;
      }
      this.upsert(alert);
      this.setState({ lastReport: `${alert.severity} alert in ${alert.zoneName}.` });
    });
  }

  acknowledge(id: string): Promise<boolean> {
    return this.run(null, async () => this.upsert(await this.alerts.acknowledge(id)));
  }

  resolve(id: string): Promise<boolean> {
    return this.run(null, async () => {
      await this.alerts.resolve(id);
      this.setState({ alerts: this.getState().alerts.filter((alert) => alert.id !== id) });
    });
  }

  /** What the notification saga answered for an alert. */
  static notificationLabel(alert: Alert): string {
    switch (alert.notificationStatus) {
      case 'SENT':
        return 'Notified';
      case 'FAILED':
        return 'Notification failed';
      default:
        return 'Notifying…';
    }
  }

  private upsert(alert: Alert): void {
    const others = this.getState().alerts.filter((a) => a.id !== alert.id);
    this.setState({ alerts: [alert, ...others] });
  }

  private async run(problem: string | null, change: () => Promise<void>): Promise<boolean> {
    if (problem) {
      this.setState({ error: problem });
      return false;
    }
    this.setState({ saving: true, error: null });
    try {
      await change();
      this.setState({ saving: false });
      return true;
    } catch (error) {
      this.setState({ saving: false, error: messageOf(error) });
      return false;
    }
  }
}
