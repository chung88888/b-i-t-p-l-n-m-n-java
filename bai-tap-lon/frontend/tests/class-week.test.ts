import { describe, expect, it } from 'vitest'
import { classWeek, shiftClassDate } from '../src/pages/booking/classWeekDates'
import { vietnamDate } from '../src/services/clubTime'

describe('Tuần lớp tập theo giờ Việt Nam', () => {
  it('lấy thứ Hai đến hết Chủ nhật khi tuần đi qua hai năm', () => {
    expect(classWeek('2027-01-01')).toEqual({
      days: ['2026-12-28', '2026-12-29', '2026-12-30', '2026-12-31', '2027-01-01', '2027-01-02', '2027-01-03'],
      from: '2026-12-27T17:00:00.000Z',
      to: '2027-01-03T17:00:00.000Z',
    })
  })

  it('mở tuần mới tại 00:00 thứ Hai tại Việt Nam', () => {
    const sunday = vietnamDate(new Date('2026-12-13T16:59:59Z'))
    const monday = vietnamDate(new Date('2026-12-13T17:00:00Z'))
    expect(classWeek(sunday).days[0]).toBe('2026-12-07')
    expect(classWeek(monday).days[0]).toBe('2026-12-14')
    expect(shiftClassDate(monday, -7)).toBe('2026-12-07')
    expect(shiftClassDate(monday, 7)).toBe('2026-12-21')
  })
})
