import test from 'node:test'
import assert from 'node:assert/strict'
import { readShowroomDraft, showroomConfigBlob, writeShowroomDraft } from '../src/utils/showroomDraft.js'
import { cartRows, checkoutSelection, hasUnavailableSelection } from '../src/utils/cartPacks.js'
import { projectCart } from '../src/utils/optimisticCart.js'

test('returning from a product restores the current build and undo/redo for the same account', () => {
  const values = new Map()
  const storage = { getItem: key => values.get(key), setItem: (key, value) => values.set(key, value) }
  const history = { past: [['old-ram']], current: ['new-ram', 'monitor'], future: [['other-ram']] }
  writeShowroomDraft(storage, 'alice', 'shared-ram', history)
  assert.deepEqual(readShowroomDraft(storage, 'alice', 'shared-ram', ['sample']), history)
  assert.deepEqual(readShowroomDraft(storage, 'alice', null, ['sample']), history)
  assert.deepEqual(readShowroomDraft(storage, 'alice', 'other-build', ['sample']).current, ['other-build'])
  assert.deepEqual(readShowroomDraft(storage, 'bob', null, ['sample']).current, ['sample'])
  writeShowroomDraft(storage, 'alice', null, { past: [], current: [], future: [] })
  assert.deepEqual(readShowroomDraft(storage, 'alice', null, ['sample']).current, [])
})

test('the downloadable config has Vietnamese component names and a total', async () => {
  const pack = showroomConfigBlob([{ category: 'monitor', name: 'Màn hình 27 inch' }],
    { monitor: 'Màn hình' }, () => '2.000.000 ₫', 'Tổng giá', '2.000.000 ₫')
  assert.equal(pack.type, 'text/plain;charset=utf-8')
  assert.equal(await pack.text(), 'Custom PC\r\nMàn hình\tMàn hình 27 inch\t2.000.000 ₫\r\n\r\nTổng giá\t2.000.000 ₫')
  assert.deepEqual(Array.from(new Uint8Array(await pack.arrayBuffer()).slice(0, 3)), [239, 187, 191])
})

test('packs are separate checkout rows while component stock is shared with loose items', () => {
  const ram = { id: 'ram', productId: 'ram', unitPrice: 400, quantity: 1, purchasable: true, availableQuantity: 1 }
  const pack = { packId: 'build', name: 'Custom PC', items: [ram], subtotal: 900, purchasable: true }
  const rows = cartRows([ram], [pack])
  assert.deepEqual(checkoutSelection(rows.map(item => item.id)), { selectedProductIds: ['ram'], selectedPackIds: ['build'] })
  assert.equal(hasUnavailableSelection(rows), true)
  assert.equal(hasUnavailableSelection([rows[0]]), false)
  const confirmed = { cartVersion: 2, items: [ram], packs: [pack] }
  assert.equal(projectCart(confirmed, []).subtotal, 1300)
  const removed = projectCart(confirmed, [{ type: 'remove-pack', id: 'build' }])
  assert.equal(removed.subtotal, 400)
  assert.deepEqual(removed.items, [ram])
})
