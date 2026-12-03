import {createServer} from 'node:http'
import {readFile} from 'node:fs/promises'
const html=await readFile(new URL('./phone-preview.html',import.meta.url))
const server=createServer((req,res)=>{
 if(!['GET','HEAD'].includes(req.method)){res.writeHead(405);res.end();return}
 if(!['/','/phone-preview.html'].includes(req.url.split('?')[0])){res.writeHead(404);res.end();return}
 res.writeHead(200,{'Content-Type':'text/html; charset=utf-8','Cache-Control':'no-store','X-Content-Type-Options':'nosniff'})
 res.end(req.method==='HEAD'?undefined:html)
})
server.listen(15200,'0.0.0.0',()=>console.log('Standalone design preview listening on port 15200'))
