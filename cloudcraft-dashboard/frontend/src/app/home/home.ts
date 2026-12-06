import { Component, signal, computed } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { InfrastructureRequestService, RequestFilters } from '../services/infrastructure-request';
import { AuthService } from '../services/auth';

interface CostBreakdownItem {
  resource: string;
  type: string;
  monthlyCost: number;
  note?: string;
}

const STEP_ORDER = ['architecture', 'generation', 'security', 'cost', 'validation'];

const STEP_LABELS: Record<string, string> = {
  architecture: "Analyse de l'architecture",
  generation: 'Génération du code Terraform',
  security: 'Audit de sécurité',
  cost: 'Estimation du coût',
  validation: 'Validation (tflint / checkov)',
};

interface CostEstimate {
  currency: string;
  monthlyEstimateLow: number;
  monthlyEstimateHigh: number;
  breakdown: CostBreakdownItem[];
  assumptions?: string;
}

interface ResourceItem {
  type: string;
  name: string;
  count: number;
}

interface LayoutNode {
  x: number;
  y: number;
  w: number;
  h: number;
  label: string;
  count: number;
  type: string;
  color: string;
  bg: string;
}

interface LayoutEdge {
  x1: number;
  y1: number;
  x2: number;
  y2: number;
}

// Alias pour les anciennes générations dont le resourcesJson utilisait encore l'ancienne
// taxonomie ("server" au lieu de "compute") — évite de casser l'affichage des demandes existantes.
const TYPE_ALIASES: Record<string, string> = { server: 'compute' };

function normalizeResourceType(type: string): string {
  return TYPE_ALIASES[type] ?? type;
}

const TYPE_ORDER = [
  'network',
  'security',
  'cdn',
  'api',
  'loadbalancer',
  'compute',
  'serverless',
  'database',
  'storage',
  'monitoring',
  'other',
];

const TYPE_LABELS: Record<string, string> = {
  network: 'Réseau',
  security: 'Sécurité',
  cdn: 'CDN',
  api: 'API',
  loadbalancer: 'Load balancer',
  compute: 'Serveur',
  serverless: 'Serverless',
  database: 'Base de données',
  storage: 'Stockage',
  monitoring: 'Supervision',
  other: 'Autre ressource',
};

const TYPE_COLORS: Record<string, { color: string; bg: string }> = {
  network: { color: '#5F5E5A', bg: '#F1EFE8' },
  security: { color: '#B23B3B', bg: '#FBEAEA' },
  cdn: { color: '#1B7A72', bg: '#E4F5F3' },
  api: { color: '#4A3F9E', bg: '#ECEAFB' },
  loadbalancer: { color: '#534AB7', bg: '#EEEDFE' },
  compute: { color: '#185FA5', bg: '#E6F1FB' },
  serverless: { color: '#0E7C9B', bg: '#E3F4F8' },
  database: { color: '#0F6E56', bg: '#E1F5EE' },
  storage: { color: '#A66A00', bg: '#FBEFDD' },
  monitoring: { color: '#47576B', bg: '#EAEFF3' },
  other: { color: '#993C1D', bg: '#FAECE7' },
};

const APP_TYPES = ['Site web', 'API / Backend', 'Application mobile', 'E-commerce', 'Autre'];
const TRAFFIC_LEVELS = ['Faible (< 1 000 utilisateurs)', 'Moyen', 'Élevé / je veux du scalable'];
const CONSTRAINTS = ['Haute disponibilité', 'Budget limité', 'Conformité RGPD'];

const AWS_SERVICES = [
  'VPC',
  'Public Subnet',
  'Private Subnet',
  'Internet Gateway',
  'NAT Gateway',
  'Security Groups',
  'IAM Roles',
  'EC2',
  'ECS Fargate',
  'Application Load Balancer',
  'S3',
  'RDS PostgreSQL',
  'Secrets Manager',
  'CloudWatch',
];

