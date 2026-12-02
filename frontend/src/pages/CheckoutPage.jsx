import React, { useCallback, useEffect, useMemo, useRef, useState } from 'react'
import { Link, useLocation, useNavigate } from 'react-router-dom'
import {
  ArrowLeft, ArrowRight, Banknote, Check, CheckCircle2, ChevronDown, CreditCard,
  MapPin, Package, ShieldCheck, ShoppingBag, Tag, Truck, UserRound, AlertTriangle,
} from 'lucide-react'
import { useCart } from '../contexts/cartContextStore'
import { useAuth } from '../contexts/authContextStore'
import { cartRows, checkoutSelection, hasUnavailableSelection } from '../utils/cartPacks'
import CartDemoPanel from '../components/CartDemoPanel'
import CartPackDetails from '../components/CartPackDetails'
import CartQuantity from '../components/CartQuantity'
import OrderReference from '../components/OrderReference'
import AddressSelect from '../components/AddressSelect'
import provinces from '../data/vietnamDistricts.json'
import wardsByDistrict from '../data/vietnamWards.json'
import { selectedAddress, changeProvince, changeDistrict, formatFullAddress, canonicalizeShippingLocation } from '../utils/addresses'
import { createAddress, fetchAddresses, updateAddress } from '../services/identity'
import { orderApi, orderError, paymentMethodLabels, shippingMethodLabels } from '../services/orders'
import { formatVND } from '../utils/cart'
import {
  SELECTED_CART_STORAGE_KEY,
  administrativeAddressError,
  calculateSelectedPreview,
  checkoutDraftRemaining,
  checkoutDraftSelection,
  checkoutPurchaseRows,
  checkoutReviewRows,
  formatDraftRemaining,
  invalidatesQuote,
  isReconfirmationError,
  mergeCustomerShipping,
  placeOrderWithTimeoutCheck,
  requestVnpayPaymentUrl,
  resolveVoucherSelection,
  shippingFromCustomer,
  shippingFromSavedAddress,
  voucherDiscount,
  voucherOrderSubtotal,
} from '../utils/checkout'
import '../styles/orders.css'

const fields = [
  ['recipient', 'Họ và tên người nhận', 'Nhập họ và tên', 100, 'name'],
  ['phone', 'Số điện thoại nhận hàng', 'Ví dụ: 0912345678', 16, 'tel'],
  ['province', 'Tỉnh / thành phố', 'Ví dụ: TP. Hồ Chí Minh', 100, 'address-level1'],
  ['district', 'Quận / huyện', 'Chọn tỉnh / thành phố trước', 100, 'address-level2'],
  ['ward', 'Phường / xã', 'Nhập phường hoặc xã', 100, 'address-level3'],
  ['addressLine', 'Địa chỉ nhận hàng', 'Số nhà, tên đường, tòa nhà…', 255, 'street-address'],
]

const voucherPercentage = new Intl.NumberFormat('vi-VN', { maximumFractionDigits: 2 })

const DEFAULT_SHIPPING_OPTIONS = [
  { method: 'EXPRESS', label: 'Vận chuyển nhanh', description: 'Giao hàng tiêu chuẩn toàn quốc (2–4 ngày)', fee: 50000, available: true },
  { method: 'INSTANT', label: 'Ship hỏa tốc 2h', description: 'Áp dụng nội thành TP.HCM & Hà Nội', fee: 80000, available: false, unavailableReason: 'Chọn TP. Hồ Chí Minh hoặc Hà Nội để dùng Ship hỏa tốc.' },
  { method: 'STORE_PICKUP', label: 'Nhận tại cửa hàng', description: 'Giữ hàng và nhận trực tiếp tại showroom PixelCore', fee: 0, available: true },
]

function readInitialSelectedIds(locationState) {
  const fromCart = locationState?.selectedCartIds ?? locationState?.selectedProductIds
  if (Array.isArray(fromCart)) return fromCart
  try {
    const raw = sessionStorage.getItem(SELECTED_CART_STORAGE_KEY)
    if (raw) {
      const parsed = JSON.parse(raw)
      if (Array.isArray(parsed)) return parsed
    }
  } catch { /* ignore */ }
  return []
}

function CheckoutSteps({ step }) {
  return (
    <ol className="checkout-steps" aria-label="Tiến trình đặt hàng">
      {['Thông tin đặt hàng', 'Kiểm tra & xác nhận', 'Hoàn tất'].map((label, index) => (
        <li
          key={label}
          className={index < step ? 'is-complete' : index === step ? 'is-current' : ''}
          aria-current={index === step ? 'step' : undefined}
        >
          <span>{index < step ? <Check size={15} /> : String(index + 1).padStart(2, '0')}</span>
          <strong>{label}</strong>
        </li>
      ))}
    </ol>
  )
}

function CheckoutProducts({ selection, hasInvalidQuantity, disabled, loading, onQuantityChange, onQuantityValidityChange }) {
  const { selectedItems, selectedQuantity, selectedSubtotal } = selection

  return (
    <section className="checkout-panel checkout-products" aria-labelledby="checkout-products-title">
      <div className="checkout-section-title">
        <span><ShoppingBag size={21} aria-hidden="true" /></span>
        <h2 id="checkout-products-title">Sản phẩm chọn mua</h2>
      </div>
      <p className="checkout-products__note">Chỉnh số lượng tại đây. Phần chưa mua vẫn được giữ trong giỏ.</p>
      {loading && <p className="checkout-status" role="status">Đang tải sản phẩm đã chọn…</p>}
      <ul className="checkout-selection-list">
        {selectedItems.map(item => {
          const unavailable = item.purchasable === false || item.availableQuantity === 0
          const exceedsLimit = item.quantity > item.purchaseLimit
          return (
            <li key={item.id} className="checkout-select-item">
              {item.image ? (
                <img src={item.image} alt="" width="56" height="56" loading="lazy" />
              ) : (
                <span className="checkout-item__placeholder"><Package size={20} aria-hidden="true" /></span>
              )}
              <div className="checkout-select-item__info">
                <strong>{item.name}</strong>
                <span>{item.packId ? `${item.items.length} linh kiện mỗi bộ` : `Đơn giá: ${formatVND(item.price)}`}</span>
                <div className="checkout-select-item__purchase">
                  <div className="checkout-purchase-quantity">
                    <CartQuantity
                      id={item.id}
                      name={item.name}
                      quantity={item.quantity}
                      availableQuantity={item.purchaseLimit}
                      disabled={disabled || unavailable || item.purchaseLimit === 0}
                      onUpdate={onQuantityChange}
                      onValidityChange={onQuantityValidityChange}
                    />
                  </div>
                  <strong className="checkout-select-item__total">{formatVND(item.price * item.quantity)}</strong>
                </div>
                {(unavailable || exceedsLimit) && (
                  <small className="checkout-purchase-warning" role="status">
                    {unavailable || item.purchaseLimit === 0
                      ? 'Mặt hàng hiện không khả dụng với lựa chọn này.'
                      : `Có thể mua tối đa ${item.purchaseLimit} ${item.packId ? 'bộ' : 'sản phẩm'}.`}
                  </small>
                )}
              </div>
            </li>
          )
        })}
      </ul>
      {hasInvalidQuantity && (
        <p className="checkout-purchase-warning" role="status">
          Vui lòng chỉnh số lượng hoặc quay lại giỏ hàng để cập nhật các mặt hàng không khả dụng.
        </p>
      )}
      <div className="checkout-products__subtotal" aria-live="polite">
        <div><span>Tạm tính</span><small>{selectedQuantity} sản phẩm</small></div>
        <strong>{formatVND(selectedSubtotal)}</strong>
      </div>
    </section>
  )
}

