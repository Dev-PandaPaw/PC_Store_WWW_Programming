const packPrefix = 'pack:'

export const packSelectionId = packId => packPrefix + packId

export function cartRows(items, packs) {
  return [...(packs ?? []).map(pack => ({
    ...pack,
    id: packSelectionId(pack.packId),
    quantity: 1,
    price: Number(pack.subtotal),
    availableQuantity: pack.purchasable ? 1 : 0,
  })), ...items]
}

export function checkoutSelection(ids) {
  const selectedProductIds = []
  const selectedPackIds = []
  for (const id of ids) {
    if (id.startsWith(packPrefix)) selectedPackIds.push(id.slice(packPrefix.length))
    else selectedProductIds.push(id)
  }
  return { selectedProductIds, selectedPackIds }
}

export function componentItems(items, packs) {
  const parts = new Map()
  for (const item of [...items, ...(packs ?? []).flatMap(pack => pack.items)]) {
    const id = item.productId ?? item.id
    const previous = parts.get(id)
    if (previous) previous.quantity += item.quantity
    else parts.set(id, { ...item })
  }
  return [...parts.values()]
}

export function hasUnavailableSelection(rows) {
  const products = rows.flatMap(item => item.packId ? item.items : [item])
  return rows.some(item => item.purchasable === false)
    || componentItems(products).some(item => item.availableQuantity != null && item.quantity > item.availableQuantity)
}
