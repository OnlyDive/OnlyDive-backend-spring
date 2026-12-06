package com.onlydive.onlydive.controller;

import com.onlydive.onlydive.dto.ProfilePhotoDto;
import com.onlydive.onlydive.dto.ProfileUpdateDto;
import com.onlydive.onlydive.dto.UserDto;
import jakarta.validation.Valid;
import com.onlydive.onlydive.model.LicenceEnum;
import com.onlydive.onlydive.service.LicencesService;
import com.onlydive.onlydive.service.UserService;
import lombok.AllArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

import static org.springframework.http.ResponseEntity.status;

@RestController
@RequestMapping("/users")
@AllArgsConstructor
public class UsersController {

    private final UserService userService;
    private final LicencesService licencesService;

    @GetMapping()
    public ResponseEntity<List<UserDto>> getUsers() {
        return status(HttpStatus.OK).body(userService.getAllUsers());
    }

    @GetMapping("/by-id/{uuid}")
    public ResponseEntity<UserDto> getUserById(@PathVariable UUID uuid) {
        return status(HttpStatus.OK).body(userService.getUserById(uuid));
    }

    @GetMapping("/by-username/{username}")
    public ResponseEntity<UserDto> getUserByName(@PathVariable String username) {
        return status(HttpStatus.OK).body(userService.getUserByUsername(username));
    }

    @GetMapping("/licences")
    public ResponseEntity<List<LicenceEnum>> getAllLicences() {
        return status(HttpStatus.OK).body(licencesService.getAllLicences());
    }

    @PatchMapping("/licence/{uuid}")
    public ResponseEntity<String> updateLicence(@RequestBody LicenceEnum licence, @PathVariable UUID uuid) {
        licencesService.updateLicence(uuid, licence);
        return status(HttpStatus.OK).body(licence + " licence applied for user with id = " + uuid);
    }

    /** the signed-in user changes their name, bio and licence */
    @PutMapping("/me")
    public ResponseEntity<UserDto> updateMe(@Valid @RequestBody ProfileUpdateDto request) {
        return status(HttpStatus.OK).body(userService.updateMe(request));
    }

    /** the signed-in user sets or removes their profile photo (kind = avatar) or cover photo (kind = cover) */
    @PutMapping("/me/{kind}")
    public ResponseEntity<UserDto> setPhoto(@PathVariable String kind, @RequestBody ProfilePhotoDto request) {
        return status(HttpStatus.OK).body(userService.setPhoto(kind, request));
    }

}
