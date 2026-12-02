package org.example.projet.Services;

import java.io.IOException;
import java.util.List;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.multipart.MultipartFile;

@Service
public class VisionServiceImpl implements IVisionService {

    private static final Logger log = LoggerFactory.getLogger(VisionServiceImpl.class);

    private final RestTemplate restTemplate;
    private final String visionUrl;
    private final boolean enabled;

    public VisionServiceImpl(@Value("${vision.service.url:http://localhost:8001}") String visionUrl,
                             @Value("${vision.enabled:true}") boolean enabled,
                             @Value("${vision.connect-timeout-ms:2000}") int connectTimeoutMs,
                             @Value("${vision.read-timeout-ms:10000}") int readTimeoutMs) {
        // Délais d'attente : sans eux, un service Python bloqué bloquerait aussi l'upload
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(connectTimeoutMs);
        factory.setReadTimeout(readTimeoutMs);

        this.restTemplate = new RestTemplate(factory);
        this.visionUrl = visionUrl;
        this.enabled = enabled;
    }

    @Override
    public AvatarResult validateAvatar(MultipartFile file) {
        // 1) Contrôles rapides, sans appel réseau
        if (file == null || file.isEmpty()) {
            return new AvatarResult(false, "Aucun fichier sélectionné");
        }
        String type = file.getContentType();
        if (type == null || !type.startsWith("image/")) {
            return new AvatarResult(false, "Le fichier doit être une image (JPG, PNG...)");
        }
        if (!enabled) {
            return new AvatarResult(true, "Validation désactivée");
        }

        // 2) Appel du service Python
        try {
            Map<?, ?> body = restTemplate.postForObject(
                    visionUrl + "/validate-avatar", buildRequest(file), Map.class);

            if (body == null || body.get("valid") == null) {
                return new AvatarResult(true, "Validation indisponible");
            }
            boolean valid = Boolean.TRUE.equals(body.get("valid"));
            return new AvatarResult(valid, String.valueOf(body.get("reason")));

        } catch (HttpClientErrorException e) {
            // Python a répondu 400 ou 413 : l'image elle-même est le problème
            log.info("Image rejetée par le service Vision : {}", e.getStatusCode());
            return new AvatarResult(false, "Image invalide ou trop volumineuse");

        } catch (Exception e) {
            // Service Python arrêté, trop lent, etc. : on ne bloque pas l'utilisateur
            log.warn("Service Vision indisponible, photo acceptée sans validation : {}", e.getMessage());
            return new AvatarResult(true, "Validation indisponible");
        }
    }

    @Override
    public List<String> suggestTags(MultipartFile file) {
        if (!enabled || file == null || file.isEmpty()) {
            return List.of();
        }
        try {
            Map<?, ?> body = restTemplate.postForObject(
                    visionUrl + "/analyze-portfolio", buildRequest(file), Map.class);

            if (body != null && body.get("suggested_tags") instanceof List<?> tags) {
                return tags.stream().map(String::valueOf).toList();
            }
            return List.of();

        } catch (Exception e) {
            log.warn("Analyse de portfolio indisponible : {}", e.getMessage());
            return List.of();
        }
    }

    /** Construit la requête multipart/form-data attendue par FastAPI (champ « file »). */
    private HttpEntity<MultiValueMap<String, Object>> buildRequest(MultipartFile file) throws IOException {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.MULTIPART_FORM_DATA);

        MultiValueMap<String, Object> body = new LinkedMultiValueMap<>();
        body.add("file", new ByteArrayResource(file.getBytes()) {
            @Override
            public String getFilename() {
                // Obligatoire : sans nom de fichier, FastAPI ne reconnaît pas la partie comme un fichier
                return file.getOriginalFilename() != null ? file.getOriginalFilename() : "image";
            }
        });
        return new HttpEntity<>(body, headers);
    }
}