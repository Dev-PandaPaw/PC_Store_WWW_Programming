import http from './http'

const customer = '/v1/orders'
const admin = '/v1/admin/orders'

export const orderApi = {
  adminAccount: () => http.get(`${admin}/account`),
  account: () => http.get(`${customer}/account`),
  shippingOptions: (province = '', district = '') =>
    http.get(`${customer}/shipping-options`, { params: { province, district } }),
  vouchers: () => http.get(`${customer}/vouchers`),
  quote: body => http.post(`${customer}/quotes`, body),
  drafts: (page, signal) => http.get(`${customer}/quotes`, { params: { page }, signal, timeout: 8000 }),
  draft: (id, signal) => http.get(`${customer}/quotes/${encodeURIComponent(id)}`, { signal, timeout: 8000 }),
  place: (body, key) => http.post(customer, body, { headers: { 'Idempotency-Key': key }, timeout: 20000 }),
  checkIdempotency: key => http.get(`${customer}/idempotency/${encodeURIComponent(key)}`, { timeout: 10000 }),
  get: (id, management = false, signal) => http.get(`${management ? admin : customer}/${id}`, { signal }),
  list: (management, page = 0, signal) => http.get(management ? admin : customer, { params: { page }, signal }),
  summaries: (page, signal) => http.get(`${customer}/summaries`, { params: { page }, signal, timeout: 8000 }),
  cancel: order => http.post(`${customer}/${order.id}/cancel`, { version: order.version, status: 'CANCELLED', reason: 'Khách hàng hủy đơn' }),
  createVnpayUrl: (orderId, amount, idempotencyKey) =>
    http.post('/v1/payments/vnpay/create-url', { orderId, amount, idempotencyKey }),
  transition: (order, status, reason) => http.patch(`${admin}/${order.id}/status`, { version: order.version, status, reason }),
}

export const orderError = error => {
  const data = error?.response?.data
  if (data?.invalidParams && typeof data.invalidParams === 'object') {
    const firstFieldMsg = Object.values(data.invalidParams).find(Boolean)
    if (firstFieldMsg && (!data.detail || data.detail === 'Dữ liệu đầu vào không hợp lệ')) {
      return String(firstFieldMsg)
    }
  }
  return (
    data?.detail ||
    'Không nhận được phản hồi từ máy chủ. Hệ thống sẽ kiểm tra trạng thái đơn trước khi thử lại.'
  )
}

export const orderLabels = {
  PENDING_PAYMENT: 'Chờ thanh toán',
  PENDING_CONFIRMATION: 'Chờ xác nhận',
  CONFIRMED: 'Đã xác nhận',
  PROCESSING: 'Đang chuẩn bị hàng',
  SHIPPING: 'Đang giao hàng',
  DELIVERED: 'Đã giao hàng',
  COMPLETED: 'Hoàn tất',
  CANCELLED: 'Đã hủy',
  EXPIRED: 'Hết hạn',
  UNPAID: 'Chưa thanh toán',
  PAID: 'Đã thanh toán',
  FAILED: 'Thanh toán thất bại',
  REVIEW_REQUIRED: 'Cần đối soát thanh toán',
}

export const shippingMethodLabels = {
  EXPRESS: 'Vận chuyển nhanh',
  INSTANT: 'Ship hỏa tốc 2h',
  STORE_PICKUP: 'Nhận tại cửa hàng',
}

export const paymentMethodLabels = {
  COD: 'Thanh toán khi nhận hàng (COD)',
  VNPAY: 'Thanh toán trực tuyến (VNPay)',
}
