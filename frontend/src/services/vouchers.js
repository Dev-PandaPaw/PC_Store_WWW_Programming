import http from './http'

const admin = '/v1/admin/vouchers'

export const voucherAdminApi = {
  list: (query, page, signal) => http.get(admin, { params: { query, page }, signal }),
  create: (code, settings) => http.post(admin, { code, settings }),
  update: (code, version, settings) => http.patch(`${admin}/${encodeURIComponent(code)}`, { version, settings }),
}
