package com.onlydive.onlydive.mapper;

import com.onlydive.onlydive.dto.SpotDto;
import com.onlydive.onlydive.model.Spot;
import com.onlydive.onlydive.model.SpotComment;
import com.onlydive.onlydive.model.User;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.MappingTarget;

import java.util.List;

@Mapper(componentModel = "spring")
public interface SpotMapper {

    @Mapping(target = "uuid", source = "spot.uuid")
    @Mapping(target = "id", ignore = true)
    @Mapping(target = "name",source = "spot.name")
    @Mapping(target = "latitude",source = "spot.latitude")
    @Mapping(target = "longitude",source = "spot.longitude")
    @Mapping(target = "comments",ignore = true)
    @Mapping(target = "creator",source = "user")
    Spot mapToSpot(SpotDto spot, User user);

    @Mapping(target = "commentCount",expression = "java(countComments(spot))")
    @Mapping(target = "creatorUsername",source = "creator.username")
    SpotDto mapToResponse(Spot spot);


    /** copies the editable fields (name, position, details) onto an existing spot */
    @Mapping(target = "id", ignore = true)
    @Mapping(target = "uuid", ignore = true)
    @Mapping(target = "comments", ignore = true)
    @Mapping(target = "creator", ignore = true)
    @Mapping(target = "creationDate", ignore = true)
    void updateSpot(SpotDto source, @MappingTarget Spot spot);

    default Long countComments(Spot spot){
        List<SpotComment> comments = spot.getComments();
        if (comments == null)
            return 0L;
        return (long) comments.size();
    }

}
