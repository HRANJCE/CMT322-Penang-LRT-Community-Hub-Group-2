package com.example.controller;
import com.example.common.Result;
import com.example.exception.CustomException;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import java.io.IOException;
import java.nio.file.*;
import java.util.UUID;
import java.util.Set;

@RestController
@RequestMapping("/files")
public class FileController {
    @Value("${fileBaseUrl:}") private String fileBaseUrl;
    private Path folder() throws IOException {
        String data=System.getenv("LRT_DATA_DIR");
        Path root=data==null||data.isBlank()?Paths.get(System.getProperty("user.dir")):Paths.get(data);
        Path dir=root.resolve("files").toAbsolutePath().normalize();
        Files.createDirectories(dir);
        return dir;
    }
    @PostMapping("/upload")
    public Result upload(@RequestParam("file") MultipartFile file) throws IOException {
        if(file.isEmpty()||file.getSize()>8*1024*1024)throw new CustomException("400","Invalid upload size");
        String original=String.valueOf(file.getOriginalFilename());
        String suffix=original.contains(".")?original.substring(original.lastIndexOf('.')).toLowerCase():"";
        if(!Set.of(".jpg",".jpeg",".png",".webp",".gif").contains(suffix))throw new CustomException("400","Image type not allowed");
        String name=UUID.randomUUID().toString()+suffix;
        Files.copy(file.getInputStream(),folder().resolve(name),StandardCopyOption.REPLACE_EXISTING);
        return Result.success(fileBaseUrl+"/files/download/"+name);
    }
    @GetMapping("/download/{fileName}")
    public void download(@PathVariable String fileName,HttpServletResponse response) throws IOException {
        if(!fileName.matches("[A-Za-z0-9_-]{1,70}[.](jpg|jpeg|png|webp|gif)"))
            throw new CustomException("400","Invalid file name");
        Path file=folder().resolve(fileName);
        if(!Files.isRegularFile(file))throw new CustomException("404","File not found");
        String lower=fileName.toLowerCase();
        String mime=lower.endsWith(".png")?"image/png":lower.endsWith(".webp")?"image/webp":lower.endsWith(".gif")?"image/gif":"image/jpeg";
        response.setContentType(mime);
        response.setHeader("X-Content-Type-Options","nosniff");
        response.setHeader("Content-Disposition","inline; filename=\""+fileName+"\"");
        Files.copy(file,response.getOutputStream());
    }
}
