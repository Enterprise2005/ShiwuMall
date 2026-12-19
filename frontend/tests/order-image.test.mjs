import test from 'node:test'
import assert from 'node:assert/strict'
import {readFileSync} from 'node:fs'
import {orderItemImage} from '../src/utils.js'

test('order images prefer the purchased binary cover over the static path',()=>{
 for(const mime of ['image/png','image/jpeg'])assert.equal(orderItemImage({image_snapshot:'c25hcHNob3Q=',image_mime:mime,image_path_snapshot:'/old.png'}),'data:'+mime+';base64,c25hcHNob3Q=')
})
test('missing or unsupported binary snapshots retain the static fallback',()=>{
 for(const snapshot of [{},{image_snapshot:'',image_mime:'image/png'},{image_snapshot:'data',image_mime:'image/svg+xml'},{image_snapshot:[1,2],image_mime:'image/png'}])assert.equal(orderItemImage({...snapshot,image_path_snapshot:'/old.png'}),'/old.png')
 assert.equal(orderItemImage({}),'')
})
test('admin order details render the shared snapshot image source',()=>{
 const source=readFileSync(new URL('../src/pages/Admin.vue',import.meta.url),'utf8')
 assert.match(source,/import \{[^}]*orderItemImage[^}]*\} from '\.\.\/utils.js'/)
 assert.ok(source.includes('v-if="orderItemImage(i)" :src="orderItemImage(i)"'))
})
