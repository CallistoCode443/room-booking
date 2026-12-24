import { expect, it } from "vitest";
import { instant } from "../bookings/booking";
import { changeDay, timeline } from "./schedule";
const date = "2026-03-31";
const at = (time: string) => instant(date, time);
const meeting = {
  id: 1,
  title: "План",
  roomId: 1,
  roomName: "Нева",
  organizerName: "Анна",
  startAt: at("08:00"),
  endAt: at("08:15"),
};
it("сохраняет московскую дату при переходе через месяц и год", () => {
  expect(changeDay(date, 1)).toBe("2026-04-01");
  expect(changeDay("2027-01-01", -1)).toBe("2026-12-31");
});
it("оставляет смежные четверти свободными и учитывает последнюю ячейку", () => {
  const day = timeline(date, [
    meeting,
    { ...meeting, startAt: at("14:00"), endAt: at("22:00") },
  ]);
  expect(day.occupied.size).toBe(33);
  expect(day.occupied.has(0)).toBe(true);
  expect(day.occupied.has(1)).toBe(false);
  expect(day.occupied.has(55)).toBe(true);
  expect(day.blocks[1].to).toBe(56);
});
it("сокращает блок до фактической минуты завершения", () => {
  const day = timeline(date, [
    {
      ...meeting,
      startAt: at("10:00"),
      endAt: at("12:00"),
      finishedAt: at("10:47"),
    },
  ]);
  expect(day.blocks[0].to).toBeCloseTo(11 + 2 / 15);
  expect(day.occupied.has(11)).toBe(true);
  expect(day.occupied.has(12)).toBe(false);
});
