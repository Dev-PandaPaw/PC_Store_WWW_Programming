import http, { ensureCsrfToken } from './http.js'

export const WARRANTY_STATUS_LABELS = {
  SUBMITTED: 'Đã gửi yêu cầu',
  APPROVED: 'Đã duyệt tiếp nhận',
  RECEIVED: 'Đã nhận sản phẩm',
  IN_PROGRESS: 'Đang kiểm tra / sửa chữa',
  RESOLVED: 'Đã xử lý xong',
  COMPLETED: 'Hoàn tất bàn giao',
  REJECTED: 'Từ chối bảo hành',
  CANCELLED: 'Đã hủy',
}

export const WARRANTY_STATUS_TONES = {
  SUBMITTED: 'pending',
  APPROVED: 'progress',
  RECEIVED: 'progress',
  IN_PROGRESS: 'progress',
  RESOLVED: 'positive',
  COMPLETED: 'positive',
  REJECTED: 'negative',
  CANCELLED: 'muted',
}

export const WARRANTY_ISSUE_OPTIONS = [
  { value: 'HARDWARE_DEFECT', label: 'Lỗi phần cứng / hoạt động chập chờn' },
  { value: 'NO_POWER', label: 'Không lên nguồn / không khởi động' },
  { value: 'DISPLAY_OR_NOISE', label: 'Lỗi hiển thị / quá nhiệt / tiếng ồn bất thường' },
  { value: 'DOA_EXCHANGE', label: 'Lỗi kỹ thuật ngay khi nhận hàng (DOA)' },
  { value: 'OTHER', label: 'Lỗi kỹ thuật khác' },
]

export const WARRANTY_SERVICE_OPTIONS = [
  {
    value: 'COURIER',
    label: 'Thu hồi / trả bảo hành tại địa chỉ',
    description: 'Đơn vị vận chuyển đến lấy và trả sản phẩm tận nơi theo địa chỉ bạn cung cấp.',
  },
  {
    value: 'STORE_PICKUP',
    label: 'Mang trực tiếp đến showroom PixelCore',
    description: 'Khách hàng mang sản phẩm và phiếu bảo hành đến trực tiếp trung tâm bảo hành PixelCore.',
  },
]

export const CATEGORY_WARRANTY_DEFAULTS = {
  case: 12,
  mouse: 24,
  keyboard: 24,
  cooling: 24,
  'pc-office': 24,
  'pc-gaming': 36,
  'pc-workstation': 36,
  cpu: 36,
  mainboard: 36,
  vga: 36,
  monitor: 36,
  psu: 36,
  storage: 36,
  ram: 60,
}

export function defaultWarrantyMonthsForCategory(categorySlug) {
  if (!categorySlug) return 24
  return CATEGORY_WARRANTY_DEFAULTS[String(categorySlug).trim().toLowerCase()] ?? 24
}

export const ADMIN_WARRANTY_TRANSITIONS = {
  SUBMITTED: ['APPROVED', 'REJECTED'],
  APPROVED: ['RECEIVED', 'REJECTED'],
  RECEIVED: ['IN_PROGRESS', 'REJECTED'],
  IN_PROGRESS: ['RESOLVED', 'REJECTED'],
  RESOLVED: ['COMPLETED'],
  COMPLETED: [],
  REJECTED: [],
  CANCELLED: [],
}

export const MAX_WARRANTY_IMAGES = 5
export const MAX_WARRANTY_IMAGE_BYTES = 5 * 1024 * 1024
const ALLOWED_WARRANTY_IMAGE_TYPES = new Set(['image/jpeg', 'image/jpg', 'image/png', 'image/webp'])

export function validateWarrantyImageFile(file) {
  if (!file || file.size <= 0) {
    return 'Vui lòng chọn tệp ảnh hợp lệ.'
  }
  if (file.size > MAX_WARRANTY_IMAGE_BYTES) {
    return 'Kích thước ảnh minh họa tối đa 5 MB.'
  }
  if (file.type && !ALLOWED_WARRANTY_IMAGE_TYPES.has(file.type.toLowerCase())) {
    return 'Chỉ hỗ trợ ảnh định dạng JPG, PNG hoặc WEBP.'
  }
  return ''
}

export function extractWarrantyError(error, fallback = 'Không thể xử lý yêu cầu bảo hành. Vui lòng thử lại.') {
  const data = error?.response?.data
  if (data?.invalidParams && typeof data.invalidParams === 'object') {
    const first = Object.values(data.invalidParams).find(Boolean)
    if (first && (!data.detail || data.detail === 'Dữ liệu đầu vào không hợp lệ')) {
      return String(first)
    }
  }
  return data?.detail || data?.error?.message || data?.message || error?.message || fallback
}

export const warrantyApi = {
  eligibleItems: signal => http.get('/warranties/eligible-items', { signal }),
  lookup: (code, signal) => http.get('/warranties/lookup', { params: { code }, signal }),
  listMyRequests: signal => http.get('/warranties/requests', { signal }),
  getMyRequest: (id, signal) => http.get(`/warranties/requests/${id}`, { signal }),
  createRequest: async payload => {
    await ensureCsrfToken()
    return http.post('/warranties/requests', payload)
  },
  cancelRequest: async (id, reason = '') => {
    await ensureCsrfToken()
    return http.post(`/warranties/requests/${id}/cancel`, { reason })
  },
  uploadImage: async file => {
    await ensureCsrfToken()
    const formData = new FormData()
    formData.append('file', file)
    return http.post('/warranties/images', formData, {
      headers: { 'Content-Type': undefined },
    })
  },
}

export const warrantyAdminApi = {
  list: ({ query = '', status = '', page = 0 } = {}, signal) => {
    const params = { page }
    if (query && query.trim()) params.query = query.trim()
    if (status) params.status = status
    return http.get('/admin/warranties', { params, signal })
  },
  get: (id, signal) => http.get(`/admin/warranties/${id}`, { signal }),
  transition: async (id, payload) => {
    await ensureCsrfToken()
    return http.patch(`/admin/warranties/${id}/status`, payload)
  },
}