@Component({
  selector: 'app-home',
  standalone: true,
  imports: [FormsModule, RouterLink],
  templateUrl: './home.html',
  styleUrl: './home.css',
})
export class Home {
  // --- Champ libre (toujours optionnel, s'ajoute aux filtres) ---
  description = signal('');

  // --- État du wizard guidé ---
  appTypes = APP_TYPES;
  trafficLevels = TRAFFIC_LEVELS;
  constraintOptions = CONSTRAINTS;
  awsServiceOptions = AWS_SERVICES;

  appType = signal<string | null>(null);
  hasDatabase = signal<'oui' | 'non' | 'je ne sais pas' | null>(null);
  trafficLevel = signal<string | null>(null);
  constraints = signal<string[]>([]);
  awsServices = signal<string[]>([]);
  showAdvanced = signal(false);

  message = signal('');
  terraformCode = signal('');
  resourcesJson = signal('');
  costEstimateJson = signal('');
  loading = signal(false);

  stepOrder = STEP_ORDER;
  stepLabels = STEP_LABELS;
  steps = signal<Record<string, string>>({});
  private eventSource: EventSource | null = null;

  // Mode "Explique-moi" : chat sur l'architecture de la dernière génération réussie.
  currentRequestId = signal<number | null>(null);
  chatMessages = signal<{ role: 'user' | 'assistant'; content: string }[]>([]);
  chatInput = signal('');
  chatLoading = signal(false);

  constructor(
    private requestService: InfrastructureRequestService,
    private authService: AuthService
  ) {}

  // --- Sélection des filtres (chips) ---

  selectAppType(type: string) {
    this.appType.set(this.appType() === type ? null : type);
  }

  selectHasDatabase(value: 'oui' | 'non' | 'je ne sais pas') {
    this.hasDatabase.set(this.hasDatabase() === value ? null : value);
  }

  selectTrafficLevel(level: string) {
    this.trafficLevel.set(this.trafficLevel() === level ? null : level);
  }

  toggleConstraint(constraint: string) {
    const current = this.constraints();
    this.constraints.set(
      current.includes(constraint) ? current.filter((c) => c !== constraint) : [...current, constraint]
    );
  }

  toggleAwsService(service: string) {
    const current = this.awsServices();
    this.awsServices.set(
      current.includes(service) ? current.filter((s) => s !== service) : [...current, service]
    );
  }

  toggleAdvanced() {
    this.showAdvanced.set(!this.showAdvanced());
  }

  hasAnyFilter = computed(
    () =>
      this.appType() !== null ||
      this.hasDatabase() !== null ||
      this.trafficLevel() !== null ||
      this.constraints().length > 0 ||
      this.awsServices().length > 0
  );

  canSubmit = computed(() => this.hasAnyFilter() || this.description().trim().length > 0);

  filters = computed<RequestFilters>(() => {
    const filters: RequestFilters = {};
    if (this.appType()) filters.appType = this.appType()!;
    if (this.hasDatabase()) filters.hasDatabase = this.hasDatabase()!;
    if (this.trafficLevel()) filters.trafficLevel = this.trafficLevel()!;
    if (this.constraints().length > 0) filters.constraints = this.constraints();
    if (this.awsServices().length > 0) filters.awsServices = this.awsServices();
    return filters;
  });

  // Aperçu en direct de ce qui sera envoyé à l'IA — purement informatif,
  // le backend recalcule la version faisant foi côté serveur.
  previewText = computed(() => {
    const parts: string[] = [];
    if (this.appType()) parts.push(`Type d'application : ${this.appType()}`);
    if (this.hasDatabase() === 'oui') parts.push('nécessite une base de données');
    if (this.hasDatabase() === 'non') parts.push('ne nécessite pas de base de données');
    if (this.trafficLevel()) parts.push(`trafic attendu : ${this.trafficLevel()}`);
    if (this.constraints().length > 0) {
      parts.push(`contraintes particulières : ${this.constraints().join(', ')}`);
    }
    if (this.awsServices().length > 0) {
      parts.push(`préférence pour les services AWS suivants si pertinent : ${this.awsServices().join(', ')}`);
    }

    let text = parts.join(', ');
    const free = this.description().trim();
    if (free) {
      text = text ? `${text}. ${free}` : free;
    }
    return text;
  });

