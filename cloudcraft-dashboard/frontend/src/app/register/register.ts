import { Component, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { Router, RouterLink } from '@angular/router';
import { AuthService } from '../services/auth';

@Component({
  selector: 'app-register',
  standalone: true,
  imports: [FormsModule, RouterLink],
    templateUrl: './register.html',
  styleUrl: './register.css',

})
export class Register {
  username = signal('');
  email = signal('');
  password = signal('');
  error = signal('');
  loading = signal(false);

  constructor(private authService: AuthService, private router: Router) {}

  submit() {
    this.error.set('');
    this.loading.set(true);

    this.authService.register(this.username(), this.email(), this.password()).subscribe({
      next: () => {
        this.loading.set(false);
        // Ne PAS connecter automatiquement : l'utilisateur doit s'authentifier
        // explicitement avec les identifiants qu'il vient de créer.
        this.router.navigate(['/login'], { queryParams: { registered: true } });
      },
      error: (err) => {
        this.loading.set(false);
        this.error.set(err.error?.message || 'Erreur lors de la création du compte');
      }
    });
  }
}