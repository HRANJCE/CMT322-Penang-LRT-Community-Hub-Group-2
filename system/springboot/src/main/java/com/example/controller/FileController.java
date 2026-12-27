package com.example.controller;

import com.example.common.Result;
import com.example.exception.CustomException;
import com.example.mapper.Phase5Mapper;
import com.example.mapper.FeedbackMapMapper;
import com.example.service.Phase5Service;
import jakarta.annotation.Resource;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import com.example.utils.ImageContentValidator;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;

@RestController
@RequestMapping("/files")
public class FileController {
    @Value("${LRT_FEEDBACK_STORAGE_DIR:}")
    private String configuredStorageDir;

    private Path root() {
        if (configuredStorageDir != null && !configuredStorageDir.isBlank()) {
            Path supplied = Paths.get(configuredStorageDir);
            if (!supplied.isAbsolute()) {
                throw new CustomException("500", "Invalid feedback storage directory");
            }
            return supplied.normalize();
        }
        Path current = Paths.get(System.getProperty("user.dir")).toAbsolutePath().normalize();
        for (Path candidate = current; candidate != null; candidate = candidate.getParent()) {
            if (Files.isRegularFile(candidate.resolve("project322.sql")) ||
                    Files.isRegularFile(candidate.resolve("system/springboot/pom.xml"))) {
                return candidate.resolve("files").toAbsolutePath().normalize();
            }
        }
        return Paths.get(System.getProperty("user.home"), ".project322", "feedback-files")
                .toAbsolutePath().normalize();
    }

    private List<Path> existingLocations(String fileName) {
        Path primary = root();
        LinkedHashSet<Path> locations = new LinkedHashSet<>();
        locations.add(primary.resolve(fileName));
        Path project = primary.getParent();
        if (project != null) {
            locations.add(project.resolve("system/files").resolve(fileName));
        }
        return new ArrayList<>(locations);
    }

    private void deleteStoredFile(String fileName) {
        for (Path path : existingLocations(fileName)) {
            try {
                Files.deleteIfExists(path);
            } catch (IOException ignored) {
            }
        }
    }

    private static final int MAX_SIZE = 5 * 1024 * 1024;
    private static final Semaphore IMAGE_DECODERS = new Semaphore(2, true);

    @Resource
    private Phase5Mapper files;

    @Resource
    private Phase5Service phase5;

    @Resource
    private FeedbackMapMapper publicMap;

    private record Saved(String fileName, String mimeType, int size) {
    }