  resetFilters() {
    this.appType.set(null);
    this.hasDatabase.set(null);
    this.trafficLevel.set(null);
    this.constraints.set([]);
    this.awsServices.set([]);
    this.description.set('');
  }

  // --- Diagramme d'architecture (inchangé) ---

  resourceList = computed<ResourceItem[]>(() => {
    try {
      const parsed = JSON.parse(this.resourcesJson());
      if (!Array.isArray(parsed)) return [];
      return parsed.map((item: ResourceItem) => ({
        ...item,
        type: normalizeResourceType(item.type),
      }));
    } catch {
      return [];
    }
  });

  // --- Estimation de coût ---

  costEstimate = computed<CostEstimate | null>(() => {
    const raw = this.costEstimateJson();
    if (!raw) return null;
    try {
      const parsed = JSON.parse(raw);
      if (typeof parsed !== 'object' || parsed === null) return null;
      return {
        currency: parsed.currency ?? 'USD',
        monthlyEstimateLow: Number(parsed.monthlyEstimateLow) || 0,
        monthlyEstimateHigh: Number(parsed.monthlyEstimateHigh) || 0,
        breakdown: Array.isArray(parsed.breakdown) ? parsed.breakdown : [],
        assumptions: parsed.assumptions ?? '',
      };
    } catch {
      return null;
    }
  });

  currencySymbol(currency: string): string {
    return currency === 'USD' ? '$' : currency === 'EUR' ? '€' : currency + ' ';
  }

  layout = computed(() => {
    const items = this.resourceList();
    const nodes: LayoutNode[] = [];
    const edges: LayoutEdge[] = [];
    const viewWidth = 700;
    const maxRowWidth = 660;
    const gap = 20;
    const lineGap = 14;
    const boxHeight = 70;
    const categoryGap = 40;

    let y = 30;
    let prevCenterX: number | null = null;
    let prevBottomY: number | null = null;

    for (const type of TYPE_ORDER) {
      const rowItems = items.filter((i) => i.type === type);
      if (rowItems.length === 0) continue;

      const boxes = rowItems.map((item) => ({
        item,
        w: Math.max(160, item.name.length * 8 + 70),
      }));

      const lines: { boxes: typeof boxes; width: number }[] = [];
      let currentLine: typeof boxes = [];
      let currentWidth = 0;

      for (const b of boxes) {
        const projected = currentLine.length === 0 ? b.w : currentWidth + gap + b.w;
        if (currentLine.length > 0 && projected > maxRowWidth) {
          lines.push({ boxes: currentLine, width: currentWidth });
          currentLine = [b];
          currentWidth = b.w;
        } else {
          currentLine.push(b);
          currentWidth = projected;
        }
      }
      if (currentLine.length > 0) {
        lines.push({ boxes: currentLine, width: currentWidth });
      }

      const categoryStartY = y;
      const rowCenterX = viewWidth / 2;

      if (prevCenterX !== null && prevBottomY !== null) {
        edges.push({ x1: prevCenterX, y1: prevBottomY, x2: rowCenterX, y2: categoryStartY });
      }

      lines.forEach((line, idx) => {
        let x = (viewWidth - line.width) / 2;
        for (const b of line.boxes) {
          const colors = TYPE_COLORS[type];
          nodes.push({
            x,
            y,
            w: b.w,
            h: boxHeight,
            label: b.item.name,
            count: b.item.count,
            type,
            color: colors.color,
            bg: colors.bg,
          });
          x += b.w + gap;
        }
        y += boxHeight;
        if (idx < lines.length - 1) {
          y += lineGap;
        }
      });

      prevBottomY = y;
      prevCenterX = rowCenterX;
      y += categoryGap;
    }

    return { nodes, edges, viewHeight: y };
  });

