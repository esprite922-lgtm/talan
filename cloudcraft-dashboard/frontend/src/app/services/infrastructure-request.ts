import { Injectable } from '@angular/core';
import { HttpClient } from '@angular/common/http';

export interface RequestFilters {
  appType?: string;
  hasDatabase?: 'oui' | 'non' | 'je ne sais pas';
  trafficLevel?: string;
  constraints?: string[];
  awsServices?: string[];
}

export interface InfrastructureRequestResponse {
  id: number;
  description: string;
  status: string;
  terraformCode: string | null;
  resourcesJson?: string;
  costEstimateJson?: string;
}

export interface RequestSummary {
  id: number;
  description: string;
  status: string;
  createdAt: string;
  generatedCodeId?: number;
  resourcesJson?: string;
  costEstimateJson?: string;
  terraformCode?: string;
  securityPassed?: boolean | null;
  tflintPassed?: boolean | null;
  checkovPassed?: boolean | null;
}

export interface CreateRequestAck {
  id: number;
  description: string;
}

@Injectable({
  providedIn: 'root'
})
export class InfrastructureRequestService {
  private apiUrl = 'http://localhost:8081/api/requests';

  constructor(private http: HttpClient) {}

  createRequest(description: string, userId: number, filters?: RequestFilters) {
    return this.http.post<CreateRequestAck>(this.apiUrl, {
      description,
      userId,
      filters,
    });
  }

  /**
   * Ouvre le flux SSE de génération pour une demande donnée. Le token est passé en
   * paramètre de requête (et non en header Authorization) car l'API EventSource du
   * navigateur ne permet pas d'attacher de headers personnalisés — le backend accepte
   * ce fallback uniquement pour cet endpoint (voir JwtFilter).
   */
  createEventSource(requestId: number, token: string): EventSource {
    return new EventSource(`${this.apiUrl}/${requestId}/stream?token=${encodeURIComponent(token)}`);
  }

  getMyRequests() {
    return this.http.get<RequestSummary[]>(`${this.apiUrl}/mine`);
  }

  /** Mode "Explique-moi" : pose une question sur l'architecture d'une demande précise. */
  explainRequest(requestId: number, question: string) {
    return this.http.post<{ answer: string }>(`${this.apiUrl}/${requestId}/explain`, { question });
  }
}