package com.onlydive.onlydive.mapper;

import com.onlydive.onlydive.dto.SpotCommentDto;
import com.onlydive.onlydive.model.Spot;
import com.onlydive.onlydive.model.SpotComment;
import com.onlydive.onlydive.model.User;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;


@Mapper(componentModel = "spring", uses = {ImageMapper.class})
public interface SpotCommentMapper {

    @Mapping(target = "uuid", source = "request.uuid")
    @Mapping(target = "id", ignore = true)
    @Mapping(target = "name",source = "request.name")
    @Mapping(target = "description",source = "request.description")
    @Mapping(target = "images", ignore = true)
    @Mapping(target = "creationDate", source = "request.creationDate")
    SpotComment mapToSpotComment(SpotCommentDto request, Spot spot, User user);

    @Mapping(target = "spotUuid", source = "spotComment.spot.uuid")
    @Mapping(target = "username", source = "spotComment.user.username")
    @Mapping(target = "userAvatarUuid", source = "spotComment.user.avatar.uuid")
    SpotCommentDto mapToSpotCommentResponse(SpotComment spotComment);
}
