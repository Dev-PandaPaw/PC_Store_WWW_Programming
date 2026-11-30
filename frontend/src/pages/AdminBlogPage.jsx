import React, { useCallback, useEffect, useState } from 'react'
import { Link } from 'react-router-dom'
import { useCatalog } from '../contexts/catalogContextStore'
import {
  createAdminBlogArticle,
  deleteAdminBlogArticle,
  extractBlogError,
  fetchAdminBlogArticles,
  fetchAdminMongoStatus,
  syncAdminBlogMongo,
  toggleAdminBlogPublish,
  updateAdminBlogArticle,
} from '../services/blog'

const IMAGE_CATEGORY_OPTIONS = [
  { value: 'pc-gaming', label: 'PC Gaming' },
  { value: 'cpu', label: 'CPU / Vi xử lý' },
  { value: 'mainboard', label: 'Mainboard / Bo mạch chủ' },
  { value: 'vga', label: 'VGA / Card đồ họa' },
  { value: 'ram', label: 'Bộ nhớ RAM' },
  { value: 'storage', label: 'Lưu trữ SSD' },
  { value: 'cooling', label: 'Tản nhiệt' },
  { value: 'case', label: 'Vỏ case' },
  { value: 'psu', label: 'Nguồn máy tính' },
  { value: 'monitor', label: 'Màn hình' },
  { value: 'keyboard', label: 'Bàn phím & Chuột' },
  { value: 'pc-office', label: 'PC Văn phòng / Góc làm việc' },
  { value: 'pc-workstation', label: 'PC Đồ họa / Workstation' },
  { value: 'promo-build', label: 'Banner Ưu đãi Build PC' },
  { value: 'promo-collection', label: 'Banner Gian hàng HSSV' },
  { value: 'promo-i5', label: 'Banner PC i5 / RTX 5060' },
]

const tableHeaderStyle = {
  textAlign: 'left',
  padding: '0.75rem 0.9rem',
  fontSize: '0.8rem',
  fontWeight: 700,
  color: '#475569',
  borderBottom: '1px solid #e2e8f0',
  background: '#f8fafc',
  whiteSpace: 'nowrap',
}

const tableCellStyle = {
  padding: '0.8rem 0.9rem',
  fontSize: '0.86rem',
  color: '#0f172a',
  borderBottom: '1px solid #f1f5f9',
  verticalAlign: 'middle',
}

const inputStyle = {
  width: '100%',
  padding: '0.55rem 0.7rem',
  border: '1px solid #cbd5e1',
  borderRadius: '8px',
  fontSize: '0.88rem',
  color: '#0f172a',
  background: '#ffffff',
}

const labelStyle = {
  display: 'block',
  fontSize: '0.82rem',
  fontWeight: 600,
  color: '#334155',
  marginBottom: '0.32rem',
}

function createEmptyForm() {
  const today = new Date().toISOString().slice(0, 10)
  return {
    slug: '',
    title: '',
    excerpt: '',
    category: 'Cấu hình',
    imageCategory: 'pc-gaming',
    readMinutes: 4,
    date: today,
    intro: '',
    takeaway: '',
    promotion: false,
    published: true,
    sortOrder: 0,
    relatedCategoriesText: 'pc-gaming, cpu, vga',
    sourcesText: '',
    sections: [
      {
        heading: '',
        paragraphsText: '',
        bulletsText: '',
      },
    ],
  }
}

function mapArticleToForm(article) {
  return {
    slug: article.slug || '',
    title: article.title || '',
    excerpt: article.excerpt || '',
    category: article.category || 'Cấu hình',
    imageCategory: article.imageCategory || 'pc-gaming',
    readMinutes: article.readMinutes || 4,
    date: article.date || new Date().toISOString().slice(0, 10),
    intro: article.intro || '',
    takeaway: article.takeaway || '',
    promotion: Boolean(article.promotion),
    published: article.published !== false,
    sortOrder: Number.isFinite(article.sortOrder) ? article.sortOrder : 0,
    relatedCategoriesText: Array.isArray(article.relatedCategories)
      ? article.relatedCategories.join(', ')
      : '',
    sourcesText: Array.isArray(article.sources)
      ? article.sources.map((s) => `${s.name} | ${s.url}`).join('\n')
      : '',
    sections:
      Array.isArray(article.sections) && article.sections.length > 0
        ? article.sections.map((sec) => ({
            heading: sec.heading || '',
            paragraphsText: Array.isArray(sec.paragraphs) ? sec.paragraphs.join('\n') : '',
            bulletsText: Array.isArray(sec.bullets) ? sec.bullets.join('\n') : '',
          }))
        : [{ heading: '', paragraphsText: '', bulletsText: '' }],
  }
}

