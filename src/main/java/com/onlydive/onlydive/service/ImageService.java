package com.onlydive.onlydive.service;

import org.springframework.http.HttpStatus;
import com.onlydive.onlydive.exceptions.SpringOnlyDiveWebStatusException;
import com.onlydive.onlydive.dto.ImageDto;
import com.onlydive.onlydive.mapper.ImageMapper;
import com.onlydive.onlydive.model.Image;
import com.onlydive.onlydive.model.ImageDirectoryEnum;
import com.onlydive.onlydive.repository.ImageRepository;
import com.onlydive.onlydive.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Scope;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Transactional
@Scope("singleton")
@Slf4j
public class ImageService {

    private final ImageRepository imageRepository;
    private final FileService fileService;
    private final ImageMapper imageMapper;
    private final SpotCommentService spotCommentService;
    private final AuthService authService;
    private final UserRepository userRepository;

    public ImageDto saveImage(MultipartFile file, String directory) throws IOException {
        if (file.isEmpty() || file.getContentType() == null || !file.getContentType().startsWith("image/"))
            throw new SpringOnlyDiveWebStatusException("file must be an image", HttpStatus.BAD_REQUEST);

        UUID uuid = UUID.randomUUID();
        String actualImagePath = fileService.saveFileInDirectory(file, toDirectory(directory), uuid);

        Image image = Image.builder()
                .name(file.getOriginalFilename() == null ? uuid.toString() : file.getOriginalFilename())
                .type(file.getContentType())
                .uuid(uuid)
                .filePath(actualImagePath)
                .build();

        image = imageRepository.save(image);

        return imageMapper.mapToDto(image);
    }

    /** only the folders listed in ImageDirectoryEnum are allowed, e.g. "spot" */
    private String toDirectory(String directory) {
        for (ImageDirectoryEnum value : ImageDirectoryEnum.values()) {
            if (value.name().equalsIgnoreCase(directory))
                return value.getDirectory().replaceFirst("^/", "");
        }
        throw new SpringOnlyDiveWebStatusException("unknown image directory: " + directory, HttpStatus.BAD_REQUEST);
    }

    public Image getImageByUuid(UUID uuid) {
        return imageRepository.findByUuid(uuid).orElseThrow(
                () -> new SpringOnlyDiveWebStatusException("image with uuid: " + uuid + " does not exist", HttpStatus.NOT_FOUND)
        );
    }

    public ImageDto getImageDtoByUuid(UUID uuid)  {
        return imageMapper.mapToDto(getImageByUuid(uuid));
    }

    public byte[] getImageContent(Image image) throws IOException {
        return fileService.getFile(image.getFilePath());
    }

    public void deleteImageByUuid(UUID uuid) throws IOException {
        Image image = imageRepository.findByUuid(uuid).orElseThrow(
                () -> new SpringOnlyDiveWebStatusException("image with uuid: " + uuid + " does not exist", HttpStatus.NOT_FOUND)
        );

        spotCommentService.findCommentWithImage(uuid).ifPresent(comment -> {
            if (!comment.getUser().getUsername().equals(authService.getCurrentUser().getUsername()))
                throw new SpringOnlyDiveWebStatusException("Only the author of the comment can delete this image", HttpStatus.FORBIDDEN);
            comment.getImages().remove(image);
        });

        userRepository.findByAvatarUuidOrCoverUuid(uuid, uuid).ifPresent(owner -> {
            if (!owner.getUsername().equals(authService.getCurrentUser().getUsername()))
                throw new SpringOnlyDiveWebStatusException("Only the owner of the profile can delete this image", HttpStatus.FORBIDDEN);
            if (owner.getAvatar() != null && owner.getAvatar().getUuid().equals(uuid)) owner.setAvatar(null);
            if (owner.getCover() != null && owner.getCover().getUuid().equals(uuid)) owner.setCover(null);
            userRepository.saveAndFlush(owner);
        });

        imageRepository.delete(image);
        fileService.deleteFile(image.getFilePath());
    }

    public List<ImageDto> getImagesBySpotCommentUuid(UUID spotCommentUuid, Pageable pageable) {
        return spotCommentService.getSpotCommentByUuid(spotCommentUuid).getImages().stream()
                .map(imageMapper::mapToDto)
                .toList();
    }
}
