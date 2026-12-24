import { instant, local, slots, type Booking } from "../bookings/booking";

export function changeDay(date: string, offset: number) {
  const day = new Date(date + "T12:00:00Z");
  day.setUTCDate(day.getUTCDate() + offset);
  return day.toISOString().slice(0, 10);
}

export function timeline(date: string, events: Booking[]) {
  const opening = Date.parse(instant(date, slots[0]));
  const quarter = 15 * 60 * 1000;
  const position = (iso: string) =>
    Math.max(0, Math.min(56, (Date.parse(iso) - opening) / quarter));
  const occupied = new Set<number>();
  const blocks = events
    .map((event) => {
      const endAt = event.finishedAt ?? event.endAt;
      const from = position(event.startAt);
      const to = position(endAt);
      for (let i = Math.floor(from); i < to; i++) occupied.add(i);
      return {
        event,
        from,
        to,
        range: local(event.startAt).time + "–" + local(endAt).time,
      };
    })
    .filter((block) => block.to > block.from);
  return { blocks, occupied };
}