function buildPayloadFromForm(form) {
  const sections = form.sections
    .map((sec) => ({
      heading: sec.heading.trim(),
      paragraphs: sec.paragraphsText
        .split('\n')
        .map((line) => line.trim())
        .filter(Boolean),
      bullets: sec.bulletsText
        .split('\n')
        .map((line) => line.trim())
        .filter(Boolean),
    }))
    .filter((sec) => sec.heading.length > 0)

  const relatedCategories = form.relatedCategoriesText
    .split(',')
    .map((item) => item.trim().toLowerCase())
    .filter(Boolean)

  const sources = form.sourcesText
    .split('\n')
    .map((line) => line.trim())
    .filter(Boolean)
    .map((line) => {
      const idx = line.indexOf('|')
      if (idx === -1) return null
      const name = line.slice(0, idx).trim()
      const url = line.slice(idx + 1).trim()
      return name && url ? { name, url } : null
    })
    .filter(Boolean)

  return {
    slug: form.slug.trim() || undefined,
    title: form.title.trim(),
    excerpt: form.excerpt.trim(),
    category: form.category.trim(),
    imageCategory: form.imageCategory,
    readMinutes: Math.max(1, Math.min(60, Number(form.readMinutes) || 4)),
    date: form.date,
    intro: form.intro.trim(),
    takeaway: form.takeaway.trim(),
    promotion: Boolean(form.promotion),
    published: Boolean(form.published),
    sortOrder: Number(form.sortOrder) || 0,
    sections,
    relatedCategories,
    sources,
  }
}

