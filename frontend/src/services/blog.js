import http, { ensureCsrfToken } from './http'

export function extractBlogError(err, fallback = 'Đã xảy ra lỗi khi xử lý bài viết.') {
  const data = err?.response?.data
  if (data?.invalidParams && typeof data.invalidParams === 'object') {
    const firstMsg = Object.values(data.invalidParams).find(Boolean)
    if (firstMsg) return String(firstMsg)
  }
  if (data?.fieldErrors && typeof data.fieldErrors === 'object') {
    const firstFieldMsg = Object.values(data.fieldErrors).find(Boolean)
    if (firstFieldMsg) return String(firstFieldMsg)
  }
  if (data?.detail) return data.detail
  if (data?.message) return data.message
  if (err?.response?.status === 409) return 'Đường dẫn (slug) bài viết đã tồn tại.'
  if (err?.response?.status === 403) return 'Bạn không có quyền quản trị để thực hiện thao tác này.'
  if (err?.response?.status === 401) return 'Phiên đăng nhập đã hết hạn. Vui lòng đăng nhập lại.'
  return fallback
}

export async function fetchPublishedArticles({ q = '', category = '', page = 0, size = 20 } = {}) {
  const params = { page, size }
  if (q && q.trim()) params.q = q.trim()
  if (category && category.trim()) params.category = category.trim()
  const { data } = await http.get('/blog/articles', { params })
  return data
}

export async function fetchPublishedArticleBySlug(slug) {
  const { data } = await http.get(`/blog/articles/${encodeURIComponent(slug)}`)
  return data
}

export async function fetchAdminBlogArticles({
  query = '',
  category = 'ALL',
  published = 'ALL',
  page = 0,
  size = 12,
} = {}) {
  const params = { page, size }
  if (query && query.trim()) params.query = query.trim()
  if (category && category !== 'ALL') params.category = category
  if (published === 'PUBLISHED') params.published = true
  if (published === 'DRAFT') params.published = false
  const { data } = await http.get('/admin/blog/articles', { params })
  return data
}

export async function fetchAdminBlogArticle(slug) {
  const { data } = await http.get(`/admin/blog/articles/${encodeURIComponent(slug)}`)
  return data
}

export async function createAdminBlogArticle(payload) {
  await ensureCsrfToken()
  const { data } = await http.post('/admin/blog/articles', payload)
  return data
}

export async function updateAdminBlogArticle(slug, payload) {
  await ensureCsrfToken()
  const { data } = await http.put(`/admin/blog/articles/${encodeURIComponent(slug)}`, payload)
  return data
}

export async function toggleAdminBlogPublish(slug, published) {
  await ensureCsrfToken()
  const { data } = await http.patch(`/admin/blog/articles/${encodeURIComponent(slug)}/publish`, {
    published,
  })
  return data
}

export async function deleteAdminBlogArticle(slug) {
  await ensureCsrfToken()
  await http.delete(`/admin/blog/articles/${encodeURIComponent(slug)}`)
}

export async function syncAdminBlogMongo() {
  await ensureCsrfToken()
  const { data } = await http.post('/admin/blog/sync')
  return data
}

export async function fetchAdminMongoStatus() {
  const { data } = await http.get('/admin/blog/mongo-status')
  return data
}

