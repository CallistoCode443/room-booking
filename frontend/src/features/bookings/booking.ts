export const states = {
  SCHEDULED: "Запланирована",
  IN_PROGRESS: "Идёт сейчас",
  COMPLETED: "Завершена",
  FINISHED_EARLY: "Завершена досрочно",
  CANCELLED: "Отменена",
};
export type Booking = {
  id: number;
  roomId: number;
  roomName: string;
  organizerName: string;
  organizerId?: number;
  title: string;
  startAt: string;
  endAt: string;
  description?: string;
  participantsCount?: number;
  version?: number;
  state?: keyof typeof states;
  finishedAt?: string;
};
const office = new Intl.DateTimeFormat("sv-SE", {
  timeZone: "Europe/Moscow",
  year: "numeric",
  month: "2-digit",
  day: "2-digit",
  hour: "2-digit",
  minute: "2-digit",
  hourCycle: "h23",
});
export function local(iso: string | number) {
  const [date, time] = office.format(new Date(iso)).split(" ");
  return { date, time };
}
export function instant(date: string, time: string) {
  return date + "T" + time + ":00+03:00";
}
export const slots = Array.from({ length: 57 }, (_, i) => {
  const minutes = 480 + i * 15;
  return (
    String(Math.floor(minutes / 60)).padStart(2, "0") +
    ":" +
    String(minutes % 60).padStart(2, "0")
  );
});
export function defaults(now: number) {
  const today = local(now).date;
  const first = slots
    .slice(0, -1)
    .findIndex((time) => Date.parse(instant(today, time)) >= now);
  const date = first < 0 ? local(now + 86400000).date : today;
  const index = Math.max(0, first);
  return { date, start: slots[index], end: slots[Math.min(index + 4, 56)] };
}
