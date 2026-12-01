package iuh.fit.nhom16.pcstore.aftersales.application;

import iuh.fit.nhom16.pcstore.sales.exception.OrderException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * Validates and persists warranty proof images to local configured directory without exposing path traversal or HTML/SVG uploads.
 */
@Component
public class WarrantyImageStorage {

    private static final long MAX_BYTES = 5L * 1024 * 1024;
    private static final Pattern SAFE_FILENAME = Pattern.compile("^[0-9a-f\\-]{36}\\.(jpg|png|webp)$");

    private final Path uploadDir;

    public WarrantyImageStorage(@Value("${app.warranty.upload-dir:media/warranty}") String uploadDir) {
        this.uploadDir = Path.of(uploadDir).toAbsolutePath().normalize();
    }

    public String store(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw OrderException.badRequest("WARRANTY_IMAGE_EMPTY", "Vui lòng chọn tệp ảnh hợp lệ.");
        }
        if (file.getSize() > MAX_BYTES) {
            throw OrderException.badRequest("WARRANTY_IMAGE_TOO_LARGE", "Kích thước ảnh minh họa tối đa 5 MB.");
        }

        byte[] bytes;
        try {
            bytes = file.getBytes();
        } catch (IOException ex) {
            throw OrderException.badRequest("WARRANTY_IMAGE_UNREADABLE", "Không đọc được nội dung tệp ảnh.");
        }

        String ext = detectSafeImageExtension(bytes);
        if (ext == null) {
            throw OrderException.badRequest("WARRANTY_IMAGE_TYPE_INVALID", "Chỉ hỗ trợ ảnh định dạng JPG, PNG hoặc WEBP.");
        }

        String filename = UUID.randomUUID() + "." + ext;
        try {
            Files.createDirectories(uploadDir);
            Path target = uploadDir.resolve(filename).normalize();
            if (!target.startsWith(uploadDir)) {
                throw OrderException.badRequest("WARRANTY_IMAGE_PATH_INVALID", "Tên tệp ảnh không hợp lệ.");
            }
            Files.write(target, bytes);
            return "/api/warranties/images/" + filename;
        } catch (IOException ex) {
            throw new IllegalStateException("Không thể lưu ảnh bảo hành.", ex);
        }
    }

    public StoredImage load(String filename) {
        if (filename == null || !SAFE_FILENAME.matcher(filename).matches()) {
            throw OrderException.missing();
        }
        Path target = uploadDir.resolve(filename).normalize();
        if (!target.startsWith(uploadDir) || !Files.isRegularFile(target)) {
            throw OrderException.missing();
        }
        try {
            byte[] bytes = Files.readAllBytes(target);
            MediaType mediaType = switch (filename.substring(filename.lastIndexOf('.') + 1)) {
                case "png" -> MediaType.IMAGE_PNG;
                case "webp" -> MediaType.parseMediaType("image/webp");
                default -> MediaType.IMAGE_JPEG;
            };
            return new StoredImage(bytes, mediaType);
        } catch (IOException ex) {
            throw OrderException.missing();
        }
    }

    private static String detectSafeImageExtension(byte[] bytes) {
        if (bytes.length < 12) return null;
        // JPEG: FF D8 FF
        if ((bytes[0] & 0xFF) == 0xFF && (bytes[1] & 0xFF) == 0xD8 && (bytes[2] & 0xFF) == 0xFF) {
            return "jpg";
        }
        // PNG: 89 50 4E 47 0D 0A 1A 0A
        if ((bytes[0] & 0xFF) == 0x89 && bytes[1] == 'P' && bytes[2] == 'N' && bytes[3] == 'G') {
            return "png";
        }
        // WEBP: RIFF....WEBP
        if (bytes[0] == 'R' && bytes[1] == 'I' && bytes[2] == 'F' && bytes[3] == 'F'
                && bytes[8] == 'W' && bytes[9] == 'E' && bytes[10] == 'B' && bytes[11] == 'P') {
            return "webp";
        }
        return null;
    }

    public record StoredImage(byte[] bytes, MediaType mediaType) { }
}
