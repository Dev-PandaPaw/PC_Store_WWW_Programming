import { ADMIN_HOME, hasAdminRole } from './authorization.js'
import { componentItems, packSelectionId, selectedCartComponents } from './cartPacks.js'

export const SELECTED_CART_STORAGE_KEY = 'pcstore:selectedCartIds'

export function shippingFromCustomer(customer) {
  return {
    recipient: customer?.recipientName || customer?.fullName || customer?.name || '',
    phone: customer?.shippingPhone || customer?.phone || '',
    province: customer?.province || '',
    district: customer?.district || '',
    ward: customer?.ward || '',
    addressLine: customer?.addressLine || '',
  }
}

export function shippingFromSavedAddress(address) {
  if (!address) return shippingFromCustomer(null)
  return {
    recipient: address.recipientName || '',
    phone: address.phone || '',
    province: address.province || '',
    district: address.district || '',
    ward: address.ward || '',
    addressLine: address.addressLine || '',
  }
}

export function loginDestination(from, user) {
  if (from && typeof from === 'object') from = `${from.pathname || '/'}${from.search || ''}`
  if (typeof from === 'string' && /^\/(?!\/|\\)/.test(from) && !from.startsWith('/login')) return from
  return hasAdminRole(user) ? ADMIN_HOME : '/'
}

// A late account response must never replace what the customer is typing.
export function mergeCustomerShipping(shipping, customer, edited) {
  const latest = shippingFromCustomer(customer)
  const pick = (key) => (edited.has(key) ? shipping[key] : (latest[key] || shipping[key]))
  return {
    ...shipping,
    recipient: edited.has('recipient') ? shipping.recipient : latest.recipient,
    phone: edited.has('phone') ? shipping.phone : latest.phone,
    province: pick('province'),
    district: pick('district'),
    ward: pick('ward'),
    addressLine: pick('addressLine'),
  }
}

export function shortOrderCode(code) {
  if (!code || code.length <= 16) return code || ''
  const reference = code.replace(/^PC-/i, '').replace(/-/g, '')
  return `PC-${reference.slice(0, 4).toUpperCase()}-${reference.slice(-4).toUpperCase()}`
}

export function resolveSelectedCartItems(items, selectedIds) {
  if (!Array.isArray(items) || items.length === 0) return []
  if (!Array.isArray(selectedIds)) return items
  const selectedSet = new Set(selectedIds)
  return items.filter(item => selectedSet.has(item.id || item.productId))
}

export function calculateSelectedPreview(items, selectedIds) {
  const chosen = resolveSelectedCartItems(items, selectedIds)
  return {
    selectedItems: chosen,
    selectedSkuCount: chosen.length,
    selectedQuantity: chosen.reduce((sum, item) => sum + item.quantity, 0),
    selectedSubtotal: chosen.reduce((sum, item) => sum + Number(item.price ?? item.unitPrice ?? 0) * item.quantity, 0),
  }
}

export function checkoutPurchaseRows(items, selectedIds, quantities) {
  const selected = resolveSelectedCartItems(items, selectedIds)
    .map(item => ({ ...item, quantity: quantities[item.id] ?? item.quantity }))
  const totals = new Map(componentItems(selectedCartComponents(selected)).map(part =>
    [part.productId ?? part.id, part.quantity]))
  return selected.map(item => {
    const parts = item.packId ? componentItems(item.items) : [{ ...item, quantity: 1 }]
    const limits = parts.map(part => {
      const stock = Math.min(99, part.availableQuantity ?? 99)
      const otherRows = totals.get(part.productId ?? part.id) - part.quantity * item.quantity
      return Math.floor((stock - otherRows) / part.quantity)
    })
    return { ...item, purchaseLimit: Math.max(0, Math.min(99, ...limits)) }
  })
}

export function voucherOrderSubtotal(selectedItems) {
  return componentItems(selectedCartComponents(selectedItems)).reduce((subtotal, item) => {
    const unitPriceInHundredths = Math.round(Number(item.unitPrice ?? item.price) * 100)
    return subtotal + Math.round(unitPriceInHundredths * item.quantity / 100)
  }, 0)
}

