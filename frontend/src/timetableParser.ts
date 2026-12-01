export interface OcrLine { text: string; confidence: number; box: number[][] }
export interface OcrResult { lines: OcrLine[]; regions: number[][]; width: number; height: number }
export interface CourseDraft { weekday: number; label: string; startMinute: number | null; endMinute: number | null; box: number[]; warnings: string[]; excluded: boolean }
export interface LessonTime { startMinute: number; endMinute: number; y: number }
export interface ParsedTimetable { courses: CourseDraft[]; times: LessonTime[]; dayCenters: number[]; warnings: string[] }
const normalize = (s: string) => s.normalize('NFKC').replace(/\s+/g, '')
export function parseTimetable(data: OcrResult, manualTimes?: { startMinute: number; endMinute: number }[]): ParsedTimetable {
  const points = data.lines.filter(l=>l.box.length>=4).map(l=>({ ...l, text:normalize(l.text), x:l.box.reduce((s,p)=>s+p[0]!,0)/l.box.length, y:l.box.reduce((s,p)=>s+p[1]!,0)/l.box.length }))
  const dayNames = ['一','二','三','四','五','六','日']
  const headers = points.flatMap(p=>{const match=p.text.match(/^(?:星期|周)?([一二三四五六日天])$/); const day=match?dayNames.indexOf(match[1]==='天'?'日':match[1]!):-1;return day>=0&&p.y<data.height*.15?[{day,x:p.x,y:p.y}]:[]})
  const gaps = headers.flatMap((h,i)=>headers.slice(i+1).filter(b=>b.day!==h.day).map(b=>(b.x-h.x)/(b.day-h.day))).filter(n=>n>20).sort((a,b)=>a-b)
  const spacing=gaps[Math.floor(gaps.length/2)]??(data.width*.88/7)
  const first=headers.length?headers.reduce((s,h)=>s+h.x-h.day*spacing,0)/headers.length:data.width*.12+spacing/2
  const dayCenters=dayNames.map((_,i)=>first+i*spacing)
  const left=first-spacing/2, right=first+spacing*6.5
  const dayFor=(x:number)=>dayCenters.reduce((best,c,i)=>Math.abs(x-c)<Math.abs(x-dayCenters[best]!)?i:best,0)+1
  const marks=points.filter(p=>p.x<left-2).flatMap(p=>{const values=[...p.text.matchAll(/([01]?\d|2[0-3]):([0-5]\d)/g)].map(m=>Number(m[1])*60+Number(m[2]));const ys=p.box.map(b=>b[1]!);return values.map((minute,i)=>({minute,y:Math.min(...ys)+(Math.max(...ys)-Math.min(...ys))*(i+.5)/values.length}))}).sort((a,b)=>a.y-b.y)
  const times:LessonTime[]=[]
  for(let i=0;i<marks.length-1;i++) {const a=marks[i]!,b=marks[i+1]!;if(b.y-a.y<=50&&b.minute-a.minute>=10&&b.minute-a.minute<=150){times.push({startMinute:a.minute,endMinute:b.minute,y:(a.y+b.y)/2});i++}}
  if(manualTimes?.length&&manualTimes.length===times.length) times.forEach((t,i)=>{t.startMinute=manualTimes[i]!.startMinute;t.endMinute=manualTimes[i]!.endMinute})
  const warnings:string[]=[]
  if(headers.length<3) warnings.push('星期列未完整识别，请对照原图检查课程所属日期。')
  if(!times.length) warnings.push('未找到完整时间轴，请在高级校正中补充每节课时间。')
  const headerBottom=headers.length?Math.max(...headers.map(h=>h.y))+30:data.height*.1
  const regions=data.regions.filter(b=>b.length>=4&&b[0]!>=left-8&&b[2]!<=right+8&&b[2]!-b[0]!>spacing*.35&&b[2]!-b[0]!<spacing*1.25&&b[3]!-b[1]!>24&&b[1]!>headerBottom)
  const step=times.length>1?times.slice(1).map((t,i)=>t.y-times[i]!.y).sort((a,b)=>a-b)[Math.floor((times.length-1)/2)]!:110
  if(!times.length && manualTimes?.length) {const top=regions.length?Math.min(...regions.map(r=>r[1]!)):data.height*.15;manualTimes.forEach((t,i)=>times.push({...t,y:top+(data.height-top)*(i+.5)/manualTimes.length}));warnings.splice(warnings.findIndex(w=>w.includes('时间轴')),1);warnings.push('课时位置由手动时间表估计，请逐门核对跨度。')}
  const nextWeek=(s:string)=>/1周后|下周|下一周|次周/.test(s)
  const cards=regions.map(box=>({box,excluded:false,uncertain:false}))
  for(const p of points.filter(p=>nextWeek(p.text)&&p.x>=left&&p.x<=right&&p.y>headerBottom)) {
    const known=cards.find(c=>p.x>=c.box[0]!-4&&p.x<=c.box[2]!+4&&p.y>=c.box[1]!-4&&p.y<=c.box[3]!+4)
    if(known){known.excluded=true;continue}
    const day=dayFor(p.x), next=regions.filter(b=>dayFor((b[0]!+b[2]!)/2)===day&&b[1]!>p.y).sort((a,b)=>a[1]!-b[1]!)[0]
    cards.push({box:[dayCenters[day-1]!-spacing*.48,p.y-20,dayCenters[day-1]!+spacing*.48,next?next[1]!-5:data.height],excluded:true,uncertain:false})
  }
  const gridTop=regions.length?Math.min(...regions.map(b=>b[1]!)):headerBottom+20
  for(const p of points){
    if(p.x<left||p.x>right||p.y<gridTop||!p.text||/^[@＠\d:]/.test(p.text)||nextWeek(p.text)||cards.some(c=>p.x>=c.box[0]!-3&&p.x<=c.box[2]!+3&&p.y>=c.box[1]!-3&&p.y<=c.box[3]!+3))continue
    const day=dayFor(p.x), nearby=times.reduce<LessonTime|undefined>((best,t)=>!best||Math.abs(p.y-t.y)<Math.abs(p.y-best.y)?t:best,undefined), y=nearby?.y??p.y
    cards.push({box:[dayCenters[day-1]!-spacing*.45,y-step*.4,dayCenters[day-1]!+spacing*.45,y+step*.4],excluded:false,uncertain:true})
  }
  const courses:CourseDraft[]=cards.map(({box,excluded,uncertain})=>{
    const contained=points.filter(p=>p.x>=box[0]!-3&&p.x<=box[2]!+3&&p.y>=box[1]!-3&&p.y<=box[3]!+3).sort((a,b)=>a.y-b.y||a.x-b.x)
    const address=contained.find(p=>/[@＠]/.test(p.text))
    const title=contained.filter(p=>!nextWeek(p.text)&&!/^x\d+$/i.test(p.text)&&!/^\d/.test(p.text)&&!p.text.includes(':')&&p.y<Math.min(address?.y??Infinity,box[1]!+(box[3]!-box[1]!)*.62)).slice(0,3)
    const label=title.map(p=>p.text).join('').replace(/[!！]$/,'').slice(0,80)
    const covered=times.filter(t=>t.y>=box[1]!-step*.12&&t.y<=box[3]!+step*.12)
    const issues:string[]=[]
    if(uncertain)issues.push('未识别到课程边界，请核对名称和起止时间。')
    if(!label)issues.push('课程名称未识别，请补充。')
    if(!covered.length)issues.push('未能确定课程起止时间。')
    if(headers.length<3)issues.push('请确认星期。')
    if(title.some(p=>p.confidence<.8))issues.push('名称识别置信度较低。')
    const cropped=box[3]!>=data.height-16
    if(cropped&&!excluded)issues.push('课程在截图底部被截断，请补充结束时间。')
    if(manualTimes?.length&&!marks.length)issues.push('请核对手动时间表对应的节次。')
    return {weekday:dayFor((box[0]!+box[2]!)/2),label:label||'待确认课程',startMinute:covered[0]?.startMinute??null,endMinute:cropped&&!excluded?null:covered.at(-1)?.endMinute??null,box,warnings:issues,excluded}
  }).filter(c=>c.excluded||c.label!=='待确认课程')
  courses.sort((a,b)=>a.weekday-b.weekday||a.box[1]!-b.box[1]!)
  return {courses,times,dayCenters,warnings}
}
