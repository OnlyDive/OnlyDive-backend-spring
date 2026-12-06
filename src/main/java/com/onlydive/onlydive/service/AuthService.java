package com.onlydive.onlydive.service;

import com.onlydive.onlydive.dto.*;
import com.onlydive.onlydive.exceptions.SpringOnlyDiveException;
import com.onlydive.onlydive.exceptions.SpringOnlyDiveWebStatusException;
import com.onlydive.onlydive.model.NotificationEmail;
import com.onlydive.onlydive.model.User;
import com.onlydive.onlydive.model.VerificationToken;
import com.onlydive.onlydive.repository.UserRepository;
import com.onlydive.onlydive.repository.VerificationTokenRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Scope;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Transactional
@Scope("singleton")
@Slf4j
public class AuthService { //todo add forgot password mechanism

    @Value("${custom.signUp.verificationToken.lifespan}")
    private int verificationTokenLifespan;
    @Value("${custom.signUp.verificationToken.lifespan-prettyValue}")
    private String verificationTokenLifespanPrettyValue;
    @Value("${custom.signUp.verificationToken.url}")
    private String verificationTokenUrl;
    @Value("${custom.server.domain}")
    private String serverDomain;
    @Value("${server.servlet.context-path}")
    private String contextPath;

    private final PasswordEncoder passwordEncoder;
    private final UserRepository userRepository;
    private final VerificationTokenRepository verificationTokenRepository;
    private final MailService mailService;
    private final AuthenticationManager authenticationManager;
    private final TokenService tokenService;

    private boolean usernameAndEmailInExpiredAccounts(User user) {
        List<User> existingUsers = userRepository.findByUsernameOrEmail(user.getUsername(), user.getEmail());

        for (User existingUser : existingUsers) {
            if (existingUser.isActive()) return false;
        }

        List<VerificationToken> verificationTokens = verificationTokenRepository.findByUserIn(existingUsers);

        for (VerificationToken verificationToken : verificationTokens) {
            if (verificationToken.getExpiryDate().isAfter(Instant.now())) return false;
        }

        verificationTokenRepository.deleteAll(verificationTokens);
        userRepository.deleteAll(existingUsers);

        //todo send email(s) that the account has been deleted?

        return true;
    }

    public void signUp(SignUpDto signUpDto) {
        User user = User.builder()
                .username(signUpDto.username())
                .firstName(signUpDto.firstName())
                .lastName(signUpDto.lastName())
                .email(signUpDto.email())
                .password(passwordEncoder.encode(signUpDto.password()))
                .created(Instant.now())
                .active(false)
                .uuid(UUID.randomUUID())
        .build();

        if (!usernameAndEmailInExpiredAccounts(user)) {
            throw new SpringOnlyDiveWebStatusException("Email or Username is already in use", HttpStatus.CONFLICT);
        }

        userRepository.save(user);

        String token = generateVerificationToken(user);
        String verificationLink = serverDomain + contextPath + verificationTokenUrl + token;
        // lets you activate an account locally when the mail does not arrive
        log.info("Verification link for {}: {}", user.getUsername(), verificationLink);

        mailService.sendMail(new NotificationEmail("Please Activate Your Account", user.getEmail(),
                "Thank you for signing up to OnlyDive, " +
                        "please click on the below url to activate your account : \n" +
                        verificationLink + "\n" +
                        "This url is valid for "+verificationTokenLifespanPrettyValue), "Activation");
    }

    /**generate verification token and set token, user , expiry date in it
     *
     * @param user : User from model
     * @return token : String
     */
    protected String generateVerificationToken(User user) {
        String token = UUID.randomUUID().toString();

        VerificationToken verificationToken = VerificationToken.builder()
                .token(token)
                .user(user)
                .expiryDate(Instant.now().plusSeconds(verificationTokenLifespan))
                .build();

        verificationTokenRepository.save(verificationToken);

        return token;
    }

    public void verifyAccount(String token) {
        VerificationToken verificationToken = verificationTokenRepository.findByToken(token).orElseThrow(
                () -> new SpringOnlyDiveWebStatusException("Token not found", HttpStatus.NOT_FOUND)
        );

        User user = verificationToken.getUser();

        if (user.isActive()) {
            throw new SpringOnlyDiveWebStatusException("The account is already active", HttpStatus.BAD_REQUEST);
        }

        if (verificationToken.getExpiryDate().isBefore(Instant.now())) {
            throw new SpringOnlyDiveWebStatusException("Token is expired. Sign up again", HttpStatus.BAD_REQUEST);
        }

        //todo send email that the account has been verified?

        user.setActive(true);
        userRepository.save(user);
    }


    public AuthDto login(LoginDto loginDto) {
        Authentication authentication = new UsernamePasswordAuthenticationToken(loginDto.username(), loginDto.password());

        authentication = authenticationManager.authenticate(authentication);

        User user = (User) authentication.getPrincipal();

        if (authentication.isAuthenticated() && !user.isActive()) {
            throw new SpringOnlyDiveWebStatusException("User is not active", HttpStatus.UNAUTHORIZED);
        }

        SecurityContextHolder.getContext().setAuthentication(authentication);

        return  AuthDto.builder()
                .jwtToken(tokenService.generateJwtToken(authentication))
                .refreshToken(tokenService.generateRefreshToken(user).getToken())
                .user(loginDto.username())
                .expires(tokenService.getExpirationInDays())
                .build();
    }

    public AuthDto refreshToken(RefreshTokenDto refreshRequest) {
        User user = tokenService.validateRefreshToken(refreshRequest.refreshToken(), refreshRequest.username());
        Authentication authentication = new UsernamePasswordAuthenticationToken(
                user.getUsername(), null, user.getAuthorities());

        return AuthDto.builder()
                .jwtToken(tokenService.generateJwtToken(authentication))
                .refreshToken(refreshRequest.refreshToken())
                .user(refreshRequest.username())
                .expires(tokenService.getExpirationInDays())
                .build();
    }

    public void deleteRefreshToken(RefreshTokenDto refreshTokenDto) {
        tokenService.deleteRefreshToken(refreshTokenDto.refreshToken(), refreshTokenDto.username());
    }

    public User getCurrentUser(){
        String username = (String) SecurityContextHolder.getContext().getAuthentication().getPrincipal();
        return userRepository.findByUsername(username).orElseThrow(
                () -> new SpringOnlyDiveWebStatusException("User not found", HttpStatus.UNAUTHORIZED)
        );
    }

    public Boolean isUserPermitted(PermissionDto permissionRequest) {
        return permissionRequest.username().equals(getCurrentUser().getUsername());
    }
}
