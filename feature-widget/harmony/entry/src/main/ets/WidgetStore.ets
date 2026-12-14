import { fileIo as fs } from '@kit.CoreFileKit'
import { formBindingData, formProvider } from '@kit.FormKit'
import { util } from '@kit.ArkTS'
import { CardState, Lesson, cardState, decodeSchedule, encodeSchedule, FILE_LIMIT } from './Schedule'

const DATA = '/schedule.json'
const PREFIX = 'course-form-'

export function readSchedule(directory: string): Lesson[] {
  const path = directory + DATA
  if (!fs.accessSync(path)) return []
  const size = fs.statSync(path).size
  if (size < 1 || size > FILE_LIMIT) throw new Error('size')
  return decodeSchedule(fs.readTextSync(path, { length: size }))
}

export async function importFile(uri: string): Promise<Lesson[]> {
  const file = await fs.open(uri, fs.OpenMode.READ_ONLY)
  try {
    const info = await fs.stat(file.fd)
    if (info.size < 1 || info.size > FILE_LIMIT) throw new Error('size')
    const bytes = new ArrayBuffer(info.size)
    const read = await fs.read(file.fd, bytes)
    if (read !== info.size) throw new Error('read')
    return decodeSchedule(util.TextDecoder.create('utf-8', { fatal: true }).decodeToString(new Uint8Array(bytes)))
  } finally {
    await fs.close(file)
  }
}

export function saveSchedule(directory: string, lessons: Lesson[]): void {
  const path = directory + DATA
  if (lessons.length === 0) {
    if (fs.accessSync(path)) fs.unlinkSync(path)
    return
  }
  const text = encodeSchedule(lessons)
  const staging = path + '.tmp'
  try {
    const file = fs.openSync(staging, fs.OpenMode.CREATE | fs.OpenMode.WRITE_ONLY | fs.OpenMode.TRUNC)
    try {
      const bytes = fs.writeSync(file.fd, text)
      if (bytes > FILE_LIMIT) throw new Error('size')
    } finally {
      fs.closeSync(file)
    }
    if (fs.readTextSync(staging) !== text) throw new Error('write')
    fs.renameSync(staging, path)
  } finally {
    if (fs.accessSync(staging)) fs.unlinkSync(staging)
  }
}

export function trackCard(directory: string, id: string, added: boolean): void {
  if (!/^[1-9][0-9]*$/.test(id)) return
  const path = `${directory}/${PREFIX}${id}`
  try {
    if (added) {
      fs.closeSync(fs.openSync(path, fs.OpenMode.CREATE | fs.OpenMode.WRITE_ONLY))
    } else if (fs.accessSync(path)) {
      fs.unlinkSync(path)
    }
  } catch {
    console.warn('Could not record widget change')
  }
}

export async function scheduleRefresh(id: string, minutes: number): Promise<void> {
  if (minutes === 0 || !/^[1-9][0-9]*$/.test(id)) return
  try {
    await formProvider.setFormNextRefreshTime(id, minutes)
  } catch {
    console.warn('Card refresh deferred')
  }
}

export async function updateCard(id: string, state: CardState): Promise<void> {
  await formProvider.updateForm(id, formBindingData.createFormBindingData(state))
  await scheduleRefresh(id, state.minutes)
}

export async function refreshCards(directory: string, lessons: Lesson[]): Promise<number> {
  const state = cardState(lessons, Date.now())
  const ids = fs.listFileSync(directory).filter((name: string) => /^course-form-[1-9][0-9]*$/.test(name))
  const updates = await Promise.all(ids.map(async (name: string): Promise<boolean> => {
    try {
      await updateCard(name.slice(PREFIX.length), state)
      return true
    } catch {
      return false
    }
  }))
  if (updates.includes(false)) throw new Error('refresh')
  return updates.length
}
