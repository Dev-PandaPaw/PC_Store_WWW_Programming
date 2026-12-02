import test from 'node:test'
import assert from 'node:assert/strict'
import {
  administrativeAddressError,
  automaticVoucher,
  calculateSelectedPreview,
  canCancelOrder,
  canResumeVnpayPayment,
  checkoutDraftRemaining,
  checkoutDraftSelection,
  checkoutPurchaseRows,
  checkoutReviewRows,
  formatDraftRemaining,
  invalidatesQuote,
  isOrderPaymentWindowExpired,
  isReconfirmationError,
  loginDestination,
  mergeCustomerShipping,
  placeOrderWithTimeoutCheck,
  requestVnpayPaymentUrl,
  resolveSelectedCartItems,
  resolveVoucherSelection,
  shippingFromCustomer,
  shippingFromSavedAddress,
  shortOrderCode,
  voucherOrderSubtotal,
} from '../src/utils/checkout.js'
import { canonicalizeShippingLocation, filterAddresses, resolveWardName, selectedAddress, changeProvince, changeDistrict } from '../src/utils/addresses.js'
import { readFileSync } from 'node:fs'

const provinces = JSON.parse(readFileSync(new URL('../src/data/vietnamDistricts.json', import.meta.url), 'utf8'))

test('checkout can render the current session name and phone without waiting for an API', () => {
  const result = shippingFromCustomer({ fullName: 'Nguyễn An', phone: '+84912345678' })
  assert.equal(result.recipient, 'Nguyễn An')
  assert.equal(result.phone, '+84912345678')
  assert.equal(result.addressLine, '')
  assert.equal(shippingFromCustomer(null).recipient, '')
})

test('a delayed account response updates untouched fields and preserves user edits', () => {
  const shipping = { ...shippingFromCustomer({ fullName: 'Old name', phone: 'Old phone' }), recipient: 'Người nhận khác', ward: 'Phường 1', addressLine: '123 Đường A' }
  const result = mergeCustomerShipping(shipping, { name: 'Current account name', phone: '0912345678' }, new Set(['recipient', 'ward', 'addressLine']))
  assert.equal(result.recipient, 'Người nhận khác')
  assert.equal(result.phone, '0912345678')
  assert.equal(result.ward, 'Phường 1')
  assert.equal(result.addressLine, '123 Đường A')
})

test('clearing an autofilled field deliberately is preserved when the API responds', () => {
  const shipping = { ...shippingFromCustomer({ fullName: 'An' }), recipient: '', phone: '' }
  const result = mergeCustomerShipping(shipping, { name: 'An', phone: '0912345678' }, new Set(['recipient', 'phone']))
  assert.equal(result.recipient, '')
  assert.equal(result.phone, '')
})

test('long order references are compact for display while short codes stay unchanged', () => {
  const original = 'PC-1234567890abcdef1234567890abcdef'
  assert.equal(shortOrderCode(original), 'PC-1234-CDEF')
  assert.equal(original, 'PC-1234567890abcdef1234567890abcdef')
  assert.equal(shortOrderCode('PC-001'), 'PC-001')
  assert.equal(shortOrderCode(null), '')
})

test('login returns to checkout and rejects external redirect destinations', () => {
  assert.equal(loginDestination('/checkout'), '/checkout')
  assert.equal(loginDestination('/checkout?step=shipping'), '/checkout?step=shipping')
  assert.equal(loginDestination({ pathname: '/checkout', search: '?step=shipping' }), '/checkout?step=shipping')
  assert.equal(loginDestination({ pathname: '//example.com' }), '/')
  for (const from of [undefined, 'https://example.com', '//example.com', '/\\example.com', '/login']) {
    assert.equal(loginDestination(from), '/')
  }
})