  typeLabel(type: string): string {
    return TYPE_LABELS[type] ?? type;
  }

  submitRequest() {
    const userId = this.authService.getUserId();
    const token = this.authService.getToken();
    if (!userId || !token) {
      this.message.set('Vous devez être connecté pour créer une demande');
      return;
    }

    if (!this.canSubmit()) {
      this.message.set('Choisis au moins une option ci-dessus, ou décris ton besoin en quelques mots.');
      return;
    }

    this.loading.set(true);
    this.message.set('');
    this.terraformCode.set('');
    this.resourcesJson.set('');
    this.costEstimateJson.set('');
    this.resetSteps();

    this.requestService.createRequest(this.description(), userId, this.filters()).subscribe({
      next: (ack) => this.streamGeneration(ack.id, token),
      error: () => {
        this.loading.set(false);
        this.message.set('Erreur lors de la création de la demande');
      },
    });
  }

  private resetSteps() {
    const initial: Record<string, string> = {};
    for (const step of STEP_ORDER) {
      initial[step] = 'idle';
    }
    this.steps.set(initial);
  }

  private streamGeneration(requestId: number, token: string) {
    this.eventSource?.close();
    const es = this.requestService.createEventSource(requestId, token);
    this.eventSource = es;

    es.addEventListener('step', (event: MessageEvent) => {
      const data = JSON.parse(event.data);
      this.steps.update((current) => ({ ...current, [data.step]: data.status }));
    });

    es.addEventListener('done', (event: MessageEvent) => {
      const res = JSON.parse(event.data);
      this.loading.set(false);
      es.close();
      this.eventSource = null;

      if (res.status === 'GENERATED' && res.terraformCode) {
        this.message.set(`Demande créée avec succès (id: ${res.id})`);
        this.terraformCode.set(res.terraformCode);
        this.resourcesJson.set(res.resourcesJson);
        this.currentRequestId.set(res.id);
        this.chatMessages.set([]);
        if (res.costEstimateJson) {
          this.costEstimateJson.set(res.costEstimateJson);
        }
      } else if (res.status === 'UNCLEAR') {
        this.message.set("Ta description ne semble pas décrire un besoin d'infrastructure. Peux-tu préciser ?");
      } else if (res.status === 'QUOTA_EXCEEDED') {
        this.message.set(res.errorMessage || 'Quota IA journalier atteint. Réessaie demain.');
      } else {
        this.message.set(res.errorMessage || 'La génération a échoué, réessaie.');
      }
    });

    es.onerror = () => {
      this.loading.set(false);
      es.close();
      this.eventSource = null;
      // Ne pas écraser un message plus précis si "done" est déjà arrivé juste avant
      // la fermeture normale du flux (le navigateur déclenche parfois onerror même
      // après un complete() propre côté serveur).
      if (!this.terraformCode() && !this.message()) {
        this.message.set('Connexion perdue pendant la génération, réessaie.');
      }
    };
  }

  stepStatus(step: string): string {
    return this.steps()[step] ?? 'idle';
  }

  askQuestion() {
    const question = this.chatInput().trim();
    const requestId = this.currentRequestId();
    if (!question || !requestId || this.chatLoading()) return;

    this.chatMessages.update((msgs) => [...msgs, { role: 'user', content: question }]);
    this.chatInput.set('');
    this.chatLoading.set(true);

    this.requestService.explainRequest(requestId, question).subscribe({
      next: (res) => {
        this.chatLoading.set(false);
        this.chatMessages.update((msgs) => [...msgs, { role: 'assistant', content: res.answer }]);
      },
      error: () => {
        this.chatLoading.set(false);
        this.chatMessages.update((msgs) => [
          ...msgs,
          { role: 'assistant', content: "Désolé, je n'ai pas pu répondre. Réessaie." },
        ]);
      },
    });
  }

  logout() {
    this.eventSource?.close();
    this.authService.logout();
  }
}