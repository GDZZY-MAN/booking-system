import assert from 'node:assert/strict'
import fs from 'node:fs/promises'
import {createRequire} from 'node:module'
const ts=createRequire(import.meta.url)('../frontend/node_modules/typescript')
const code=ts.transpileModule(await fs.readFile(new URL('../frontend/src/timeline.ts',import.meta.url),'utf8'),{compilerOptions:{target:ts.ScriptTarget.ES2022,module:ts.ModuleKind.ESNext}}).outputText
const {layoutDay,timelineRange}=await import('data:text/javascript;base64,'+Buffer.from(code).toString('base64'))
const course=(id,weekday,startMinute,endMinute)=>({id,weekday,startMinute,endMinute,label:'安排'+id})
const items=[course(0,1,490,585),course(1,1,615,710),course(2,2,870,965)]
assert.equal(layoutDay(items,1).length,2)
assert.equal(layoutDay(items,6).length,0)
assert.deepEqual(timelineRange(items).ticks.slice(0,3),[480,540,600])
assert.equal(timelineRange(items).end,1320)
assert.equal(layoutDay([...items,{...course(3,1,990,1085),excluded:true},{...course(4,1,1170,null)}],1).length,2)
const overlap=layoutDay([course(0,1,540,660),course(1,1,570,600),course(2,1,600,640),course(3,1,660,720)],1)
assert.equal(overlap[0].lanes,2);assert.equal(overlap[1].lanes,2);assert.equal(overlap[2].lane,1);assert.equal(overlap[3].lanes,1)
assert.equal(timelineRange([course(0,1,420,1440)]).start,420)
assert.equal(timelineRange([course(0,1,420,1440)]).end,1440)
console.log('PASS: empty days, hour axis, excluded and uncertain times, overnight boundary and overlapping arrangements.')
