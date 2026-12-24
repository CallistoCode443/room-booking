import { describe, it, expect } from "vitest";
import { defaults, instant, local, slots } from "./booking";
describe("Время офиса", () => {
  it("строит четверти часа от открытия до закрытия", () => {
    expect(slots).toHaveLength(57);
    expect(slots[0]).toBe("08:00");
    expect(slots.at(-1)).toBe("22:00");
  });
  it("учитывает московскую дату и полночь", () => {
    expect(local("2026-03-31T21:15:00Z")).toEqual({
      date: "2026-04-01",
      time: "00:15",
    });
    expect(Date.parse(instant("2026-04-01", "08:00"))).toBe(
      Date.parse("2026-04-01T05:00:00Z"),
    );
  });
  it("предлагает ближайший интервал и переносит на завтра после последнего", () => {
    expect(defaults(Date.parse("2026-04-01T21:44:00+03:00"))).toEqual({
      date: "2026-04-01",
      start: "21:45",
      end: "22:00",
    });
    expect(defaults(Date.parse("2026-04-01T21:46:00+03:00"))).toEqual({
      date: "2026-04-02",
      start: "08:00",
      end: "09:00",
    });
  });
});