test('normal and test admin accounts default to product management after signing in', () => {
  for (const role of ['ROLE_ADMIN', 'ADMIN']) {
    const account = { roles: ['ROLE_CUSTOMER', role] }
    assert.equal(loginDestination(undefined, account), '/admin/products')
    assert.equal(loginDestination('/admin/orders?page=2', account), '/admin/orders?page=2')
    assert.equal(loginDestination('/checkout', account), '/checkout')
    assert.equal(loginDestination('//example.com', account), '/admin/products')
  }

  assert.equal(loginDestination(undefined, { roles: ['ROLE_CUSTOMER', 'ROLE_STAFF'] }), '/')
  assert.equal(loginDestination(undefined, { roles: 'ROLE_ADMIN' }), '/')
})

test('province suggestions support Vietnamese with and without accents', () => {
  assert.equal(provinces.length, 63)
  assert.equal(filterAddresses(provinces, 'ho chi minh')[0].name, 'Thành phố Hồ Chí Minh')
  assert.equal(filterAddresses(provinces, 'HÀ NỘI')[0].name, 'Thành phố Hà Nội')
  assert.equal(filterAddresses(provinces, 'da nang')[0].name, 'Thành phố Đà Nẵng')
  assert.equal(filterAddresses(provinces, 'not-a-province').length, 0)
})

test('district choices belong to the selected province only', () => {
  const hanoi = selectedAddress(provinces, 'Thành phố Hà Nội')
  const hcm = selectedAddress(provinces, 'Thành phố Hồ Chí Minh')
  assert.ok(selectedAddress(hanoi.districts, 'Quận Ba Đình'))
  assert.equal(selectedAddress(hcm.districts, 'Quận Ba Đình'), undefined)
  assert.ok(filterAddresses(hcm.districts, 'go vap').some(district => district.name === 'Quận Gò Vấp'))
  assert.equal(new Set(provinces.map(p => p.code)).size, provinces.length)
})

test('changing province clears district and ward, retaining recipient and street', () => {
  const shipping = { ...shippingFromCustomer({ name: 'An' }), province: 'Thành phố Hà Nội', district: 'Quận Ba Đình', ward: 'Phường A', addressLine: '123 Street' }
  const changed = changeProvince(shipping, 'Thành phố Hồ Chí Minh')
  assert.equal(changed.district, '')
  assert.equal(changed.ward, '')
  assert.equal(changed.recipient, 'An')
  assert.equal(changed.addressLine, '123 Street')
  const district = changeDistrict(shipping, 'Quận Hoàn Kiếm')
  assert.equal(district.ward, '')
  assert.equal(district.province, shipping.province)
})

test('selective cart preview computes subtotal and quantity only for chosen items', () => {
  const items = [
    { id: 'cpu', name: 'CPU', price: 3_000_000, quantity: 1 },
    { id: 'gpu', name: 'GPU', price: 12_000_000, quantity: 2 },
    { id: 'mouse', name: 'Mouse', price: 500_000, quantity: 1 },
  ]
  assert.equal(resolveSelectedCartItems(items, ['cpu', 'mouse']).length, 2)
  const preview = calculateSelectedPreview(items, ['cpu', 'mouse'])
  assert.equal(preview.selectedSkuCount, 2)
  assert.equal(preview.selectedQuantity, 2)
  assert.equal(preview.selectedSubtotal, 3_500_000)
})