export default function AdminBlogPage() {
  const { retry: refreshStorefront } = useCatalog()

  const [queryInput, setQueryInput] = useState('')
  const [appliedQuery, setAppliedQuery] = useState('')
  const [categoryFilter, setCategoryFilter] = useState('ALL')
  const [publishedFilter, setPublishedFilter] = useState('ALL')
  const [page, setPage] = useState(0)

  const [data, setData] = useState({
    items: [],
    page: 0,
    size: 12,
    totalElements: 0,
    totalPages: 0,
    categories: [],
    storageEngine: 'MONGODB',
    totalPublished: 0,
    totalDrafts: 0,
  })
  const [mongoInfo, setMongoInfo] = useState(null)
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState('')
  const [notice, setNotice] = useState('')

  const [editorMode, setEditorMode] = useState(null) // 'create' | 'edit' | null
  const [editingSlug, setEditingSlug] = useState('')
  const [form, setForm] = useState(createEmptyForm)
  const [formError, setFormError] = useState('')
  const [saving, setSaving] = useState(false)

  const [deletingArticle, setDeletingArticle] = useState(null)
  const [busySlug, setBusySlug] = useState('')
  const [syncing, setSyncing] = useState(false)

  const invalidateStorefrontCache = useCallback(() => {
    try {
      localStorage.removeItem('pc_catalog_cache')
    } catch {}
    if (typeof refreshStorefront === 'function') {
      refreshStorefront()
    }
  }, [refreshStorefront])

  const loadArticles = useCallback(async () => {
    setLoading(true)
    setError('')
    try {
      const [pageData, statusData] = await Promise.all([
        fetchAdminBlogArticles({
          query: appliedQuery,
          category: categoryFilter,
          published: publishedFilter,
          page,
          size: 12,
        }),
        fetchAdminMongoStatus().catch(() => null),
      ])
      setData(pageData)
      if (statusData) setMongoInfo(statusData)
    } catch (err) {
      setError(extractBlogError(err, 'Không tải được danh sách bài viết từ MongoDB.'))
    } finally {
      setLoading(false)
    }
  }, [appliedQuery, categoryFilter, publishedFilter, page])

  useEffect(() => {
    document.title = 'Quản lý bài viết | PixelCore Admin'
    return () => {
      document.title = 'PixelCore - Cửa Hàng PC & Linh Kiện'
    }
  }, [])

  useEffect(() => {
    loadArticles()
  }, [loadArticles])

  const handleSearchSubmit = (event) => {
    event.preventDefault()
    setPage(0)
    setAppliedQuery(queryInput.trim())
  }

  const openCreateModal = () => {
    setForm(createEmptyForm())
    setEditingSlug('')
    setFormError('')
    setEditorMode('create')
  }

  const openEditModal = (article) => {
    setForm(mapArticleToForm(article))
    setEditingSlug(article.slug)
    setFormError('')
    setEditorMode('edit')
  }

  const closeEditor = () => {
    if (saving) return
    setEditorMode(null)
    setEditingSlug('')
    setFormError('')
  }

  const updateSection = (index, field, value) => {
    setForm((prev) => ({
      ...prev,
      sections: prev.sections.map((sec, idx) =>
        idx === index ? { ...sec, [field]: value } : sec,
      ),
    }))
  }

  const addSection = () => {
    setForm((prev) => ({
      ...prev,
      sections: [...prev.sections, { heading: '', paragraphsText: '', bulletsText: '' }],
    }))
  }

  const removeSection = (index) => {
    setForm((prev) => {
      if (prev.sections.length <= 1) return prev
      return {
        ...prev,
        sections: prev.sections.filter((_, idx) => idx !== index),
      }
    })
  }

  const handleSaveArticle = async (event) => {
    event.preventDefault()
    setFormError('')
    setNotice('')

    const payload = buildPayloadFromForm(form)
    if (!payload.title || !payload.excerpt || !payload.intro) {
      setFormError('Vui lòng điền đầy đủ tiêu đề, mô tả ngắn và đoạn mở đầu.')
      return
    }
    if (payload.sections.length === 0 || payload.sections.some((s) => s.paragraphs.length === 0)) {
      setFormError('Mỗi mục nội dung cần có tiêu đề và ít nhất 1 đoạn văn.')
      return
    }

    setSaving(true)
    try {
      if (editorMode === 'create') {
        const created = await createAdminBlogArticle(payload)
        setNotice(`Đã tạo bài viết "${created.title}" trên MongoDB.`)
      } else {
        const updated = await updateAdminBlogArticle(editingSlug, payload)
        setNotice(`Đã cập nhật bài viết "${updated.title}".`)
      }
      setEditorMode(null)
      invalidateStorefrontCache()
      await loadArticles()
    } catch (err) {
      setFormError(extractBlogError(err))
    } finally {
      setSaving(false)
    }
  }

  const handleTogglePublish = async (article) => {
    setBusySlug(article.slug)
    setError('')
    setNotice('')
    try {
      const updated = await toggleAdminBlogPublish(article.slug, !article.published)
      setNotice(
        updated.published
          ? `Đã hiển thị bài viết "${updated.title}".`
          : `Đã ẩn bài viết "${updated.title}".`,
      )
      invalidateStorefrontCache()
      await loadArticles()
    } catch (err) {
      setError(extractBlogError(err))
    } finally {
      setBusySlug('')
    }
  }

  const handleConfirmDelete = async () => {
    if (!deletingArticle) return
    setBusySlug(deletingArticle.slug)
    setError('')
    setNotice('')
    try {
      await deleteAdminBlogArticle(deletingArticle.slug)
      setNotice(`Đã xóa bài viết "${deletingArticle.title}" khỏi MongoDB.`)
      setDeletingArticle(null)
      invalidateStorefrontCache()
      await loadArticles()
    } catch (err) {
      setError(extractBlogError(err))
    } finally {
      setBusySlug('')
    }
  }

  const handleSyncSeed = async () => {
    setSyncing(true)
    setError('')
    setNotice('')
    try {
      const result = await syncAdminBlogMongo()
      setNotice(
        `Đồng bộ hoàn tất: bổ sung ${result.insertedArticles} bài viết mẫu, ${result.migratedActivityLogs} nhật ký hành vi sang MongoDB (${result.database}).`,
      )
      invalidateStorefrontCache()
      await loadArticles()
    } catch (err) {
      setError(extractBlogError(err, 'Không thể đồng bộ dữ liệu sang MongoDB.'))
    } finally {
      setSyncing(false)
    }
  }

  return (
    <div style={{ maxWidth: '1240px', margin: '0 auto', padding: '1.5rem 1rem 3rem' }}>
      <div
        style={{
          display: 'flex',
          flexWrap: 'wrap',
          justifyContent: 'space-between',
          alignItems: 'flex-start',
          gap: '1rem',
          marginBottom: '1.25rem',
        }}
      >
        <div>
          <h1 style={{ fontSize: '1.45rem', fontWeight: 700, color: '#0f172a', margin: 0 }}>
            Quản lý bài viết Góc kiến thức
          </h1>
          <p style={{ margin: '0.35rem 0 0', fontSize: '0.86rem', color: '#64748b' }}>
            Hiển thị: <strong>{data.totalPublished}</strong> bài viết • Đang ẩn:{' '}
            <strong>{data.totalDrafts}</strong>
            {mongoInfo?.connected && (
              <>
                {' '}
                • Nguồn lưu trữ: <strong>MongoDB ({mongoInfo.database})</strong>
                {typeof mongoInfo.userActivityLogsCount === 'number' &&
                  mongoInfo.userActivityLogsCount >= 0 && (
                    <>
                      {' '}
                      • Nhật ký hành vi: <strong>{mongoInfo.userActivityLogsCount}</strong> bản ghi
                    </>
                  )}
              </>
            )}
          </p>
        </div>

        <div style={{ display: 'flex', gap: '0.6rem', flexWrap: 'wrap' }}>
          <button
            type="button"
            onClick={handleSyncSeed}
            disabled={syncing}
            style={{
              padding: '0.55rem 0.9rem',
              borderRadius: '8px',
              border: '1px solid #cbd5e1',
              background: '#ffffff',
              color: '#334155',
              fontSize: '0.84rem',
              fontWeight: 600,
              cursor: syncing ? 'wait' : 'pointer',
            }}
          >
            {syncing ? 'Đang đồng bộ…' : 'Đồng bộ dữ liệu gốc'}
          </button>
          <button
            type="button"
            onClick={openCreateModal}
            style={{
              padding: '0.55rem 1rem',
              borderRadius: '8px',
              border: '1px solid #0f172a',
              background: '#0f172a',
              color: '#ffffff',
              fontSize: '0.84rem',
              fontWeight: 600,
              cursor: 'pointer',
            }}
          >
            + Viết bài mới
          </button>
        </div>
      </div>

      {notice && (
        <div
          role="status"
          style={{
            marginBottom: '1rem',
            padding: '0.75rem 1rem',
            borderRadius: '8px',
            background: '#f0fdf4',
            border: '1px solid #bbf7d0',
            color: '#166534',
            fontSize: '0.86rem',
          }}
        >
          {notice}
        </div>
      )}

      {error && (
        <div
          role="alert"
          style={{
            marginBottom: '1rem',
            padding: '0.75rem 1rem',
            borderRadius: '8px',
            background: '#fef2f2',
            border: '1px solid #fecaca',
            color: '#991b1b',
            fontSize: '0.86rem',
          }}
        >
          {error}
        </div>
      )}

      <form
        onSubmit={handleSearchSubmit}
        style={{
          display: 'flex',
          flexWrap: 'wrap',
          gap: '0.65rem',
          padding: '0.9rem',
          background: '#ffffff',
          border: '1px solid #e2e8f0',
          borderRadius: '10px',
          marginBottom: '1rem',
        }}
      >
        <input
          type="search"
          placeholder="Tìm theo tiêu đề, chủ đề hoặc slug…"
          value={queryInput}
          onChange={(e) => setQueryInput(e.target.value)}
          style={{ ...inputStyle, flex: '1 1 260px' }}
        />
        <select
          value={categoryFilter}
          onChange={(e) => {
            setCategoryFilter(e.target.value)
            setPage(0)
          }}
          style={{ ...inputStyle, width: 'auto', minWidth: '170px' }}
        >
          <option value="ALL">Tất cả chủ đề</option>
          {data.categories?.map((cat) => (
            <option key={cat} value={cat}>
              {cat}
            </option>
          ))}
        </select>
        <select
          value={publishedFilter}
          onChange={(e) => {
            setPublishedFilter(e.target.value)
            setPage(0)
          }}
          style={{ ...inputStyle, width: 'auto', minWidth: '155px' }}
        >
          <option value="ALL">Tất cả trạng thái</option>
          <option value="PUBLISHED">Đang hiển thị</option>
          <option value="DRAFT">Đang ẩn</option>
        </select>
        <button
          type="submit"
          style={{
            padding: '0.55rem 1rem',
            borderRadius: '8px',
            border: '1px solid #cbd5e1',
            background: '#f8fafc',
            color: '#0f172a',
            fontWeight: 600,
            fontSize: '0.84rem',
            cursor: 'pointer',
          }}
        >
          Lọc
        </button>
        {(appliedQuery || categoryFilter !== 'ALL' || publishedFilter !== 'ALL') && (
          <button
            type="button"
            onClick={() => {
              setQueryInput('')
              setAppliedQuery('')
              setCategoryFilter('ALL')
              setPublishedFilter('ALL')
              setPage(0)
            }}
            style={{
              padding: '0.55rem 0.85rem',
              borderRadius: '8px',
              border: '1px solid transparent',
              background: 'transparent',
              color: '#64748b',
              fontSize: '0.84rem',
              cursor: 'pointer',
            }}
          >
            Đặt lại
          </button>
        )}
      </form>

      <div
        style={{
          background: '#ffffff',
          border: '1px solid #e2e8f0',
          borderRadius: '10px',
          overflowX: 'auto',
        }}
      >
        <table style={{ width: '100%', borderCollapse: 'collapse' }}>
          <thead>
            <tr>
              <th style={tableHeaderStyle}>Bài viết</th>
              <th style={tableHeaderStyle}>Chủ đề</th>
              <th style={tableHeaderStyle}>Cấu trúc</th>
              <th style={tableHeaderStyle}>Ngày đăng</th>
              <th style={tableHeaderStyle}>Trạng thái</th>
              <th style={{ ...tableHeaderStyle, textAlign: 'right' }}>Thao tác</th>
            </tr>
          </thead>
          <tbody>
            {loading ? (
              <tr>
                <td colSpan={6} style={{ ...tableCellStyle, textAlign: 'center', padding: '2rem', color: '#64748b' }}>
                  Đang tải danh sách bài viết…
                </td>
              </tr>
            ) : data.items.length === 0 ? (
              <tr>
                <td colSpan={6} style={{ ...tableCellStyle, textAlign: 'center', padding: '2rem', color: '#64748b' }}>
                  Không có bài viết nào khớp bộ lọc.
                </td>
              </tr>
            ) : (
              data.items.map((article) => (
                <tr key={article.slug}>
                  <td style={{ ...tableCellStyle, maxWidth: '420px' }}>
                    <div style={{ fontWeight: 600, color: '#0f172a', marginBottom: '0.2rem' }}>
                      {article.published ? (
                        <Link
                          to={`/blog/${article.slug}`}
                          target="_blank"
                          rel="noreferrer"
                          style={{ color: '#0f172a', textDecoration: 'none' }}
                        >
                          {article.title}
                        </Link>
                      ) : (
                        article.title
                      )}
                    </div>
                    <div style={{ fontSize: '0.77rem', color: '#64748b' }}>
                      /{article.slug}
                    </div>
                  </td>
                  <td style={tableCellStyle}>
                    <span
                      style={{
                        display: 'inline-block',
                        padding: '0.2rem 0.55rem',
                        borderRadius: '999px',
                        background: '#f1f5f9',
                        color: '#334155',
                        fontSize: '0.78rem',
                        fontWeight: 600,
                      }}
                    >
                      {article.category}
                    </span>
                  </td>
                  <td style={{ ...tableCellStyle, whiteSpace: 'nowrap', color: '#475569' }}>
                    {article.sections?.length || 0} mục • {article.readMinutes} phút
                  </td>
                  <td style={{ ...tableCellStyle, whiteSpace: 'nowrap', color: '#475569' }}>
                    {article.date || '—'}
                  </td>
                  <td style={tableCellStyle}>
                    <span
                      style={{
                        display: 'inline-block',
                        padding: '0.22rem 0.6rem',
                        borderRadius: '999px',
                        fontSize: '0.76rem',
                        fontWeight: 600,
                        background: article.published ? '#dcfce7' : '#f1f5f9',
                        color: article.published ? '#166534' : '#475569',
                      }}
                    >
                      {article.published ? 'Hiển thị' : 'Đang ẩn'}
                    </span>
                  </td>
                  <td style={{ ...tableCellStyle, textAlign: 'right', whiteSpace: 'nowrap' }}>
                    <div style={{ display: 'inline-flex', gap: '0.4rem' }}>
                      <button
                        type="button"
                        onClick={() => openEditModal(article)}
                        disabled={busySlug === article.slug}
                        style={{
                          padding: '0.35rem 0.65rem',
                          borderRadius: '6px',
                          border: '1px solid #cbd5e1',
                          background: '#ffffff',
                          color: '#0f172a',
                          fontSize: '0.8rem',
                          cursor: 'pointer',
                        }}
                      >
                        Sửa
                      </button>
                      <button
                        type="button"
                        onClick={() => handleTogglePublish(article)}
                        disabled={busySlug === article.slug}
                        style={{
                          padding: '0.35rem 0.65rem',
                          borderRadius: '6px',
                          border: '1px solid #cbd5e1',
                          background: '#f8fafc',
                          color: '#334155',
                          fontSize: '0.8rem',
                          cursor: 'pointer',
                        }}
                      >
                        {article.published ? 'Ẩn' : 'Hiện'}
                      </button>
                      <button
                        type="button"
                        onClick={() => setDeletingArticle(article)}
                        disabled={busySlug === article.slug}
                        style={{
                          padding: '0.35rem 0.65rem',
                          borderRadius: '6px',
                          border: '1px solid #fecaca',
                          background: '#fff1f2',
                          color: '#be123c',
                          fontSize: '0.8rem',
                          cursor: 'pointer',
                        }}
                      >
                        Xóa
                      </button>
                    </div>
                  </td>
                </tr>
              ))
            )}
          </tbody>
        </table>
      </div>

      {data.totalPages > 1 && (
        <div
          style={{
            display: 'flex',
            justifyContent: 'space-between',
            alignItems: 'center',
            marginTop: '1rem',
            fontSize: '0.85rem',
            color: '#475569',
          }}
        >
          <span>
            Trang {data.page + 1} / {data.totalPages} ({data.totalElements} bài viết)
          </span>
          <div style={{ display: 'flex', gap: '0.5rem' }}>
            <button
              type="button"
              disabled={page <= 0}
              onClick={() => setPage((p) => Math.max(0, p - 1))}
              style={{
                padding: '0.4rem 0.8rem',
                borderRadius: '6px',
                border: '1px solid #cbd5e1',
                background: '#ffffff',
                cursor: page <= 0 ? 'not-allowed' : 'pointer',
                opacity: page <= 0 ? 0.5 : 1,
              }}
            >
              Trước
            </button>
            <button
              type="button"
              disabled={page + 1 >= data.totalPages}
              onClick={() => setPage((p) => p + 1)}
              style={{
                padding: '0.4rem 0.8rem',
                borderRadius: '6px',
                border: '1px solid #cbd5e1',
                background: '#ffffff',
                cursor: page + 1 >= data.totalPages ? 'not-allowed' : 'pointer',
                opacity: page + 1 >= data.totalPages ? 0.5 : 1,
              }}
            >
              Sau
            </button>
          </div>
        </div>
      )}

      {editorMode && (
        <div
          role="dialog"
          aria-modal="true"
          style={{
            position: 'fixed',
            inset: 0,
            background: 'rgba(15, 23, 42, 0.45)',
            display: 'flex',
            alignItems: 'center',
            justifyContent: 'center',
            padding: '1rem',
            zIndex: 1000,
          }}
        >
          <div
            style={{
              background: '#ffffff',
              borderRadius: '12px',
              width: '100%',
              maxWidth: '820px',
              maxHeight: '90vh',
              overflowY: 'auto',
              padding: '1.5rem',
              boxShadow: '0 20px 40px rgba(15, 23, 42, 0.18)',
            }}
          >
            <div
              style={{
                display: 'flex',
                justifyContent: 'space-between',
                alignItems: 'center',
                marginBottom: '1rem',
                paddingBottom: '0.75rem',
                borderBottom: '1px solid #e2e8f0',
              }}
            >
              <h2 style={{ margin: 0, fontSize: '1.15rem', color: '#0f172a' }}>
                {editorMode === 'create' ? 'Viết bài mới' : 'Chỉnh sửa bài viết'}
              </h2>
              <button
                type="button"
                onClick={closeEditor}
                style={{
                  border: 'none',
                  background: 'transparent',
                  fontSize: '1.2rem',
                  color: '#64748b',
                  cursor: 'pointer',
                }}
              >
                ✕
              </button>
            </div>

            {formError && (
              <div
                role="alert"
                style={{
                  marginBottom: '1rem',
                  padding: '0.65rem 0.9rem',
                  borderRadius: '8px',
                  background: '#fef2f2',
                  border: '1px solid #fecaca',
                  color: '#991b1b',
                  fontSize: '0.84rem',
                }}
              >
                {formError}
              </div>
            )}

            <form onSubmit={handleSaveArticle} style={{ display: 'grid', gap: '0.9rem' }}>
              <div style={{ display: 'grid', gridTemplateColumns: '2fr 1fr', gap: '0.8rem' }}>
                <div>
                  <label style={labelStyle}>Tiêu đề bài viết *</label>
                  <input
                    type="text"
                    required
                    maxLength={250}
                    value={form.title}
                    onChange={(e) => setForm({ ...form, title: e.target.value })}
                    placeholder="Ví dụ: Hướng dẫn chọn SSD NVMe cho sinh viên CNTT"
                    style={inputStyle}
                  />
                </div>
                <div>
                  <label style={labelStyle}>Slug đường dẫn (để trống sẽ tự tạo)</label>
                  <input
                    type="text"
                    maxLength={200}
                    value={form.slug}
                    onChange={(e) => setForm({ ...form, slug: e.target.value })}
                    placeholder="huong-dan-chon-ssd-nvme"
                    style={inputStyle}
                  />
                </div>
              </div>

              <div
                style={{
                  display: 'grid',
                  gridTemplateColumns: 'repeat(auto-fit, minmax(150px, 1fr))',
                  gap: '0.8rem',
                }}
              >
                <div>
                  <label style={labelStyle}>Chủ đề *</label>
                  <input
                    type="text"
                    required
                    maxLength={100}
                    value={form.category}
                    onChange={(e) => setForm({ ...form, category: e.target.value })}
                    placeholder="Cấu hình, Nâng cấp, Tản nhiệt…"
                    style={inputStyle}
                  />
                </div>
                <div>
                  <label style={labelStyle}>Ảnh bìa minh họa</label>
                  <select
                    value={form.imageCategory}
                    onChange={(e) => setForm({ ...form, imageCategory: e.target.value })}
                    style={inputStyle}
                  >
                    {IMAGE_CATEGORY_OPTIONS.map((opt) => (
                      <option key={opt.value} value={opt.value}>
                        {opt.label}
                      </option>
                    ))}
                  </select>
                </div>
                <div>
                  <label style={labelStyle}>Số phút đọc</label>
                  <input
                    type="number"
                    min={1}
                    max={60}
                    value={form.readMinutes}
                    onChange={(e) => setForm({ ...form, readMinutes: e.target.value })}
                    style={inputStyle}
                  />
                </div>
                <div>
                  <label style={labelStyle}>Ngày đăng</label>
                  <input
                    type="date"
                    value={form.date}
                    onChange={(e) => setForm({ ...form, date: e.target.value })}
                    style={inputStyle}
                  />
                </div>
              </div>

              <div>
                <label style={labelStyle}>Mô tả ngắn (hiển thị ngoài thẻ bài viết) *</label>
                <textarea
                  rows={2}
                  required
                  maxLength={500}
                  value={form.excerpt}
                  onChange={(e) => setForm({ ...form, excerpt: e.target.value })}
                  style={{ ...inputStyle, resize: 'vertical' }}
                />
              </div>

              <div>
                <label style={labelStyle}>Đoạn mở đầu *</label>
                <textarea
                  rows={3}
                  required
                  maxLength={2000}
                  value={form.intro}
                  onChange={(e) => setForm({ ...form, intro: e.target.value })}
                  style={{ ...inputStyle, resize: 'vertical' }}
                />
              </div>

              <div style={{ display: 'grid', gridTemplateColumns: '2fr 1fr', gap: '0.8rem' }}>
                <div>
                  <label style={labelStyle}>Điểm nhấn cốt lõi (Takeaway)</label>
                  <input
                    type="text"
                    maxLength={500}
                    value={form.takeaway}
                    onChange={(e) => setForm({ ...form, takeaway: e.target.value })}
                    placeholder="Câu đúc kết ngắn gọn cho người đọc…"
                    style={inputStyle}
                  />
                </div>
                <div>
                  <label style={labelStyle}>Danh mục sản phẩm liên quan</label>
                  <input
                    type="text"
                    value={form.relatedCategoriesText}
                    onChange={(e) => setForm({ ...form, relatedCategoriesText: e.target.value })}
                    placeholder="pc-gaming, cpu, storage"
                    style={inputStyle}
                  />
                </div>
              </div>

              <div style={{ borderTop: '1px solid #e2e8f0', paddingTop: '0.85rem' }}>
                <div
                  style={{
                    display: 'flex',
                    justifyContent: 'space-between',
                    alignItems: 'center',
                    marginBottom: '0.6rem',
                  }}
                >
                  <span style={{ fontSize: '0.88rem', fontWeight: 700, color: '#0f172a' }}>
                    Các mục nội dung chi tiết ({form.sections.length})
                  </span>
                  <button
                    type="button"
                    onClick={addSection}
                    style={{
                      padding: '0.32rem 0.7rem',
                      borderRadius: '6px',
                      border: '1px solid #cbd5e1',
                      background: '#f8fafc',
                      fontSize: '0.8rem',
                      fontWeight: 600,
                      color: '#0f172a',
                      cursor: 'pointer',
                    }}
                  >
                    + Thêm mục
                  </button>
                </div>

                <div style={{ display: 'grid', gap: '0.8rem' }}>
                  {form.sections.map((section, idx) => (
                    <div
                      key={idx}
                      style={{
                        padding: '0.85rem',
                        borderRadius: '8px',
                        border: '1px solid #e2e8f0',
                        background: '#f8fafc',
                      }}
                    >
                      <div
                        style={{
                          display: 'flex',
                          justifyContent: 'space-between',
                          alignItems: 'center',
                          marginBottom: '0.5rem',
                        }}
                      >
                        <strong style={{ fontSize: '0.82rem', color: '#334155' }}>
                          Mục #{idx + 1}
                        </strong>
                        {form.sections.length > 1 && (
                          <button
                            type="button"
                            onClick={() => removeSection(idx)}
                            style={{
                              border: 'none',
                              background: 'transparent',
                              color: '#be123c',
                              fontSize: '0.78rem',
                              cursor: 'pointer',
                            }}
                          >
                            Xóa mục này
                          </button>
                        )}
                      </div>
                      <div style={{ display: 'grid', gap: '0.55rem' }}>
                        <input
                          type="text"
                          required
                          placeholder="Tiêu đề mục *"
                          value={section.heading}
                          onChange={(e) => updateSection(idx, 'heading', e.target.value)}
                          style={inputStyle}
                        />
                        <textarea
                          rows={3}
                          required
                          placeholder="Nội dung đoạn văn (mỗi dòng là một đoạn văn) *"
                          value={section.paragraphsText}
                          onChange={(e) => updateSection(idx, 'paragraphsText', e.target.value)}
                          style={{ ...inputStyle, resize: 'vertical' }}
                        />
                        <textarea
                          rows={2}
                          placeholder="Danh sách kiểm tra / gạch đầu dòng (tùy chọn, mỗi dòng 1 ý)"
                          value={section.bulletsText}
                          onChange={(e) => updateSection(idx, 'bulletsText', e.target.value)}
                          style={{ ...inputStyle, resize: 'vertical' }}
                        />
                      </div>
                    </div>
                  ))}
                </div>
              </div>

              <div>
                <label style={labelStyle}>
                  Tài liệu tham khảo (tùy chọn, định dạng: Tên nguồn | https://...)
                </label>
                <textarea
                  rows={2}
                  value={form.sourcesText}
                  onChange={(e) => setForm({ ...form, sourcesText: e.target.value })}
                  placeholder="Intel — Hướng dẫn chọn CPU | https://www.intel.com/..."
                  style={{ ...inputStyle, resize: 'vertical' }}
                />
              </div>

              <div
                style={{
                  display: 'flex',
                  flexWrap: 'wrap',
                  gap: '1.25rem',
                  alignItems: 'center',
                  paddingTop: '0.25rem',
                }}
              >
                <label style={{ display: 'inline-flex', alignItems: 'center', gap: '0.45rem', fontSize: '0.85rem', color: '#0f172a' }}>
                  <input
                    type="checkbox"
                    checked={form.published}
                    onChange={(e) => setForm({ ...form, published: e.target.checked })}
                  />
                  Hiển thị công khai trên trang Góc kiến thức
                </label>
                <label style={{ display: 'inline-flex', alignItems: 'center', gap: '0.45rem', fontSize: '0.85rem', color: '#475569' }}>
                  <input
                    type="checkbox"
                    checked={form.promotion}
                    onChange={(e) => setForm({ ...form, promotion: e.target.checked })}
                  />
                  Bài thông báo ưu đãi
                </label>
              </div>

              <div
                style={{
                  display: 'flex',
                  justifyContent: 'flex-end',
                  gap: '0.6rem',
                  paddingTop: '0.75rem',
                  borderTop: '1px solid #e2e8f0',
                }}
              >
                <button
                  type="button"
                  onClick={closeEditor}
                  disabled={saving}
                  style={{
                    padding: '0.55rem 1rem',
                    borderRadius: '8px',
                    border: '1px solid #cbd5e1',
                    background: '#ffffff',
                    color: '#334155',
                    fontWeight: 600,
                    fontSize: '0.85rem',
                    cursor: 'pointer',
                  }}
                >
                  Hủy
                </button>
                <button
                  type="submit"
                  disabled={saving}
                  style={{
                    padding: '0.55rem 1.2rem',
                    borderRadius: '8px',
                    border: '1px solid #0f172a',
                    background: '#0f172a',
                    color: '#ffffff',
                    fontWeight: 600,
                    fontSize: '0.85rem',
                    cursor: saving ? 'wait' : 'pointer',
                  }}
                >
                  {saving ? 'Đang lưu…' : editorMode === 'create' ? 'Đăng bài viết' : 'Lưu thay đổi'}
                </button>
              </div>
            </form>
          </div>
        </div>
      )}

      {deletingArticle && (
        <div
          role="dialog"
          aria-modal="true"
          style={{
            position: 'fixed',
            inset: 0,
            background: 'rgba(15, 23, 42, 0.45)',
            display: 'flex',
            alignItems: 'center',
            justifyContent: 'center',
            padding: '1rem',
            zIndex: 1000,
          }}
        >
          <div
            style={{
              background: '#ffffff',
              borderRadius: '12px',
              width: '100%',
              maxWidth: '440px',
              padding: '1.35rem',
              boxShadow: '0 20px 40px rgba(15, 23, 42, 0.18)',
            }}
          >
            <h3 style={{ margin: '0 0 0.5rem', fontSize: '1.05rem', color: '#0f172a' }}>
              Xác nhận xóa bài viết
            </h3>
            <p style={{ margin: '0 0 1.2rem', fontSize: '0.86rem', color: '#475569', lineHeight: 1.5 }}>
              Bạn có chắc chắn muốn xóa bài viết <strong>{deletingArticle.title}</strong> khỏi cơ sở dữ liệu MongoDB?
            </p>
            <div style={{ display: 'flex', justifyContent: 'flex-end', gap: '0.6rem' }}>
              <button
                type="button"
                onClick={() => setDeletingArticle(null)}
                disabled={busySlug === deletingArticle.slug}
                style={{
                  padding: '0.5rem 0.9rem',
                  borderRadius: '8px',
                  border: '1px solid #cbd5e1',
                  background: '#ffffff',
                  color: '#334155',
                  fontSize: '0.84rem',
                  fontWeight: 600,
                  cursor: 'pointer',
                }}
              >
                Hủy
              </button>
              <button
                type="button"
                onClick={handleConfirmDelete}
                disabled={busySlug === deletingArticle.slug}
                style={{
                  padding: '0.5rem 1rem',
                  borderRadius: '8px',
                  border: '1px solid #be123c',
                  background: '#be123c',
                  color: '#ffffff',
                  fontSize: '0.84rem',
                  fontWeight: 600,
                  cursor: 'pointer',
                }}
              >
                {busySlug === deletingArticle.slug ? 'Đang xóa…' : 'Xóa bài viết'}
              </button>
            </div>
          </div>
        </div>
      )}
    </div>
  )
}

