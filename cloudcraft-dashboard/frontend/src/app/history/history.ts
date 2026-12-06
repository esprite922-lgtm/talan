import { Component, OnInit, signal, computed } from '@angular/core';
import { RouterLink } from '@angular/router';
import { InfrastructureRequestService, RequestSummary } from '../services/infrastructure-request';

interface CostEstimate {
  currency: string;
  monthlyEstimateLow: number;
  monthlyEstimateHigh: number;
}

const STATUS_LABELS: Record<string, string> = {
  GENERATED: 'Générée',
  GENERATING: 'En cours',
  FAILED: 'Échouée',
  UNCLEAR: 'Description à préciser',
  QUOTA_EXCEEDED: 'Quota IA atteint',
};

const STATUS_CLASSES: Record<string, string> = {
  GENERATED: 'status-ok',
  GENERATING: 'status-pending',
  FAILED: 'status-error',
  UNCLEAR: 'status-warn',
  QUOTA_EXCEEDED: 'status-warn',
};

@Component({
  selector: 'app-history',
  standalone: true,
  imports: [RouterLink],
  templateUrl: './history.html',
  styleUrl: './history.css',
})
export class History implements OnInit {
  requests = signal<RequestSummary[]>([]);
  loading = signal(true);
  errorMessage = signal('');
  expandedId = signal<number | null>(null);

  constructor(private requestService: InfrastructureRequestService) {}

  ngOnInit() {
    this.requestService.getMyRequests().subscribe({
      next: (res) => {
        this.requests.set(res);
        this.loading.set(false);
      },
      error: () => {
        this.errorMessage.set("Impossible de charger l'historique.");
        this.loading.set(false);
      },
    });
  }

  toggleExpand(id: number) {
    this.expandedId.set(this.expandedId() === id ? null : id);
  }

  statusLabel(status: string): string {
    return STATUS_LABELS[status] ?? status;
  }

  statusClass(status: string): string {
    return STATUS_CLASSES[status] ?? 'status-pending';
  }

  formatDate(iso: string): string {
    try {
      return new Date(iso).toLocaleString('fr-FR', {
        day: '2-digit',
        month: 'short',
        year: 'numeric',
        hour: '2-digit',
        minute: '2-digit',
      });
    } catch {
      return iso;
    }
  }

  costLabel(item: RequestSummary): string | null {
    if (!item.costEstimateJson) return null;
    try {
      const cost: CostEstimate = JSON.parse(item.costEstimateJson);
      const symbol = cost.currency === 'USD' ? '$' : cost.currency;
      return `${symbol}${Math.round(cost.monthlyEstimateLow)}–${Math.round(cost.monthlyEstimateHigh)}/mois`;
    } catch {
      return null;
    }
  }

  resourceCount(item: RequestSummary): number {
    if (!item.resourcesJson) return 0;
    try {
      const parsed = JSON.parse(item.resourcesJson);
      return Array.isArray(parsed) ? parsed.reduce((sum: number, r: any) => sum + (r.count || 1), 0) : 0;
    } catch {
      return 0;
    }
  }

  checkLabel(passed: boolean | null | undefined): string {
    if (passed === null || passed === undefined) return '–';
    return passed ? '✓' : '✗';
  }

  checkClass(passed: boolean | null | undefined): string {
    if (passed === null || passed === undefined) return 'check-neutral';
    return passed ? 'check-pass' : 'check-fail';
  }
}
