package com.onlydive.onlydive.mapper;

import com.onlydive.onlydive.dto.UserDto;
import com.onlydive.onlydive.model.User;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

@Mapper(componentModel = "spring")
public interface UserMapper {

    @Mapping(target = "avatarUuid", source = "avatar.uuid")
    @Mapping(target = "coverUuid", source = "cover.uuid")
    UserDto mapToResponse(User user);
}
