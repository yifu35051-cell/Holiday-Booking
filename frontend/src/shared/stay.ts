import type { StayInput } from '@/api/types'
import { day } from './format'
import suite from '@/assets/suite.avif'
import courtyard from '@/assets/courtyard.avif'
import family from '@/assets/family.avif'
import classic from '@/assets/classic.avif'

export function roomImage(name: string) {
  if (/套房|景观|suite/i.test(name)) return suite
  if (/家庭|亲子|family/i.test(name)) return family
  if (/庭院|园景|garden/i.test(name)) return courtyard
  return classic
}

export function defaultStay(): StayInput {
  return {
    checkIn: day(7),
    checkOut: day(9),
    rooms: [{ roomTypeId: '', rooms: 1, guestsPerRoom: 2 }],
  }
}

export function nextDate(date: string) {
  if (!date) return day(1)
  const next = new Date(date + 'T00:00:00Z')
  next.setUTCDate(next.getUTCDate() + 1)
  return next.toISOString().slice(0, 10)
}

// The public search and customer portal share only dates and room choices.
let draft: StayInput | undefined
export function saveStay(stay: StayInput) {
  draft = {
    checkIn: stay.checkIn,
    checkOut: stay.checkOut,
    rooms: stay.rooms.map((room) => ({ ...room })),
  }
}
export function takeStay() {
  const saved = draft
  draft = undefined
  return saved
}
