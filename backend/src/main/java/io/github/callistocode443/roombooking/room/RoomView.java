package io.github.callistocode443.roombooking.room;

import java.util.List;

record RoomView(long id, String name, int capacity, int floor, String location, String description,
        List<EquipmentView> equipment, boolean active, boolean hasImage, long version) {}
