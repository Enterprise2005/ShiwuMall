import test from 'node:test'
import assert from 'node:assert/strict'
import http from 'node:http'
import path from 'node:path'
import {fileURLToPath} from 'node:url'
import {mkdir,mkdtemp,writeFile,rm} from 'node:fs/promises'
import {createServer} from 'vite'

test('Vite denies environment files including raw Windows backslash paths',async()=>{
 const base=fileURLToPath(new URL('../../.runtime/qa/',import.meta.url))
 await mkdir(base,{recursive:true});const root=await mkdtemp(path.join(base,'vite-deny-'));let server
 try{
  await writeFile(path.join(root,'.env'),'SECURITY_FIXTURE=local-only-test\n')
  server=await createServer({root,configFile:false,logLevel:'silent',server:{host:'127.0.0.1',port:0,strictPort:false}});await server.listen()
  for(const requestPath of ['/.env','/.env\\']){
   const response=await new Promise((resolve,reject)=>{http.get({hostname:'127.0.0.1',port:server.httpServer.address().port,path:requestPath},res=>{let body='';res.setEncoding('utf8');res.on('data',chunk=>body+=chunk);res.on('end',()=>resolve({status:res.statusCode,body}))}).on('error',reject)})
   assert.equal(response.status,403,requestPath);assert.equal(response.body.includes('local-only-test'),false)
  }
 }finally{if(server)await server.close();assert.equal(path.dirname(root),path.normalize(base).replace(/[\\/]$/,''));await rm(root,{recursive:true,force:true})}
})