function CheckoutVoucher({ code, error, vouchers, subtotal, busy, onCodeChange }) {
  const disclosure = useRef(null)
  const summary = useRef(null)
  const { best, selectedCode, discount, isAuto } = resolveVoucherSelection(vouchers, subtotal, code)

  useEffect(() => {
    if (!error || busy || !disclosure.current) return
    disclosure.current.open = true
    summary.current?.focus()
  }, [error, busy])

  const summaryLabel = selectedCode || (vouchers.length > 0 ? 'Chưa đủ điều kiện' : 'Không có mã')

  return (
    <details className="checkout-voucher" ref={disclosure}>
      <summary ref={summary}>
        <Tag size={18} aria-hidden="true" /> <span>Mã giảm giá</span>
        <span className="checkout-voucher__code" aria-live="polite" title={selectedCode || summaryLabel}>
          {summaryLabel}
        </span>
        <ChevronDown className="checkout-voucher__chevron" size={19} aria-hidden="true" />
      </summary>
      <div className="checkout-voucher__body">
        <div className="checkout-voucher-status">
          {error ? (
            <p id="checkout-voucher-error" className="checkout-voucher-error" role="alert">{error}</p>
          ) : (
            <p id="checkout-voucher-help" className="checkout-voucher-help">
              {selectedCode
                ? (isAuto
                  ? `Đang chọn mã cao nhất ${selectedCode} (dự kiến giảm ${formatVND(discount)}). Mức giảm được xác nhận ở bước tính tổng tiền.`
                  : `Đang chọn ${selectedCode} (dự kiến giảm ${formatVND(discount)}). Mức giảm được xác nhận ở bước tính tổng tiền.`)
                : (vouchers.length > 0
                  ? 'Đơn hàng chưa đạt mức tối thiểu để áp dụng mã giảm giá hiện có.'
                  : 'Hiện chưa có mã giảm giá khả dụng cho đơn hàng này.')}
            </p>
          )}
          {!isAuto && best && (
            <button
              type="button"
              className="checkout-voucher-clear"
              disabled={busy}
              onClick={() => onCodeChange('')}
            >
              Chọn mã cao nhất ({best.code})
            </button>
          )}
        </div>
        {vouchers.length > 0 && (
          <div className="checkout-voucher-chips" role="group" aria-label="Chọn mã giảm giá">
            {vouchers.map(voucher => {
              const eligible = voucherDiscount(voucher, subtotal) > 0
              const selected = eligible && selectedCode === voucher.code
              const isBest = eligible && best?.code === voucher.code
              const discountText = voucher.discountType === 'PERCENT'
                ? `Giảm ${voucherPercentage.format(voucher.discountValue)}%`
                : `Giảm ${formatVND(voucher.discountValue)}`
              return (
                <button
                  type="button"
                  key={voucher.code}
                  disabled={busy || !eligible}
                  aria-pressed={selected}
                  className={`checkout-voucher-chip${selected ? ' is-active' : ''}`}
                  onClick={() => onCodeChange(isBest || selected ? '' : voucher.code)}
                  title={voucher.description}
                >
                  <span className="checkout-voucher-chip__top">
                    <strong>{voucher.code}</strong>
                    {isBest && <span className="checkout-voucher-badge">Cao nhất</span>}
                  </span>
                  <span>
                    {discountText}
                    {voucher.discountType === 'PERCENT' && voucher.maxDiscountAmount != null && `, tối đa ${formatVND(voucher.maxDiscountAmount)}`}
                  </span>
                  {Number(voucher.minOrderSubtotal) > 0 && <span>Đơn từ {formatVND(voucher.minOrderSubtotal)}</span>}
                </button>
              )
            })}
          </div>
        )}
      </div>
    </details>
  )
}

