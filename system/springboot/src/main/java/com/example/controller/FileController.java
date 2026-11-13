package com.example.controller;

import com.example.common.Result;
import com.example.exception.CustomException;
import com.example.mapper.Phase5Mapper;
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

@RestController
@RequestMapping("/files")
public class FileController {
    private static final Path ROOT = storageRoot();

    private static Path storageRoot() {
        Path current = Paths.get(System.getProperty("user.dir")).toAbsolutePath().normalize();
        Path legacy = current.resolve("../files").normalize();
        if (current.getFileName() != null && "springboot".equals(current.getFileName().toString()) &&
                Files.isDirectory(legacy)) {
            return legacy;
        }
        return current.resolve("files").normalize();
    }
    private static final int MAX_SIZE = 5 * 1024 * 1024;

    @Value("${fileBaseUrl:}")
    private String fileBaseUrl;

    @Resource
    private Phase5Mapper files;

    @Resource
    private Phase5Service phase5;

    private record Saved(String fileName, String mimeType, int size) {
    }

    private Saved save(MultipartFile file) {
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
            String original = file.getOriginalFilename() == null ? "" : file.getOriginalFilename().toLowerCase(Locale.ROOT);
            if (!original.matches(".*\\.(png|jpg|jpeg|webp)$")) {
                throw new CustomException("400", "File extension does not match an image");
            }
            String fileName = UUID.randomUUID() + "." + ext;
            Files.createDirectories(ROOT);
            Files.write(ROOT.resolve(fileName), data, StandardOpenOption.CREATE_NEW);
            return new Saved(fileName, mime, data.length);
        } catch (IOException e) {
            throw new CustomException("500", "Unable to store image");
        }
    }

    private String avatarUrl(Saved saved) {
        return fileBaseUrl + "/files/download/" + saved.fileName();
    }

    @PostMapping("/upload")
    public Result upload(@RequestParam("file") MultipartFile file, HttpServletRequest req) {
        if (!"ADMIN".equals(Phase5Service.role(req))) {
            throw new CustomException("403", "Administrator permission required");
        }
        Saved saved = save(file);
        return Result.success(avatarUrl(saved));
    }

    @PostMapping("/upload/avatar")
    public Result avatar(@RequestParam("file") MultipartFile file, HttpServletRequest req) {
        Saved saved = save(file);
        phase5.audit(req, "AVATAR_UPLOAD", "account", Phase5Service.id(req), null);
        return Result.success(avatarUrl(saved));
    }

    @PostMapping("/upload/feedback")
    public Result feedbackImage(@RequestParam("file") MultipartFile file, HttpServletRequest req) {
        if (!"USER".equals(Phase5Service.role(req))) {
            throw new CustomException("403", "Community account required");
        }
        Saved saved = save(file);
        Map<String, Object> item = new HashMap<>();
        item.put("userId", Phase5Service.id(req));
        item.put("fileName", saved.fileName());
        item.put("mimeType", saved.mimeType());
        item.put("sizeBytes", saved.size());
        String name = file.getOriginalFilename() == null ? "image" : file.getOriginalFilename();
        item.put("originalName", name.substring(0, Math.min(name.length(), 180)));
        try {
            files.createAttachment(item);
        } catch (RuntimeException e) {
            try {
                Files.deleteIfExists(ROOT.resolve(saved.fileName()));
            } catch (IOException ignored) {
            }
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
        try {
            Files.deleteIfExists(ROOT.resolve(String.valueOf(row.get("fileName"))));
        } catch (IOException ignored) {
        }
        return Result.success();
    }

    private ResponseEntity<byte[]> read(String name, String mime) {
        if (name.isBlank() || name.contains("..") || name.contains("/") || name.contains("\\") ||
                name.indexOf(0) >= 0) {
            throw new CustomException("400", "Invalid file name");
        }
        try {
            Path path = ROOT.resolve(name).normalize();
            if (!path.startsWith(ROOT)) {
                throw new CustomException("400", "Invalid file path");
            }
            byte[] data = Files.readAllBytes(path);
            MediaType type = MediaType.parseMediaType(mime);
            return ResponseEntity.ok().contentType(type).header(HttpHeaders.CACHE_CONTROL,
                    "private, no-store").body(data);
        } catch (IOException e) {
            throw new CustomException("404", "Image not found");
        }
    }

    @GetMapping("/feedback/{id}")
    public ResponseEntity<byte[]> privateImage(@PathVariable int id, HttpServletRequest req) {
        Map<String, Object> row = phase5.attachment(id, req);
        return read(String.valueOf(row.get("fileName")), String.valueOf(row.get("mimeType")));
    }

    @GetMapping("/download/{fileName}")
    public ResponseEntity<byte[]> download(@PathVariable String fileName) {
        // Feedback images are private even if their randomized filename is disclosed.
        if (files.privateFilenameExists(fileName) > 0) {
            throw new CustomException("403", "Private attachment");
        }
        String suffix = fileName.toLowerCase(Locale.ROOT);
        String mime = suffix.endsWith(".png") ? "image/png" : suffix.endsWith(".jpg") ||
                suffix.endsWith(".jpeg") ? "image/jpeg" : suffix.endsWith(".webp") ? "image/webp" : "application/octet-stream";
        return read(fileName, mime);
    }
}
