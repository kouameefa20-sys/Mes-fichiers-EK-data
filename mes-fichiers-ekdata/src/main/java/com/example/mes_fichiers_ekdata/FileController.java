package com.example.mes_fichiers_ekdata;

import org.springframework.core.io.Resource;
import org.springframework.core.io.UrlResource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api")
@CrossOrigin(origins = "*")
public class FileController {

    private final Path rootLocation = Paths.get("uploads");

    public FileController() {
        try {
            Files.createDirectories(rootLocation);
        } catch (IOException e) {
            throw new RuntimeException("Impossible de créer le dossier de stockage !");
        }
    }

    // 1. Uploader texte, fichier quelconque et jusqu'à 5 images en même temps
    @PostMapping("/upload")
    public ResponseEntity<String> uploadMulti(
            @RequestParam(value = "text", required = false) String text,
            @RequestParam(value = "file", required = false) MultipartFile file,
            @RequestParam(value = "images", required = false) MultipartFile[] images) {
        try {
            boolean auMoinsUnElement = false;

            // Vérification de la limite de 5 images
            if (images != null && images.length > 5) {
                return ResponseEntity.badRequest().body("Erreur : Maximum 5 images autorisées en même temps.");
            }

            // A. Sauvegarde du texte dans un fichier .txt
            if (text != null && !text.trim().isEmpty()) {
                String timestamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss"));
                String textFileName = "Note_" + timestamp + ".txt";
                Files.writeString(this.rootLocation.resolve(textFileName), text, StandardCharsets.UTF_8);
                auMoinsUnElement = true;
            }

            // B. Sauvegarde du fichier (tout format)
            if (file != null && !file.isEmpty()) {
                String originalName = Paths.get(file.getOriginalFilename()).getFileName().toString();
                Files.copy(file.getInputStream(), this.rootLocation.resolve(originalName), StandardCopyOption.REPLACE_EXISTING);
                auMoinsUnElement = true;
            }

            // C. Sauvegarde des images (jusqu'à 5)
            if (images != null) {
                for (MultipartFile img : images) {
                    if (img != null && !img.isEmpty()) {
                        String imgName = Paths.get(img.getOriginalFilename()).getFileName().toString();
                        Files.copy(img.getInputStream(), this.rootLocation.resolve(imgName), StandardCopyOption.REPLACE_EXISTING);
                        auMoinsUnElement = true;
                    }
                }
            }

            if (!auMoinsUnElement) {
                return ResponseEntity.badRequest().body("Aucun texte, fichier ou image sélectionné.");
            }

            return ResponseEntity.ok("Transfert réussi vers EK data !");
        } catch (Exception e) {
            return ResponseEntity.status(500).body("Erreur lors de l'upload : " + e.getMessage());
        }
    }

    // 2. Lister tous les fichiers disponibles sur le serveur
    @GetMapping("/files")
    public ResponseEntity<List<String>> getListOfFiles() {
        try {
            List<String> filenames = Files.walk(this.rootLocation, 1)
                    .filter(path -> !path.equals(this.rootLocation))
                    .map(this.rootLocation::relativize)
                    .map(Path::toString)
                    .collect(Collectors.toList());
            return ResponseEntity.ok(filenames);
        } catch (IOException e) {
            return ResponseEntity.status(500).body(null);
        }
    }

    // 3. Télécharger un fichier (Serveur -> Autre appareil)
    @GetMapping("/files/{filename:.+}")
    @ResponseBody
    public ResponseEntity<Resource> getFile(@PathVariable String filename) {
        try {
            Path file = rootLocation.resolve(filename);
            Resource resource = new UrlResource(file.toUri());
            if (resource.exists() || resource.isReadable()) {
                return ResponseEntity.ok()
                        .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + resource.getFilename() + "\"")
                        .body(resource);
            } else {
                throw new RuntimeException("Fichier introuvable !");
            }
        } catch (Exception e) {
            return ResponseEntity.status(404).body(null);
        }
    }

    // 4. Lire le contenu texte d'un fichier .txt pour l'afficher dans la galerie
    @GetMapping("/files/{filename:.+}/content")
    public ResponseEntity<String> getTextContent(@PathVariable String filename) {
        try {
            Path baseDir = this.rootLocation.toAbsolutePath().normalize();
            Path file = baseDir.resolve(filename).normalize();

            if (!file.startsWith(baseDir) || !Files.exists(file) || !Files.isReadable(file)) {
                return ResponseEntity.status(404).body("Fichier introuvable.");
            }

            if (!filename.toLowerCase().endsWith(".txt")) {
                return ResponseEntity.badRequest().body("Ce fichier n'est pas un fichier texte.");
            }

            String content = Files.readString(file, StandardCharsets.UTF_8);
            return ResponseEntity.ok(content);
        } catch (IOException e) {
            return ResponseEntity.status(500).body("Erreur de lecture : " + e.getMessage());
        }
    }
}