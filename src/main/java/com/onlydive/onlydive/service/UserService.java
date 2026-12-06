package com.onlydive.onlydive.service;

import org.springframework.http.HttpStatus;
import com.onlydive.onlydive.exceptions.SpringOnlyDiveWebStatusException;
import com.onlydive.onlydive.dto.UserDto;
import com.onlydive.onlydive.exceptions.SpringOnlyDiveException;
import com.onlydive.onlydive.mapper.UserMapper;
import com.onlydive.onlydive.dto.ProfilePhotoDto;
import com.onlydive.onlydive.dto.ProfileUpdateDto;
import com.onlydive.onlydive.model.Image;
import com.onlydive.onlydive.model.LicenceEnum;
import com.onlydive.onlydive.model.User;
import com.onlydive.onlydive.repository.ImageRepository;
import com.onlydive.onlydive.repository.SpotCommentRepository;
import com.onlydive.onlydive.repository.UserRepository;
import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.IOException;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Function;
import java.util.UUID;

@Service
@Transactional
@AllArgsConstructor
@Slf4j
public class UserService {

    private final UserRepository userRepository;
    private final UserMapper userMapper;
    private final AuthService authService;
    private final ImageRepository imageRepository;
    private final SpotCommentRepository spotCommentRepository;
    private final FileService fileService;

    public List<UserDto> getAllUsers() {
        return userRepository.findAll()
                .stream()
                .map(userMapper::mapToResponse)
                .toList();
    }

    public UserDto getUserById(UUID uuid) {
        return userRepository.findByUuid(uuid).map(userMapper::mapToResponse).orElseThrow(
                () -> new SpringOnlyDiveWebStatusException("User with uuid " + uuid + " not found", HttpStatus.NOT_FOUND)
        );
    }

    public UserDto getUserByUsername(String username) {
        return userRepository.findByUsername(username).map(userMapper::mapToResponse).orElseThrow(
                () -> new SpringOnlyDiveWebStatusException("User with username " + username + " not found", HttpStatus.NOT_FOUND));
    }

    /** the signed-in user's name, bio and licence */
    public UserDto updateMe(ProfileUpdateDto request) {
        User user = authService.getCurrentUser();
        user.setFirstName(request.firstName().trim());
        user.setLastName(request.lastName().trim());
        user.setBio(request.bio() == null || request.bio().isBlank() ? null : request.bio().trim());
        user.setLicence(toLicence(request.licence()));
        return userMapper.mapToResponse(userRepository.save(user));
    }

    private static boolean same(Image a, Image b) {
        return b != null && a.getUuid().equals(b.getUuid());
    }

    private static LicenceEnum toLicence(String licence) {
        if (licence == null || licence.isBlank()) return null;
        try {
            return LicenceEnum.valueOf(licence);
        } catch (IllegalArgumentException e) {
            throw new SpringOnlyDiveWebStatusException("Unknown licence: " + licence, HttpStatus.BAD_REQUEST);
        }
    }

    /**
     * sets (or with a null image removes) the signed-in user's profile photo ("avatar") or
     * cover photo ("cover"); the photo it replaces is deleted
     */
    public UserDto setPhoto(String kind, ProfilePhotoDto request) {
        Function<User, Image> getter;
        BiConsumer<User, Image> setter;
        switch (kind) {
            case "avatar" -> { getter = User::getAvatar; setter = User::setAvatar; }
            case "cover" -> { getter = User::getCover; setter = User::setCover; }
            default -> throw new SpringOnlyDiveWebStatusException("Unknown photo kind: " + kind, HttpStatus.BAD_REQUEST);
        }
        User user = authService.getCurrentUser();
        Image image = null;
        if (request.imageUuid() != null) {
            image = imageRepository.findByUuid(request.imageUuid()).orElseThrow(
                    () -> new SpringOnlyDiveWebStatusException("image with uuid: " + request.imageUuid() + " does not exist", HttpStatus.NOT_FOUND));
            // a photo already shown somewhere else (a comment, another profile) cannot be taken over
            boolean inComment = spotCommentRepository.findByImagesUuid(image.getUuid()).isPresent();
            boolean onProfile = userRepository.findByAvatarUuidOrCoverUuid(image.getUuid(), image.getUuid())
                    .filter(owner -> !owner.getId().equals(user.getId())).isPresent();
            if (inComment || onProfile)
                throw new SpringOnlyDiveWebStatusException("This image is already used", HttpStatus.BAD_REQUEST);
        }
        Image old = getter.apply(user);
        setter.accept(user, image);
        userRepository.saveAndFlush(user);
        // the old photo goes, unless it is still in use (e.g. the cover photo was set as the avatar)
        if (old != null && !same(old, user.getAvatar()) && !same(old, user.getCover())) {
            imageRepository.delete(old);
            try {
                fileService.deleteFile(old.getFilePath());
            } catch (IOException e) {
                log.warn("Could not delete image file {}", old.getFilePath(), e);
            }
        }
        return userMapper.mapToResponse(user);
    }
}
