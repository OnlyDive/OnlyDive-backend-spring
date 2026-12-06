package com.onlydive.onlydive.mapper;

import com.onlydive.onlydive.dto.ImageDto;
import com.onlydive.onlydive.model.Image;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

@Mapper(componentModel = "spring")
public interface ImageMapper {

    ImageDto mapToDto(Image image);

    @Mapping(target = "id", ignore = true)
    Image mapToEntity(ImageDto dto);
}