    private Saved save(MultipartFile file, boolean privateAttachment) {
        if (file == null || file.isEmpty() || file.getSize() > MAX_SIZE) {
            throw new CustomException("400", "Image must be 1 byte to 5 MB");
        }
        try {
            byte[] data = file.getBytes();
            if (data.length > MAX_SIZE || data.length < 8) {
                throw new CustomException("400", "Invalid image");
            }
            String mime = null;
            String ext = null;
            if (data.length >= 8 && (data[0] & 255) == 137 && data[1] == 80 && data[2] == 78 &&
                    data[3] == 71 && data[4] == 13 && data[5] == 10 && data[6] == 26 && data[7] == 10) {
                mime = "image/png";
                ext = "png";
            } else if ((data[0] & 255) == 255 && (data[1] & 255) == 216 && (data[2] & 255) == 255) {
                mime = "image/jpeg";
                ext = "jpg";
            } else if (data.length >= 12 && data[0] == 'R' && data[1] == 'I' && data[2] == 'F' &&
                    data[3] == 'F' && data[8] == 'W' && data[9] == 'E' && data[10] == 'B' && data[11] == 'P') {
                mime = "image/webp";
                ext = "webp";
            } else {
                throw new CustomException("400", "Only PNG, JPG and WEBP images are allowed");
            }
            try {
                if (!IMAGE_DECODERS.tryAcquire(8, TimeUnit.SECONDS)) {
                    throw new CustomException("429", "Image processing is busy. Try again shortly.");
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new CustomException("429", "Image processing is busy. Try again shortly.");
            }
            try {
                if ("image/webp".equals(mime)) ImageContentValidator.validateWebP(data);
                else ImageContentValidator.validateRaster(data);
            } catch (IOException | RuntimeException e) {
                throw new CustomException("400", "Image dimensions or contents are invalid");
            } finally {
                IMAGE_DECODERS.release();
            }
            String original = file.getOriginalFilename() == null ? "" : file.getOriginalFilename().toLowerCase(Locale.ROOT);
            if (!original.matches(".*\\.(png|jpg|jpeg|webp)$")) {
                throw new CustomException("400", "File extension does not match an image");
            }
            String fileName = (privateAttachment ? "feedback-" : "") + UUID.randomUUID() + "." + ext;
            Files.createDirectories(root());
            Files.write(root().resolve(fileName), data, StandardOpenOption.CREATE_NEW);
            return new Saved(fileName, mime, data.length);
        } catch (IOException e) {
            throw new CustomException("500", "Unable to store image");
        }
    }

    private String avatarUrl(Saved saved) {
        return "/files/download/" + saved.fileName();
    }

    @PostMapping("/upload")
    public Result upload(@RequestParam("file") MultipartFile file, HttpServletRequest req) {
        if (!"ADMIN".equals(Phase5Service.role(req))) {
            throw new CustomException("403", "Administrator permission required");
        }
        Saved saved = save(file, false);
        return Result.success(avatarUrl(saved));
    }

    @PostMapping("/upload/avatar")
    public Result avatar(@RequestParam("file") MultipartFile file, HttpServletRequest req) {
        Saved saved = save(file, false);
        phase5.audit(req, "AVATAR_UPLOAD", "account", Phase5Service.id(req), null);
        return Result.success(avatarUrl(saved));
    }

    @PostMapping("/upload/feedback")
    public Result feedbackImage(@RequestParam("file") MultipartFile file, HttpServletRequest req) {
        if (!"USER".equals(Phase5Service.role(req))) {
            throw new CustomException("403", "Community account required");
        }
        Saved saved = save(file, true);
        Map<String, Object> item = new HashMap<>();
        item.put("userId", Phase5Service.id(req));
        item.put("fileName", saved.fileName());
        item.put("mimeType", saved.mimeType());
        item.put("sizeBytes", saved.size());
        String name = file.getOriginalFilename() == null ? "image" : file.getOriginalFilename();
        item.put("originalName", name.substring(0, Math.min(name.length(), 180)));
        try {
            if (files.createAttachment(item) != 1 || !(item.get("id") instanceof Number id) || id.intValue() <= 0) {
                throw new CustomException("500", "Unable to store image");
            }
        } catch (RuntimeException e) {
            deleteStoredFile(saved.fileName());
            throw e;
        }
        return Result.success(Map.of("id", item.get("id"), "name", item.get("originalName")));
    }

    @DeleteMapping("/feedback/pending/{id}")
    public Result removePending(@PathVariable int id, HttpServletRequest req) {
        if (!"USER".equals(Phase5Service.role(req))) {
            throw new CustomException("403", "Community account required");
        }
        Map<String, Object> row = phase5.attachment(id, req);
        if (row.get("feedbackId") != null) {
            throw new CustomException("400", "Attached images cannot be deleted from a submitted case");
        }
        if (files.deletePending(id, Phase5Service.id(req)) != 1) {
            throw new CustomException("404", "Image not found");
        }
        deleteStoredFile(String.valueOf(row.get("fileName")));
        return Result.success();
    }

    @DeleteMapping("/feedback/pending/expired")
    public Result cleanupExpired(HttpServletRequest req) {
        if (!"ADMIN".equals(Phase5Service.role(req))) {
            throw new CustomException("403", "Administrator permission required");
        }
        int deleted = 0;
        for (Map<String, Object> item : files.expiredPending(100)) {
            int attachmentId = ((Number) item.get("id")).intValue();
            if (files.deleteExpiredPending(attachmentId) == 1) {
                deleteStoredFile(String.valueOf(item.get("fileName")));
                deleted++;
            }
        }
        phase5.audit(req, "FEEDBACK_CLEAN_PENDING", "feedback_attachment", null,
                "Expired unsubmitted images removed: " + deleted);
        return Result.success(Map.of("deleted", deleted));
    }

    private ResponseEntity<byte[]> read(String name, String mime) {
        if (name.isBlank() || name.contains("..") || name.contains("/") || name.contains("\\") ||
                name.indexOf(0) >= 0) {
            throw new CustomException("400", "Invalid file name");
        }
        try {
            for (Path path : existingLocations(name)) {
                if (Files.isRegularFile(path)) {
                    byte[] data = Files.readAllBytes(path);
                    MediaType type = MediaType.parseMediaType(mime);
                    return ResponseEntity.ok().contentType(type).header(HttpHeaders.CACHE_CONTROL,
                            "private, no-store").header("X-Content-Type-Options", "nosniff").body(data);
                }
            }
            throw new CustomException("404", "Image not found");
        } catch (IOException e) {
            throw new CustomException("404", "Image not found");
        }
    }

    @GetMapping("/public-map/{feedbackId}/{attachmentId}")
    public ResponseEntity<byte[]> publicMapImage(@PathVariable int feedbackId, @PathVariable int attachmentId) {
        Map<String, Object> row = publicMap.publicImage(feedbackId, attachmentId);
        if (row == null) return ResponseEntity.notFound().build();
        return read(String.valueOf(row.get("fileName")), String.valueOf(row.get("mimeType")));
    }

    @GetMapping("/feedback/{id}")
    public ResponseEntity<byte[]> privateImage(@PathVariable int id, HttpServletRequest req) {
        Map<String, Object> row = phase5.attachment(id, req);
        return read(String.valueOf(row.get("fileName")), String.valueOf(row.get("mimeType")));
    }

    @GetMapping("/download/{fileName}")
    public ResponseEntity<byte[]> download(@PathVariable String fileName) {
        // Feedback images are private even if their randomized filename is disclosed.
        if (fileName.startsWith("feedback-") || files.privateFilenameExists(fileName) > 0) {
            throw new CustomException("403", "Private attachment");
        }
        String suffix = fileName.toLowerCase(Locale.ROOT);
        String mime = suffix.endsWith(".png") ? "image/png" : suffix.endsWith(".jpg") ||
                suffix.endsWith(".jpeg") ? "image/jpeg" : suffix.endsWith(".webp") ? "image/webp" : "application/octet-stream";
        return read(fileName, mime);
    }
}