test('checkout caps quantity by stock across selected loose products and Custom PC packs', () => {
  const items = [
    { id: 'gpu', price: 12_000_000, quantity: 1, availableQuantity: 4 },
    { id: 'mouse', price: 500_000, quantity: 1, availableQuantity: 3 },
    { id: 'pack:pc', packId: 'pc', price: 14_000_000, quantity: 1, items: [
      { productId: 'gpu', quantity: 1, availableQuantity: 4 },
      { productId: 'cpu', quantity: 1, availableQuantity: 3 },
    ] },
  ]
  const rows = checkoutPurchaseRows(items, ['gpu', 'pack:pc'], { gpu: 2 })
  assert.deepEqual(rows.map(item => item.id), ['gpu', 'pack:pc'])
  assert.equal(rows[0].purchaseLimit, 3)
  assert.equal(rows[1].purchaseLimit, 2)
  assert.equal(calculateSelectedPreview(rows).selectedSubtotal, 38_000_000)
  const adjusted = checkoutPurchaseRows(items, ['gpu', 'pack:pc'], { gpu: 2, 'pack:pc': 2 })
  assert.equal(adjusted[0].purchaseLimit, 2)
  assert.equal(calculateSelectedPreview(adjusted).selectedSubtotal, 52_000_000)
  assert.deepEqual(checkoutPurchaseRows(items, [], {}), [])
  assert.equal(items[0].quantity, 1)
  assert.equal(items[2].quantity, 1)
})

test('checkout review groups quoted parts by pack and keeps separately purchased quantities', () => {
  const quote = {
    selectedPacks: { first: ['gpu', 'cpu'], second: ['gpu', 'board'] },
    items: [
      { productId: 'gpu', name: 'GPU', sku: 'GPU-1', unitPrice: '12000000', quantity: 4 },
      { productId: 'cpu', name: 'CPU', unitPrice: '3000000', quantity: 2 },
      { productId: 'board', name: 'Mainboard', unitPrice: '2500000', quantity: 1 },
    ],
  }
  const selectedItems = [
    { id: 'pack:first', name: 'Custom PC', quantity: 2, price: 14_000_000, items: [
      { productId: 'gpu', image: '/gpu.png' },
      { productId: 'cpu' },
    ] },
    { id: 'pack:second', name: 'Custom PC', quantity: 1, items: [] },
    { id: 'gpu', quantity: 1, image: '/gpu.png' },
  ]

  const [first, second, product, ...extra] = checkoutReviewRows(quote, selectedItems)
  assert.deepEqual(extra, [])
  assert.deepEqual([first.id, first.quantity, first.unitPrice], ['pack:first', 2, 15_000_000])
  assert.deepEqual(first.items.map(item => [item.productId, item.quantity]), [['gpu', 2], ['cpu', 2]])
  assert.equal(first.items[0].image, '/gpu.png')
  assert.deepEqual([second.id, second.quantity, second.unitPrice], ['pack:second', 1, 14_500_000])
  assert.deepEqual([product.id, product.sku, product.quantity, product.image], ['gpu', 'GPU-1', 1, '/gpu.png'])
  assert.equal(quote.items[0].quantity, 4)
})

test('automatic voucher preview compares the effective discounts on the rounded merchandise subtotal', () => {
  const subtotal = voucherOrderSubtotal([
    { id: 'gpu', price: 499_999.75, quantity: 1 },
    { id: 'pack:pc', packId: 'pc', quantity: 1, items: [
      { productId: 'gpu', unitPrice: 499_999.75, quantity: 1 },
      { productId: 'cpu', unitPrice: 99_999.60, quantity: 1 },
    ] },
  ])
  assert.equal(subtotal, 1_100_000)
  const now = Date.parse('2026-12-01T12:00:00Z')
  const validUntil = '2026-12-02T12:00:00Z'
  const vouchers = [
    { code: 'CAPPED', discountType: 'PERCENT', discountValue: 20, minOrderSubtotal: 0, maxDiscountAmount: 40_000, expiresAt: validUntil },
    { code: 'FIXED', discountType: 'FIXED', discountValue: 40_000, minOrderSubtotal: 0, expiresAt: validUntil },
    { code: 'EXPIRED', discountType: 'FIXED', discountValue: 200_000, minOrderSubtotal: 0, expiresAt: '2026-12-01T12:00:00Z' },
    { code: 'BEST', discountType: 'PERCENT', discountValue: 5.25, minOrderSubtotal: 1_100_000, expiresAt: validUntil },
  ]
  assert.deepEqual(automaticVoucher(vouchers, subtotal, now), { code: 'BEST', discount: 57_750 })
  assert.deepEqual(automaticVoucher(vouchers, subtotal - 1, now), { code: 'CAPPED', discount: 40_000 })
  assert.equal(automaticVoucher(vouchers, 0, now), null)
})

