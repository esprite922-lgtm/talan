import { Component, OnInit, computed, signal } from '@angular/core';
import { DecimalPipe } from '@angular/common';
import { RouterLink } from '@angular/router';
import { InfrastructureRequestService, RequestSummary } from '../services/infrastructure-request';

@Component({
  selector: 'app-dashboard',
  standalone: true,
  imports: [RouterLink, DecimalPipe],
  templateUrl: './dashboard.html',
  styleUrl: './dashboard.css',
})
export class Dashboard implements OnInit {
  requests = signal<RequestSummary[]>([]);
  loading = signal(true);
  error = signal('');
  selected = signal<RequestSummary | null>(null);
  activeTab = signal<'overview' | 'code' | 'security' | 'cost'>('overview');

  generatedCount = computed(() => this.requests().filter(r => r.status === 'GENERATED').length);
  pendingCount = computed(() => this.requests().filter(r => ['PENDING', 'GENERATING'].includes(r.status)).length);
  secureCount = computed(() => this.requests().filter(r => r.securityPassed === true && r.checkovPassed !== false).length);
  totalResources = computed(() => this.requests().reduce((total, r) => total + this.resourceCount(r), 0));
  recent = computed(() => this.requests().slice(0, 5));

  constructor(private requestService: InfrastructureRequestService) {}

  ngOnInit() {
    this.requestService.getMyRequests().subscribe({
      next: requests => { this.requests.set(requests); this.loading.set(false); },
      error: () => { this.error.set('Impossible de charger votre espace de travail.'); this.loading.set(false); },
    });
  }

  openProject(request: RequestSummary) {
    this.selected.set(request);
    this.activeTab.set('overview');

  }


  closeProject() { this.selected.set(null); }
  setTab(tab: 'overview' | 'code' | 'security' | 'cost') { this.activeTab.set(tab); }

  statusLabel(status: string) {
    return ({ GENERATED: 'Prête', GENERATING: 'En cours', PENDING: 'En attente', FAILED: 'Échec', UNCLEAR: 'À préciser' } as Record<string, string>)[status] ?? status;
  }

  statusClass(status: string) { return ({ GENERATED: 'ready', GENERATING: 'working', PENDING: 'working', FAILED: 'failed', UNCLEAR: 'warning' } as Record<string, string>)[status] ?? 'working'; }

  formatDate(value: string) {
    try { return new Date(value).toLocaleDateString('fr-FR', { day: '2-digit', month: 'short', year: 'numeric' }); } catch { return value; }
  }

  resourceCount(item: RequestSummary) {
    try { const value = JSON.parse(item.resourcesJson || '[]'); return Array.isArray(value) ? value.reduce((sum: number, resource: any) => sum + (Number(resource.count) || 1), 0) : 0; } catch { return 0; }
  }

  cost(item: RequestSummary) {
    try { const value = JSON.parse(item.costEstimateJson || '{}'); return `${value.currency === 'EUR' ? '€' : '$'}${Math.round(Number(value.monthlyEstimateLow) || 0)}–${Math.round(Number(value.monthlyEstimateHigh) || 0)}`; } catch { return '—'; }
  }


  securityScore(item: RequestSummary) {
    const checks = [item.securityPassed, item.tflintPassed, item.checkovPassed].filter(value => value !== null && value !== undefined);
    return checks.length ? Math.round(checks.filter(Boolean).length / checks.length * 100) : 0;
  }
}
