import assert from 'node:assert/strict'
import fs from 'node:fs/promises'
import { createRequire } from 'node:module'
const ts=createRequire(import.meta.url)('../frontend/node_modules/typescript')
const source=await fs.readFile(new URL('../frontend/src/schedule.ts',import.meta.url),'utf8')
const js=ts.transpileModule(source,{compilerOptions:{target:ts.ScriptTarget.ES2022,module:ts.ModuleKind.ESNext}}).outputText
const {scheduleEntries,weekDates,overlaps,courseTone}=await import('data:text/javascript;base64,'+Buffer.from(js).toString('base64'))
const week='2026-11-30',now=Date.parse('2026-12-03T09:00:00+08:00')
const profile={weekStart:week,busy:[{weekday:4,startMinute:480,endMinute:540,kind:'COURSE',label:'大学英语'},{weekday:7,startMinute:1380,endMinute:1440,kind:'PERSONAL',label:'周末整理'}]}
assert.deepEqual(weekDates(week),['2026-11-30','2026-12-01','2026-12-02','2026-12-03','2026-12-04','2026-12-05','2026-12-06'])
const rows=scheduleEntries(profile,week,now)
assert.equal(rows[0].startsAt,'2026-12-03T00:00:00.000Z');assert.equal(rows[0].live,false)
assert.equal(rows[1].endsAt,'2026-12-06T16:00:00.000Z');assert.equal(rows[1].kind,'personal')
assert.equal(rows[1].week,week);assert.equal(rows[1].index,1)
assert.deepEqual(scheduleEntries({...profile,weekStart:null},week,now),[])
assert.deepEqual(scheduleEntries(profile,'2026-12-07',now),[])
assert(!overlaps(rows[0],{startsAt:rows[0].endsAt,endsAt:'2026-12-03T02:00:00Z'}),'Adjacent intervals do not overlap')
assert(overlaps(rows[0],{startsAt:'2026-12-03T00:30:00Z',endsAt:'2026-12-03T02:00:00Z'}))
assert.equal(courseTone('大学英语'),courseTone(' 大学英语 '))
assert.equal(rows[0].kind,'course');assert.notEqual(rows[0].id,rows[1].id)
console.log('PASS: week/date conversion, next-midnight end, unconfirmed weeks, ended courses, overlap boundaries and stable course colors')
