package io.github.callistocode443.roombooking.demo;

import io.github.callistocode443.roombooking.user.UserService;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
@Profile("demo")
@Order(2)
public class DemoInitializer implements ApplicationRunner {
    private final JdbcTemplate db;
    private final UserService users;
    private final Clock clock;
    private final String password;

    DemoInitializer(JdbcTemplate db, UserService users, Clock clock, @Value("${DEMO_PASSWORD:}") String password) {
        this.db = db;
        this.users = users;
        this.clock = clock;
        this.password = password;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        // После первого администратора заполняем только пустой каталог и базу без сотрудников.
        db.execute("LOCK TABLE users IN SHARE ROW EXCLUSIVE MODE");
        if (db.queryForObject("""
                SELECT (SELECT COUNT(*) FROM users) <> 1
                    OR EXISTS (SELECT FROM rooms) OR EXISTS (SELECT FROM equipment)
                """, Boolean.class)) {
            return;
        }
        if (password.isBlank()) {
            throw new IllegalStateException("Set DEMO_PASSWORD for demo initialization");
        }
        long anna = users.register("anna@example.test", password, "Анна", "Орлова").id();
        long ivan = users.register("ivan@example.test", password, "Иван", "Волков").id();
        long board = equipment("Доска");
        long screen = equipment("Экран");
        long camera = equipment("Видеосвязь");
        long projector = equipment("Проектор");
        long oka = room("Ока", 4, 1, "У библиотеки", board);
        long neva = room("Нева", 8, 2, "Напротив лифта", board, screen, camera);
        long don = room("Дон", 12, 2, "Восточное крыло", screen, projector);
        long volga = room("Волга", 20, 3, "Конференц-зал", board, screen, camera, projector);

        var today = LocalDate.now(clock);
        var yesterday = today.minusDays(1);
        meeting(neva, anna, "Стратегическая сессия", yesterday, 9, 7, null, false);
        meeting(oka, ivan, "Разбор макетов", yesterday, 10, 2, yesterday.atTime(10, 47), false);
        meeting(don, ivan, "Обзор продукта", yesterday, 14, 1, null, false);
        meeting(volga, anna, "Перенесённая встреча", yesterday, 17, 1, null, true);

        long[] rooms = {oka, neva, don, volga};
        String[] topics = {"Планирование", "Обзор прототипа", "Обучение", "Презентация",
                "Интервью", "Разбор задач", "Ретроспектива"};
        for (int i = 0; i < topics.length; i++) {
            meeting(rooms[i % rooms.length], i % 2 == 0 ? anna : ivan, topics[i], today, 8 + 2 * i, 2, null, false);
        }
        meeting(neva, anna, "Встреча команды", today.plusDays(1), 11, 1, null, false);
        meeting(volga, ivan, "Демонстрация проекта", today.plusDays(7), 14, 1, null, false);
    }

    private long equipment(String name) {
        return db.queryForObject("INSERT INTO equipment (name) VALUES (?) RETURNING id", Long.class, name);
    }

    private long room(String name, int capacity, int floor, String location, long... equipment) {
        long id = db.queryForObject("""
                INSERT INTO rooms (name, capacity, floor, location, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, ?) RETURNING id
                """, Long.class, name, capacity, floor, location, Timestamp.from(clock.instant()),
                Timestamp.from(clock.instant()));
        for (long item : equipment) {
            db.update("INSERT INTO room_equipment (room_id, equipment_id) VALUES (?, ?)", id, item);
        }
        return id;
    }

    private Timestamp timestamp(LocalDateTime local) {
        return Timestamp.from(local.atZone(clock.getZone()).toInstant());
    }

    private void meeting(long room, long owner, String title, LocalDate date, int hour, int hours,
                         LocalDateTime finished, boolean cancelled) {
        var start = date.atTime(hour, 0);
        var created = timestamp(date.minusDays(8).atTime(12, 0));
        var cancellation = cancelled ? timestamp(start.minusHours(1)) : null;
        var finish = finished == null ? null : timestamp(finished);
        db.update("""
                INSERT INTO bookings (room_id, organizer_id, title, start_at, end_at, finished_at, status,
                                      cancelled_at, cancelled_by, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """, room, owner, title, timestamp(start), timestamp(start.plusHours(hours)), finish,
                cancelled ? "CANCELLED" : "ACTIVE", cancellation, cancelled ? owner : null, created,
                cancelled ? cancellation : finish == null ? created : finish);
    }
}
