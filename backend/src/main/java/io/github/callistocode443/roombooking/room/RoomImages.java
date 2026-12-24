package io.github.callistocode443.roombooking.room;

import io.github.callistocode443.roombooking.common.exception.ApiException;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;
import javax.imageio.ImageIO;
import javax.imageio.stream.MemoryCacheImageInputStream;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.multipart.MultipartFile;

@Component
@Slf4j
class RoomImages {
    private final Path directory;

    RoomImages(@Value("${rooms.image-directory:room-images}") Path directory) {
        this.directory = directory;
    }

    byte[] read(String key) throws IOException {
        return Files.readAllBytes(directory.resolve(key));
    }

    String replace(String oldKey, MultipartFile file) throws IOException {
        String key = file == null ? null : save(file);
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCompletion(int status) {
                if (status == STATUS_COMMITTED) {
                    remove(oldKey);
                } else if (status == STATUS_ROLLED_BACK) {
                    remove(key);
                }
            }
        });
        return key;
    }

    private String save(MultipartFile file) throws IOException {
        if (file.isEmpty() || file.getSize() > 5 * 1024 * 1024) {
            throw invalid();
        }
        try (var stream = new MemoryCacheImageInputStream(file.getInputStream())) {
            var readers = ImageIO.getImageReaders(stream);
            if (!readers.hasNext()) {
                throw invalid();
            }
            var reader = readers.next();
            String extension;
            try {
                reader.setInput(stream);
                extension = switch (reader.getFormatName()) {
                    case "JPEG" -> ".jpg";
                    case "png", "PNG" -> ".png";
                    default -> throw invalid();
                };
                if ((long) reader.getWidth(0) * reader.getHeight(0) > 16_000_000) {
                    throw invalid();
                }
                reader.read(0);
            } catch (IOException | IllegalArgumentException e) {
                throw invalid();
            } finally {
                reader.dispose();
            }
            Files.createDirectories(directory);
            String key = UUID.randomUUID() + extension;
            try {
                file.transferTo(directory.resolve(key));
            } catch (IOException e) {
                remove(key);
                throw e;
            }
            return key;
        }
    }

    private ApiException invalid() {
        return new ApiException(HttpStatus.BAD_REQUEST, "INVALID_ROOM_IMAGE",
                "Выберите изображение JPEG или PNG до 5 МиБ и 16 мегапикселей.");
    }

    private void remove(String key) {
        if (key == null) {
            return;
        }
        try {
            Files.deleteIfExists(directory.resolve(key));
        } catch (IOException e) {
            log.warn("Не удалось удалить фотографию {}", key, e);
        }
    }
}
