import { Injectable, signal } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { Router } from '@angular/router';

export interface AuthResponse {
  token: string;
  userId: number;
  username: string;
  role: string;
}

@Injectable({
  providedIn: 'root'
})
export class AuthService {
  private apiUrl = 'http://localhost:8081/api/auth';

  // Signal exposé pour savoir si l'utilisateur est connecté (utile dans les templates)
  currentUser = signal<AuthResponse | null>(this.loadFromStorage());

  constructor(private http: HttpClient, private router: Router) {}

  private loadFromStorage(): AuthResponse | null {
    const raw = localStorage.getItem('auth');
    if (!raw) return null;

    const parsed: AuthResponse = JSON.parse(raw);

    // Une session dont le token JWT est expiré ne doit jamais être considérée comme
    // valide, même si elle est encore présente dans le localStorage (ex: le navigateur
    // n'a pas été fermé depuis plus de 10h). Sans cette vérification, authGuard laisse
    // passer vers Home avec un token mort, qui échouera au premier appel API.
    if (this.isTokenExpired(parsed.token)) {
      localStorage.removeItem('auth');
      return null;
    }

    return parsed;
  }

  /** Décode le payload du JWT (sans vérifier la signature, ce n'est pas son rôle ici)
   *  et compare son "exp" (en secondes) à l'heure actuelle. */
  private isTokenExpired(token: string): boolean {
    try {
      const payload = JSON.parse(atob(token.split('.')[1]));
      if (!payload.exp) return false;
      return Date.now() >= payload.exp * 1000;
    } catch {
      // Token illisible/malformé : on le traite comme invalide plutôt que de planter.
      return true;
    }
  }

  register(username: string, email: string, password: string) {
    return this.http.post<AuthResponse>(`${this.apiUrl}/register`, { username, email, password });
  }

  login(username: string, password: string) {
    return this.http.post<AuthResponse>(`${this.apiUrl}/login`, { username, password });
  }

  saveSession(response: AuthResponse) {
    localStorage.setItem('auth', JSON.stringify(response));
    this.currentUser.set(response);
  }

  logout() {
    localStorage.removeItem('auth');
    this.currentUser.set(null);
    this.router.navigate(['/login']);
  }

  getToken(): string | null {
    return this.currentUser()?.token ?? null;
  }

  getUserId(): number | null {
    return this.currentUser()?.userId ?? null;
  }

  isLoggedIn(): boolean {
    const user = this.currentUser();
    if (!user) return false;

    if (this.isTokenExpired(user.token)) {
      // Session expirée pendant que l'onglet était ouvert (au-delà des 10h de validité) :
      // on la nettoie immédiatement plutôt que de laisser passer un token mort.
      localStorage.removeItem('auth');
      this.currentUser.set(null);
      return false;
    }

    return true;
  }
}