test('resolveVoucherSelection defaults to highest voucher and falls back when a selection becomes ineligible', () => {
  const now = Date.parse('2026-12-01T12:00:00Z')
  const validUntil = '2026-12-02T12:00:00Z'
  const vouchers = [
    { code: 'PIXEL50K', discountType: 'FIXED', discountValue: 50_000, minOrderSubtotal: 1_000_000, expiresAt: validUntil },
    { code: 'PIXEL5', discountType: 'PERCENT', discountValue: 5, maxDiscountAmount: 500_000, minOrderSubtotal: 5_000_000, expiresAt: validUntil },
    { code: 'BUILDPC200K', discountType: 'FIXED', discountValue: 200_000, minOrderSubtotal: 15_000_000, expiresAt: validUntil },
  ]

  assert.deepEqual(resolveVoucherSelection(vouchers, 20_000_000, '', now), {
    best: { code: 'PIXEL5', discount: 500_000 },
    selectedCode: 'PIXEL5',
    discount: 500_000,
    isAuto: true,
  })
  assert.deepEqual(resolveVoucherSelection(vouchers, 20_000_000, 'pixel5', now), {
    best: { code: 'PIXEL5', discount: 500_000 },
    selectedCode: 'PIXEL5',
    discount: 500_000,
    isAuto: true,
  })
  assert.deepEqual(resolveVoucherSelection(vouchers, 20_000_000, 'BUILDPC200K', now), {
    best: { code: 'PIXEL5', discount: 500_000 },
    selectedCode: 'BUILDPC200K',
    discount: 200_000,
    isAuto: false,
  })
  assert.deepEqual(resolveVoucherSelection(vouchers, 6_000_000, 'BUILDPC200K', now), {
    best: { code: 'PIXEL5', discount: 300_000 },
    selectedCode: 'PIXEL5',
    discount: 300_000,
    isAuto: true,
  })
  assert.deepEqual(resolveVoucherSelection(vouchers, 6_000_000, 'MISSING_CODE', now), {
    best: { code: 'PIXEL5', discount: 300_000 },
    selectedCode: 'PIXEL5',
    discount: 300_000,
    isAuto: true,
  })
  assert.deepEqual(resolveVoucherSelection(vouchers, 500_000, '', now), {
    best: null,
    selectedCode: '',
    discount: 0,
    isAuto: false,
  })
})

test('saved drafts restore pack quantities even when the live cart is unavailable', () => {
  const selection = checkoutDraftSelection({
    selectedProductIds: ['gpu'], selectedProductQuantities: { gpu: 1 },
    selectedPackIds: ['pc', 'other'], selectedPackQuantities: { pc: 2 },
  })
  assert.deepEqual(selection, { ids: ['gpu', 'pack:pc', 'pack:other'], quantities: { gpu: 1, 'pack:pc': 2, 'pack:other': 1 } })
  const quote = {
    selectedPacks: { pc: ['gpu', 'cpu'] },
    items: [
      { productId: 'gpu', name: 'GPU', unitPrice: 100, quantity: 3 },
      { productId: 'cpu', name: 'CPU', unitPrice: 50, quantity: 2 },
    ],
  }
  const rows = checkoutReviewRows(quote, [], { pc: 2 })
  assert.deepEqual(rows.map(item => [item.id, item.quantity, item.unitPrice]), [['pack:pc', 2, 150], ['gpu', 1, 100]])
})

