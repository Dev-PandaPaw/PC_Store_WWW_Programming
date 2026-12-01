import React, { useEffect, useRef, useState } from 'react'
import { ChevronLeft, ChevronRight, Plus, Search } from 'lucide-react'
import { voucherAdminApi } from '../services/vouchers'
import { formatVND } from '../utils/cart'
import '../styles/admin-vouchers.css'

const VIETNAM_OFFSET = 7 * 60 * 60 * 1000
const dateDisplay = new Intl.DateTimeFormat('vi-VN', {
  dateStyle: 'short', timeStyle: 'short', timeZone: 'Asia/Ho_Chi_Minh',
})
const percentDisplay = new Intl.NumberFormat('vi-VN', { maximumFractionDigits: 2 })

function localInputDate(value) {
  return new Date(new Date(value).getTime() + VIETNAM_OFFSET).toISOString().slice(0, 19)
}

function initialForm(voucher) {
  if (voucher) {
    return {
      ...voucher,
      maxDiscountAmount: voucher.maxDiscountAmount ?? '',
      usageLimit: voucher.usageLimit ?? '',
      startsAt: localInputDate(voucher.startsAt),
      expiresAt: localInputDate(voucher.expiresAt),
    }
  }
  const now = Date.now()
  return {
    code: '', description: '', discountValue: '', minOrderSubtotal: 0, maxDiscountAmount: '',
    usageLimit: '', perUserLimit: 1, active: true,
    startsAt: localInputDate(now), expiresAt: localInputDate(now + 24 * 60 * 60 * 1000),
  }
}

function statusFor(voucher) {
  const now = Date.now()
  if (!voucher.active) return ['Đã tắt', 'negative']
  if (now < Date.parse(voucher.startsAt)) return ['Chưa bắt đầu', 'pending']
  if (now >= Date.parse(voucher.expiresAt)) return ['Hết hạn', 'negative']
  if (voucher.usageLimit !== null && voucher.usedCount >= voucher.usageLimit) return ['Hết lượt', 'pending']
  return ['Đang áp dụng', 'positive']
}