export function voucherDiscount(voucher, subtotal, now = Date.now()) {
  if (!voucher || subtotal < Number(voucher.minOrderSubtotal ?? 0) || Date.parse(voucher.expiresAt) <= now) {
    return 0
  }

  let discount = Math.round(Number(voucher.discountValue))
  if (voucher.discountType === 'PERCENT') {
    const rateInBasisPoints = Math.round(Number(voucher.discountValue) * 100)
    discount = Math.round(subtotal * rateInBasisPoints / 10_000)
    if (voucher.maxDiscountAmount != null) {
      discount = Math.min(discount, Math.round(Number(voucher.maxDiscountAmount)))
    }
  }
  return Math.max(0, Math.min(discount, subtotal))
}

export function automaticVoucher(vouchers, subtotal, now = Date.now()) {
  let best = null
  for (const voucher of vouchers) {
    const discount = voucherDiscount(voucher, subtotal, now)
    if (discount > (best?.discount ?? 0)) best = { code: voucher.code, discount }
  }
  return best
}

export function resolveVoucherSelection(vouchers = [], subtotal = 0, requestedCode = '', now = Date.now()) {
  const best = automaticVoucher(vouchers, subtotal, now)
  const normalized = String(requestedCode || '').trim().toUpperCase()
  const manual = normalized ? vouchers.find(voucher => voucher.code === normalized) : null
  const manualDiscount = manual ? voucherDiscount(manual, subtotal, now) : 0

  if (manual && manualDiscount > 0 && manual.code !== best?.code) {
    return {
      best,
      selectedCode: manual.code,
      discount: manualDiscount,
      isAuto: false,
    }
  }

  return {
    best,
    selectedCode: best?.code ?? '',
    discount: best?.discount ?? 0,
    isAuto: Boolean(best),
  }
}

export function checkoutDraftSelection(request) {
  const productIds = request.selectedProductIds ?? []
  const packIds = request.selectedPackIds ?? []
  return {
    ids: [...productIds, ...packIds.map(packSelectionId)],
    quantities: {
      ...request.selectedProductQuantities,
      ...Object.fromEntries(packIds.map(id => [packSelectionId(id), request.selectedPackQuantities?.[id] ?? 1])),
    },
  }
}

export function checkoutDraftRemaining(expiresAt, now = Date.now()) {
  return Math.max(0, Math.ceil((Date.parse(expiresAt) - now) / 1000))
}

export function formatDraftRemaining(seconds) {
  return `${Math.floor(seconds / 60)}:${String(seconds % 60).padStart(2, '0')}`
}

export function checkoutReviewRows(quote, selectedItems, packQuantities = {}) {
  const cartRowsById = new Map(selectedItems.map(item => [item.id, item]))
  const remainingLines = new Map(quote.items.map(item => [item.productId, { ...item }]))

  const packs = Object.entries(quote.selectedPacks ?? {}).map(([packId, productIds]) => {
    const id = packSelectionId(packId)
    const pack = cartRowsById.get(id)
    const quantity = packQuantities[packId] ?? pack?.quantity ?? 1
    const items = productIds.map(productId => {
      const line = remainingLines.get(productId)
      line.quantity -= quantity
      const image = pack?.items.find(part => part.productId === productId)?.image
      return { productId, name: line.name, unitPrice: line.unitPrice, image, quantity, purchasable: true }
    })
    const unitPrice = items.reduce((sum, item) => sum + Number(item.unitPrice), 0)
    return { id, packId, name: pack?.name ?? 'Custom PC', quantity, unitPrice, items }
  })

  const products = [...remainingLines.values()]
    .filter(item => item.quantity > 0)
    .map(item => ({ ...item, id: item.productId, image: cartRowsById.get(item.productId)?.image }))
  return [...packs, ...products]
}

export function isReconfirmationError(error) {
  const data = error?.response?.data
  if (!data) return false
  if (data.reconfirmationRequired === true) return true
  const code = data.errorCode || data.code
  return [
    'PRICE_CHANGED',
    'VOUCHER_RECONFIRMATION_REQUIRED',
    'SHIPPING_FEE_CHANGED',
    'CART_SELECTION_CHANGED',
  ].includes(code)
}

