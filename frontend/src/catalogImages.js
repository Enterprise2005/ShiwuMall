// Only replace bundled demo covers. Uploaded images and order snapshots take precedence.
const covers = new Map([
  ['/demo/cup.svg', '/collection/cup.webp'],
  ['/demo/lamp.svg', '/collection/lamp.webp'],
  ['/demo/basket.svg', '/collection/basket.webp'],
  ['/demo/notebook.svg', '/collection/notebook.webp'],
  ['/demo/tote.svg', '/collection/tote.webp'],
  ['/demo/mug.svg', '/collection/mug.webp'],
  ['/demo/stand.svg', '/collection/stand.webp'],
  ['/demo/umbrella.svg', '/collection/umbrella.webp'],
  ['/products/wireless-headphones.jpg', '/collection/wireless-headphones.webp'],
  ['/products/desktop-speaker.jpg', '/collection/desktop-speaker.webp'],
  ['/products/keyboard-mouse.jpg', '/collection/keyboard-mouse.webp'],
  ['/products/reading-lamp-yellow.jpg', '/collection/reading-lamp-yellow.webp'],
  ['/products/canvas-tote.jpg', '/collection/canvas-tote.webp'],
  ['/products/daily-notebook.jpg', '/collection/daily-notebook.webp'],
  ['/products/ceramic-mug.jpg', '/collection/ceramic-mug.webp'],
  ['/products/ceramic-vase.jpg', '/collection/ceramic-vase.webp'],
])
export function productImage(product) {
  if (product.imageId) return '/api/catalog/images/' + product.imageId
  return covers.get(product.image_path) ?? product.image_path
}
export function productDescription(product) {
  return covers.has(product.image_path)
    ? product.description?.replace('商品图为示意插画。', '')
    : product.description
}
