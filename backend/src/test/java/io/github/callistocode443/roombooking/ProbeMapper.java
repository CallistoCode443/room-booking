package io.github.callistocode443.roombooking;

import org.mapstruct.Mapper;

@Mapper
interface ProbeMapper {
    ProbeDto toDto(SchemaProbe probe);
}
