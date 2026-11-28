package com.ansimue.nht.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import javax.imageio.ImageIO;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.util.UUID;

@Service
public class FileStorageService {

    @Value("${file.upload-dir:uploads}")
    private String uploadDir;

    public String storeProfilePhoto(MultipartFile file) {
        try (var stream = ImageIO.createImageInputStream(file.getInputStream())) {
            if (stream != null) {
                var readers = ImageIO.getImageReaders(stream);
                if (readers.hasNext()) {
                    var reader = readers.next();
                    try {
                        return storeFile(file, "avatar." + reader.getFormatName().toLowerCase(java.util.Locale.ROOT));
                    } finally {
                        reader.dispose();
                    }
                }
            }
        } catch (IOException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Image illisible", e);
        }
        throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Format d’image non pris en charge");
    }

    public String storeFile(MultipartFile file) {
        return storeFile(file, file == null ? null : file.getOriginalFilename());
    }

    private String storeFile(MultipartFile file, String originalName) {
        if (file == null || file.isEmpty()) {
            return null;
        }
        try {
            Path uploadPath = Paths.get(uploadDir);
            if (!Files.exists(uploadPath)) {
                Files.createDirectories(uploadPath);
            }

            String fileName = UUID.randomUUID().toString() + "_" + originalName;
            Path filePath = uploadPath.resolve(fileName);
            Files.copy(file.getInputStream(), filePath, StandardCopyOption.REPLACE_EXISTING);

            return fileName;
        } catch (IOException e) {
            throw new RuntimeException("Could not store file " + file.getOriginalFilename() + ". Please try again!", e);
        }
    }
}
