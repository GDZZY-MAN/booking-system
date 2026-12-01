export interface TimelineItem {
  id: number; weekday: number; label: string; startMinute: number | null; endMinute: number | null
  badge?: string; excluded?: boolean; uncertain?: boolean; personal?: boolean
}
export const MINUTE_HEIGHT = 1.25
export function hasTime(item: TimelineItem): item is TimelineItem & {startMinute:number;endMinute:number} {
  return item.startMinute !== null && item.endMinute !== null && Number.isFinite(item.startMinute) && Number.isFinite(item.endMinute) && item.endMinute > item.startMinute
}
export function timelineRange(items: TimelineItem[]) {
  const timed=items.filter(item=>!item.excluded&&hasTime(item))
  const start=Math.floor(Math.min(480,...timed.map(item=>item.startMinute!))/60)*60
  const end=Math.ceil(Math.max(1320,...timed.map(item=>item.endMinute!))/60)*60
  return {start,end,height:(end-start)*MINUTE_HEIGHT,ticks:Array.from({length:(end-start)/60+1},(_,i)=>start+i*60)}
}
export function layoutDay(items: TimelineItem[], weekday: number) {
  const sorted=items.filter(item=>item.weekday===weekday&&!item.excluded&&hasTime(item)).sort((a,b)=>a.startMinute!-b.startMinute!||a.endMinute!-b.endMinute!||a.id-b.id)
  const result: {item:TimelineItem;lane:number;lanes:number}[]=[]
  let cluster: typeof result=[], laneEnds:number[]=[], clusterEnd=-1
  const flush=()=>{cluster.forEach(entry=>entry.lanes=laneEnds.length);result.push(...cluster);cluster=[];laneEnds=[];clusterEnd=-1}
  for(const item of sorted){
    if(item.startMinute!>=clusterEnd&&cluster.length)flush()
    let lane=laneEnds.findIndex(end=>end<=item.startMinute!)
    if(lane<0)lane=laneEnds.length
    laneEnds[lane]=item.endMinute!;clusterEnd=Math.max(clusterEnd,item.endMinute!)
    cluster.push({item,lane,lanes:1})
  }
  flush();return result
}
