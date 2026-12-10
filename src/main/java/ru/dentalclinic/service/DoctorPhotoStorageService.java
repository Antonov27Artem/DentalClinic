package ru.dentalclinic.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

@Service
public class DoctorPhotoStorageService {
    private static final long MAX_BYTES = 5L * 1024 * 1024;
    private static final Set<String> ALLOWED = Set.of("image/jpeg", "image/png");
    private final Path root;

    public DoctorPhotoStorageService(@Value("${app.upload.dir:./uploads}") String directory) throws IOException {
        this.root = Path.of(directory).toAbsolutePath().normalize().resolve("doctors");
        Files.createDirectories(root);
    }

    public String store(MultipartFile file) throws IOException {
        if (file == null || file.isEmpty()) return null;
        if (file.getSize() > MAX_BYTES) throw new IllegalArgumentException("Размер фотографии не должен превышать 5 МБ.");
        String type = file.getContentType() == null ? "" : file.getContentType().toLowerCase(Locale.ROOT);
        if (!ALLOWED.contains(type)) throw new IllegalArgumentException("Поддерживаются только фотографии JPG и PNG.");
        BufferedImage decoded;
        try (InputStream in=file.getInputStream(); var stream=ImageIO.createImageInputStream(in)) {
            if(stream==null) throw new IllegalArgumentException("Не удалось прочитать изображение.");
            var readers=ImageIO.getImageReaders(stream);
            if(!readers.hasNext()) throw new IllegalArgumentException("Неверный формат изображения.");
            var reader=readers.next();
            try {
                reader.setInput(stream,true,true);
                String format=reader.getFormatName().toLowerCase(Locale.ROOT);
                if(!Set.of("jpeg","jpg","png").contains(format)) throw new IllegalArgumentException("Поддерживаются только JPG и PNG.");
                int width=reader.getWidth(0), height=reader.getHeight(0);
                if(width<80 || height<80 || width>4000 || height>4000 || (long)width*height>12_000_000L) throw new IllegalArgumentException("Недопустимый размер изображения.");
                decoded=reader.read(0);
            } finally { reader.dispose(); }
        }
        if(decoded==null) throw new IllegalArgumentException("Некорректное изображение.");
        String ext = ".png";
        String name = UUID.randomUUID() + ext;
        Path target = root.resolve(name).normalize();
        if (!target.startsWith(root)) throw new IllegalArgumentException("Недопустимое имя файла.");
        try { if(!ImageIO.write(decoded,"png",target.toFile())) throw new IOException("Не удалось сохранить изображение."); }
        catch(IOException ex) { Files.deleteIfExists(target); throw ex; }
        return "/uploads/doctors/" + name;
    }

    public void delete(String publicPath) {
        if (publicPath == null || !publicPath.startsWith("/uploads/doctors/")) return;
        String name = publicPath.substring("/uploads/doctors/".length());
        if (name.contains("/") || name.contains("\\") || name.contains("..")) return;
        try { Files.deleteIfExists(root.resolve(name).normalize()); } catch (IOException ignored) { }
    }
}
