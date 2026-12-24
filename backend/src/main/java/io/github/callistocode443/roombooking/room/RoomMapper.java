package io.github.callistocode443.roombooking.room;

import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

@Mapper
interface RoomMapper {
    EquipmentView view(Equipment equipment);

    @Mapping(target = "hasImage", expression = "java(room.getImagePath() != null)")
    RoomView view(Room room);
}
