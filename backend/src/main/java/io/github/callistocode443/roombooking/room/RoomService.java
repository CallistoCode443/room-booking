package io.github.callistocode443.roombooking.room;

import io.github.callistocode443.roombooking.common.exception.ApiException;
import io.github.callistocode443.roombooking.administration.RoomPolicy;
import java.io.IOException;
import java.time.Clock;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class RoomService {
    private final RoomRepository rooms;
    private final EquipmentRepository equipment;
    private final RoomMapper mapper;
    private final RoomImages images;
    private final Clock clock;
    private final RoomPolicy policy;

    List<EquipmentView> equipment() {
        return equipment.findAllByOrderByName().stream().map(mapper::view).toList();
    }

    @Transactional
    EquipmentView saveEquipment(Long id, String name) {
        var item = id == null ? new Equipment(name) : item(id);
        if (equipment.nameTaken(name.strip(), id)) {
            throw duplicateEquipment();
        }
        if (id != null) {
            item.rename(name);
        }
        try {
            return mapper.view(equipment.saveAndFlush(item));
        } catch (DataIntegrityViolationException e) {
            throw duplicateEquipment();
        }
    }

    private ApiException duplicateEquipment() {
        return new ApiException(HttpStatus.CONFLICT, "EQUIPMENT_ALREADY_EXISTS",
                "Оборудование с таким названием уже есть.");
    }

    @Transactional
    void deleteEquipment(long id) {
        try {
            equipment.delete(item(id));
            equipment.flush();
        } catch (DataIntegrityViolationException e) {
            throw new ApiException(HttpStatus.CONFLICT, "EQUIPMENT_IN_USE",
                    "Сначала уберите оборудование из всех комнат.");
        }
    }

    private Equipment item(long id) {
        return equipment.findById(id).orElseThrow(this::missingEquipment);
    }

    private ApiException missingEquipment() {
        return new ApiException(HttpStatus.NOT_FOUND, "EQUIPMENT_NOT_FOUND", "Оборудование не найдено.");
    }

    public List<RoomView> catalog(boolean includeInactive) {
        return rooms.catalog(includeInactive).stream().map(mapper::view).toList();
    }

    RoomView details(long id, boolean admin) {
        return mapper.view(visible(id, admin));
    }

    private Room visible(long id, boolean admin) {
        return rooms.findById(id).filter(room -> admin || room.isActive())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "ROOM_NOT_FOUND", "Комната не найдена."));
    }

    private Room current(long id, Long version) {
        if (version == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR", "Укажите версию комнаты.");
        }
        Room room = rooms.lock(id).orElseThrow(() ->
                new ApiException(HttpStatus.NOT_FOUND, "ROOM_NOT_FOUND", "Комната не найдена."));
        if (room.getVersion() != version) {
            throw conflict();
        }
        return room;
    }

    private ApiException conflict() {
        return new ApiException(HttpStatus.CONFLICT, "OPTIMISTIC_LOCK_CONFLICT",
                "Комната уже изменена. Обновите страницу и повторите действие.");
    }

    @Transactional
    RoomView save(Long id, RoomDetails data) {
        var room = id == null ? new Room(clock.instant()) : current(id, data.version());
        if (id != null && data.capacity() < room.getCapacity()) {
            policy.check(id, data.capacity());
        }
        var items = equipment.findByIdInOrderByName(data.equipmentIds());
        if (items.size() != data.equipmentIds().size()) {
            throw missingEquipment();
        }
        room.edit(data, items, clock.instant());
        return persist(room);
    }

    @Transactional
    RoomView status(long id, long version, boolean active) {
        Room room = current(id, version);
        if (!active) {
            policy.check(id, null);
        }
        room.changeStatus(active, clock.instant());
        return persist(room);
    }

    record Photo(String mediaType, byte[] bytes) {}

    Photo image(long id, boolean admin) throws IOException {
        String key = visible(id, admin).getImagePath();
        if (key == null) {
            throw new ApiException(HttpStatus.NOT_FOUND, "IMAGE_NOT_FOUND", "Фотография не найдена.");
        }
        return new Photo(key.endsWith(".png") ? "image/png" : "image/jpeg", images.read(key));
    }

    @Transactional(rollbackFor = IOException.class)
    RoomView changeImage(long id, long version, MultipartFile file) throws IOException {
        Room room = current(id, version);
        room.changeImage(images.replace(room.getImagePath(), file), clock.instant());
        return persist(room);
    }

    private RoomView persist(Room room) {
        try {
            return mapper.view(rooms.saveAndFlush(room));
        } catch (OptimisticLockingFailureException e) {
            throw conflict();
        } catch (DataIntegrityViolationException e) {
            if (e.getCause() instanceof org.hibernate.exception.ConstraintViolationException violation
                    && "rooms_name_key".equals(violation.getConstraintName())) {
                throw new ApiException(HttpStatus.CONFLICT, "ROOM_ALREADY_EXISTS",
                        "Комната с таким названием уже есть.");
            }
            throw new ApiException(HttpStatus.CONFLICT, "ROOM_EQUIPMENT_CONFLICT",
                    "Состав оборудования изменился. Обновите страницу.");
        }
    }
}
