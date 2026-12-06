package com.onlydive.onlydive.controller;

import com.onlydive.onlydive.dto.SpotDto;
import com.onlydive.onlydive.dto.SpotLookupDto;
import com.onlydive.onlydive.dto.WaterTemperatureDto;
import com.onlydive.onlydive.service.SpotLookupService;
import com.onlydive.onlydive.service.WaterTemperatureService;
import com.onlydive.onlydive.service.SpotService;
import com.onlydive.onlydive.validator.GroupsValidator;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

import static org.springframework.http.ResponseEntity.status;

@RestController
@RequiredArgsConstructor
@RequestMapping("/spot")
@Slf4j
@Validated
public class SpotController {

    private final SpotService spotService;
    private final SpotLookupService spotLookupService;
    private final WaterTemperatureService waterTemperatureService;

    @PostMapping("/create")
    public ResponseEntity<SpotDto> createSpot(@Validated(GroupsValidator.CreateSpot.class) @RequestBody SpotDto spotDto){
        return status(HttpStatus.CREATED).body(spotService.createSpot(spotDto));
    }

    @GetMapping("/get/{uuid}")
    public ResponseEntity<SpotDto> getSpotById(@PathVariable UUID uuid){
        return status(HttpStatus.OK).body(spotService.getSpotDtoByUuid(uuid));
    }

    @GetMapping("/get/all")
    public ResponseEntity<List<SpotDto>> getAllSpots(){
        return status(HttpStatus.OK).body(spotService.getAllSpots());
    }


    @PutMapping("/update/{uuid}")
    public ResponseEntity<SpotDto> updateSpot(@PathVariable UUID uuid,
                                              @Validated(GroupsValidator.UpdateSpot.class) @RequestBody SpotDto spotDto){
        return status(HttpStatus.OK).body(spotService.updateSpot(uuid, spotDto));
    }

    /** suggested details for a point on the map (OpenStreetMap + Wikidata) */
    @GetMapping("/lookup")
    public ResponseEntity<SpotLookupDto> lookup(@RequestParam double lat, @RequestParam double lng){
        return status(HttpStatus.OK).body(spotLookupService.lookup(lat, lng));
    }

    /** current water temperature near the spot (IMGW for fresh water, Open-Meteo for the sea) */
    @GetMapping("/water-temperature/{uuid}")
    public ResponseEntity<WaterTemperatureDto> waterTemperature(@PathVariable UUID uuid){
        return status(HttpStatus.OK).body(waterTemperatureService.forSpot(spotService.getSpotByUuid(uuid)));
    }

    @DeleteMapping("/delete/{uuid}")
    public ResponseEntity<String> deleteSpotByUuid(@PathVariable UUID uuid){
        spotService.deleteSpotByUuid(uuid);
        return status(HttpStatus.NO_CONTENT).body("Deleted spot");
    }

}
