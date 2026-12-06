import { Component, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { Router, RouterLink, ActivatedRoute } from '@angular/router';
import { AuthService } from '../services/auth';

@Component({
  selector: 'app-login',
  standalone: true,
  imports: [FormsModule, RouterLink],
    templateUrl: './login.html',
  styleUrl: './login.css',

})
export class Login {
  username = signal('');
  password = signal('');
  error = signal('');
  loading = signal(false);
  justRegistered = signal(false);

  constructor(
    private authService: AuthService,
    private router: Router,
    private route: ActivatedRoute
  ) {
    this.justRegistered.set(this.route.snapshot.queryParamMap.get('registered') === 'true');
  }

  submit() {
    this.error.set('');
    this.loading.set(true);

    this.authService.login(this.username(), this.password()).subscribe({
      next: (res) => {
        this.loading.set(false);
        this.authService.saveSession(res);
        this.router.navigate(['/']);
      },
      error: () => {
        this.loading.set(false);
        this.error.set('Identifiants incorrects');
      }
    });
  }
}