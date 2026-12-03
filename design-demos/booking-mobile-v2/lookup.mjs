import {writeFile} from 'node:fs/promises'
const entries=[['ctrip',379395415],['qunar',395096736],['meituan',423084029]]
const result=await Promise.allSettled(entries.map(async([name,id])=>{
 const r=await fetch(`https://itunes.apple.com/lookup?id=${id}&country=cn`,{signal:AbortSignal.timeout(15000)})
 const j=await r.json(),a=j.results?.[0]
 if(!a)throw Error(name+' has no result')
 const data={name,id,title:a.trackName,version:a.version,currentVersionReleaseDate:a.currentVersionReleaseDate,appStoreUrl:a.trackViewUrl,screenshotUrls:a.screenshotUrls,ipadScreenshotUrls:a.ipadScreenshotUrls}
 await writeFile(`design-demos/booking-mobile-v2/refs/${name}-metadata.json`,JSON.stringify(data,null,2))
 console.log(JSON.stringify(data))
}))
for(const r of result)if(r.status==='rejected')console.log(String(r.reason))
