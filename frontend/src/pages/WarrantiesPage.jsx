import React, { useCallback, useEffect, useState } from 'react'
import { useSearchParams } from 'react-router-dom'
import { ShieldCheck, Search, Upload, CheckCircle2, Clock } from 'lucide-react'
import AccountLayout from '../components/AccountLayout'
import { useAuth } from '../contexts/authContextStore'
import { fetchAddresses } from '../services/identity'
import {
  MAX_WARRANTY_IMAGES,
  WARRANTY_ISSUE_OPTIONS,
  WARRANTY_SERVICE_OPTIONS,
  WARRANTY_STATUS_LABELS,
  WARRANTY_STATUS_TONES,
  extractWarrantyError,
  validateWarrantyImageFile,
  warrantyApi,
} from '../services/warranties'
import { formatFullAddress } from '../utils/addresses'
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

function formatDate(value) {
  return value ? dateFormatter.format(new Date(value)) : '—'
}

function formatDateTime(value) {
  return value ? dateTimeFormatter.format(new Date(value)) : '—'
}

export default function WarrantiesPage() {
  const { user } = useAuth()
  const [searchParams, setSearchParams] = useSearchParams()

  const [tab, setTab] = useState('eligible')
  const [eligibleItems, setEligibleItems] = useState([])
  const [requests, setRequests] = useState([])
  const [savedAddresses, setSavedAddresses] = useState([])
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState('')
  const [notice, setNotice] = useState('')

  // Lookup
  const [lookupCode, setLookupCode] = useState('')
  const [lookupBusy, setLookupBusy] = useState(false)
  const [lookupResult, setLookupResult] = useState(null)

  // Request creation form
  const [activeItem, setActiveItem] = useState(null)
  const [form, setForm] = useState({
    quantity: 1,
    serialNumber: '',
    issueType: 'HARDWARE_DEFECT',
    issueDescription: '',
    serviceMethod: 'COURIER',
    contactName: '',
    contactPhone: '',
    returnAddress: '',
    imageUrls: [],
  })
  const [uploadingImage, setUploadingImage] = useState(false)
  const [imageError, setImageError] = useState('')
  const [submitting, setSubmitting] = useState(false)

  // Request detail modal/drawer
  const [expandedDetails, setExpandedDetails] = useState({})
  const [busyActionId, setBusyActionId] = useState(null)

  const loadAll = useCallback(async (signal) => {
    setLoading(true)
    setError('')
    try {
      const [eligibleRes, requestsRes, addressesRes] = await Promise.allSettled([
        warrantyApi.eligibleItems(signal),
        warrantyApi.listMyRequests(signal),
        fetchAddresses(),
      ])
      if (signal?.aborted) return
      if (eligibleRes.status === 'fulfilled') {
        setEligibleItems(eligibleRes.value.data || [])
      } else {
        setError(extractWarrantyError(eligibleRes.reason, 'Không tải được danh sách sản phẩm bảo hành.'))
      }
      if (requestsRes.status === 'fulfilled') {
        setRequests(requestsRes.value.data || [])
      }
      if (addressesRes.status === 'fulfilled') {
        setSavedAddresses(addressesRes.value || [])
      }
    } finally {
      if (!signal?.aborted) setLoading(false)
    }
  }, [])

  useEffect(() => {
    document.title = 'Bảo hành sản phẩm | PixelCore'
    const controller = new AbortController()
    loadAll(controller.signal)
    return () => {
      controller.abort()
      document.title = 'PixelCore - Cửa Hàng PC & Linh Kiện'
    }
  }, [loadAll])

  const openCreateForm = useCallback((item) => {
    setError('')
    setImageError('')
    setNotice('')
    const defaultAddr = savedAddresses.find(a => a.isDefault) || savedAddresses[0]
    const profileAddress = defaultAddr
      ? formatFullAddress(defaultAddr)
      : formatFullAddress(user)
    setActiveItem(item)
    setForm({
      quantity: 1,
      serialNumber: '',
      issueType: 'HARDWARE_DEFECT',
      issueDescription: '',
      serviceMethod: 'COURIER',
      contactName: defaultAddr?.recipientName || user?.recipientName || user?.fullName || '',
      contactPhone: defaultAddr?.phone || user?.phone || '',
      returnAddress: profileAddress || '',
      imageUrls: [],
    })
    setTab('eligible')
    window.scrollTo({ top: 0, behavior: 'smooth' })
  }, [savedAddresses, user])

  // Auto-open form when navigated from OrdersPage (?orderId=...&productId=...)
  useEffect(() => {
    const qOrderId = searchParams.get('orderId')
    const qProductId = searchParams.get('productId')
    if (!qOrderId || !qProductId || eligibleItems.length === 0) return
    const match = eligibleItems.find(
      item => item.orderId === qOrderId && item.productId === qProductId
    )
    if (match && match.warrantyActive && match.remainingWarrantyQuantity > 0) {
      openCreateForm(match)
      setSearchParams({}, { replace: true })
    }
  }, [eligibleItems, searchParams, setSearchParams, openCreateForm])

  const handleLookup = async (e) => {
    e.preventDefault()
    const code = lookupCode.trim()
    if (!code || lookupBusy) return
    setLookupBusy(true)
    setError('')
    try {
      const { data } = await warrantyApi.lookup(code)
      setLookupResult(data)
    } catch (err) {
      setError(extractWarrantyError(err, 'Không tra cứu được thông tin bảo hành.'))
    } finally {
      setLookupBusy(false)
    }
  }

  const handleImageUpload = async (e) => {
    const files = Array.from(e.target.files || [])
    e.target.value = ''
    if (files.length === 0 || uploadingImage) return

    const remainingSlots = MAX_WARRANTY_IMAGES - form.imageUrls.length
    if (remainingSlots <= 0) {
      setImageError(`Chỉ được đính kèm tối đa ${MAX_WARRANTY_IMAGES} hình ảnh minh họa.`)
      return
    }

    const queue = files.slice(0, remainingSlots)
    let uploadFailure = files.length > remainingSlots
      ? `Chỉ được đính kèm tối đa ${MAX_WARRANTY_IMAGES} hình ảnh minh họa.`
      : ''

    setImageError('')
    setUploadingImage(true)
    try {
      for (const file of queue) {
        const validationError = validateWarrantyImageFile(file)
        if (validationError) {
          uploadFailure = validationError
          continue
        }
        try {
          const { data } = await warrantyApi.uploadImage(file)
          if (data?.url) {
            setForm(prev => (
              prev.imageUrls.includes(data.url)
                ? prev
                : { ...prev, imageUrls: [...prev.imageUrls, data.url] }
            ))
          } else {
            uploadFailure = 'Không nhận được đường dẫn ảnh từ hệ thống.'
          }
        } catch (err) {
          uploadFailure = extractWarrantyError(err, 'Tải ảnh minh họa thất bại.')
        }
      }
      if (uploadFailure) {
        setImageError(uploadFailure)
      }
    } finally {
      setUploadingImage(false)
    }
  }

  const handleSubmit = async (e) => {
    e.preventDefault()
    if (!activeItem || submitting) return
    setError('')
    setNotice('')
    setSubmitting(true)
    try {
      const { data: created } = await warrantyApi.createRequest({
        orderId: activeItem.orderId,
        productId: activeItem.productId,
        quantity: Number(form.quantity),
        serialNumber: form.serialNumber.trim() || null,
        issueType: form.issueType,
        issueDescription: form.issueDescription.trim(),
        serviceMethod: form.serviceMethod,
        contactName: form.contactName.trim(),
        contactPhone: form.contactPhone.trim(),
        returnAddress: form.serviceMethod === 'COURIER' ? form.returnAddress.trim() : null,
        imageUrls: form.imageUrls,
      })
      setActiveItem(null)
      setNotice(`Đã gửi yêu cầu bảo hành ${created.requestCode} thành công! Chúng tôi cũng đã gửi email xác nhận cho bạn.`)
      setTab('requests')
      await loadAll()
      setExpandedDetails(prev => ({ ...prev, [created.id]: created }))
    } catch (err) {
      setError(extractWarrantyError(err))
    } finally {
      setSubmitting(false)
    }
  }

  const toggleDetails = async (reqSummary) => {
    const id = reqSummary.id
    if (expandedDetails[id]) {
      setExpandedDetails(prev => {
        const next = { ...prev }
        delete next[id]
        return next
      })
      return
    }
    try {
      const { data } = await warrantyApi.getMyRequest(id)
      setExpandedDetails(prev => ({ ...prev, [id]: data }))
    } catch (err) {
      setError(extractWarrantyError(err, 'Không tải được chi tiết phiếu bảo hành.'))
    }
  }

  const handleCancel = async (reqSummary) => {
    if (busyActionId) return
    setBusyActionId(reqSummary.id)
    setError('')
    setNotice('')
    try {
      const { data } = await warrantyApi.cancelRequest(reqSummary.id, 'Khách hàng hủy yêu cầu bảo hành')
      setNotice(`Đã hủy phiếu bảo hành ${data.requestCode}.`)
      await loadAll()
      setExpandedDetails(prev => ({ ...prev, [data.id]: data }))
    } catch (err) {
      setError(extractWarrantyError(err))
    } finally {
      setBusyActionId(null)
    }
  }

  return (
    <AccountLayout activeSection="warranties">
      <div className="warranty-page">
        <section className="warranty-hero">
          <div>
            <p className="warranty-hero__eyebrow">PIXELCORE AFTERSALES CARE</p>
            <h1>Bảo hành &amp; Hậu mãi sản phẩm</h1>
            <p>Tra cứu hạn bảo hành điện tử theo đơn hàng, gửi yêu cầu bảo hành và theo dõi tiến độ xử lý.</p>
          </div>
        </section>

      <form className="warranty-lookup" onSubmit={handleLookup}>
        <Search size={18} color="#64748b" aria-hidden="true" />
        <input
          type="text"
          placeholder="Nhập mã phiếu bảo hành (VD: BH-...) hoặc mã đơn hàng (PC-...) của bạn"
          value={lookupCode}
          onChange={e => setLookupCode(e.target.value)}
        />
        <button type="submit" disabled={lookupBusy || !lookupCode.trim()}>
          {lookupBusy ? 'Đang tra cứu...' : 'Tra cứu nhanh'}
        </button>
        {lookupResult && (
          <button
            type="button"
            className="warranty-btn-secondary"
            onClick={() => {
              setLookupResult(null)
              setLookupCode('')
            }}
          >
            Đóng kết quả
          </button>
        )}
      </form>

      {error && <div className="warranty-alert warranty-alert--error" role="alert">{error}</div>}
      {notice && <div className="warranty-alert warranty-alert--success" role="status">{notice}</div>}

      {lookupResult && (
        <section className="warranty-form-panel" style={{ borderColor: '#93c5fd' }}>
          <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: '10px' }}>
            <h2 style={{ margin: 0, fontSize: '16px' }}>
              Kết quả tra cứu cho &ldquo;{lookupResult.query}&rdquo;
            </h2>
          </div>
          {lookupResult.requests.length === 0 && lookupResult.items.length === 0 ? (
            <p style={{ margin: 0, color: '#64748b', fontSize: '14px' }}>
              Không tìm thấy phiếu bảo hành hay đơn hàng đã giao khớp với mã bạn nhập trong tài khoản hiện tại.
            </p>
          ) : (
            <div style={{ display: 'grid', gap: '12px' }}>
              {lookupResult.requests.map(req => (
                <div key={req.id} className="warranty-meta">
                  <div>
                    <strong>{req.requestCode}</strong> · {req.productName} (SL: {req.quantity}) —{' '}
                    <span className={`warranty-pill warranty-pill--${WARRANTY_STATUS_TONES[req.status] || 'muted'}`}>
                      {WARRANTY_STATUS_LABELS[req.status] || req.statusLabel}
                    </span>
                  </div>
                  <div>Đơn hàng: {shortOrderCode(req.orderCode)} · Hạn BH: {formatDate(req.warrantyExpiresAt)} (23:59)</div>
                  {req.resolutionNotes && <div>Kết quả xử lý: {req.resolutionNotes}</div>}
                </div>
              ))}
              {lookupResult.items.map(item => (
                <div key={`${item.orderId}:${item.productId}`} className="warranty-meta" style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', gap: '12px', flexWrap: 'wrap' }}>
                  <div>
                    <div>
                      <strong>{item.productName}</strong> ({item.productSku}) — {item.warrantyActive ? `Còn bảo hành (${item.daysRemaining} ngày)` : 'Hết hạn bảo hành'}
                    </div>
                    <div>Đơn {shortOrderCode(item.orderCode)} · Hạn đến {formatDate(item.warrantyExpiresAt)} (23:59)</div>
                  </div>
                  {item.warrantyActive && item.remainingWarrantyQuantity > 0 && (
                    <button
                      type="button"
                      className="warranty-btn warranty-btn--primary"
                      onClick={() => openCreateForm(item)}
                    >
                      Yêu cầu bảo hành
                    </button>
                  )}
                </div>
              ))}
            </div>
          )}
        </section>
      )}

      {activeItem && (
        <section className="warranty-form-panel" aria-labelledby="create-warranty-title">
          <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'flex-start', gap: '12px' }}>
            <div>
              <h2 id="create-warranty-title" style={{ margin: '0 0 4px', fontSize: '18px' }}>
                Gửi yêu cầu bảo hành
              </h2>
              <p style={{ margin: 0, fontSize: '13px', color: '#475569' }}>
                <strong>{activeItem.productName}</strong> ({activeItem.productSku}) · Đơn {shortOrderCode(activeItem.orderCode)} · Hạn BH đến{' '}
                <strong>{formatDate(activeItem.warrantyExpiresAt)} (23:59)</strong>
              </p>
            </div>
            <button type="button" className="warranty-btn" onClick={() => setActiveItem(null)}>
              Đóng
            </button>
          </div>

          <form onSubmit={handleSubmit}>
            <div className="warranty-form-grid">
              <label className="warranty-field">
                Số lượng gửi bảo hành (tối đa {activeItem.remainingWarrantyQuantity})
                <input
                  type="number"
                  min={1}
                  max={activeItem.remainingWarrantyQuantity}
                  required
                  value={form.quantity}
                  onChange={e => setForm(f => ({ ...f, quantity: e.target.value }))}
                />
              </label>

              <label className="warranty-field">
                Số Serial / Tem bảo hành (nếu có)
                <input
                  type="text"
                  maxLength={100}
                  placeholder="VD: SN-RTX4060-00123"
                  value={form.serialNumber}
                  onChange={e => setForm(f => ({ ...f, serialNumber: e.target.value }))}
                />
              </label>

              <label className="warranty-field">
                Tình trạng / Phân loại lỗi *
                <select
                  value={form.issueType}
                  onChange={e => setForm(f => ({ ...f, issueType: e.target.value }))}
                >
                  {WARRANTY_ISSUE_OPTIONS.map(opt => (
                    <option key={opt.value} value={opt.value}>{opt.label}</option>
                  ))}
                </select>
              </label>

              <label className="warranty-field">
                Hình thức tiếp nhận *
                <select
                  value={form.serviceMethod}
                  onChange={e => setForm(f => ({ ...f, serviceMethod: e.target.value }))}
                >
                  {WARRANTY_SERVICE_OPTIONS.map(opt => (
                    <option key={opt.value} value={opt.value}>{opt.label}</option>
                  ))}
                </select>
              </label>

              <label className="warranty-field">
                Họ tên người liên hệ *
                <input
                  type="text"
                  required
                  minLength={2}
                  maxLength={150}
                  value={form.contactName}
                  onChange={e => setForm(f => ({ ...f, contactName: e.target.value }))}
                />
              </label>

              <label className="warranty-field">
                Số điện thoại liên hệ *
                <input
                  type="tel"
                  required
                  maxLength={20}
                  placeholder="0912345678"
                  value={form.contactPhone}
                  onChange={e => setForm(f => ({ ...f, contactPhone: e.target.value }))}
                />
              </label>

              {form.serviceMethod === 'COURIER' && (
                <div className="warranty-field warranty-field--wide">
                  <span>Địa chỉ nhận &amp; trả sản phẩm bảo hành *</span>
                  {savedAddresses.length > 0 && (
                    <div style={{ display: 'flex', flexWrap: 'wrap', gap: '8px', marginBottom: '4px' }}>
                      {savedAddresses.map(addr => (
                        <button
                          key={addr.id}
                          type="button"
                          className="warranty-btn"
                          style={{ fontSize: '12px', padding: '5px 10px' }}
                          onClick={() => setForm(f => ({
                            ...f,
                            contactName: addr.recipientName,
                            contactPhone: addr.phone,
                            returnAddress: formatFullAddress(addr),
                          }))}
                        >
                          {addr.label || 'Địa chỉ'}{addr.isDefault ? ' (Mặc định)' : ''}
                        </button>
                      ))}
                    </div>
                  )}
                  <input
                    type="text"
                    required
                    minLength={5}
                    maxLength={500}
                    placeholder="Số nhà, đường, phường/xã, quận/huyện, tỉnh/thành phố"
                    value={form.returnAddress}
                    onChange={e => setForm(f => ({ ...f, returnAddress: e.target.value }))}
                  />
                </div>
              )}

              <label className="warranty-field warranty-field--wide">
                Mô tả chi tiết lỗi gặp phải (tối thiểu 10 ký tự) *
                <textarea
                  rows={3}
                  required
                  minLength={10}
                  maxLength={2000}
                  placeholder="Ví dụ: Máy tự tắt nguồn sau 10 phút chơi game, quạt GPU quay lớn bất thường..."
                  value={form.issueDescription}
                  onChange={e => setForm(f => ({ ...f, issueDescription: e.target.value }))}
                />
              </label>

              <div className="warranty-field warranty-field--wide">
                <span>Ảnh minh họa lỗi (JPG/PNG/WEBP, tối đa {MAX_WARRANTY_IMAGES} ảnh)</span>
                <div style={{ display: 'flex', alignItems: 'center', gap: '10px', flexWrap: 'wrap' }}>
                  <label
                    className={`warranty-btn${uploadingImage || form.imageUrls.length >= MAX_WARRANTY_IMAGES ? ' is-disabled' : ''}`}
                    style={{ display: 'inline-flex', alignItems: 'center', gap: '6px' }}
                  >
                    <Upload size={15} />
                    <span>{uploadingImage ? 'Đang tải ảnh...' : 'Chọn ảnh từ máy'}</span>
                    <input
                      type="file"
                      accept="image/jpeg,image/png,image/webp"
                      multiple
                      disabled={uploadingImage || form.imageUrls.length >= MAX_WARRANTY_IMAGES}
                      onChange={handleImageUpload}
                      style={{ display: 'none' }}
                    />
                  </label>
                  <span style={{ fontSize: '12px', color: '#64748b', fontWeight: 400 }}>
                    Đã đính kèm {form.imageUrls.length}/{MAX_WARRANTY_IMAGES} ảnh
                  </span>
                </div>
                {imageError && <p className="warranty-field__error" role="alert">{imageError}</p>}
                {form.imageUrls.length > 0 && (
                  <div className="warranty-images">
                    {form.imageUrls.map((url, idx) => (
                      <div className="warranty-image-item" key={url}>
                        <img src={url} alt={`Ảnh lỗi ${idx + 1}`} />
                        <button
                          type="button"
                          aria-label="Xóa ảnh"
                          onClick={() => {
                            setImageError('')
                            setForm(f => ({
                              ...f,
                              imageUrls: f.imageUrls.filter(item => item !== url),
                            }))
                          }}
                        >
                          ×
                        </button>
                      </div>
                    ))}
                  </div>
                )}
              </div>
            </div>

            <div style={{ display: 'flex', justifyContent: 'flex-end', gap: '10px', marginTop: '18px' }}>
              <button type="button" className="warranty-btn" onClick={() => setActiveItem(null)}>
                Hủy bỏ
              </button>
              <button type="submit" className="warranty-btn warranty-btn--primary" disabled={submitting || uploadingImage}>
                {submitting ? 'Đang gửi phiếu...' : 'Gửi yêu cầu bảo hành'}
              </button>
            </div>
          </form>
        </section>
      )}

      <div className="warranty-tabs" role="tablist">
        <button
          type="button"
          role="tab"
          aria-selected={tab === 'eligible'}
          className={`warranty-tab${tab === 'eligible' ? ' is-active' : ''}`}
          onClick={() => setTab('eligible')}
        >
          Sản phẩm đã mua &amp; Hạn bảo hành ({eligibleItems.length})
        </button>
        <button
          type="button"
          role="tab"
          aria-selected={tab === 'requests'}
          className={`warranty-tab${tab === 'requests' ? ' is-active' : ''}`}
          onClick={() => setTab('requests')}
        >
          Phiếu bảo hành của tôi ({requests.length})
        </button>
      </div>

      {loading ? (
        <p role="status" style={{ color: '#64748b' }}>Đang tải dữ liệu bảo hành...</p>
      ) : tab === 'eligible' ? (
        eligibleItems.length === 0 ? (
          <div className="warranty-card">
            <p style={{ margin: 0, color: '#64748b' }}>
              Bạn chưa có sản phẩm nào thuộc đơn hàng <strong>Đã giao hàng</strong> hoặc <strong>Hoàn tất</strong> để kích hoạt bảo hành.
            </p>
          </div>
        ) : (
          <div className="warranty-grid">
            {eligibleItems.map(item => {
              const canSubmit = item.warrantyActive && item.remainingWarrantyQuantity > 0
              return (
                <article className="warranty-card" key={`${item.orderId}:${item.productId}`}>
                  <div className="warranty-card__top">
                    <div>
                      <h3 className="warranty-card__title">{item.productName}</h3>
                      <span className="warranty-card__sku">SKU: {item.productSku} · Đơn {shortOrderCode(item.orderCode)}</span>
                    </div>
                    <span className={`warranty-pill warranty-pill--${item.warrantyActive ? 'positive' : 'muted'}`}>
                      {item.warrantyActive ? `Còn ${item.daysRemaining} ngày` : 'Hết hạn BH'}
                    </span>
                  </div>
                  <div className="warranty-meta">
                    <div><ShieldCheck size={14} style={{ verticalAlign: '-2px', marginRight: '5px' }} />Thời hạn: <strong>{item.warrantyMonths} tháng</strong> (từ {formatDate(item.warrantyStartAt)})</div>
                    <div><Clock size={14} style={{ verticalAlign: '-2px', marginRight: '5px' }} />Hạn bảo hành đến: <strong>{formatDate(item.warrantyExpiresAt)} (23:59)</strong></div>
                    <div>
                      Đã mua: <strong>{item.purchasedQuantity}</strong> · Đang mở BH: <strong>{item.openWarrantyQuantity}</strong> · Còn lại: <strong>{item.remainingWarrantyQuantity}</strong>
                    </div>
                  </div>
                  <div className="warranty-card__actions">
                    <button
                      type="button"
                      className={`warranty-btn${canSubmit ? ' warranty-btn--primary' : ''}`}
                      disabled={!canSubmit}
                      onClick={() => openCreateForm(item)}
                    >
                      {!item.warrantyActive
                        ? 'Đã hết hạn bảo hành'
                        : item.remainingWarrantyQuantity === 0
                        ? 'Đang có phiếu xử lý'
                        : 'Yêu cầu bảo hành'}
                    </button>
                  </div>
                </article>
              )
            })}
          </div>
        )
      ) : requests.length === 0 ? (
        <div className="warranty-card">
          <p style={{ margin: 0, color: '#64748b' }}>
            Bạn chưa gửi yêu cầu bảo hành nào. Chọn sản phẩm ở tab <strong>Sản phẩm đã mua &amp; Hạn bảo hành</strong> để tạo phiếu mới.
          </p>
        </div>
      ) : (
        <div style={{ display: 'grid', gap: '14px' }}>
          {requests.map(req => {
            const detail = expandedDetails[req.id]
            return (
              <article className="warranty-card" key={req.id}>
                <div className="warranty-card__top">
                  <div>
                    <h3 className="warranty-card__title">
                      {req.requestCode} — {req.productName}
                    </h3>
                    <span className="warranty-card__sku">
                      SKU: {req.productSku} · SL: {req.quantity} · Đơn {shortOrderCode(req.orderCode)} · Gửi lúc {formatDateTime(req.createdAt)}
                    </span>
                  </div>
                  <span className={`warranty-pill warranty-pill--${WARRANTY_STATUS_TONES[req.status] || 'muted'}`}>
                    {WARRANTY_STATUS_LABELS[req.status] || req.statusLabel}
                  </span>
                </div>

                <div className="warranty-meta">
                  <div>Loại lỗi: <strong>{req.issueTypeLabel}</strong></div>
                  <div>Hình thức: {req.serviceMethodLabel}</div>
                  <div>Hạn bảo hành sản phẩm: {formatDate(req.warrantyExpiresAt)} (23:59){req.serialNumber ? ` · Serial: ${req.serialNumber}` : ''}</div>
                </div>

                <div className="warranty-card__actions">
                  <button type="button" className="warranty-btn" onClick={() => toggleDetails(req)}>
                    {detail ? 'Thu gọn chi tiết' : 'Xem chi tiết & tiến độ'}
                  </button>
                  {req.status === 'SUBMITTED' && (
                    <button
                      type="button"
                      className="warranty-btn warranty-btn--danger"
                      disabled={busyActionId === req.id}
                      onClick={() => handleCancel(req)}
                    >
                      {busyActionId === req.id ? 'Đang hủy...' : 'Hủy yêu cầu'}
                    </button>
                  )}
                </div>

                {detail && (
                  <div style={{ borderTop: '1px solid #e2e8f0', paddingTop: '12px', display: 'grid', gap: '10px' }}>
                    <div style={{ fontSize: '13px', color: '#334155' }}>
                      <strong>Mô tả lỗi:</strong> {detail.issueDescription}
                    </div>
                    <div style={{ fontSize: '13px', color: '#334155' }}>
                      <strong>Liên hệ:</strong> {detail.contactName} ({detail.contactPhone})
                      {detail.returnAddress ? ` · ${detail.returnAddress}` : ''}
                    </div>
                    {detail.resolutionNotes && (
                      <div className="warranty-alert warranty-alert--success" style={{ margin: 0 }}>
                        <CheckCircle2 size={15} style={{ verticalAlign: '-2px', marginRight: '6px' }} />
                        <strong>Kết quả xử lý:</strong> {detail.resolutionNotes}
                      </div>
                    )}
                    {detail.imageUrls?.length > 0 && (
                      <div className="warranty-images">
                        {detail.imageUrls.map((url, idx) => (
                          <a className="warranty-image-item" key={url} href={url} target="_blank" rel="noreferrer">
                            <img src={url} alt={`Ảnh bảo hành ${idx + 1}`} />
                          </a>
                        ))}
                      </div>
                    )}
                    <div>
                      <strong style={{ fontSize: '13px' }}>Lịch sử xử lý</strong>
                      <ul className="warranty-timeline">
                        {detail.events?.map((ev, index) => (
                          <li key={index}>
                            <strong>{formatDateTime(ev.createdAt)}</strong> · {ev.toStatusLabel} — {ev.notes}
                          </li>
                        ))}
                      </ul>
                    </div>
                  </div>
                )}
              </article>
            )
          })}
        </div>
      )}
      </div>
    </AccountLayout>
  )
}