test('saved draft countdown expires at the deadline', () => {
  const expiry = '2026-12-01T12:10:00Z'
  const remaining = checkoutDraftRemaining(expiry, Date.parse('2026-12-01T12:01:55.500Z'))
  assert.equal(formatDraftRemaining(remaining), '8:05')
  assert.equal(checkoutDraftRemaining(expiry, Date.parse(expiry)), 0)
  assert.equal(checkoutDraftRemaining(expiry, Date.parse(expiry) + 1000), 0)
})

test('timeout during order placement checks backend idempotency result before allowing retry', async () => {
  // Case 1: Backend already created the order before response timed out -> recovers immediately without duplicate POST
  let postAttempts = 0
  let checkAttempts = 0
  const recovered = await placeOrderWithTimeoutCheck({
    quoteId: 'quote-1',
    paymentMethod: 'COD',
    idempotencyKey: 'idem-key-001',
    placeRequest: async () => {
      postAttempts += 1
      const err = new Error('timeout of 20000ms exceeded')
      err.code = 'ECONNABORTED'
      throw err
    },
    checkIdempotency: async key => {
      checkAttempts += 1
      assert.equal(key, 'idem-key-001')
      return { status: 200, data: { id: 'order-99', code: 'PC-99' } }
    },
  })
  assert.equal(postAttempts, 1)
  assert.equal(checkAttempts, 1)
  assert.equal(recovered.recoveredFromTimeout, true)
  assert.equal(recovered.order.id, 'order-99')

  // Case 2: Backend had NOT created the order yet (204) -> surfaces retryable error with same idempotencyKey
  await assert.rejects(
    () =>
      placeOrderWithTimeoutCheck({
        quoteId: 'quote-2',
        paymentMethod: 'COD',
        idempotencyKey: 'idem-key-002',
        placeRequest: async () => {
          const err = new Error('network error')
          throw err
        },
        checkIdempotency: async () => ({ status: 204, data: null }),
      }),
    err => {
      assert.equal(err.canRetrySameKey, true)
      assert.equal(err.idempotencyKey, 'idem-key-002')
      return true
    },
  )
})

test('recognizes price, voucher, and shipping reconfirmation errors from backend', () => {
  assert.equal(isReconfirmationError({ response: { data: { errorCode: 'PRICE_CHANGED' } } }), true)
  assert.equal(isReconfirmationError({ response: { data: { errorCode: 'VOUCHER_RECONFIRMATION_REQUIRED' } } }), true)
  assert.equal(isReconfirmationError({ response: { data: { errorCode: 'INSUFFICIENT_STOCK' } } }), false)
})

test('retry after a timed-out attempt checks the backend first and never re-POSTs a committed order', async () => {
  let postAttempts = 0
  const calls = []
  const result = await placeOrderWithTimeoutCheck({
    quoteId: 'quote-3',
    paymentMethod: 'COD',
    idempotencyKey: 'idem-key-003',
    hadPriorTimeout: true,
    placeRequest: async () => { postAttempts += 1; calls.push('post'); return { data: { id: 'dup' } } },
    checkIdempotency: async () => { calls.push('check'); return { status: 200, data: { id: 'order-3' } } },
  })
  assert.equal(postAttempts, 0)
  assert.deepEqual(calls, ['check'])
  assert.equal(result.order.id, 'order-3')
  assert.equal(result.recoveredFromTimeout, true)

  // Nothing committed yet (404): resend once with the same key
  const sent = []
  const retried = await placeOrderWithTimeoutCheck({
    quoteId: 'quote-4',
    paymentMethod: 'COD',
    idempotencyKey: 'idem-key-004',
    hadPriorTimeout: true,
    placeRequest: async (_body, key) => { sent.push(key); return { data: { id: 'order-4' } } },
    checkIdempotency: async () => { const err = new Error('not found'); err.response = { status: 404 }; throw err },
  })
  assert.deepEqual(sent, ['idem-key-004'])
  assert.equal(retried.order.id, 'order-4')
  assert.equal(retried.recoveredFromTimeout, false)
})

