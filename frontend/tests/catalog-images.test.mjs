import test from 'node:test'
import assert from 'node:assert/strict'
import { existsSync, readFileSync } from 'node:fs'
import { productImage, productDescription } from '../src/catalogImages.js'

test('all seeded products resolve to distinct local WebP covers', () => {
  const demo = new URL('../../src/main/resources/db/demo/', import.meta.url)
  const paths = new Set()
  for (const file of ['V100__catalog_demo.sql', 'V102__photographic_products.sql']) {
    const sql = readFileSync(new URL(file, demo), 'utf8')
    for (const [, path] of sql.matchAll(/'(\/(?:demo|products)\/[^']+)'/g)) {
      paths.add(path.replace('reading-lamp.jpg', 'reading-lamp-yellow.jpg'))
    }
  }
  const urls = new Set([...paths].map(image_path => productImage({ image_path })))
  assert.equal(urls.size, 16)
  for (const url of urls) {
    assert.match(url, /^\/collection\/.+\.webp$/)
    assert.ok(existsSync(new URL('../public' + url, import.meta.url)))
  }
})
test('uploaded and custom covers take priority over bundled art', () => {
  assert.equal(productImage({image_path:'/demo/mug.svg',imageId:42}), '/api/catalog/images/42')
  assert.equal(productImage({image_path:'/custom.jpg'}), '/custom.jpg')
  assert.equal(productDescription({image_path:'/demo/mug.svg',description:'手作。商品图为示意插画。'}),'手作。')
})
