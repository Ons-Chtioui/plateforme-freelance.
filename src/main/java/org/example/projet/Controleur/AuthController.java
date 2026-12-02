package org.example.projet.Controleur;

import jakarta.servlet.http.HttpSession;
import lombok.AllArgsConstructor;
import org.example.projet.Entites.Profil;
import org.example.projet.Entites.RoleType;
import org.example.projet.Entites.Utilisateur;
import org.example.projet.Services.IProfilService;
import org.example.projet.Services.IUserService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.Optional;

@AllArgsConstructor
@Controller
public class AuthController {


    private IUserService userService;


    private IProfilService profilService;


    // MODIFIÉ (1/5) : redirection selon le rôle regroupée dans une seule méthode,
    // utilisée par la connexion et par la page d'accueil.
    private String redirectionSelonRole(Utilisateur user) {
        return switch (user.getRole()) {
            case ADMIN -> "redirect:/admin/dashboard";
            case ENTREPRENEUR -> "redirect:/entrepreneur/dashboard";
            case FREELANCE -> "redirect:/freelance/dashboard";
        };
    }


    @GetMapping("/login")
    public String loginPage() {
        return "auth/login";
    }


    @PostMapping("/login")
    public String login(@RequestParam String email,
                        @RequestParam String password,
                        HttpSession session,
                        RedirectAttributes redirectAttributes) {

        Optional<Utilisateur> utilisateur = userService.authentifier(email, password);

        if (utilisateur.isPresent()) {
            Utilisateur user = utilisateur.get();
            session.setAttribute("utilisateurConnecte", user);

            // MODIFIÉ (2/5) : redirection selon le rôle
            return redirectionSelonRole(user);
        }

        redirectAttributes.addFlashAttribute("error", "Email ou mot de passe incorrect");
        return "redirect:/login";
    }


    @GetMapping("/register")
    public String registerPage() {
        return "auth/register";
    }


    @PostMapping("/register")
    public String register(@RequestParam String email,
                           @RequestParam String password,
                           @RequestParam String confirmPassword,
                           @RequestParam RoleType role,
                           @RequestParam String nom,
                           @RequestParam String prenom,
                           @RequestParam(required = false) String telephone,
                           @RequestParam(required = false) String biographie,
                           RedirectAttributes redirectAttributes) {

        // MODIFIÉ (3/5) : seuls FREELANCE et ENTREPRENEUR peuvent s'inscrire.
        // Sans ce contrôle, une requête modifiée pouvait créer un compte ADMIN.
        if (role != RoleType.FREELANCE && role != RoleType.ENTREPRENEUR) {
            redirectAttributes.addFlashAttribute("error", "Rôle invalide");
            return "redirect:/register";
        }

        // Validation
        if (!password.equals(confirmPassword)) {
            redirectAttributes.addFlashAttribute("error", "Les mots de passe ne correspondent pas");
            return "redirect:/register";
        }

        if (userService.emailExists(email)) {
            redirectAttributes.addFlashAttribute("error", "Cet email est déjà utilisé");
            return "redirect:/register";
        }

        try {
            // Créer l'utilisateur
            Utilisateur utilisateur = userService.creerUtilisateur(email, password, role);

            // Créer le profil (COMPOSITION - automatique)
            profilService.creerProfil(utilisateur, nom, prenom, telephone, biographie);

            redirectAttributes.addFlashAttribute("success", "Inscription réussie ! Vous pouvez maintenant vous connecter.");
            return "redirect:/login";

        } catch (Exception e) {
            redirectAttributes.addFlashAttribute("error", "Erreur lors de l'inscription : " + e.getMessage());
            return "redirect:/register";
        }
    }


    @GetMapping("/logout")
    public String logout(HttpSession session) {
        session.invalidate();
        // MODIFIÉ (4/5) : après la déconnexion, retour à la page d'accueil
        return "redirect:/";
    }


    // MODIFIÉ (5/5) : page d'accueil publique.
    // Un utilisateur déjà connecté est envoyé directement vers son tableau de bord.
    @GetMapping("/")
    public String home(HttpSession session) {
        Utilisateur utilisateur = (Utilisateur) session.getAttribute("utilisateurConnecte");
        if (utilisateur != null) {
            return redirectionSelonRole(utilisateur);
        }
        return "home";
    }
}