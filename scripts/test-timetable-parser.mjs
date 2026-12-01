import assert from 'node:assert/strict'
import fs from 'node:fs/promises'
import {createRequire} from 'node:module'
const require=createRequire(import.meta.url)
const ts=require('../frontend/node_modules/typescript')
const source=await fs.readFile(new URL('../frontend/src/timetableParser.ts',import.meta.url),'utf8')
const js=ts.transpileModule(source,{compilerOptions:{target:ts.ScriptTarget.ES2022,module:ts.ModuleKind.ESNext}}).outputText
const {parseTimetable}=await import('data:text/javascript;base64,'+Buffer.from(js).toString('base64'))
const line=(text,x,y)=>({text,confidence:.99,box:[[x-15,y-7],[x+15,y-7],[x+15,y+7],[x-15,y+7]]})
const headers=['二','三','四','五','六','日'].map((name,i)=>line(name,232+i*108,60))
const fixture={width:822,height:1174,lines:[...headers,line('08:10',30,183),line('08:55',30,201),line('09:00',30,292),line('09:45',30,311),line('10:15',30,426),line('11:00',30,445),line('11:05',30,537),line('11:50',30,554),line('经济数学',121,152),line('X1',88,182),line('@演示教学楼',118,212),line('402(多)',104,232),line('演示老师',101,317),line('政治经济',121,374),line('学',88,402),line('@演示教学楼',118,433),line('演示老师',100,528)],regions:[[71,129,174,337],[71,350,174,546]]}
const parsed=parseTimetable(fixture)
assert.equal(parsed.courses[0].label,'经济数学');assert.equal(parsed.courses[0].weekday,1)
assert.equal(parsed.courses[0].startMinute,490);assert.equal(parsed.courses[0].endMinute,585)
assert.equal(parsed.courses[1].label,'政治经济学');assert.equal(parsed.courses[1].startMinute,615);assert.equal(parsed.courses[1].endMinute,710)
assert.deepEqual(parsed.courses[0].warnings,[])
const plain=parseTimetable({...fixture,lines:[...fixture.lines,line('计算机',340,435)]})
assert(plain.courses.some(c=>c.label==='计算机'&&c.weekday===3&&c.warnings.some(w=>w.includes('边界'))))
const corrected=parseTimetable(fixture,[{startMinute:480,endMinute:525},{startMinute:535,endMinute:580},{startMinute:600,endMinute:645},{startMinute:655,endMinute:700}])
assert.equal(corrected.courses[0].startMinute,480);assert.equal(corrected.courses[0].endMinute,580)
const missing=parseTimetable({...fixture,lines:fixture.lines.filter(l=>!l.text.includes(':'))})
assert.equal(missing.courses[0].startMinute,null);assert(missing.courses[0].warnings.length)
const later=parseTimetable({...fixture,lines:[...fixture.lines,line('1周后',102,853),line('大学英语',110,882),line('@演示教室',122,943)]})
assert(later.courses.some(c=>c.excluded&&c.weekday===1&&c.label==='大学英语'))
const crop=parseTimetable({...fixture,regions:[[71,1047,174,1165]],lines:[...fixture.lines,line('19:30',31,1102),line('20:15',31,1120),line('经济史',109,1072),line('@演示教室',119,1103)]})
assert.equal(crop.courses[0].startMinute,1170);assert.equal(crop.courses[0].endMinute,null);assert(crop.courses[0].warnings.some(w=>w.includes('截断')))
if(process.argv[2]){const actual=parseTimetable(JSON.parse(await fs.readFile(process.argv[2],'utf8')));const monday=actual.courses.filter(c=>c.weekday===1&&!c.excluded);assert(monday.some(c=>c.label==='经济数学'&&c.startMinute===490&&c.endMinute===585));assert(monday.some(c=>c.label==='政治经济学'&&c.startMinute===615&&c.endMinute===710));assert.equal(actual.courses.filter(c=>c.excluded).length,2);assert(actual.courses.every(c=>!c.label.includes('@')&&!c.label.includes('08:10')));console.log(JSON.stringify(actual.courses.map(({box,...course})=>course),null,2))}
console.log('PASS: time axis, actual weekdays, merged courses, clean names, next-week exclusion, unknown times and cropped ends.')
