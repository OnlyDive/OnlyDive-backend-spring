package com.onlydive.onlydive.service;

import org.springframework.http.HttpStatus;
import com.onlydive.onlydive.exceptions.SpringOnlyDiveWebStatusException;
import com.onlydive.onlydive.model.LicenceEnum;
import com.onlydive.onlydive.model.User;
import com.onlydive.onlydive.repository.UserRepository;
import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Scope;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Arrays;
import java.util.List;
import java.util.UUID;

@Service
@AllArgsConstructor
@Transactional
@Scope("singleton")
@Slf4j
public class LicencesService {

    private final UserRepository userRepository;
    private final AuthService authService;

    public List<LicenceEnum> getAllLicences() {
        return Arrays.asList(LicenceEnum.values());
    }

    public void updateLicence(UUID uuid, LicenceEnum licence) {
        User user = userRepository.findByUuid(uuid).orElseThrow(
                () -> new IllegalArgumentException("User not found")
        );
        if (!user.getUsername().equals(authService.getCurrentUser().getUsername()))
            throw new SpringOnlyDiveWebStatusException("You can only change your own licence", HttpStatus.FORBIDDEN);
        user.setLicence(licence);
    }
}