test('failed placements that make the quote unusable send the customer back to re-quote', () => {
  for (const code of ['QUOTE_EXPIRED', 'QUOTE_USED', 'INSUFFICIENT_STOCK', 'CART_ITEM_NOT_IN_CART', 'INVALID_SHIPPING_ADDRESS']) {
    assert.equal(invalidatesQuote({ response: { data: { errorCode: code } } }), true, code)
  }
  assert.equal(invalidatesQuote({ response: { data: { errorCode: 'PHONE_NOT_VERIFIED' } } }), false)
  assert.equal(invalidatesQuote(new Error('network')), false)
})

test('ward list comes from the official district code and blocks unselected wards', () => {
  const wards = JSON.parse(readFileSync(new URL('../src/data/vietnamWards.json', import.meta.url), 'utf8'))
  const hcm = selectedAddress(provinces, 'Thành phố Hồ Chí Minh')
  const district1 = selectedAddress(hcm.districts, 'Quận 1')
  const district1Wards = wards[district1.code]
  assert.ok(selectedAddress(district1Wards, 'Phường Bến Nghé'))
  assert.equal(selectedAddress(district1Wards, 'Phường Phúc Xá'), undefined)

  assert.match(administrativeAddressError({ province: hcm, district: district1, ward: undefined, wards: district1Wards }), /phường/i)
  assert.equal(administrativeAddressError({ province: hcm, district: district1, ward: district1Wards[0], wards: district1Wards }), '')
  assert.match(administrativeAddressError({ province: hcm, district: undefined, ward: undefined, wards: [] }), /quận/i)
  assert.match(administrativeAddressError({ province: undefined }), /tỉnh/i)
})

test('saved default address and legacy ward resolution populate checkout shipping cleanly', () => {
  const wards = JSON.parse(readFileSync(new URL('../src/data/vietnamWards.json', import.meta.url), 'utf8'))
  const hcm = selectedAddress(provinces, 'Thành phố Hồ Chí Minh')
  const binhThanh = selectedAddress(hcm.districts, 'Quận Bình Thạnh')
  const binhThanhWards = wards[binhThanh.code]

  assert.equal(resolveWardName(binhThanhWards, '12'), 'Phường 12')
  assert.equal(resolveWardName(binhThanhWards, 'Phường 12'), 'Phường 12')

  const fromAccount = shippingFromCustomer({
    name: 'Huỳnh Đoàn Nhân',
    recipientName: 'Nhân Nhận Hàng',
    phone: '0913407875',
    shippingPhone: '0988777666',
    province: 'Thành phố Hồ Chí Minh',
    district: 'Quận Bình Thạnh',
    ward: 'Phường 12',
    addressLine: '5/12 Nơ Trang Long',
  })
  assert.deepEqual(fromAccount, {
    recipient: 'Nhân Nhận Hàng',
    phone: '0988777666',
    province: 'Thành phố Hồ Chí Minh',
    district: 'Quận Bình Thạnh',
    ward: 'Phường 12',
    addressLine: '5/12 Nơ Trang Long',
  })

  const merged = mergeCustomerShipping(
    { recipient: 'Người khác', phone: '', province: '', district: '', ward: '', addressLine: '' },
    {
      recipientName: 'Mặc định',
      shippingPhone: '0913407875',
      province: 'Thành phố Hồ Chí Minh',
      district: 'Quận Bình Thạnh',
      ward: 'Phường 12',
      addressLine: '5/12 Nơ Trang Long',
    },
    new Set(['recipient'])
  )
  assert.equal(merged.recipient, 'Người khác')
  assert.equal(merged.phone, '0913407875')
  assert.equal(merged.province, 'Thành phố Hồ Chí Minh')
  assert.equal(merged.ward, 'Phường 12')
  assert.equal(merged.addressLine, '5/12 Nơ Trang Long')

  const fromSaved = shippingFromSavedAddress({
    id: 'addr-1',
    label: 'Văn phòng',
    recipientName: 'Công ty PixelCore',
    phone: '0901234567',
    province: 'Thành phố Hồ Chí Minh',
    district: 'Quận 1',
    ward: 'Phường Bến Nghé',
    addressLine: '12 Nguyễn Huệ',
    isDefault: false,
  })
  assert.equal(fromSaved.recipient, 'Công ty PixelCore')
  assert.equal(fromSaved.ward, 'Phường Bến Nghé')
  assert.equal(fromSaved.addressLine, '12 Nguyễn Huệ')

  const canonical = canonicalizeShippingLocation(
    { recipient: 'Nhân', phone: '0913407875', province: 'TP. Hồ Chí Minh', district: 'Bình Thạnh', ward: '12', addressLine: '5/12' },
    provinces,
    { [binhThanh.code]: binhThanhWards }
  )
  assert.equal(canonical.province, 'Thành phố Hồ Chí Minh')
  assert.equal(canonical.district, 'Quận Bình Thạnh')
  assert.equal(canonical.ward, 'Phường 12')
})

