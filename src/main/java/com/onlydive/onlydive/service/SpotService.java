package com.onlydive.onlydive.service;

import org.springframework.http.HttpStatus;
import com.onlydive.onlydive.exceptions.SpringOnlyDiveWebStatusException;
import com.onlydive.onlydive.dto.SpotDto;
import com.onlydive.onlydive.exceptions.SpringOnlyDiveException;
import com.onlydive.onlydive.mapper.SpotMapper;
import com.onlydive.onlydive.model.Spot;
import com.onlydive.onlydive.model.User;
import com.onlydive.onlydive.repository.SpotRepository;
import lombok.AllArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

@Service
@Transactional
@AllArgsConstructor
public class SpotService {
    private final SpotRepository spotRepository;
    private final SpotMapper spotMapper;
    private final AuthService authService;
    private final SpotLookupService spotLookupService;

    public SpotDto createSpot(SpotDto spotDto) {
        User user =  authService.getCurrentUser();
        checkOnWater(spotDto);

        Spot spot = spotMapper.mapToSpot(spotDto,user);
        spot.setCreationDate(Instant.now());
        spot.setUuid(UUID.randomUUID());

        spotRepository.save(spot);

        return spotMapper.mapToResponse(spot);
    }

    public SpotDto getSpotDtoByUuid(UUID uuid) {
        return spotMapper.mapToResponse(getSpotByUuid(uuid));
    }

    public Spot getSpotByUuid(UUID uuid) {
        return spotRepository.findByUuid(uuid).orElseThrow(
                () -> new SpringOnlyDiveWebStatusException("Spot with uuid " + uuid + " not found", HttpStatus.NOT_FOUND)
        );
    }

    public List<SpotDto> getAllSpots() {
        return spotRepository.findAll()
                .stream()
                .map(spotMapper::mapToResponse)
                .toList();
    }

    public void deleteSpotByUuid(UUID uuid) {
        Spot spot = getSpotByUuid(uuid);
        checkCreator(spot, "Only the creator can delete this spot");
        spotRepository.delete(spot);
    }

    public SpotDto updateSpot(UUID uuid, SpotDto spotDto) {
        Spot spot = getSpotByUuid(uuid);
        checkCreator(spot, "Only the creator can edit this spot");
        if (!Objects.equals(spot.getLatitude(), spotDto.latitude()) || !Objects.equals(spot.getLongitude(), spotDto.longitude()))
            checkOnWater(spotDto);
        spotMapper.updateSpot(spotDto, spot);
        spot.setName(spot.getName().trim());
        return spotMapper.mapToResponse(spotRepository.save(spot));
    }

    /** a dive spot must be on or next to water; when the map data cannot be checked the spot is allowed */
    private void checkOnWater(SpotDto spotDto) {
        if (Boolean.FALSE.equals(spotLookupService.lookup(spotDto.latitude(), spotDto.longitude()).onWater()))
            throw new SpringOnlyDiveWebStatusException("A dive spot has to be on or next to water", HttpStatus.BAD_REQUEST);
    }

    private void checkCreator(Spot spot, String message) {
        if (spot.getCreator() == null
                || !spot.getCreator().getUsername().equals(authService.getCurrentUser().getUsername()))
            throw new SpringOnlyDiveWebStatusException(message, HttpStatus.FORBIDDEN);
    }
}