/** Errors after which the current quote can no longer be used and the customer must re-quote. */
export function invalidatesQuote(error) {
  const code = error?.response?.data?.errorCode || error?.response?.data?.code
  return [
    'QUOTE_EXPIRED',
    'QUOTE_USED',
    'QUOTE_NOT_FOUND',
    'INSUFFICIENT_STOCK',
    'PRODUCT_DELETED',
    'PRODUCT_UNAVAILABLE',
    'CART_ITEM_NOT_IN_CART',
    'CART_VERSION_CONFLICT',
    'SHIPPING_METHOD_UNSUPPORTED',
    'SHIPPING_ADDRESS_UNSUPPORTED',
    'INVALID_SHIPPING_ADDRESS',
  ].includes(code)
}

/** Validates the 3-level administrative address chosen from the official lists. */
export function administrativeAddressError({ province, district, ward, wards }) {
  if (!province) return 'Vui lòng chọn tỉnh / thành phố hợp lệ từ danh sách.'
  if (!district) return 'Vui lòng chọn quận / huyện thuộc tỉnh / thành phố đã chọn.'
  if (Array.isArray(wards) && wards.length > 0 && !ward) {
    return 'Vui lòng chọn phường / xã thuộc quận / huyện đã chọn.'
  }
  return ''
}

export function isTimeoutOrNetworkError(error) {
  return !error?.response || error.code === 'ECONNABORTED'
}

export function canCancelOrder(order, now = Date.now()) {
  if (!order) return false
  return ['PENDING_PAYMENT', 'PENDING_CONFIRMATION'].includes(order.status)
    && order.paymentStatus !== 'PAID'
    && Date.parse(order.expiresAt) > now
}

export function canResumeVnpayPayment(order, now = Date.now()) {
  if (!order) return false
  return order.paymentMethod === 'VNPAY'
    && order.status === 'PENDING_PAYMENT'
    && !['PAID', 'REVIEW_REQUIRED'].includes(order.paymentStatus)
    && Date.parse(order.expiresAt) > now
}

export function isOrderPaymentWindowExpired(order, now = Date.now()) {
  if (!order) return false
  const expiry = Date.parse(order.expiresAt)
  return ['PENDING_PAYMENT', 'PENDING_CONFIRMATION'].includes(order.status)
    && order.paymentStatus !== 'PAID'
    && Number.isFinite(expiry)
    && expiry <= now
}

export async function requestVnpayPaymentUrl({
  orderId,
  amount,
  createVnpayUrl,
  idempotencyKey = crypto.randomUUID(),
}) {
  const response = await createVnpayUrl(orderId, amount, idempotencyKey)
  const data = response?.data ?? response
  const paymentUrl = typeof data === 'string'
    ? data
    : (data?.paymentUrl || data?.url)

  if (!paymentUrl || typeof paymentUrl !== 'string' || !paymentUrl.startsWith('http')) {
    throw new Error('Không nhận được đường dẫn thanh toán VNPay hợp lệ từ máy chủ.')
  }
  return paymentUrl
}

/**
 * Places an order with an Idempotency-Key. If the request times out or loses network connection,
 * checks the operation result on the backend BEFORE allowing a retry so an already-created order
 * is immediately recovered instead of re-submitted blindly.
 */
export async function placeOrderWithTimeoutCheck({
  quoteId,
  paymentMethod,
  idempotencyKey,
  hadPriorTimeout = false,
  placeRequest,
  checkIdempotency,
}) {
  // A previous attempt with this key timed out: ask the backend first so an order that was
  // already committed is recovered without sending another POST.
  if (hadPriorTimeout) {
    try {
      const prior = await checkIdempotency(idempotencyKey)
      if (prior?.status === 200 && prior?.data?.id) {
        return { order: prior.data, recoveredFromTimeout: true }
      }
    } catch {
      // 404 / network: no committed order yet, continue with the same key
    }
  }
  try {
    const response = await placeRequest({ quoteId, paymentMethod }, idempotencyKey)
    return { order: response.data, recoveredFromTimeout: false }
  } catch (error) {
    if (!isTimeoutOrNetworkError(error)) {
      throw error
    }
    try {
      const checkResponse = await checkIdempotency(idempotencyKey)
      if (checkResponse?.status === 200 && checkResponse?.data?.id) {
        return { order: checkResponse.data, recoveredFromTimeout: true }
      }
    } catch {
      // Fall through so caller can safely retry using the exact same idempotencyKey
    }
    error.canRetrySameKey = true
    error.idempotencyKey = idempotencyKey
    throw error
  }
}
