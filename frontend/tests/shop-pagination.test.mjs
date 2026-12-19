import test from 'node:test'
import assert from 'node:assert/strict'
import { readFileSync } from 'node:fs'
const source = readFileSync(new URL('../src/pages/Shop.vue', import.meta.url), 'utf8')
const condition = source.match(/<div v-if="([^"]+)" class="pagination">/)[1]
const visible = new Function('favorites', 'products', 'page', 'return !!(' + condition + ')')
test('empty later catalog page keeps navigation back to previous page', () => {
 assert.equal(visible(false, [], 2), true)
 assert.equal(visible(false, [], 1), false)
 assert.equal(visible(true, [], 2), false)
 assert.equal(visible(false, [{id:1}], 1), true)
})
