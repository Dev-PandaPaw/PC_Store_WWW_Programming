export function projectCart(confirmed, operations) {
  let items = confirmed.items.map(item => ({ ...item }))
  let packs = confirmed.packs ?? []
  for (const operation of operations) {
    const { type, id, quantity, product } = operation
    const existing = items.find(item => item.productId === id)
    if (type === 'add') {
      if (existing) existing.quantity += quantity
      else items.push({ productId: id, name: product.name, sku: product.sku,
        unitPrice: product.price, quantity, availableQuantity: product.availableQuantity ?? product.stockOnHand ?? 99,
        purchasable: true, image: product.image || '' })
    } else if (type === 'quantity' && existing) existing.quantity = quantity
    else if (type === 'remove') items = items.filter(item => item.productId !== id)
    else if (type === 'remove-pack') packs = packs.filter(pack => pack.packId !== id)
    else if (type === 'clear') { items = []; packs = [] }
  }
  return { ...confirmed, items, ...(confirmed.packs ? { packs } : {}),
    totalQuantity: items.reduce((sum, item) => sum + item.quantity, 0) + packs.length,
    subtotal: items.reduce((sum, item) => sum + Number(item.unitPrice) * item.quantity, 0)
      + packs.reduce((sum, pack) => sum + Number(pack.subtotal), 0) }
}
