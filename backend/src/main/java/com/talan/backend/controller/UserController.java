package com.talan.backend.controller;

import com.talan.backend.model.User;
import com.talan.backend.repository.UserRepository;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * Lecture seule côté utilisateurs. La CRÉATION de comptes passe exclusivement par
 * AuthController.register(), qui hache le mot de passe et vérifie les doublons
 * (username/email). Un ancien endpoint POST ici sauvegardait les utilisateurs avec
 * un mot de passe en clair, sans aucune vérification — d'où des comptes créés mais
 * impossibles à reconnecter ensuite (BCrypt ne peut pas comparer un mot de passe en
 * clair à lui-même). Supprimé volontairement : ne pas le réintroduire sans y ajouter
 * le hachage du mot de passe et le contrôle d'unicité.
 */
@RestController
@RequestMapping("/api/users")
@CrossOrigin(origins = "http://localhost:4200")
public class UserController {

    private final UserRepository userRepository;

    public UserController(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    @GetMapping
    public List<User> getAllUsers() {
        return userRepository.findAll();
    }
}