export default function AdminVouchersPage() {
  const [search, setSearch] = useState('')
  const [query, setQuery] = useState('')
  const [page, setPage] = useState(0)
  const [revision, setRevision] = useState(0)
  const [result, setResult] = useState({ items: [], hasNext: false })
  const [loading, setLoading] = useState(true)
  const [loadError, setLoadError] = useState('')
  const [notice, setNotice] = useState('')
  const [form, setForm] = useState(null)
  const [formError, setFormError] = useState('')
  const [saving, setSaving] = useState(false)
  const editing = form?.version !== undefined
  const firstField = useRef(null)
  const formTarget = editing ? form.code : form && 'create'

  useEffect(() => {
    if (formTarget) firstField.current?.focus()
  }, [formTarget])

  useEffect(() => {
    const controller = new AbortController()
    setLoading(true)
    setLoadError('')
    voucherAdminApi.list(query, page, controller.signal)
      .then(({ data }) => {
        if (!controller.signal.aborted) setResult(data)
      })
      .catch(error => {
        if (!controller.signal.aborted) {
          setLoadError(error?.response?.data?.detail || 'Không tải được danh sách mã giảm giá.')
        }
      })
      .finally(() => {
        if (!controller.signal.aborted) setLoading(false)
      })
    return () => controller.abort()
  }, [query, page, revision])

  function openForm(voucher) {
    setNotice('')
    setFormError('')
    setForm(initialForm(voucher))
  }

  function updateField(event) {
    const { name, type, value, checked } = event.target
    setForm(current => ({
      ...current,
      [name]: type === 'checkbox' ? checked : name === 'code' ? value.toUpperCase() : value,
    }))
  }

  async function save(event) {
    event.preventDefault()
    if (!form || saving) return
    setFormError('')
    const description = form.description.trim()
    if (!description) {
      setFormError('Vui lòng nhập mô tả mã giảm giá.')
      return
    }
    const startsAt = new Date(`${form.startsAt}+07:00`)
    const expiresAt = new Date(`${form.expiresAt}+07:00`)
    if (!(expiresAt > startsAt)) {
      setFormError('Thời điểm kết thúc phải sau thời điểm bắt đầu.')
      return
    }
    if (editing && form.usageLimit !== '' && Number(form.usageLimit) < form.usedCount) {
      setFormError(`Tổng lượt cho phép phải từ ${form.usedCount} trở lên.`)
      return
    }
    setSaving(true)
    const settings = {
      description,
      discountValue: Number(form.discountValue),
      minOrderSubtotal: Number(form.minOrderSubtotal),
      maxDiscountAmount: form.maxDiscountAmount === '' ? null : Number(form.maxDiscountAmount),
      usageLimit: form.usageLimit === '' ? null : Number(form.usageLimit),
      perUserLimit: Number(form.perUserLimit),
      active: form.active,
      startsAt: startsAt.toISOString(),
      expiresAt: expiresAt.toISOString(),
    }
    try {
      const { data } = editing
        ? await voucherAdminApi.update(form.code, form.version, settings)
        : await voucherAdminApi.create(form.code, settings)
      setNotice(`Đã ${editing ? 'cập nhật' : 'tạo'} mã ${data.code}.`)
      setForm(null)
      if (!editing) {
        setSearch(data.code)
        setQuery(data.code)
        setPage(0)
      }
      setRevision(current => current + 1)
    } catch (error) {
      setFormError(error?.response?.data?.detail || 'Không lưu được mã giảm giá.')
      if (error?.response?.status === 409) setRevision(current => current + 1)
    } finally {
      setSaving(false)
    }
  }

  return (
    <section className="admin-list" aria-labelledby="admin-voucher-title">
      <header className="admin-list__heading">
        <h1 id="admin-voucher-title">Mã giảm giá phần trăm</h1>
        <button className="admin-list__button admin-list__button--primary" type="button"
          onClick={() => openForm()} disabled={saving}>
          <Plus size={16} aria-hidden="true" /> Tạo mã
        </button>
      </header>
      {notice && <p className="admin-list__notice" role="status">{notice}</p>}
      {form && (
        <form className="admin-voucher-form" onSubmit={save}>
          <h2>{editing ? `Chỉnh sửa ${form.code}` : 'Tạo mã giảm giá'}</h2>
          <fieldset className="admin-voucher-form__fields" disabled={saving}>
            <label>Mã
              <input ref={editing ? null : firstField} className="admin-list__control" name="code" value={form.code} onChange={updateField}
                pattern="[A-Z0-9][A-Z0-9_\-]{0,49}" maxLength={50} required readOnly={editing} />
            </label>
            <label className="admin-voucher-form__wide">Mô tả
              <input ref={editing ? firstField : null} className="admin-list__control" name="description" value={form.description}
                onChange={updateField} maxLength={255} required />
            </label>
            <label>Mức giảm (%)
              <input className="admin-list__control" name="discountValue" type="number" min="0.01" max="100"
                step="0.01" value={form.discountValue} onChange={updateField} required />
            </label>
            <label>Đơn tối thiểu (₫)
              <input className="admin-list__control" name="minOrderSubtotal" type="number" min="0" max="999999999999999"
                value={form.minOrderSubtotal} onChange={updateField} required />
            </label>
            <label>Giảm tối đa (₫)
              <input className="admin-list__control" name="maxDiscountAmount" type="number" min="1" max="999999999999999"
                value={form.maxDiscountAmount} onChange={updateField} placeholder="Không giới hạn" />
            </label>
            <label>Tổng lượt dùng
              <input className="admin-list__control" name="usageLimit" type="number" min="1" max="2147483647"
                value={form.usageLimit} onChange={updateField} placeholder="Không giới hạn" />
            </label>
            <label>Lượt mỗi tài khoản
              <input className="admin-list__control" name="perUserLimit" type="number" min="1" max="2147483647"
                value={form.perUserLimit} onChange={updateField} required />
            </label>
            <label className="admin-voucher-form__toggle">
              <input name="active" type="checkbox" checked={form.active} onChange={updateField} /> Bật mã
            </label>
            <label>Bắt đầu (giờ Việt Nam)
              <input className="admin-list__control" name="startsAt" type="datetime-local" step="1"
                value={form.startsAt} onChange={updateField} required />
            </label>
            <label>Kết thúc (giờ Việt Nam)
              <input className="admin-list__control" name="expiresAt" type="datetime-local" step="1"
                value={form.expiresAt} onChange={updateField} required />
            </label>
          </fieldset>
          {formError && <p className="admin-list__notice admin-list__notice--error" role="alert">{formError}</p>}
          <div className="admin-list__actions">
            <button type="submit" className="admin-list__button admin-list__button--primary" disabled={saving}>
              {saving ? 'Đang lưu…' : 'Lưu mã'}
            </button>
            <button type="button" className="admin-list__button" onClick={() => setForm(null)} disabled={saving}>Hủy</button>
          </div>
        </form>
      )}
      <form className="admin-list__toolbar" onSubmit={event => {
        event.preventDefault()
        setQuery(search.trim())
        setPage(0)
        setRevision(current => current + 1)
      }}>
        <div className="admin-list__actions">
          <input type="search" className="admin-list__control" aria-label="Tìm mã giảm giá"
            placeholder="Tìm theo mã hoặc mô tả" maxLength={255} value={search}
            onChange={event => setSearch(event.target.value)} />
          <button type="submit" className="admin-list__button"><Search size={16} aria-hidden="true" /> Tìm</button>
        </div>
      </form>
      {loadError && <p className="admin-list__notice admin-list__notice--error" role="alert">{loadError}</p>}
      <div className="admin-list__table-wrap" aria-busy={loading}>
        <table className="admin-list__table">
          <thead>
            <tr><th>Mã</th><th>Điều kiện</th><th>Lượt dùng</th><th>Hiệu lực (giờ Việt Nam)</th><th>Trạng thái</th><th className="admin-list__end">Thao tác</th></tr>
          </thead>
          <tbody>
            {loading || loadError || !result.items.length ? (
              <tr><td colSpan={6} className="admin-list__empty">
                {loading ? 'Đang tải…' : loadError ? 'Chưa tải được dữ liệu.' : 'Không tìm thấy mã giảm giá.'}
              </td></tr>
            ) : result.items.map(voucher => {
              const [label, tone] = statusFor(voucher)
              return (
                <tr key={voucher.code}>
                  <td><strong>{voucher.code}</strong><span className="admin-list__subline">{voucher.description}</span></td>
                  <td>
                    <strong>{percentDisplay.format(voucher.discountValue)}%</strong>
                    {voucher.maxDiscountAmount != null && <span className="admin-list__subline">Tối đa {formatVND(voucher.maxDiscountAmount)}</span>}
                    <span className="admin-list__subline">Đơn từ {formatVND(voucher.minOrderSubtotal)}</span>
                  </td>
                  <td>{voucher.usedCount} / {voucher.usageLimit ?? '∞'}<span className="admin-list__subline">{voucher.perUserLimit} lượt / tài khoản</span></td>
                  <td className="admin-list__nowrap">
                    {dateDisplay.format(new Date(voucher.startsAt))}
                    <span className="admin-list__subline">đến {dateDisplay.format(new Date(voucher.expiresAt))}</span>
                  </td>
                  <td><span className={`admin-list__pill admin-list__pill--${tone}`}>{label}</span></td>
                  <td className="admin-list__end">
                    <button className="admin-list__button admin-list__button--small" type="button"
                      disabled={saving} onClick={() => openForm(voucher)}>Chỉnh sửa</button>
                  </td>
                </tr>
              )
            })}
          </tbody>
        </table>
      </div>
      <nav className="admin-list__pagination" aria-label="Trang danh sách mã giảm giá">
        <span>Trang {page + 1}</span>
        <div className="admin-list__actions">
          <button className="admin-list__button" type="button" disabled={loading || page === 0} onClick={() => setPage(page - 1)}>
            <ChevronLeft size={16} aria-hidden="true" /> Trước
          </button>
          <button className="admin-list__button" type="button" disabled={loading || Boolean(loadError) || !result.hasNext} onClick={() => setPage(page + 1)}>
            Sau <ChevronRight size={16} aria-hidden="true" />
          </button>
        </div>
      </nav>
    </section>
  )
}
