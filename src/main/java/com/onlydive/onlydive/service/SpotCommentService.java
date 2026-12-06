package com.onlydive.onlydive.service;

import java.util.stream.Collectors;
import java.util.ArrayList;
import com.onlydive.onlydive.repository.ImageRepository;
import org.springframework.http.HttpStatus;
import com.onlydive.onlydive.exceptions.SpringOnlyDiveWebStatusException;
import com.onlydive.onlydive.dto.SpotCommentDto;
import com.onlydive.onlydive.exceptions.SpringOnlyDiveException;
import com.onlydive.onlydive.mapper.SpotCommentMapper;
import com.onlydive.onlydive.model.Image;
import com.onlydive.onlydive.model.Spot;
import com.onlydive.onlydive.model.SpotComment;
import com.onlydive.onlydive.model.User;
import com.onlydive.onlydive.repository.SpotCommentRepository;
import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.IOException;
import java.time.Instant;
import java.util.Optional;
import java.util.List;
import java.util.UUID;

@Service
@Transactional
@AllArgsConstructor
@Slf4j
public class SpotCommentService {
    private final SpotCommentMapper spotCommentMapper;
    private final AuthService authService;
    private final SpotService spotService;
    private final SpotCommentRepository spotCommentRepository;
    private final ImageRepository imageRepository;
    private final FileService fileService;

    public SpotCommentDto createSpotComment(SpotCommentDto request) {
        User user = authService.getCurrentUser();
        Spot spot = spotService.getSpotByUuid(request.spotUuid());

        SpotComment comment = spotCommentMapper.mapToSpotComment(request, spot, user);
        comment.setImages(request.images() == null ? new ArrayList<>() : request.images().stream()
                .map(image -> imageRepository.findByUuid(image.uuid()).orElseThrow(
                        () -> new SpringOnlyDiveWebStatusException("image with uuid: " + image.uuid() + " does not exist", HttpStatus.NOT_FOUND)))
                .collect(Collectors.toCollection(ArrayList::new)));
        comment.setCreationDate(Instant.now());
        comment.setUuid(UUID.randomUUID());

        spotCommentRepository.save(comment);

        return spotCommentMapper.mapToSpotCommentResponse(comment);
    }

    public void deleteSpotComment(UUID uuid) {
        SpotComment spotComment = spotCommentRepository.findByUuid(uuid).orElseThrow(
                () -> new SpringOnlyDiveWebStatusException("Comment with id " + uuid + " not found", HttpStatus.NOT_FOUND)
        );
        if (!spotComment.getUser().getUsername().equals(authService.getCurrentUser().getUsername()))
            throw new SpringOnlyDiveWebStatusException("Only the author can delete this comment", HttpStatus.FORBIDDEN);
        List<String> files = spotComment.getImages().stream().map(Image::getFilePath).toList();
        spotCommentRepository.delete(spotComment);
        spotCommentRepository.flush();
        for (String file : files) {
            try {
                fileService.deleteFile(file);
            } catch (IOException e) {
                log.warn("Could not delete image file {}", file, e);
            }
        }
    }

    /** the comment an image is attached to, if any */
    public Optional<SpotComment> findCommentWithImage(UUID imageUuid) {
        return spotCommentRepository.findByImagesUuid(imageUuid);
    }

    public SpotComment getSpotCommentByUuid(UUID uuid){
        return spotCommentRepository.findByUuid(uuid).orElseThrow(
                () -> new SpringOnlyDiveWebStatusException("Comment with uuid " + uuid + " not found", HttpStatus.NOT_FOUND)
        );
    }

    public List<SpotCommentDto> getSpotCommentsBySpotId(UUID spotUuid, Pageable page) {
        Spot spot = spotService.getSpotByUuid(spotUuid);

        return spotCommentRepository.findAllBySpot(spot,page).stream()
                .map(spotCommentMapper::mapToSpotCommentResponse)
                .toList();
    }
}
