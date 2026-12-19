import test from 'node:test'
import assert from 'node:assert/strict'
import {checkoutItems,money,displayTime,addressText} from '../src/utils.js'
test('checkout excludes unchecked SKUs and sends no client prices',()=>{assert.deepEqual(checkoutItems([{sku_id:4,quantity:2,price:0},{sku_id:5,quantity:1,selected:false}]),[{skuId:4,quantity:2}])})
test('checkout rejects empty or invalid quantities',()=>{for(const items of [[],[{sku_id:1,quantity:0}],[{sku_id:1,quantity:1.5}],[{sku_id:1,quantity:100}]])assert.throws(()=>checkoutItems(items))})
test('currency has consistent precision',()=>{assert.equal(money('12.3'),'12.30');assert.equal(money(null),'0.00')})
import {cartIssue} from '../src/utils.js'
test('cart blocks disabled items and insufficient stock but uses current valid selection',()=>{assert.match(cartIssue({product_enabled:0,quantity:1}),/下架/);assert.match(cartIssue({sku_enabled:false,quantity:1}),/下架/);assert.match(cartIssue({available:2,quantity:3}),/不足/);assert.equal(cartIssue({available:3,quantity:3}),'');assert.throws(()=>checkoutItems([{sku_id:1,quantity:3,available:2}]));assert.deepEqual(checkoutItems([{sku_id:1,quantity:2,available:2,price_changed:true,quoted_price:1,price:2}]),[{skuId:1,quantity:2}])})

test("timestamps use Shanghai time and reject invalid values",()=>{assert.match(displayTime("2026-11-18T00:00:00Z"),/08:00/);assert.equal(displayTime(null),"—");assert.equal(displayTime("invalid"),"时间格式异常")})

test("address snapshots show only readable delivery fields",()=>{assert.equal(addressText(JSON.stringify({recipient:"收货人",phone:"13800000000",detail:"测试地址",user_id:9})),"收货人 · 13800000000 · 测试地址");assert.equal(addressText(null),"未提供收货信息");assert.equal(addressText("旧地址文本"),"旧地址文本")})
