package org.example.projet.Services;

import java.util.List;

import org.springframework.web.multipart.MultipartFile;

/**
 * Service de vision par ordinateur : valide les photos de profil
 * et analyse les images de portfolio via le service Python (YOLO).
 */
public interface IVisionService {

    /** Résultat d'une validation : accepté ou non, avec le message à afficher. */
    record AvatarResult(boolean valid, String reason) {}

    /** Vérifie qu'une photo de profil contient une personne bien visible. */
    AvatarResult validateAvatar(MultipartFile file);

    /** Propose des catégories de compétences à partir d'une image de portfolio. */
    List<String> suggestTags(MultipartFile file);
}