export default function CheckoutPage() {
  const { cartVersion, demo, ready, syncing, refresh, items: singles, packs } = useCart()
  const items = useMemo(() => cartRows(singles, packs), [singles, packs])
  const { user, loading: authLoading } = useAuth()
  const navigate = useNavigate()
  const location = useLocation()
  const customerIdentity = user?.id || demo?.userId || ''
  const routeDraftId = new URLSearchParams(location.search).get('draft')

  const initialIds = useMemo(() => readInitialSelectedIds(location.state), [location.state])
  const [restoredIds, setRestoredIds] = useState(null)
  const selectedIds = restoredIds ?? initialIds
  const [purchaseQuantities, setPurchaseQuantities] = useState(() => location.state?.selectedCartQuantities ?? {})
  const [invalidQuantityDrafts, setInvalidQuantityDrafts] = useState(() => new Set())
  const [shipping, setShipping] = useState(() => shippingFromCustomer(user))
  const [savedAddresses, setSavedAddresses] = useState([])
  const [selectedAddressId, setSelectedAddressId] = useState('')
  const [addressFormVersion, setAddressFormVersion] = useState(0)
  const [saveAddressOption, setSaveAddressOption] = useState('none')
  const [saveAsDefault, setSaveAsDefault] = useState(false)
  const [newAddressLabel, setNewAddressLabel] = useState('')
  const [shippingMethod, setShippingMethod] = useState('EXPRESS')
  const [shippingOptions, setShippingOptions] = useState(DEFAULT_SHIPPING_OPTIONS)
  const [voucherCode, setVoucherCode] = useState('')
  const [voucherError, setVoucherError] = useState('')
  const [availableVouchers, setAvailableVouchers] = useState([])
  const [paymentMethod, setPaymentMethod] = useState('COD')
  const [savedQuote, setQuote] = useState(null)
  const quote = savedQuote?.customerId === customerIdentity ? savedQuote : null
  const [created, setCreated] = useState(null)
  const [error, setError] = useState('')
  const [reconfirmNotice, setReconfirmNotice] = useState('')
  const [busy, setBusy] = useState(false)
  const [redirectingVnpay, setRedirectingVnpay] = useState(false)
  const [accountLoading, setAccountLoading] = useState(false)
  const [now, setNow] = useState(Date.now())
  const [draftLoadState, setDraftLoadState] = useState(routeDraftId ? 'loading' : 'ready')
  const [draftLoadAttempt, setDraftLoadAttempt] = useState(0)

  const sending = useRef(false)
  const edited = useRef(new Set())
  const identityRevision = useRef(0)
  const loadedDraftId = useRef(null)
  const session = useRef({ location, user })
  session.current = { location, user }
  const heading = useRef(null)
  const timedOutKeys = useRef(new Set())

  const province = selectedAddress(provinces, shipping.province)
  const districts = province?.districts || []
  const selectedDistrict = province ? selectedAddress(districts, shipping.district) : undefined
  const wards = selectedDistrict ? (wardsByDistrict[selectedDistrict.code] || []) : []
  const selectedWard = wards.length ? selectedAddress(wards, shipping.ward) : undefined

  const handleError = useCallback(err => {
    if (err?.response?.status === 401) {
      const current = session.current.location
      navigate('/login', { replace: true, state: { from: '/checkout' + current.search, checkoutSelection: current.state } })
    } else {
      setError(orderError(err))
    }
  }, [navigate])

  useEffect(() => {
    let active = true
    edited.current = new Set()
    loadedDraftId.current = null
    setRestoredIds(null)
    setQuote(null)
    setCreated(null)
    setError('')
    setVoucherCode('')
    setVoucherError('')
    setAvailableVouchers([])
    setReconfirmNotice('')
    setSavedAddresses([])
    setSelectedAddressId('')
    setSaveAddressOption('none')
    setSaveAsDefault(false)
    setNewAddressLabel('')
    setShipping(canonicalizeShippingLocation(shippingFromCustomer(session.current.user), provinces, wardsByDistrict))
    setAddressFormVersion(v => v + 1)
    if (authLoading || !customerIdentity) return
    setAccountLoading(true)
    orderApi.account()
      .then(({ data }) => {
        if (!active) return
        setShipping(value => canonicalizeShippingLocation(mergeCustomerShipping(value, data, edited.current), provinces, wardsByDistrict))
        if (!edited.current.has('province')) {
          setAddressFormVersion(v => v + 1)
        }
      })
      .catch(err => { if (active) handleError(err) })
      .finally(() => { if (active) setAccountLoading(false) })

    const hasDraftParam = Boolean(new URLSearchParams(session.current.location.search).get('draft'))
    if (user?.id) {
      fetchAddresses()
        .then(list => {
          if (!active) return
          setSavedAddresses(list)
          if (list.length > 0 && edited.current.size === 0 && !hasDraftParam) {
            const preferred = list.find(a => a.isDefault) || list[0]
            setSelectedAddressId(preferred.id)
            setShipping(canonicalizeShippingLocation(shippingFromSavedAddress(preferred), provinces, wardsByDistrict))
            setAddressFormVersion(v => v + 1)
          } else if (list.length === 0) {
            setSelectedAddressId('new')
          }
        })
        .catch(() => { /* fallback to orderApi.account default fields */ })
    }

    orderApi.vouchers()
      .then(({ data }) => { if (active && Array.isArray(data)) setAvailableVouchers(data) })
      .catch(() => { /* vouchers optional */ })

    return () => { active = false; identityRevision.current++ }
  }, [customerIdentity, authLoading, handleError])

  useEffect(() => {
    if (!routeDraftId || !customerIdentity || authLoading || loadedDraftId.current === routeDraftId) return undefined
    const controller = new AbortController()
    setDraftLoadState('loading')
    setQuote(null)
    setError('')
    orderApi.draft(routeDraftId, controller.signal).then(({ data }) => {
      if (controller.signal.aborted) return
      const selection = checkoutDraftSelection(data.request)
      edited.current = new Set(fields.map(([key]) => key))
      loadedDraftId.current = data.quote.id
      setRestoredIds(selection.ids)
      setPurchaseQuantities(selection.quantities)
      setInvalidQuantityDrafts(new Set())
      setShipping(data.request.shipping)
      setShippingMethod(data.quote.shippingMethod)
      setPaymentMethod(data.quote.paymentMethod)
      setVoucherCode(data.request.voucherCode || '')
      setVoucherError('')
      setQuote({ ...data.quote, draftRequest: data.request })
      setNow(Date.now())
      setDraftLoadState('ready')
    }).catch(err => {
      if (controller.signal.aborted) return
      setDraftLoadState([400, 404, 409].includes(err?.response?.status) ? 'unavailable' : 'failed')
      handleError(err)
    })
    return () => controller.abort()
  }, [routeDraftId, customerIdentity, authLoading, draftLoadAttempt, handleError])

  // Fetch server-authoritative shipping options; zones are resolved by official administrative codes
  useEffect(() => {
    let active = true
    if (!user && !demo?.userId) return undefined
    orderApi.shippingOptions(shipping.province, shipping.district)
      .then(({ data }) => {
        if (!active || !Array.isArray(data) || !data.length) return
        setShippingOptions(data)
        const currentOpt = data.find(opt => opt.method === shippingMethod)
        if (currentOpt && !currentOpt.available) {
          const fallback = data.find(opt => opt.available)
          if (fallback) setShippingMethod(fallback.method)
        }
      })
      .catch(() => { /* keep fallback options */ })
    return () => { active = false }
  }, [shipping.province, shipping.district, user, demo?.userId, shippingMethod])

  useEffect(() => {
    if (!quote) return undefined
    const timer = setInterval(() => setNow(Date.now()), 1000)
    return () => clearInterval(timer)
  }, [quote?.id])

  useEffect(() => {
    heading.current?.focus()
  }, [quote?.id, created?.id])

  const previewSelection = useMemo(
    () => calculateSelectedPreview(checkoutPurchaseRows(items, selectedIds, purchaseQuantities)),
    [items, selectedIds, purchaseQuantities],
  )
  const selectedItems = previewSelection.selectedItems
  const reviewItems = useMemo(() => quote
    ? checkoutReviewRows(quote, items, quote.draftRequest.selectedPackQuantities ?? {})
    : [], [quote, items])
  const voucherSubtotal = useMemo(() => voucherOrderSubtotal(selectedItems), [selectedItems])
  const hasInvalidQuantity = selectedItems.some(item => item.quantity > item.purchaseLimit)
    || hasUnavailableSelection(selectedItems)
  const hasInvalidDraft = selectedItems.some(item => invalidQuantityDrafts.has(item.id))
  const selectionPayload = useMemo(() => ({
    ...checkoutSelection(selectedItems.map(item => item.id)),
    selectedProductQuantities: Object.fromEntries(selectedItems
      .filter(item => !item.packId).map(item => [item.id, item.quantity])),
    selectedPackQuantities: Object.fromEntries(selectedItems
      .filter(item => item.packId).map(item => [item.packId, item.quantity])),
  }), [selectedItems])

  const changePurchaseQuantity = (id, quantity) => {
    setError('')
    setVoucherError('')
    setPurchaseQuantities(previous => ({ ...previous, [id]: quantity }))
    return { success: true }
  }

  const updateQuantityValidity = useCallback((id, valid) => {
    setInvalidQuantityDrafts(current => {
      if (current.has(id) === !valid) return current
      const next = new Set(current)
      if (valid) next.delete(id)
      else next.add(id)
      return next
    })
  }, [])

  const changeVoucher = code => {
    setVoucherCode(code)
    setVoucherError('')
  }

  const remaining = quote ? checkoutDraftRemaining(quote.expiresAt, now) : 0

  const requestServerQuote = async ({ overrideVoucherCode = voucherCode, overrideCartVersion = cartVersion, snapshot } = {}) => {
    const base = snapshot ?? { ...selectionPayload, shipping, shippingMethod, paymentMethod }
    const rawShipping = base.shipping || shipping
    const normalizedShipping = {
      recipient: String(rawShipping.recipient || '').trim(),
      phone: String(rawShipping.phone || '').trim().replace(/[\s.-]+/g, ''),
      province: String(rawShipping.province || '').trim(),
      district: String(rawShipping.district || '').trim(),
      ward: String(rawShipping.ward || '').trim(),
      addressLine: String(rawShipping.addressLine || '').trim(),
    }
    const effectiveVoucherCode = !snapshot && availableVouchers.length > 0
      ? (() => {
        const selection = resolveVoucherSelection(availableVouchers, voucherSubtotal, overrideVoucherCode)
        return selection.isAuto ? null : (selection.selectedCode || null)
      })()
      : (overrideVoucherCode.trim() || null)
    const payload = {
      ...base,
      cartVersion: overrideCartVersion,
      shipping: normalizedShipping,
      voucherCode: effectiveVoucherCode,
      replacesQuoteId: loadedDraftId.current,
    }
    const { data } = await orderApi.quote(payload)
    return { ...data, draftRequest: payload }
  }

  const showQuote = data => {
    loadedDraftId.current = data.id
    setQuote(data)
    setNow(Date.now())
    navigate(`/checkout?draft=${data.id}`, { replace: true, state: location.state })
  }

  const preview = async event => {
    event.preventDefault()
    if (sending.current || syncing || !ready) return
    if (previewSelection.selectedItems.length === 0) {
      setError('Vui lòng chọn ít nhất một sản phẩm cần mua từ giỏ hàng.')
      return
    }
    if (hasInvalidQuantity || hasInvalidDraft) {
      setError('Mặt hàng đã chọn đang vượt tồn kho hoặc có linh kiện không khả dụng.')
      return
    }
    const addressError = administrativeAddressError({
      province, district: selectedDistrict, ward: selectedWard, wards,
    })
    if (addressError) {
      setError(addressError)
      return
    }
    sending.current = true
    setBusy(true)
    setError('')
    setVoucherError('')
    setReconfirmNotice('')
    const revision = identityRevision.current
    try {
      const data = await requestServerQuote()
      if (revision === identityRevision.current) {
        showQuote(data)
        window.scrollTo(0, 0)
      }
    } catch (err) {
      if (revision === identityRevision.current) {
        if (err?.response?.data?.errorCode === 'VOUCHER_INVALID') {
          setVoucherError(orderError(err))
        } else {
          handleError(err)
          if (err?.response?.status !== 401) void refresh()
        }
      }
    } finally {
      sending.current = false
      setBusy(false)
    }
  }

  useEffect(() => {
    const handlePageShow = event => {
      if (event.persisted) {
        setRedirectingVnpay(false)
      }
    }
    window.addEventListener('pageshow', handlePageShow)
    return () => window.removeEventListener('pageshow', handlePageShow)
  }, [])

  const redirectToVnpay = async (orderId, total) => {
    setRedirectingVnpay(true)
    setError('')
    try {
      const paymentUrl = await requestVnpayPaymentUrl({
        orderId,
        amount: total,
        createVnpayUrl: orderApi.createVnpayUrl,
      })
      window.location.assign(paymentUrl)
      return true
    } catch (payErr) {
      setError(payErr?.response?.data?.detail || payErr.message || 'Chưa thể chuyển sang VNPay lúc này. Vui lòng bấm Thanh toán qua VNPay bên dưới.')
      setRedirectingVnpay(false)
      return false
    }
  }

  const selectedSavedAddress = useMemo(
    () => savedAddresses.find(a => a.id === selectedAddressId) || null,
    [savedAddresses, selectedAddressId],
  )

  const hasEditedSavedAddress = useMemo(() => {
    if (!selectedSavedAddress) return false
    const base = shippingFromSavedAddress(selectedSavedAddress)
    return ['recipient', 'phone', 'province', 'district', 'ward', 'addressLine']
      .some(key => String(shipping[key] || '').trim() !== String(base[key] || '').trim())
  }, [selectedSavedAddress, shipping])

  const selectSavedAddress = addr => {
    edited.current = new Set(['recipient', 'phone', 'province', 'district', 'ward', 'addressLine'])
    setSelectedAddressId(addr.id)
    setShipping(canonicalizeShippingLocation(shippingFromSavedAddress(addr), provinces, wardsByDistrict))
    setAddressFormVersion(v => v + 1)
    setSaveAddressOption('none')
    setSaveAsDefault(false)
    setError('')
  }

  const chooseNewAddress = () => {
    edited.current = new Set(['recipient', 'phone', 'province', 'district', 'ward', 'addressLine'])
    setSelectedAddressId('new')
    setShipping({
      recipient: user?.fullName || '',
      phone: user?.phone || '',
      province: '',
      district: '',
      ward: '',
      addressLine: '',
    })
    setAddressFormVersion(v => v + 1)
    setSaveAddressOption('none')
    setSaveAsDefault(savedAddresses.length === 0)
    setNewAddressLabel('')
    setError('')
  }

  const place = async () => {
    if (sending.current || !quote || !remaining) return
    sending.current = true
    setBusy(true)
    setError('')
    const revision = identityRevision.current
    const quotedPayment = quote.paymentMethod
    const storageKey = `order-key:${quote.id}:${quotedPayment}`
    const idempotencyKey = sessionStorage.getItem(storageKey) || crypto.randomUUID()
    sessionStorage.setItem(storageKey, idempotencyKey)

    try {
      const { order, recoveredFromTimeout } = await placeOrderWithTimeoutCheck({
        quoteId: quote.id,
        paymentMethod: quotedPayment,
        idempotencyKey,
        hadPriorTimeout: timedOutKeys.current.has(idempotencyKey),
        placeRequest: orderApi.place,
        checkIdempotency: orderApi.checkIdempotency,
      })
      timedOutKeys.current.delete(idempotencyKey)
      try { sessionStorage.removeItem(storageKey) } catch { /* ignore */ }
      if (revision !== identityRevision.current) return
      setReconfirmNotice(recoveredFromTimeout
        ? 'Kết nối bị gián đoạn nhưng đơn hàng đã được tạo thành công trước đó. Hệ thống không tạo thêm đơn trùng.'
        : '')
      try { sessionStorage.removeItem(SELECTED_CART_STORAGE_KEY) } catch { /* ignore */ }

      if (user?.id && !recoveredFromTimeout && saveAddressOption !== 'none') {
        const addressPayload = {
          label: saveAddressOption === 'update' && selectedSavedAddress
            ? selectedSavedAddress.label
            : (newAddressLabel.trim() || null),
          recipientName: shipping.recipient.trim(),
          phone: shipping.phone.trim(),
          province: shipping.province,
          district: shipping.district,
          ward: shipping.ward,
          addressLine: shipping.addressLine.trim(),
          isDefault: saveAddressOption === 'update' && selectedSavedAddress
            ? Boolean(selectedSavedAddress.isDefault || saveAsDefault)
            : Boolean(saveAsDefault),
        }
        try {
          if (saveAddressOption === 'update' && selectedSavedAddress) {
            await updateAddress(selectedSavedAddress.id, addressPayload)
          } else if (saveAddressOption === 'create') {
            await createAddress(addressPayload)
          }
        } catch {
          /* Do not block order/payment flow if optional address-book persistence fails. */
        }
      }

      await refresh()
      setCreated(order)

      if (order.paymentMethod === 'VNPAY' && order.paymentStatus !== 'PAID') {
        await redirectToVnpay(order.id, order.total)
        return
      }

      window.scrollTo(0, 0)
    } catch (err) {
      if (revision !== identityRevision.current) return
      if (err?.canRetrySameKey) {
        // Keep the same key: the next click checks the backend result before re-sending.
        timedOutKeys.current.add(idempotencyKey)
        setError('Không nhận được phản hồi từ máy chủ. Bấm "Xác nhận đặt hàng" lần nữa: hệ thống sẽ kiểm tra đơn đã tạo trước khi gửi lại, không tạo đơn trùng.')
      } else if (isReconfirmationError(err)) {
        const detailMessage = orderError(err)
        const errData = err?.response?.data || {}
        const invalidVoucher = Boolean(errData.invalidVoucherCode)
        if (invalidVoucher) {
          setVoucherCode('')
        }
        try { sessionStorage.removeItem(storageKey) } catch { /* ignore */ }
        // Use the freshly loaded cart version instead of the stale render closure.
        const freshCart = await refresh()
        if (revision !== identityRevision.current) return
        try {
          const data = await requestServerQuote({
            overrideCartVersion: freshCart?.cartVersion ?? errData.cartVersion ?? cartVersion,
            overrideVoucherCode: invalidVoucher ? '' : quote.draftRequest.voucherCode || '',
            snapshot: quote.draftRequest,
          })
          if (revision !== identityRevision.current) return
          showQuote(data)
          setReconfirmNotice(detailMessage)
        } catch (reQuoteErr) {
          // Re-quote failed (e.g. stock ran out): go back to step 1 and show the real reason.
          if (revision !== identityRevision.current) return
          setQuote(null)
          setReconfirmNotice(detailMessage)
          handleError(reQuoteErr)
        }
      } else {
        handleError(err)
        if (invalidatesQuote(err)) {
          try { sessionStorage.removeItem(storageKey) } catch { /* ignore */ }
          setQuote(null)
          void refresh()
        }
      }
    } finally {
      sending.current = false
      setBusy(false)
    }
  }

  const step = created ? 2 : quote ? 1 : 0

  return (
    <div className="orders-page checkout-page">
      <CartDemoPanel />
      <header className="checkout-hero">
        <h1>Thanh toán</h1>
      </header>
      <CheckoutSteps step={step} />

      {reconfirmNotice && (
        <div className="checkout-reconfirm-banner" role="alert">
          <AlertTriangle size={20} aria-hidden="true" />
          <div>
            <strong>Cần xác nhận lại thông tin đơn hàng</strong>
            <p>{reconfirmNotice}</p>
          </div>
        </div>
      )}
      {error && <p className="order-error" role="alert">{error}</p>}

      {draftLoadState === 'loading' ? (
        <section className="checkout-panel checkout-empty" role="status">
          <p>Đang mở đơn đã lưu…</p>
        </section>
      ) : draftLoadState !== 'ready' ? (
        <section className="checkout-panel checkout-empty" aria-labelledby="checkout-draft-unavailable">
          <h2 id="checkout-draft-unavailable">Không mở được đơn đã lưu</h2>
          {draftLoadState === 'failed' && (
            <button className="store-button" type="button" onClick={() => setDraftLoadAttempt(value => value + 1)}>Thử tải lại</button>
          )}
          <Link className="checkout-back" to="/orders?view=drafts">Xem đơn đã lưu</Link>
          <Link className="checkout-back" to="/orders">Xem đơn đã đặt</Link>
        </section>
      ) : created ? (
        <section className="checkout-panel order-success" aria-labelledby="order-success-title">
          <div className="order-success__icon"><CheckCircle2 size={34} aria-hidden="true" /></div>
          <p className="checkout-eyebrow">CẢM ƠN BẠN ĐÃ CHỌN PIXELCORE</p>
          <h2 id="order-success-title" ref={heading} tabIndex={-1}>Đặt hàng thành công!</h2>
          <p>
            {created.paymentMethod === 'VNPAY'
              ? 'Đơn hàng đã được khởi tạo ở trạng thái Chờ thanh toán và giữ tồn kho cho bạn.'
              : 'Chúng mình đã ghi nhận đơn hàng và giữ tồn kho cho các sản phẩm bạn đặt.'}
          </p>
          <OrderReference code={created.code} />
          <div className="checkout-delivery">
            <MapPin size={21} aria-hidden="true" />
            <div>
              <strong>{created.recipient}</strong>
              <span>{created.phone} · {shippingMethodLabels[created.shippingMethod] || created.shippingMethod}</span>
              <p>{created.address}</p>
            </div>
          </div>
          <div className="checkout-totals">
            <div><span>Tạm tính ({created.items.reduce((s, i) => s + i.quantity, 0)} sản phẩm)</span><span>{formatVND(Number(created.subtotal))}</span></div>
            <div><span>Phí vận chuyển</span><span>{formatVND(Number(created.shippingFee))}</span></div>
            {Number(created.discountAmount) > 0 && (
              <div className="checkout-discount-row">
                <span>Giảm giá ({created.voucherCode})</span>
                <strong>−{formatVND(Number(created.discountAmount))}</strong>
              </div>
            )}
            <div><span>Phương thức thanh toán</span><span>{paymentMethodLabels[created.paymentMethod] || created.paymentMethod}</span></div>
          </div>
          <div className="checkout-total">
            <span>Tổng thanh toán</span>
            <strong>{formatVND(Number(created.total))}</strong>
          </div>
          {items.length > 0 && (
            <p className="checkout-note">
              {items.length} mặt hàng chưa chọn mua vẫn được giữ nguyên trong giỏ hàng của bạn.
            </p>
          )}
          <div className="checkout-footer">
            {created.paymentMethod === 'VNPAY' && created.paymentStatus !== 'PAID' && (
              <button
                type="button"
                className="store-button"
                disabled={redirectingVnpay}
                onClick={() => redirectToVnpay(created.id, created.total)}
              >
                {redirectingVnpay ? 'Đang chuyển sang VNPay…' : 'Thanh toán qua VNPay ngay'} <ArrowRight size={16} />
              </button>
            )}
            <Link
              className={created.paymentMethod === 'VNPAY' && created.paymentStatus !== 'PAID' ? 'checkout-back' : 'store-button'}
              to="/orders"
              state={{ recentOrder: {
                id: created.id, customerId: created.customerId, code: created.code, status: created.status,
                createdAt: created.createdAt, expiresAt: created.expiresAt, total: created.total, version: created.version,
                paymentMethod: created.paymentMethod, paymentStatus: created.paymentStatus,
              } }}
            >
              Theo dõi đơn hàng <ArrowRight size={16} />
            </Link>
            <Link className="checkout-back" to="/cart">Về giỏ hàng</Link>
          </div>
        </section>
      ) : ready && !quote && selectedItems.length === 0 ? (
        <section className="checkout-panel checkout-empty">
          <Package size={40} />
          <h2>{items.length ? 'Chưa có sản phẩm được chọn để mua' : 'Giỏ hàng đang trống'}</h2>
          <Link className="store-button" to="/cart">Quay lại giỏ hàng</Link>
        </section>
      ) : !quote ? (
        <div className="checkout-layout">
          <CheckoutProducts
            selection={previewSelection}
            hasInvalidQuantity={hasInvalidQuantity}
            disabled={busy || syncing || !ready}
            loading={!ready}
            onQuantityChange={changePurchaseQuantity}
            onQuantityValidityChange={updateQuantityValidity}
          />
          <form className="checkout-panel checkout-order-form" onSubmit={preview} aria-busy={busy} aria-labelledby="checkout-form-title">
            <div className="checkout-section-title">
              <span><UserRound size={21} aria-hidden="true" /></span>
              <h2 id="checkout-form-title" ref={heading} tabIndex={-1}>Thông tin đặt hàng</h2>
            </div>
            <div className="checkout-subsection">
              <h3><MapPin size={17} aria-hidden="true" /> Người nhận và địa chỉ</h3>
              {accountLoading && !user && <p className="checkout-status" role="status">Đang lấy thông tin tài khoản…</p>}

              {user?.id && savedAddresses.length > 0 && (
                <div className="checkout-address-book">
                  <div className="checkout-address-book__header">
                    <span>Chọn từ sổ địa chỉ đã lưu (có thể chỉnh sửa trực tiếp bên dưới)</span>
                  </div>
                  <div className="checkout-address-book__grid" role="radiogroup" aria-label="Địa chỉ nhận hàng đã lưu">
                    {savedAddresses.map(addr => {
                      const active = selectedAddressId === addr.id
                      return (
                        <button
                          key={addr.id}
                          type="button"
                          disabled={busy || authLoading}
                          aria-pressed={active}
                          onClick={() => selectSavedAddress(addr)}
                          className={`checkout-address-card${active ? ' is-selected' : ''}`}
                        >
                          <div className="checkout-address-card__top">
                            <strong>{addr.label || 'Địa chỉ giao hàng'}</strong>
                            {addr.isDefault && <span className="checkout-address-card__badge">Mặc định</span>}
                          </div>
                          <span className="checkout-address-card__meta">
                            {addr.recipientName} · {addr.phone}
                          </span>
                          <span className="checkout-address-card__detail">
                            {formatFullAddress(canonicalizeShippingLocation(addr, provinces, wardsByDistrict))}
                          </span>
                        </button>
                      )
                    })}
                    <button
                      type="button"
                      disabled={busy || authLoading}
                      aria-pressed={selectedAddressId === 'new'}
                      onClick={chooseNewAddress}
                      className={`checkout-address-card checkout-address-card--new${selectedAddressId === 'new' ? ' is-selected' : ''}`}
                    >
                      + Giao tới địa chỉ khác
                    </button>
                  </div>
                </div>
              )}

              <fieldset disabled={busy || authLoading} className="checkout-fields">
                {fields.map(([key, label, placeholder, maxLength, autoComplete]) => key === 'province' ? (
                  <AddressSelect
                    key={`province:${customerIdentity}:${addressFormVersion}`}
                    label={label}
                    placeholder="Gõ để tìm tỉnh / thành phố"
                    options={provinces}
                    value={shipping.province}
                    disabled={busy || authLoading}
                    onChange={value => {
                      edited.current.add('province')
                      edited.current.add('district')
                      edited.current.add('ward')
                      setShipping(previous => changeProvince(previous, value))
                    }}
                  />
                ) : key === 'district' ? (
                  <AddressSelect
                    key={`district:${customerIdentity}:${addressFormVersion}:${shipping.province}`}
                    label={label}
                    placeholder={province ? 'Gõ để tìm quận / huyện' : placeholder}
                    options={districts}
                    value={shipping.district}
                    disabled={!province || busy || authLoading}
                    onChange={value => {
                      edited.current.add('district')
                      edited.current.add('ward')
                      setShipping(previous => changeDistrict(previous, value))
                    }}
                  />
                ) : key === 'ward' && wards.length > 0 ? (
                  <AddressSelect
                    key={`ward:${customerIdentity}:${addressFormVersion}:${shipping.province}:${shipping.district}`}
                    label={label}
                    placeholder="Gõ để tìm phường / xã"
                    options={wards}
                    value={shipping.ward}
                    disabled={!selectedDistrict || busy || authLoading}
                    onChange={value => {
                      edited.current.add('ward')
                      setShipping(previous => ({ ...previous, ward: value }))
                    }}
                  />
                ) : key === 'ward' && !selectedDistrict ? (
                  <AddressSelect
                    key={`ward-empty:${customerIdentity}:${addressFormVersion}:${shipping.province}`}
                    label={label}
                    placeholder="Chọn quận / huyện trước"
                    options={[]}
                    value=""
                    disabled
                    onChange={() => { }}
                  />
                ) : (
                  <label key={key} className={key === 'addressLine' ? 'checkout-field--wide' : ''}>
                    {label}<span aria-hidden="true"> *</span>
                    <input
                      required
                      maxLength={maxLength}
                      minLength={key === 'addressLine' || key === 'recipient' ? 2 : undefined}
                      type={key === 'phone' ? 'tel' : 'text'}
                      autoComplete={autoComplete}
                      placeholder={placeholder}
                      value={shipping[key]}
                      onChange={event => {
                        edited.current.add(key)
                        setShipping(value => ({ ...value, [key]: event.target.value }))
                      }}
                    />
                  </label>
                ))}
              </fieldset>

              {user?.id && (
                (selectedSavedAddress && hasEditedSavedAddress) || !selectedSavedAddress || selectedAddressId === 'new'
              ) && (
                  <div className="checkout-address-save-row">
                    {selectedSavedAddress && hasEditedSavedAddress ? (
                      <>
                        <label>
                          <input
                            type="checkbox"
                            checked={saveAddressOption === 'update'}
                            disabled={busy}
                            onChange={e => setSaveAddressOption(e.target.checked ? 'update' : 'none')}
                          />
                          Cập nhật thay đổi vào "{selectedSavedAddress.label || 'địa chỉ đã chọn'}"
                        </label>
                        <label>
                          <input
                            type="checkbox"
                            checked={saveAddressOption === 'create'}
                            disabled={busy}
                            onChange={e => setSaveAddressOption(e.target.checked ? 'create' : 'none')}
                          />
                          Lưu thành địa chỉ mới
                        </label>
                      </>
                    ) : (
                      <label>
                        <input
                          type="checkbox"
                          checked={saveAddressOption === 'create'}
                          disabled={busy}
                          onChange={e => setSaveAddressOption(e.target.checked ? 'create' : 'none')}
                        />
                        Lưu địa chỉ này vào sổ địa chỉ của tôi
                      </label>
                    )}

                    {saveAddressOption === 'create' && (
                      <>
                        <input
                          type="text"
                          maxLength={60}
                          placeholder="Tên gợi nhớ (VD: Nhà riêng, Công ty)"
                          value={newAddressLabel}
                          disabled={busy}
                          onChange={e => setNewAddressLabel(e.target.value)}
                          style={{
                            flex: '1 1 200px',
                            minWidth: 0,
                            border: '1px solid #cbd5e1',
                            borderRadius: '8px',
                            padding: '6px 10px',
                            fontSize: '13px',
                            background: '#ffffff',
                          }}
                        />
                        <label>
                          <input
                            type="checkbox"
                            checked={saveAsDefault}
                            disabled={busy}
                            onChange={e => setSaveAsDefault(e.target.checked)}
                          />
                          Đặt làm địa chỉ mặc định
                        </label>
                      </>
                    )}
                  </div>
                )}
            </div>

            <div className="checkout-subsection">
              <h3><Truck size={17} /> Phương thức vận chuyển</h3>
              <div className="checkout-option-grid" role="radiogroup" aria-label="Phương thức vận chuyển">
                {shippingOptions.map(option => (
                  <label
                    key={option.method}
                    className={`checkout-option-card${shippingMethod === option.method ? ' is-selected' : ''}${!option.available ? ' is-disabled' : ''}`}
                  >
                    <input
                      type="radio"
                      name="shippingMethod"
                      value={option.method}
                      checked={shippingMethod === option.method}
                      disabled={busy || !option.available}
                      onChange={() => setShippingMethod(option.method)}
                    />
                    <div>
                      <strong>{option.label} — {option.fee === 0 ? 'Miễn phí' : formatVND(Number(option.fee))}</strong>
                      <small>{option.available ? option.description : option.unavailableReason}</small>
                    </div>
                  </label>
                ))}
              </div>
            </div>

            <div className="checkout-subsection">
              <h3><CreditCard size={17} /> Phương thức thanh toán</h3>
              <div className="checkout-option-grid" role="radiogroup" aria-label="Phương thức thanh toán">
                <label className={`checkout-option-card${paymentMethod === 'COD' ? ' is-selected' : ''}`}>
                  <input
                    type="radio"
                    name="paymentMethod"
                    value="COD"
                    checked={paymentMethod === 'COD'}
                    disabled={busy}
                    onChange={() => setPaymentMethod('COD')}
                  />
                  <div>
                    <strong>Thanh toán khi nhận hàng (COD)</strong>
                    <small>Kiểm tra và thanh toán tiền mặt khi nhận hàng.</small>
                  </div>
                </label>
                <label className={`checkout-option-card${paymentMethod === 'VNPAY' ? ' is-selected' : ''}`}>
                  <input
                    type="radio"
                    name="paymentMethod"
                    value="VNPAY"
                    checked={paymentMethod === 'VNPAY'}
                    disabled={busy}
                    onChange={() => setPaymentMethod('VNPAY')}
                  />
                  <div>
                    <strong>Thanh toán trực tuyến (VNPay)</strong>
                    <small>Tạo đơn giữ hàng và chuyển sang bước thanh toán trực tuyến.</small>
                  </div>
                </label>
              </div>
            </div>

            <CheckoutVoucher
              code={voucherCode}
              error={voucherError}
              vouchers={availableVouchers}
              subtotal={voucherSubtotal}
              busy={busy}
              onCodeChange={changeVoucher}
            />

            <div className="checkout-footer">
              <Link className="checkout-back" to="/cart"><ArrowLeft size={16} /> Quay lại giỏ hàng</Link>
              <button
                className="store-button"
                disabled={busy || syncing || authLoading || !ready || selectedItems.length === 0 || hasInvalidQuantity || hasInvalidDraft}
                type="submit"
              >
                Tính tổng tiền & Tiếp tục <ArrowRight size={17} />
              </button>
            </div>
            {syncing && !busy && <p className="checkout-status" role="status">Đang đồng bộ giỏ hàng…</p>}
            {busy && <p className="checkout-status" role="status">Đang kiểm tra tồn kho, phí vận chuyển và tính tổng tiền…</p>}
          </form>
        </div>
      ) : (
        <section className="checkout-panel" aria-labelledby="confirmation-title" aria-busy={busy}>
          <div className="checkout-section-title">
            <span><ShieldCheck size={21} /></span>
            <div><p>BƯỚC 02</p><h2 id="confirmation-title" ref={heading} tabIndex={-1}>Kiểm tra & Xác nhận đặt hàng</h2></div>
          </div>
          <p className="checkout-note">
            Tổng tiền dưới đây được xác nhận trực tiếp từ hệ thống. Khi bấm Đặt hàng, hệ thống sẽ kiểm tra lại giá, tồn kho và voucher lần cuối.
          </p>

          <div className="checkout-review-grid">
            <div className="checkout-delivery">
              <MapPin size={21} aria-hidden="true" />
              <div>
                <small>GIAO ĐẾN · {shippingMethodLabels[quote.shippingMethod] || quote.shippingMethod}</small>
                <strong>{quote.recipient}</strong>
                <span>{quote.phone}</span>
                <p>{quote.address}</p>
              </div>
            </div>
            <section className="checkout-payment" aria-label="Phương thức thanh toán">
              <h3 className="checkout-payment__title"><Banknote size={17} /> Phương thức thanh toán</h3>
              <div className="checkout-payment__summary">
                <CheckCircle2 size={20} aria-hidden="true" />
                <div>
                  <strong>{paymentMethodLabels[quote.paymentMethod] || quote.paymentMethod}</strong>
                  <small>
                    {quote.paymentMethod === 'VNPAY'
                      ? 'Sau khi tạo đơn, đơn hàng sẽ ở trạng thái Chờ thanh toán để tiến hành thanh toán.'
                      : 'Nhận hàng và thanh toán trực tiếp cho đơn vị vận chuyển.'}
                  </small>
                </div>
              </div>
            </section>
          </div>

          <div className="checkout-items">
            <div className="checkout-items__heading">
              <h3>Sản phẩm đặt mua</h3>
              <span>{reviewItems.reduce((sum, item) => sum + item.quantity, 0)} mặt hàng</span>
            </div>
            {reviewItems.map(item => (
              <div className="checkout-item" key={item.id}>
                {item.image ? (
                  <img src={item.image} alt="" width="56" height="56" />
                ) : (
                  <span className="checkout-item__placeholder"><Package size={24} aria-hidden="true" /></span>
                )}
                <div>
                  <strong>{item.name}</strong>
                  {item.packId ? (
                    <>
                      <span>{item.quantity} bộ · {formatVND(item.unitPrice)}/bộ</span>
                      <CartPackDetails pack={item} />
                    </>
                  ) : (
                    <span>Mã SKU: {item.sku} · Đơn giá: {formatVND(Number(item.unitPrice))} × {item.quantity}</span>
                  )}
                </div>
                <strong>{formatVND(Number(item.unitPrice) * item.quantity)}</strong>
              </div>
            ))}
          </div>

          <div className="checkout-totals">
            <div>
              <span>Tạm tính</span>
              <span>{formatVND(Number(quote.subtotal))}</span>
            </div>
            <div>
              <span><Truck size={16} /> Phí vận chuyển ({shippingMethodLabels[quote.shippingMethod] || quote.shippingMethod})</span>
              <span>{Number(quote.shippingFee) === 0 ? 'Miễn phí' : formatVND(Number(quote.shippingFee))}</span>
            </div>
            {Number(quote.taxAmount) > 0 && (
              <div>
                <span>Thuế</span>
                <span>{formatVND(Number(quote.taxAmount))}</span>
              </div>
            )}
            {Number(quote.discountAmount) > 0 && (
              <div className="checkout-discount-row">
                <span><Tag size={15} /> Giảm giá ({quote.voucherCode})</span>
                <strong>−{formatVND(Number(quote.discountAmount))}</strong>
              </div>
            )}
          </div>
          <div className="checkout-total">
            <span>Tổng thanh toán</span>
            <strong>{formatVND(Number(quote.total))}</strong>
          </div>
          <div className="checkout-draft-deadline">
            <p>
              {remaining
                ? <>Xác nhận trong <strong role="timer">{formatDraftRemaining(remaining)}</strong>. Đơn đã được lưu và sẽ tự hủy khi hết hạn.</>
                : 'Đơn chưa xác nhận đã bị hủy do quá thời hạn.'}
            </p>
            <Link to="/orders?view=drafts">Xem đơn đã lưu</Link>
          </div>
          <div className="checkout-footer">
            <button
              className="checkout-back"
              type="button"
              disabled={busy}
              onClick={() => { setQuote(null); setError(''); setReconfirmNotice('') }}
            >
              <ArrowLeft size={16} /> Chỉnh sửa thông tin / voucher
            </button>
            <button
              className="store-button"
              type="button"
              onClick={place}
              disabled={busy || !remaining}
            >
              {busy ? 'Đang xử lý đặt hàng…' : 'Xác nhận đặt hàng'} <ArrowRight size={17} />
            </button>
          </div>
          {busy && (
            <p className="checkout-status" role="status">
              {redirectingVnpay
                ? 'Đang kết nối cổng thanh toán VNPay Sandbox…'
                : 'Đang kiểm tra lại giá, tồn kho, voucher và tạo đơn hàng…'}
            </p>
          )}
        </section>
      )}
      <p className="checkout-assurance"><ShieldCheck size={15} /> Thông tin của bạn chỉ được sử dụng để xử lý và giao đơn hàng.</p>
    </div>
  )
}
