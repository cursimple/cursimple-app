export const FILE_LIMIT = 1024 * 1024
const FORMAT = 'cursimple.widget.v1'

export interface Lesson {
  title: string
  location: string
  start: number
  end: number
}

interface WidgetFile {
  format: string
  lessons: Lesson[]
}

export interface CardRow {
  title: string
  room: string
  time: string
  day: string
  live: boolean
}

export interface CardState {
  loaded: boolean
  next: CardRow
  today: CardRow[]
  remaining: number
  minutes: number
}

export function decodeSchedule(text: string): Lesson[] {
  if (text.length > FILE_LIMIT) throw new Error('size')
  const file = JSON.parse(text) as WidgetFile
  if (!file || file.format !== FORMAT || !Array.isArray(file.lessons) || file.lessons.length === 0) {
    throw new Error('format')
  }
  const lessons: Lesson[] = []
  for (const lesson of file.lessons) {
    if (!lesson || typeof lesson.title !== 'string' || !lesson.title.trim() ||
      typeof lesson.location !== 'string' || !Number.isSafeInteger(lesson.start) ||
      !Number.isSafeInteger(lesson.end) || lesson.start < 0 || lesson.end > 8640000000000000 ||
      lesson.end <= lesson.start) throw new Error('lesson')
    lessons.push({
      title: lesson.title.trim(),
      location: lesson.location.trim(),
      start: lesson.start,
      end: lesson.end
    })
  }
  return lessons.sort((first: Lesson, second: Lesson) => first.start - second.start)
}

export function encodeSchedule(lessons: Lesson[]): string {
  const file: WidgetFile = { format: FORMAT, lessons: lessons }
  return JSON.stringify(file)
}

function clock(time: Date): string {
  const hours = time.getHours().toString().padStart(2, '0')
  const minutes = time.getMinutes().toString().padStart(2, '0')
  const seconds = time.getSeconds()
  return seconds === 0 ? `${hours}:${minutes}` : `${hours}:${minutes}:${seconds.toString().padStart(2, '0')}`
}

function shortText(text: string): string {
  const last = text.charCodeAt(95)
  return text.slice(0, last >= 0xD800 && last <= 0xDBFF ? 95 : 96)
}

export function cardRow(lesson: Lesson, now: number): CardRow {
  const start = new Date(lesson.start)
  const end = new Date(lesson.end)
  return {
    title: shortText(lesson.title),
    room: shortText(lesson.location),
    time: `${clock(start)}–${clock(end)}`,
    day: `${start.getMonth() + 1}/${start.getDate()}`,
    live: lesson.start <= now && now < lesson.end
  }
}

export function cardState(lessons: Lesson[], now: number): CardState {
  const date = new Date(now)
  const tomorrow = new Date(date.getFullYear(), date.getMonth(), date.getDate() + 1).getTime()
  let boundary = tomorrow
  let next: CardRow = { title: '', room: '', time: '', day: '', live: false }
  const today: CardRow[] = []
  let remaining = 0
  for (const lesson of lessons) {
    if (lesson.end <= now) continue
    if (next.title === '') next = cardRow(lesson, now)
    if (lesson.start >= tomorrow) break
    if (today.length < 3) today.push(remaining === 0 ? next : cardRow(lesson, now))
    remaining++
    boundary = Math.min(boundary, lesson.start > now ? lesson.start : lesson.end)
  }
  return {
    loaded: lessons.length > 0,
    next: next,
    today: today,
    remaining: remaining,
    minutes: boundary === tomorrow ? 0 : Math.max(5, Math.ceil((boundary - now) / 60000))
  }
}
