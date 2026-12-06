package com.onlydive.onlydive.controller;

import com.onlydive.onlydive.dto.ImageDto;
import com.onlydive.onlydive.model.Image;
import com.onlydive.onlydive.service.ImageService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/image")
@RequiredArgsConstructor
@Slf4j
@Validated
public class ImageController{

    private final ImageService imageService;

    @Value("${custom.database.requestsPerPage}")
    private Integer requestsPerPage;

    @PostMapping("/upload/{directory}")
    public ResponseEntity<ImageDto> uploadImage(@RequestParam("file") MultipartFile file,
                                                @PathVariable String directory) throws IOException {
        return new ResponseEntity<>(imageService.saveImage(file,directory), HttpStatus.CREATED);
    }

    @GetMapping("/{uuid}")
    public ResponseEntity<ImageDto> getImage(@PathVariable UUID uuid) {
        return new ResponseEntity<>(imageService.getImageDtoByUuid(uuid),HttpStatus.OK);
    }

    @GetMapping("/{spotCommentUuid}/{pageNumber}")
    public ResponseEntity<List<ImageDto>> getImagesBySpotComment(@PathVariable UUID spotCommentUuid,
                                                                 @PathVariable Integer pageNumber){
        Pageable pageable = PageRequest.of(pageNumber,requestsPerPage);
        return new ResponseEntity<>(imageService.getImagesBySpotCommentUuid(spotCommentUuid, pageable),
                HttpStatus.OK);
    }

    @DeleteMapping("/delete/{uuid}")
    public ResponseEntity<String> deleteImage(@PathVariable UUID uuid) throws IOException {
        imageService.deleteImageByUuid(uuid);
        return new ResponseEntity<>("Image deleted",HttpStatus.NO_CONTENT);
    }

    // was GET /{filePath}, which clashed with GET /{uuid} and could read any file on the server
    @GetMapping("/file/{uuid}")
    public ResponseEntity<byte[]> getImageFile(@PathVariable UUID uuid) throws IOException {
        Image image = imageService.getImageByUuid(uuid);
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(image.getType()))
                .body(imageService.getImageContent(image));
    }
}
