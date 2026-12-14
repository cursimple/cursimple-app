import assert from 'node:assert/strict'
import { readFileSync } from 'node:fs'
import { test } from 'node:test'
import { cardState, decodeSchedule, encodeSchedule, FILE_LIMIT } from '../../feature-widget/harmony/entry/src/main/ets/Schedule.ts'

process.env.TZ = 'Asia/Shanghai'
const fixture = readFileSync(new URL('../../app/src/test/resources/harmony-widget.json', import.meta.url), 'utf8').trim()
const lessons = decodeSchedule(fixture)
const first = lessons[0]
const minute = 60000

test('reads the exact Android file including a moved lesson and a skipped holiday', () => {
  assert.equal(encodeSchedule(lessons), fixture)
  const state = cardState(lessons, first.start)
  assert.deepEqual(state.next, {
    title: '课堂', room: '原教室', time: '08:12:30–09:40:30', day: '9/7', live: true
  })
  assert.equal(state.remaining, 1)
  const holiday = cardState(lessons, Date.parse('2026-09-14T08:30:00+08:00'))
  assert.deepEqual(holiday.today, [])
  assert.deepEqual(holiday.next, { title: '实验', room: '研讨室', time: '10:00–11:40', day: '9/15', live: false })
})

test('start is inclusive, end is exclusive, and refresh rounds up to at least five minutes', () => {
  assert.equal(cardState(lessons, first.start - 1).next.live, false)
  assert.equal(cardState(lessons, first.start - 1).minutes, 5)
  assert.equal(cardState(lessons, first.start - 5 * minute - 1).minutes, 6)
  assert.equal(cardState(lessons, first.start).minutes, 88)
  assert.equal(cardState(lessons, first.end - 1).next.live, true)
  const after = cardState(lessons, first.end)
  assert.equal(after.next.day, '9/15')
  assert.equal(after.minutes, 0)
  assert.equal(after.remaining, 0)
})

test('an overnight class stays live until its actual end', () => {
  const midnight = Date.parse('2026-09-08T00:00:00+08:00')
  const overnight = [{ ...first, start: midnight - 30 * minute, end: midnight + 15 * minute }]
  assert.equal(cardState(overnight, midnight - 1).next.live, true)
  const after = cardState(overnight, midnight)
  assert.equal(after.remaining, 1)
  assert.equal(after.next.live, true)
  assert.equal(after.next.time, '23:30–00:15')
  assert.equal(after.minutes, 15)
  assert.equal(cardState(overnight, midnight + 15 * minute).remaining, 0)
})

test('sorts overlapping lessons and shows three rows with an accurate total', () => {
  const rows = [4, 2, 0, 1, 3].map(offset => ({
    ...first, start: first.start + offset * 15 * minute, title: `课${offset}`
  }))
  const sorted = decodeSchedule(encodeSchedule(rows))
  const state = cardState(sorted, first.start + 20 * minute)
  assert.deepEqual(state.today.map(row => row.title), ['课0', '课1', '课2'])
  assert.deepEqual(state.today.map(row => row.live), [true, true, false])
  assert.equal(state.remaining, 5)
  assert.equal(state.minutes, 10)
})

test('distinguishes an empty widget from a finished timetable', () => {
  const done = cardState(lessons, lessons[1].end)
  assert.equal(done.next.title, '')
  assert.equal(done.loaded, true)
  assert.equal(done.minutes, 0)
  assert.equal(cardState([], first.start).loaded, false)
})

test('strips private fields and clips long card labels without splitting a surrogate pair', () => {
  const title = '课'.repeat(95) + '📖'
  const cleaned = decodeSchedule(encodeSchedule([{ ...first, title, teacher: 'private', token: 'secret' }]))
  assert.deepEqual(cleaned, [{ ...first, title }])
  assert.equal(cardState(cleaned, first.start).next.title, '课'.repeat(95))
})

test('rejects malformed and oversized files without keeping a partial schedule', () => {
  for (const value of ['{', 'null', '{}', encodeSchedule([]), fixture.replace('v1', 'v2'), ' '.repeat(FILE_LIMIT) + fixture]) {
    assert.throws(() => decodeSchedule(value))
  }
  for (const invalid of [null, { title: ' ' }, { location: 1 }, { start: -1 }, { end: first.start },
    { start: '123' }, { start: 0.1 }, { end: Number.MAX_SAFE_INTEGER }]) {
    assert.throws(() => decodeSchedule(encodeSchedule([first, invalid === null ? null : { ...first, ...invalid }])))
  }
})