test('pending VNPay orders can resume payment when unpaid or failed before deadline', async () => {
  const now = Date.parse('2026-12-02T07:00:00Z')
  const future = '2026-12-02T07:15:00Z'
  const past = '2026-12-02T06:59:59Z'

  const failedVnpay = { paymentMethod: 'VNPAY', status: 'PENDING_PAYMENT', paymentStatus: 'FAILED', expiresAt: future }
  const unpaidVnpay = { paymentMethod: 'VNPAY', status: 'PENDING_PAYMENT', paymentStatus: 'UNPAID', expiresAt: future }
  const paidVnpay = { paymentMethod: 'VNPAY', status: 'CONFIRMED', paymentStatus: 'PAID', expiresAt: future }
  const expiredFailedVnpay = { paymentMethod: 'VNPAY', status: 'PENDING_PAYMENT', paymentStatus: 'FAILED', expiresAt: past }
  const pendingCod = { paymentMethod: 'COD', status: 'PENDING_CONFIRMATION', paymentStatus: 'UNPAID', expiresAt: future }

  assert.equal(canResumeVnpayPayment(failedVnpay, now), true)
  assert.equal(canResumeVnpayPayment(unpaidVnpay, now), true)
  assert.equal(canCancelOrder(failedVnpay, now), true)
  assert.equal(isOrderPaymentWindowExpired(failedVnpay, now), false)

  assert.equal(canResumeVnpayPayment(paidVnpay, now), false)
  assert.equal(canResumeVnpayPayment(pendingCod, now), false)
  assert.equal(canResumeVnpayPayment(expiredFailedVnpay, now), false)
  assert.equal(canCancelOrder(expiredFailedVnpay, now), false)
  assert.equal(isOrderPaymentWindowExpired(expiredFailedVnpay, now), true)

  const seenCalls = []
  const paymentUrl = await requestVnpayPaymentUrl({
    orderId: 'order-1',
    amount: 18910000,
    idempotencyKey: 'retry-key-123',
    createVnpayUrl: async (orderId, amount, key) => {
      seenCalls.push({ orderId, amount, key })
      return { data: { paymentUrl: 'https://sandbox.vnpayment.vn/paymentv2/vpcpay.html?vnp_TxnRef=' + key } }
    },
  })
  assert.deepEqual(seenCalls, [{ orderId: 'order-1', amount: 18910000, key: 'retry-key-123' }])
  assert.match(paymentUrl, /^https:\/\/sandbox\.vnpayment\.vn\//)

  await assert.rejects(
    () => requestVnpayPaymentUrl({
      orderId: 'order-1',
      amount: 18910000,
      idempotencyKey: 'bad-url',
      createVnpayUrl: async () => ({ data: { paymentUrl: '' } }),
    }),
    /đường dẫn thanh toán VNPay/,
  )
})
