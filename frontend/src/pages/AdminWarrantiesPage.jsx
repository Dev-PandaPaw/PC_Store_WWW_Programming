import React, { useCallback, useEffect, useState } from 'react'
import { Search, ChevronLeft, ChevronRight } from 'lucide-react'
import {
  ADMIN_WARRANTY_TRANSITIONS,
  WARRANTY_STATUS_LABELS,
  WARRANTY_STATUS_TONES,
  extractWarrantyError,
  warrantyAdminApi,
} from '../services/warranties'
import { shortOrderCode } from '../utils/checkout'
import '../styles/warranties.css'

const dateFormatter = new Intl.DateTimeFormat('vi-VN', {
  dateStyle: 'short',
  timeZone: 'Asia/Ho_Chi_Minh',
})

const dateTimeFormatter = new Intl.DateTimeFormat('vi-VN', {
  dateStyle: 'short',
  timeStyle: 'short',
  timeZone: 'Asia/Ho_Chi_Minh',
})

export default function AdminWarrantiesPage() {
  const [searchInput, setSearchInput] = useState('')
  const [query, setQuery] = useState('')
  const [statusFilter, setStatusFilter] = useState('')
  const [page, setPage] = useState(0)
  const [result, setResult] = useState({ items: [], hasNext: false })
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState('')
  const [notice, setNotice] = useState('')

  const [selected, setSelected] = useState(null)
  const [transitionForm, setTransitionForm] = useState({
    status: '',
    serialNumber: '',
    staffNotes: '',
    resolutionNotes: '',
    notes: '',
  })
  const [saving, setSaving] = useState(false)
  const [modalError, setModalError] = useState('')

  const loadList = useCallback((signal) => {
    setLoading(true)
    setError('')
    warrantyAdminApi.list({ query, status: statusFilter, page }, signal)
      .then(({ data }) => {
        if (!signal?.aborted) setResult(data)
      })
      .catch(err => {
        if (!signal?.aborted) setError(extractWarrantyError(err, 'Không tải được danh sách bảo hành.'))
      })
      .finally(() => {
        if (!signal?.aborted) setLoading(false)
      })
  }, [query, statusFilter, page])

  useEffect(() => {
    document.title = 'Quản lý bảo hành | PixelCore Admin'
    const controller = new AbortController()
    loadList(controller.signal)
    return () => controller.abort()
  }, [loadList])

  const openDetail = async (id) => {
    setModalError('')
    try {
      const { data } = await warrantyAdminApi.get(id)
      const nextOptions = ADMIN_WARRANTY_TRANSITIONS[data.status] || []
      setSelected(data)
      setTransitionForm({
        status: nextOptions[0] || '',
        serialNumber: data.serialNumber || '',
        staffNotes: data.staffNotes || '',
        resolutionNotes: data.resolutionNotes || '',
        notes: '',
      })
    } catch (err) {
      setError(extractWarrantyError(err, 'Không tải được chi tiết phiếu bảo hành.'))
    }
  }

  const handleTransition = async (e) => {
    e.preventDefault()
    if (!selected || !transitionForm.status || saving) return
    setSaving(true)
    setModalError('')
    try {
      const { data: updated } = await warrantyAdminApi.transition(selected.id, {
        version: selected.version,
        status: transitionForm.status,
        serialNumber: transitionForm.serialNumber.trim() || null,
        staffNotes: transitionForm.staffNotes.trim() || null,
        resolutionNotes: transitionForm.resolutionNotes.trim() || null,
        notes: transitionForm.notes.trim(),
      })
      setNotice(`Đã cập nhật phiếu ${updated.requestCode} sang "${WARRANTY_STATUS_LABELS[updated.status] || updated.statusLabel}".`)
      setSelected(null)
      loadList()
    } catch (err) {
      setModalError(extractWarrantyError(err))
    } finally {
      setSaving(false)
    }
  }

  const nextChoices = selected ? (ADMIN_WARRANTY_TRANSITIONS[selected.status] || []) : []

  return (
    <div className="admin-list">
      <div className="admin-list__header">
        <div>
          <h1>Quản lý yêu cầu bảo hành</h1>
          <p>Tiếp nhận, kiểm tra kỹ thuật, cập nhật số serial và phản hồi trạng thái cho khách hàng.</p>
        </div>
      </div>

      <form
        className="warranty-lookup"
        style={{ marginBottom: '16px' }}
        onSubmit={e => {
          e.preventDefault()
          setPage(0)
          setQuery(searchInput.trim())
        }}
      >
        <Search size={18} color="#64748b" aria-hidden="true" />
        <input
          type="text"
          placeholder="Tìm theo mã phiếu (BH-...), mã đơn, sản phẩm, SKU, SĐT, serial..."
          value={searchInput}
          onChange={e => setSearchInput(e.target.value)}
        />
        <select
          value={statusFilter}
          onChange={e => {
            setPage(0)
            setStatusFilter(e.target.value)
          }}
          style={{ padding: '10px 12px', borderRadius: '8px', border: '1px solid #cbd5e1', fontSize: '14px' }}
        >
          <option value="">Tất cả trạng thái</option>
          {Object.entries(WARRANTY_STATUS_LABELS).map(([key, label]) => (
            <option key={key} value={key}>{label}</option>
          ))}
        </select>
        <button type="submit">Lọc</button>
      </form>

      {error && <div className="warranty-alert warranty-alert--error" role="alert">{error}</div>}
      {notice && <div className="warranty-alert warranty-alert--success" role="status">{notice}</div>}

      <div className="admin-list__table-wrap">
        <table className="admin-list__table">
          <thead>
            <tr>
              <th>Mã phiếu</th>
              <th>Sản phẩm &amp; Đơn hàng</th>
              <th>Khách hàng</th>
              <th>Hình thức &amp; Lỗi</th>
              <th>Hạn BH</th>
              <th>Trạng thái</th>
              <th>Thao tác</th>
            </tr>
          </thead>
          <tbody>
            {loading ? (
              <tr><td colSpan={7}>Đang tải danh sách yêu cầu bảo hành...</td></tr>
            ) : result.items.length === 0 ? (
              <tr><td colSpan={7}>Không có yêu cầu bảo hành nào phù hợp.</td></tr>
            ) : result.items.map(item => (
              <tr key={item.id}>
                <td>
                  <strong>{item.requestCode}</strong>
                  <div style={{ fontSize: '12px', color: '#64748b' }}>
                    {dateTimeFormatter.format(new Date(item.createdAt))}
                  </div>
                </td>
                <td>
                  <strong>{item.productName}</strong>
                  <div style={{ fontSize: '12px', color: '#64748b' }}>
                    SKU: {item.productSku} · SL: {item.quantity} · {shortOrderCode(item.orderCode)}
                  </div>
                </td>
                <td>
                  <span>{item.serialNumber ? `SN: ${item.serialNumber}` : 'Chưa ghi SN'}</span>
                </td>
                <td>
                  <div>{item.issueTypeLabel}</div>
                  <div style={{ fontSize: '12px', color: '#64748b' }}>{item.serviceMethodLabel}</div>
                </td>
                <td>{dateFormatter.format(new Date(item.warrantyExpiresAt))}</td>
                <td>
                  <span className={`warranty-pill warranty-pill--${WARRANTY_STATUS_TONES[item.status] || 'muted'}`}>
                    {WARRANTY_STATUS_LABELS[item.status] || item.statusLabel}
                  </span>
                </td>
                <td>
                  <button
                    type="button"
                    className="admin-list__button admin-list__button--small"
                    onClick={() => openDetail(item.id)}
                  >
                    Chi tiết / Xử lý
                  </button>
                </td>
              </tr>
            ))}
          </tbody>
        </table>
      </div>

      <div className="admin-list__pagination">
        <span>Trang {page + 1}</span>
        <div className="admin-list__actions">
          <button
            type="button"
            className="admin-list__button admin-list__button--small"
            disabled={page === 0 || loading}
            onClick={() => setPage(p => Math.max(0, p - 1))}
          >
            <ChevronLeft size={14} /> Trang trước
          </button>
          <button
            type="button"
            className="admin-list__button admin-list__button--small"
            disabled={!result.hasNext || loading}
            onClick={() => setPage(p => p + 1)}
          >
            Trang sau <ChevronRight size={14} />
          </button>
        </div>
      </div>

      {selected && (
        <div className="warranty-admin-modal" role="dialog" aria-modal="true" aria-labelledby="admin-warranty-dialog-title">
          <div className="warranty-admin-modal__card">
            <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: '12px' }}>
              <h2 id="admin-warranty-dialog-title" style={{ margin: 0, fontSize: '18px' }}>
                Phiếu bảo hành {selected.requestCode}
              </h2>
              <button type="button" className="warranty-btn" onClick={() => setSelected(null)}>Đóng</button>
            </div>

            {modalError && <div className="warranty-alert warranty-alert--error" role="alert">{modalError}</div>}

            <div className="warranty-meta" style={{ marginBottom: '14px' }}>
              <div><strong>Sản phẩm:</strong> {selected.productName} ({selected.productSku}) · SL: {selected.quantity}</div>
              <div><strong>Đơn hàng:</strong> {selected.orderCode} · <strong>Hạn BH:</strong> {dateFormatter.format(new Date(selected.warrantyExpiresAt))} ({selected.warrantyMonths} tháng)</div>
              <div><strong>Khách hàng:</strong> {selected.contactName} — {selected.contactPhone}</div>
              <div><strong>Hình thức:</strong> {selected.serviceMethodLabel}{selected.returnAddress ? ` (${selected.returnAddress})` : ''}</div>
              <div><strong>Loại lỗi:</strong> {selected.issueTypeLabel}</div>
              <div><strong>Mô tả lỗi:</strong> {selected.issueDescription}</div>
            </div>

            {selected.imageUrls?.length > 0 && (
              <div style={{ marginBottom: '14px' }}>
                <strong style={{ fontSize: '13px' }}>Ảnh minh họa từ khách hàng</strong>
                <div className="warranty-images">
                  {selected.imageUrls.map((url, idx) => (
                    <a className="warranty-image-item" key={url} href={url} target="_blank" rel="noreferrer">
                      <img src={url} alt={`Ảnh lỗi ${idx + 1}`} />
                    </a>
                  ))}
                </div>
              </div>
            )}

            <div style={{ marginBottom: '16px' }}>
              <strong style={{ fontSize: '13px' }}>Lịch sử trạng thái</strong>
              <ul className="warranty-timeline">
                {selected.events?.map((ev, index) => (
                  <li key={index}>
                    <strong>{dateTimeFormatter.format(new Date(ev.createdAt))}</strong> · {ev.toStatusLabel} — {ev.notes}
                  </li>
                ))}
              </ul>
            </div>

            {nextChoices.length > 0 ? (
              <form onSubmit={handleTransition} style={{ borderTop: '1px solid #e2e8f0', paddingTop: '14px' }}>
                <div className="warranty-form-grid">
                  <label className="warranty-field">
                    Chuyển sang trạng thái *
                    <select
                      value={transitionForm.status}
                      onChange={e => setTransitionForm(f => ({ ...f, status: e.target.value }))}
                    >
                      {nextChoices.map(st => (
                        <option key={st} value={st}>{WARRANTY_STATUS_LABELS[st] || st}</option>
                      ))}
                    </select>
                  </label>

                  <label className="warranty-field">
                    Số Serial thực tế (cập nhật nếu có)
                    <input
                      type="text"
                      maxLength={100}
                      value={transitionForm.serialNumber}
                      onChange={e => setTransitionForm(f => ({ ...f, serialNumber: e.target.value }))}
                    />
                  </label>

                  <label className="warranty-field warranty-field--wide">
                    Lý do / Thông báo bước xử lý *
                    <input
                      type="text"
                      required
                      minLength={2}
                      maxLength={1000}
                      placeholder="VD: Đã duyệt tiếp nhận, mời khách gửi hàng qua GHTK..."
                      value={transitionForm.notes}
                      onChange={e => setTransitionForm(f => ({ ...f, notes: e.target.value }))}
                    />
                  </label>

                  <label className="warranty-field warranty-field--wide">
                    Kết quả xử lý kỹ thuật (hiển thị cho khách hàng)
                    <textarea
                      rows={2}
                      maxLength={1000}
                      placeholder="VD: Đã vệ sinh keo tản nhiệt & đổi mới module RAM theo chính sách..."
                      value={transitionForm.resolutionNotes}
                      onChange={e => setTransitionForm(f => ({ ...f, resolutionNotes: e.target.value }))}
                    />
                  </label>

                  <label className="warranty-field warranty-field--wide">
                    Ghi chú nội bộ nhân viên
                    <textarea
                      rows={2}
                      maxLength={1000}
                      value={transitionForm.staffNotes}
                      onChange={e => setTransitionForm(f => ({ ...f, staffNotes: e.target.value }))}
                    />
                  </label>
                </div>

                <div style={{ display: 'flex', justifyContent: 'flex-end', gap: '10px', marginTop: '16px' }}>
                  <button type="button" className="warranty-btn" onClick={() => setSelected(null)}>
                    Đóng
                  </button>
                  <button type="submit" className="warranty-btn warranty-btn--primary" disabled={saving}>
                    {saving ? 'Đang cập nhật...' : 'Cập nhật trạng thái'}
                  </button>
                </div>
              </form>
            ) : (
              <p style={{ margin: 0, color: '#64748b', fontSize: '13px' }}>
                Phiếu bảo hành đã ở trạng thái kết thúc ({WARRANTY_STATUS_LABELS[selected.status] || selected.statusLabel}).
              </p>
            )}
          </div>
        </div>
      )}
    </div>
  )
}
