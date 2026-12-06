// Convert a Repique Room snapshot at the boundary. Source ids make an explicit re-import idempotent.
const number = v => Number(String(v ?? '').replace(',', '.')) || 0
const dayOf = ms => {
  const d = new Date(ms)
  return [d.getFullYear(), String(d.getMonth() + 1).padStart(2, '0'), String(d.getDate()).padStart(2, '0')].join('-')
}
const routineId = id => id == null ? null : 'repique-r-' + id

export function fromRepique(data, mapped = {}) {
  const custom = new Map()
  const own = new Map((data.exercises || []).map(ex => [ex.id, ex]))
  function exerciseId(ex) {
    const source = ex.ref || ex.name.trim().toLowerCase()
    const local = own.get(ex.ref)
    if (mapped[source] && !ex.variant && !local?.how && !local?.video) return mapped[source]
    const id = 'repique-ex-' + source + (ex.variant ? '-' + ex.variant : '')
    if (!custom.has(id)) custom.set(id, {
      id, n: ex.name || local?.name, custom: true, cat: ex.cardio ? 'cardio' : 'strength',
      bp: ex.cardio ? 'cardio' : 'full body', eq: local?.equipment || '', tg: local?.muscle || '',
      ...(local?.how ? { description: local.how } : {}),
      ...(local?.video || ex.video ? { url: local?.video || ex.video } : {})
    })
    return id
  }
  const kg = (weight, unit) => number(weight) * (/^lbs?$/i.test(unit || '') ? 0.45359237 : 1)
  const config = ex => ({
    id: exerciseId(ex), sets: number(ex.sets) || 1, reps: number(ex.target) || 10,
    weight: kg(ex.load, ex.unit), ...(ex.cardio ? { mode: 'cardio' } : { mode: 'reps' }),
    ...(ex.rest ? { rest: ex.rest } : {}), ...(ex.note ? { notes: ex.note } : {})
  })
  function session(w, active = false) {
    const entries = (w.entries || []).map(({ exercise: ex, series }) => {
      const sets = series.map(s => {
        const min = number(s.first), distance = number(s.second)
        return {
          ...(ex.cardio ? { min, speed: number(s.speed) || (min > 0 ? distance * 60 / min : 0) }
            : { w: kg(s.first, ex.unit), r: number(s.second) }),
          done: !active || !!s.done, ...(s.kind === 'w' ? { phase: 'warmup' } : {}),
          ...(s.kind === 'f' ? { failure: true } : {}), ...(s.rpe ? { rpe: number(s.rpe) } : {})
        }
      })
      return { ...config(ex), sets }
    })
    return {
      id: 'repique-w-' + (w.id || w.date), name: w.name, d: dayOf(w.date), routineId: routineId(w.routineId),
      start: w.date, ...(active ? {} : { end: w.date + (w.duration || 0) * 1000 }), entries,
      vol: entries.reduce((v, e) => v + e.sets.reduce((a, s) => a + (s.done && s.phase !== 'warmup' ? (s.w || 0) * (s.r || 0) : 0), 0), 0),
      notes: w.note || '', prs: []
    }
  }
  for (const ex of own.values()) if (ex.name) exerciseId({ ...ex, ref: ex.id })
  const routines = (data.routines || []).map(r => ({ id: routineId(r.id), name: r.name,
    emoji: '💪', ex: r.exercises.map(config) }))
  const workouts = (data.workouts || []).map(w => session(w))
  const active = data.draft ? session(data.draft, true) : null
  const bodyweight = [], measurements = []
  const fields = { fat: 'bodyFat', shoulders: 'shoulders', chest: 'chest', waist: 'waist', hips: 'hips' }
  const limbs = { arm: 'Braço', forearm: 'Antebraço', thigh: 'Coxa', calf: 'Panturrilha' }
  const customMeasurements = new Map()
  for (const m of data.measures || []) {
    const date = new Date(m.day * 86400000).toISOString().slice(0, 10)
    const t = new Date(date + 'T12:00:00').getTime()
    if (number(m.data.weight)) bodyweight.push({ d: date, t, w: number(m.data.weight) })
    const entry = { d: date, t, other: [] }
    for (const [key, value] of Object.entries(m.data)) {
      if (!number(value)) continue
      if (fields[key]) entry[fields[key]] = number(value)
      else if (limbs[key]) {
        const field = { id: 'repique-' + key, name: limbs[key], unit: 'cm', enabled: true }
        customMeasurements.set(key, field)
        entry.other.push({ ...field, value: number(value) })
      }
    }
    if (Object.keys(entry).length > 3 || entry.other.length) measurements.push(entry)
  }
  return { routines, workouts, customEx: [...custom.values()], active, bodyweight, measurements,
    customMeasurements: [...customMeasurements.values()], restSec: data.restSec || 90 }
}

export function mergeRepique(state, incoming) {
  for (const key of ['routines', 'workouts', 'customEx', 'bodyweight', 'measurements', 'customMeasurements']) {
    const id = row => row.id ?? row.d
    const saved = state[key] || []
    const ids = new Set(saved.map(id))
    state[key] = saved.concat(incoming[key].filter(row => !ids.has(id(row))))
  }
}
