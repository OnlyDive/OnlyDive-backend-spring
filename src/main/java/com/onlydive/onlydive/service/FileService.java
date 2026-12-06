package com.onlydive.onlydive.service;

import com.onlydive.onlydive.exceptions.SpringOnlyDiveWebStatusException;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.core.exception.SdkException;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.S3Configuration;
import software.amazon.awssdk.services.s3.model.NoSuchKeyException;

import java.io.IOException;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;
import java.util.stream.Stream;

/**
 * Stores files in a Cloudflare R2 bucket when custom.r2.* is set (see r2.properties.example),
 * otherwise under the local custom.file.upload folder. The key in the bucket is the same relative
 * path as on disk, so files saved locally before R2 was set up can still be read.
 */
@Service
@Slf4j
public class FileService {

    @Value("${custom.file.upload}")
    private String uploadImagePath;
    @Value("${custom.r2.endpoint:}")
    private String endpoint;
    @Value("${custom.r2.bucket:}")
    private String bucket;
    @Value("${custom.r2.access-key-id:}")
    private String accessKeyId;
    @Value("${custom.r2.secret-access-key:}")
    private String secretAccessKey;

    /** null when R2 is not configured */
    private S3Client r2;

    @PostConstruct
    void init() {
        long set = Stream.of(endpoint, bucket, accessKeyId, secretAccessKey).filter(v -> !v.isBlank()).count();
        if (set == 0) {
            log.info("File storage: local folder {}", uploadImagePath);
            return;
        }
        // half a configuration is a mistake: do not silently keep photos on the local disk
        if (set < 4) throw new IllegalStateException("custom.r2.* is only partly set, see r2.properties.example");
        r2 = S3Client.builder()
                .endpointOverride(URI.create(endpoint.trim()))
                .region(Region.of("auto"))
                .credentialsProvider(StaticCredentialsProvider.create(
                        AwsBasicCredentials.create(accessKeyId.trim(), secretAccessKey.trim())))
                // R2 does not support the SDK's chunked uploads
                .serviceConfiguration(S3Configuration.builder()
                        .pathStyleAccessEnabled(true)
                        .chunkedEncodingEnabled(false)
                        .build())
                .build();
        bucket = bucket.trim();
        log.info("File storage: R2 bucket {}", bucket);
        uploadLocalFiles();
    }

    @PreDestroy
    void close() {
        if (r2 != null) r2.close();
    }

    /** moves photos saved before R2 was set up; the local copies are kept */
    private void uploadLocalFiles() {
        Path root = Path.of(uploadImagePath).toAbsolutePath().normalize();
        if (!Files.isDirectory(root)) return;
        try (Stream<Path> files = Files.walk(root)) {
            for (Path file : files.filter(Files::isRegularFile).toList()) {
                String key = root.relativize(file).toString().replace('\\', '/');
                try {
                    r2.headObject(b -> b.bucket(bucket).key(key));
                } catch (NoSuchKeyException missing) {
                    r2.putObject(b -> b.bucket(bucket).key(key), RequestBody.fromFile(file));
                    log.info("Copied {} to R2", key);
                }
            }
        } catch (IOException | SdkException e) {
            log.warn("Could not copy local files to R2: {}", e.getMessage());
        }
    }

    private Path resolve(String relativePath) {
        Path root = Path.of(uploadImagePath).toAbsolutePath().normalize();
        Path path = root.resolve(relativePath).normalize();
        if (!path.startsWith(root))
            throw new SpringOnlyDiveWebStatusException("invalid file path", HttpStatus.BAD_REQUEST);
        return path;
    }

    /** the object key for a stored path; resolve() rejects paths leaving the upload folder */
    private String key(String relativePath) {
        resolve(relativePath);
        return relativePath.replaceFirst("^/", "");
    }

    public String saveFileInDirectory(MultipartFile file, String directoryName, UUID uuid) throws IOException {
        String actualImagePath = directoryName + "/" + uuid;

        if (r2 != null) {
            String key = key(actualImagePath);
            try {
                // bytes, not the stream: the SDK may read the body twice (signing, retries);
                // uploads are capped at 10 MB by spring.servlet.multipart.max-file-size
                r2.putObject(b -> b.bucket(bucket).key(key).contentType(file.getContentType()),
                        RequestBody.fromBytes(file.getBytes()));
            } catch (SdkException e) {
                throw new IOException("could not upload to R2", e);
            }
            return actualImagePath;
        }

        Path path = resolve(actualImagePath);
        Files.createDirectories(path.getParent());
        Files.copy(file.getInputStream(), path);

        return actualImagePath;
    }

    public byte[] getFile(String filePath) throws IOException {
        Path path = resolve(filePath);

        if (r2 != null) {
            try {
                return r2.getObjectAsBytes(b -> b.bucket(bucket).key(key(filePath))).asByteArray();
            } catch (NoSuchKeyException e) {
                // not in the bucket: it may still be on the local disk
            } catch (SdkException e) {
                throw new IOException("could not read from R2", e);
            }
        }

        if (!Files.exists(path))
            throw new SpringOnlyDiveWebStatusException("file not found", HttpStatus.NOT_FOUND);

        return Files.readAllBytes(path);
    }

    public void deleteFile(String filePath) throws IOException {
        if (r2 != null) {
            try {
                r2.deleteObject(b -> b.bucket(bucket).key(key(filePath)));
            } catch (SdkException e) {
                throw new IOException("could not delete from R2", e);
            }
        }
        Files.deleteIfExists(resolve(filePath));
    }
}
