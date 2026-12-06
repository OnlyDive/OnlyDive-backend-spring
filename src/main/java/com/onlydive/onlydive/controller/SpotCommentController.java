package com.onlydive.onlydive.controller;

import com.onlydive.onlydive.dto.SpotCommentDto;
import com.onlydive.onlydive.service.SpotCommentService;
import com.onlydive.onlydive.validator.GroupsValidator;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequiredArgsConstructor
@RequestMapping("/spotComment")
@Slf4j
@Validated
public class SpotCommentController {

    private final SpotCommentService spotCommentService;

    @Value("${custom.database.requestsPerPage}")
    private Integer requestsPerPage;

    @PostMapping("/create")
    public ResponseEntity<SpotCommentDto> createSpotComment(@Validated(GroupsValidator.CreateSpotComment.class) @RequestBody SpotCommentDto request) {
        return new ResponseEntity<>(spotCommentService.createSpotComment(request), HttpStatus.CREATED);
    }

    @DeleteMapping("/delete/{uuid}")
    public ResponseEntity<String> deleteSpotComment(@PathVariable UUID uuid) {
        spotCommentService.deleteSpotComment(uuid);
        return new ResponseEntity<>("spot's comment has been deleted",HttpStatus.NO_CONTENT);
    }


    @GetMapping("/get/{spotUuid}/{pageNumber}")
    public ResponseEntity<List<SpotCommentDto>> getSpotCommentsBySpotId
            (@PathVariable UUID spotUuid,@PathVariable Integer pageNumber) {
        Pageable pageable = PageRequest.of(pageNumber,requestsPerPage);

        return new ResponseEntity<>(spotCommentService.getSpotCommentsBySpotId(spotUuid,pageable),
                HttpStatus.OK);
    }

}
