import test from 'node:test'
import assert from 'node:assert/strict'
import http from 'node:http'
import { createServer } from 'vite'
import { fileURLToPath } from 'node:url'
test('context-path backend session cookies apply to frontend API requests',async()=>{
 const backend=http.createServer((req,res)=>{assert.equal(req.url,'/mall/api/auth/csrf');res.setHeader('Set-Cookie','JSESSIONID=test; Path=/mall; HttpOnly');res.setHeader('Content-Type','application/json');res.end(JSON.stringify({data:{token:'test'}}))})
 await new Promise(resolve=>backend.listen(0,'127.0.0.1',resolve));const previous=process.env.MALL_BACKEND_URL;process.env.MALL_BACKEND_URL='http://127.0.0.1:'+backend.address().port+'/mall';let vite
 try{vite=await createServer({configFile:fileURLToPath(new URL('../vite.config.js',import.meta.url)),root:fileURLToPath(new URL('..',import.meta.url)),server:{host:'127.0.0.1',port:0,strictPort:false}});await vite.listen();const response=await fetch('http://127.0.0.1:'+vite.httpServer.address().port+'/api/auth/csrf');assert.match(response.headers.get('set-cookie'),/Path=\/(?:;|$)/)}finally{if(vite)await vite.close();await new Promise(resolve=>backend.close(resolve));if(previous===undefined)delete process.env.MALL_BACKEND_URL;else process.env.MALL_BACKEND_URL=previous}
})
