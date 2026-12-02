import React, { useCallback, useEffect, useId, useRef, useState } from 'react'
import { Link, useLocation } from 'react-router-dom'
import { useCart } from '../contexts/cartContextStore'
import { useAuth } from '../contexts/authContextStore'
import CartDemoPanel from '../components/CartDemoPanel'
import { orderApi, orderError, orderLabels, paymentMethodLabels, shippingMethodLabels } from '../services/orders'
import { formatVND } from '../utils/cart'
import '../styles/orders.css'
import useAdminAccess from '../hooks/useAdminAccess'
import OrderReference from '../components/OrderReference'
import AccountLayout from '../components/AccountLayout'
import {
  canCancelOrder,
  canResumeVnpayPayment,
  checkoutDraftRemaining,
  formatDraftRemaining,
  isOrderPaymentWindowExpired,
  requestVnpayPaymentUrl,
  shortOrderCode,
} from '../utils/checkout'
import { hasAdminRole } from '../utils/authorization'
import { CalendarDays, ChevronDown, ChevronLeft, ChevronRight, CreditCard, MapPin, Package, RefreshCw, ShieldCheck, ShoppingCart, X } from 'lucide-react'

const orderDate = new Intl.DateTimeFormat('vi-VN', { dateStyle: 'medium', timeStyle: 'short' })

const NEXT_ADMIN_STATUS = {
  PENDING_CONFIRMATION: 'CONFIRMED',
  CONFIRMED: 'PROCESSING',
  PROCESSING: 'SHIPPING',
  SHIPPING: 'DELIVERED',
  DELIVERED: 'COMPLETED',
}

const ORDER_STATUS_TONE = {
  PENDING_PAYMENT: 'pending',
  PENDING_CONFIRMATION: 'pending',
  CONFIRMED: 'progress',
  PROCESSING: 'progress',
  SHIPPING: 'progress',
  DELIVERED: 'positive',
  COMPLETED: 'positive',
  CANCELLED: 'negative',
  EXPIRED: 'negative',
}

function OrderBreakdown({ order, allowWarranty = false }) {
  return (
    <>
      {order.items.map(item => (
        <div className="order-row" key={item.productId}>
          <span>
            {item.name} ({item.sku}) × {item.quantity} · {formatVND(Number(item.unitPrice))}
            {allowWarranty && item.warrantyMonths > 0 && (
              <>
                {' · '}
                <span style={{ color: '#047857', fontWeight: 600 }}>Bảo hành {item.warrantyMonths} tháng</span>
                {' · '}
                <Link
                  to={`/warranties?orderId=${encodeURIComponent(order.id)}&productId=${encodeURIComponent(item.productId)}`}
                  style={{ color: '#2563eb', fontWeight: 600, textDecoration: 'underline' }}
                >
                  Yêu cầu bảo hành
                </Link>
              </>
            )}
          </span>
          <strong>{formatVND(Number(item.unitPrice) * item.quantity)}</strong>
        </div>
      ))}
      <div className="order-row">
        <span>Tạm tính</span>
        <span>{formatVND(Number(order.subtotal ?? order.total))}</span>
      </div>
      <div className="order-row">
        <span>Phí vận chuyển ({shippingMethodLabels[order.shippingMethod] || 'Vận chuyển nhanh'})</span>
        <strong>{Number(order.shippingFee) === 0 ? 'Miễn phí' : formatVND(Number(order.shippingFee))}</strong>
      </div>
      {Number(order.discountAmount) > 0 && (
        <div className="order-row checkout-discount-row">
          <span>Giảm giá ({order.voucherCode})</span>
          <strong>−{formatVND(Number(order.discountAmount))}</strong>
        </div>
      )}
    </>
  )
}

function OrderHistory({ order }) {
  return (
    <details>
      <summary>Lịch sử trạng thái ({order.history?.length || 0})</summary>
      <ol>
        {order.history?.map((entry, index) => (
          <li key={index}>
            {new Date(entry.createdAt).toLocaleString('vi-VN')} · {orderLabels[entry.toStatus] || entry.toStatus} · {entry.reason}
          </li>
        ))}
      </ol>
    </details>
  )
}

function CustomerOrderDetails({ id, orderId, hidden }) {
  const [order, setOrder] = useState(null)
  const [error, setError] = useState('')
  const [attempt, setAttempt] = useState(0)

  useEffect(() => {
    const controller = new AbortController()
    orderApi.get(orderId, false, controller.signal).then(({ data }) => {
      if (!controller.signal.aborted) setOrder(data)
    }).catch(err => {
      if (!controller.signal.aborted) setError(orderError(err))
    })
    return () => controller.abort()
  }, [orderId, attempt])

  return (
    <div id={id} className="order-list-card__details" hidden={hidden}>
      {order ? (
        <>
          {order.deliveredAt && (
            <div className="order-row">
              <span>Thời điểm giao hàng (kích hoạt BH)</span>
              <span>{new Date(order.deliveredAt).toLocaleString('vi-VN')}</span>
            </div>
          )}
          <OrderBreakdown
            order={order}
            allowWarranty={order.status === 'DELIVERED' || order.status === 'COMPLETED'}
          />
          <OrderHistory order={order} />
        </>
      ) : error ? (
        <div className="order-error" role="alert">
          <p>{error}</p>
          <button type="button" onClick={() => { setError(''); setAttempt(value => value + 1) }}>Tải lại chi tiết</button>
        </div>
      ) : (
        <p role="status">Đang tải chi tiết đơn hàng…</p>
      )}
    </div>
  )
}

function CustomerOrderCard({ order, now, busy, paying, onCancel, onPay }) {
  const [showDetails, setShowDetails] = useState(null)
  const detailsId = useId()
  const cancellable = canCancelOrder(order, now)
  const resumablePayment = canResumeVnpayPayment(order, now)
  const paymentExpired = isOrderPaymentWindowExpired(order, now)
  const remainingPaymentSeconds = resumablePayment ? checkoutDraftRemaining(order.expiresAt, now) : 0

  return (
    <article className="customer-order" aria-label={`Đơn ${shortOrderCode(order.code)}`}>
      <header className="customer-order__header">
        <div className="customer-order__identity">
          <span className="customer-orders__icon"><Package size={21} aria-hidden="true" /></span>
          <div>
            <OrderReference code={order.code} />
            <time dateTime={order.createdAt}>{orderDate.format(new Date(order.createdAt))}</time>
          </div>
        </div>
        <span className={`order-status order-status--${order.status.toLowerCase()}`}>
          {orderLabels[order.status] || order.status}
        </span>
      </header>

      <div className="customer-order__info">
        {order.address && (
          <div>
            <MapPin size={18} aria-hidden="true" />
            <div>
              <strong>{order.recipient}</strong>{order.phone && <span> · {order.phone}</span>}
              <p>{order.address}</p>
              <p className="customer-order__shipping">{shippingMethodLabels[order.shippingMethod] || 'Vận chuyển nhanh'}</p>
            </div>
          </div>
        )}
        <div>
          <CreditCard size={18} aria-hidden="true" />
          <div>
            <strong>{paymentMethodLabels[order.paymentMethod] || order.paymentMethod}</strong>
            <p>{orderLabels[order.paymentStatus] || order.paymentStatus}</p>
            {resumablePayment && (
              <p className="customer-order__payment-deadline">
                Còn <strong role="timer">{formatDraftRemaining(remainingPaymentSeconds)}</strong> để hoàn tất thanh toán
              </p>
            )}
            {paymentExpired && (
              <p className="customer-order__payment-expired">
                Đã hết hạn chờ thanh toán. Vui lòng đặt lại đơn mới.
              </p>
            )}
          </div>
        </div>
      </div>

      <footer className="customer-order__footer">
        <div className="customer-order__total">
          <span>Tổng thanh toán</span><strong>{formatVND(Number(order.total))}</strong>
        </div>
        <div className="customer-orders__actions">
          {cancellable && (
            <button className="customer-orders__button customer-orders__button--cancel" type="button" disabled={busy} onClick={() => onCancel(order)}>
              Hủy đơn
            </button>
          )}
          {resumablePayment && (
            <button
              className="customer-orders__button customer-orders__button--pay"
              type="button"
              disabled={busy}
              onClick={() => onPay(order)}
            >
              <CreditCard size={16} aria-hidden="true" />
              {paying ? 'Đang chuyển sang VNPay…' : 'Tiếp tục thanh toán'}
            </button>
          )}
          <button
            className="customer-orders__button customer-orders__button--primary"
            type="button"
            aria-expanded={Boolean(showDetails)}
            aria-controls={showDetails !== null ? detailsId : undefined}
            onClick={() => setShowDetails(value => !value)}
          >
            {showDetails ? 'Thu gọn' : 'Chi tiết đơn'} <ChevronDown size={16} aria-hidden="true" />
          </button>
        </div>
      </footer>
      {showDetails !== null && (
        <CustomerOrderDetails key={order.version} id={detailsId} orderId={order.id} hidden={!showDetails} />
      )}
    </article>
  )
}

function CheckoutDraftCard({ draft, now }) {
  const remaining = checkoutDraftRemaining(draft.expiresAt, now)
  const expired = draft.expired || remaining === 0
  return (
    <article className="customer-order">
      <header className="customer-order__header">
        <div className="customer-order__identity">
          <span className="customer-orders__icon"><Package size={21} aria-hidden="true" /></span>
          <div>
            <strong className="customer-order__draft-name">{draft.recipient}</strong>
            <time dateTime={draft.expiresAt}>Hạn xác nhận {orderDate.format(new Date(draft.expiresAt))}</time>
          </div>
        </div>
        <span className={`order-status order-status--${expired ? 'expired' : 'pending_confirmation'}`}>
          {expired ? 'Đã hủy do quá hạn' : 'Chờ bạn xác nhận'}
        </span>
      </header>
      <footer className="customer-order__footer">
        <div className="customer-order__total">
          <span>Tổng thanh toán</span><strong>{formatVND(Number(draft.total))}</strong>
        </div>
        {!expired && (
          <div className="customer-orders__actions">
            <span className="customer-order__draft-timer">Còn <strong role="timer">{formatDraftRemaining(remaining)}</strong></span>
            <Link className="customer-orders__button customer-orders__button--primary" to={`/checkout?draft=${draft.id}`}>
              Tiếp tục xác nhận
            </Link>
          </div>
        )}
      </footer>
    </article>
  )
}

function AdminOrderCard({ order, busy, run }) {
  const [reason, setReason] = useState('')
  const next = NEXT_ADMIN_STATUS[order.status]
  const cancellable = ['PENDING_PAYMENT', 'PENDING_CONFIRMATION', 'CONFIRMED', 'PROCESSING'].includes(order.status)
    && order.paymentStatus !== 'PAID'

  return (
    <article className="order-card order-list-card" aria-label={`Đơn hàng của ${order.recipient}`}>
      <div className="order-list-card__header">
        <div className="order-list-card__identity">
          <span className="order-list-card__icon"><Package size={22} /></span>
          <div>
            <span className="order-list-card__label">ĐƠN HÀNG</span>
            <OrderReference code={order.code} />
          </div>
        </div>
        <span className={`order-status order-status--${order.status.toLowerCase()}`}>
          {orderLabels[order.status] || order.status}
        </span>
      </div>
      <div className="order-list-card__meta">
        <span><CalendarDays size={14} />{new Date(order.createdAt).toLocaleString('vi-VN')}</span>
        <span>
          {paymentMethodLabels[order.paymentMethod] || order.paymentMethod} · {orderLabels[order.paymentStatus] || order.paymentStatus}
        </span>
      </div>
      <div className="order-list-card__address">
        <MapPin size={17} />
        <div>
          <strong>{order.recipient}</strong>
          <span> · {order.phone} · {shippingMethodLabels[order.shippingMethod] || 'Vận chuyển nhanh'}</span>
          <p>{order.address}</p>
        </div>
      </div>
      <OrderBreakdown order={order} />
      <div className="order-row">
        <strong>Tổng thanh toán</strong>
        <strong>{formatVND(Number(order.total))}</strong>
      </div>
      <label>
        Lý do thao tác
        <input maxLength={500} value={reason} onChange={event => setReason(event.target.value)} />
      </label>
      <div className="order-actions">
        {cancellable && (
          <button
            type="button"
            className="admin-list__button admin-list__button--negative"
            disabled={busy || !reason.trim()}
            onClick={() => run(() => orderApi.transition(order, 'CANCELLED', reason))}
          >
            Hủy đơn
          </button>
        )}
        {next && (
          <button
            type="button"
            className="admin-list__button admin-list__button--primary"
            disabled={busy || !reason.trim()}
            onClick={() => run(() => orderApi.transition(order, next, reason))}
          >
            {orderLabels[next] || next}
          </button>
        )}
      </div>
      <OrderHistory order={order} />
    </article>
  )
}

function CancelOrderDialog({ order, onClose, onConfirm }) {
  const dialog = useRef(null)

  useEffect(() => {
    if (!dialog.current.open) dialog.current.showModal()
  }, [])

  return (
    <dialog
      ref={dialog}
      className="order-cancel-dialog"
      aria-labelledby="cancel-order-title"
      aria-describedby="cancel-order-description"
      onClose={event => {
        const confirmed = event.currentTarget.returnValue === 'confirm'
        onClose()
        if (confirmed) onConfirm(order)
      }}
    >
      <h2 id="cancel-order-title">Hủy đơn hàng?</h2>
      <p id="cancel-order-description">Bạn có chắc muốn hủy đơn {shortOrderCode(order.code)}?</p>
      <form method="dialog" className="order-actions">
        <button value="keep">Giữ đơn</button>
        <button value="confirm" className="order-cancel-dialog__confirm">Xác nhận hủy</button>
      </form>
    </dialog>
  )
}

function AdminOrderDetails({ order, busy, error, run, onClose }) {
  const dialog = useRef(null)

  useEffect(() => {
    if (!dialog.current.open) dialog.current.showModal()
  }, [])

  return (
    <dialog ref={dialog} className="admin-list__dialog admin-orders__dialog" aria-labelledby="admin-order-details-title" onClose={onClose}>
      <header className="admin-list__dialog-heading">
        <h2 id="admin-order-details-title">Chi tiết đơn hàng</h2>
        <button
          type="button" className="admin-list__button admin-list__button--small" aria-label="Đóng chi tiết đơn hàng"
          onClick={() => dialog.current.close()}
        >
          <X size={17} />
        </button>
      </header>
      {error && <p className="admin-list__notice admin-list__notice--error" role="alert">{error}</p>}
      <AdminOrderCard key={`${order.id}:${order.version}`} order={order} busy={busy} run={run} />
    </dialog>
  )
}

function AdminOrdersList({ orders, loading, busy, error, load, run, page, setPage }) {
  const [selectedId, setSelectedId] = useState(null)
  const selectedOrder = orders.find(order => order.id === selectedId)

  return (
    <div className="admin-list">
      <CartDemoPanel />
      <header className="admin-list__heading">
        <div>
          <h1>Quản lý đơn hàng</h1>
          {!loading && !error && <p>Hiển thị {orders.length} đơn hàng trên trang này.</p>}
        </div>
        <button type="button" className="admin-list__button" disabled={busy || loading} onClick={load}>
          <RefreshCw size={15} /> Tải lại
        </button>
      </header>
      {error && !selectedOrder && <p className="admin-list__notice admin-list__notice--error" role="alert">{error}</p>}
      <div className="admin-list__table-wrap">
        <table className="admin-list__table" aria-label="Danh sách đơn hàng" aria-busy={loading}>
          <thead><tr>
            <th scope="col">Mã đơn</th><th scope="col">Người nhận</th><th scope="col">Thanh toán</th>
            <th scope="col">Trạng thái</th><th scope="col">Tổng tiền</th><th scope="col">Ngày tạo</th>
            <th scope="col" className="admin-list__end">Thao tác</th>
          </tr></thead>
          <tbody>
            {loading || orders.length === 0 ? (
              <tr><td colSpan={7} className="admin-list__empty">
                <span role="status">{loading ? 'Đang tải đơn hàng…' : error ? 'Không tải được danh sách đơn hàng.' : 'Chưa có đơn hàng ở trang này.'}</span>
              </td></tr>
            ) : orders.map(order => {
              const tone = ORDER_STATUS_TONE[order.status]
              return (
                <tr key={order.id}>
                  <td className="admin-list__name admin-list__nowrap">{shortOrderCode(order.code)}</td>
                  <td>
                    <span className="admin-list__name">{order.recipient}</span>
                    {order.phone && <span className="admin-list__subline">{order.phone}</span>}
                  </td>
                  <td>
                    {paymentMethodLabels[order.paymentMethod] || order.paymentMethod}
                    <span className="admin-list__subline">{orderLabels[order.paymentStatus] || order.paymentStatus}</span>
                  </td>
                  <td><span className={`admin-list__pill${tone ? ` admin-list__pill--${tone}` : ''}`}>{orderLabels[order.status] || order.status}</span></td>
                  <td className="admin-list__nowrap">{formatVND(Number(order.total))}</td>
                  <td className="admin-list__nowrap">{new Date(order.createdAt).toLocaleString('vi-VN', { dateStyle: 'short', timeStyle: 'short' })}</td>
                  <td className="admin-list__end">
                    <button
                      type="button" className="admin-list__button admin-list__button--small"
                      aria-label={`Chi tiết đơn ${shortOrderCode(order.code)}`} onClick={() => setSelectedId(order.id)}
                    >
                      Chi tiết
                    </button>
                  </td>
                </tr>
              )
            })}
          </tbody>
        </table>
      </div>
      <div className="admin-list__pagination">
        <span>Trang {page + 1}</span>
        <div className="admin-list__actions">
          <button type="button" className="admin-list__button admin-list__button--small" disabled={!page || loading || busy} onClick={() => setPage(page - 1)}>Trang trước</button>
          <button type="button" className="admin-list__button admin-list__button--small" disabled={orders.length < 20 || loading || busy} onClick={() => setPage(page + 1)}>Trang sau</button>
        </div>
      </div>
      {selectedOrder && <AdminOrderDetails order={selectedOrder} busy={busy || loading} error={error} run={run} onClose={() => setSelectedId(null)} />}
    </div>
  )
}

export default function OrdersPage({ management = false }) {
  const { user, loading: authLoading } = useAuth()
  const { demo } = useCart()
  const { search } = useLocation()
  const viewerId = user?.id || demo?.userId
  const showDrafts = !management && new URLSearchParams(search).get('view') === 'drafts'
  const workspace = (
    <OrdersWorkspace key={`${management}:${showDrafts}:${viewerId || ''}`} management={management} viewerId={viewerId} showDrafts={showDrafts}
      authLoading={authLoading} canCheckAdmin={hasAdminRole(user) || (!user && Boolean(demo?.userId))} />
  )
  if (!management && user) {
    return <AccountLayout activeSection="orders">{workspace}</AccountLayout>
  }
  return workspace
}

function OrdersWorkspace({ management, viewerId, authLoading, canCheckAdmin, showDrafts }) {
  const adminAccess = useAdminAccess(!management && canCheckAdmin)
  const location = useLocation()
  const recentOrder = location.state?.recentOrder
  const [orders, setOrders] = useState(() => !management && !showDrafts && viewerId && recentOrder?.customerId === viewerId ? [recentOrder] : [])
  const [hasNext, setHasNext] = useState(false)
  const [page, setPage] = useState(0)
  const [error, setError] = useState('')
  const [notice, setNotice] = useState('')
  const [busy, setBusy] = useState(false)
  const [payingOrderId, setPayingOrderId] = useState(null)
  const [loading, setLoading] = useState(true)
  const [pendingCancellation, setPendingCancellation] = useState(null)
  const [draftNow, setDraftNow] = useState(Date.now)
  const activeLoad = useRef(null)
  const canLoad = management ? !authLoading : Boolean(viewerId)

  const load = useCallback(async targetPage => {
    if (!canLoad) return
    activeLoad.current?.abort()
    const controller = new AbortController()
    activeLoad.current = controller
    setLoading(true)
    setError('')
    try {
      const { data } = await (management
        ? orderApi.list(true, targetPage, controller.signal)
        : showDrafts ? orderApi.drafts(targetPage, controller.signal) : orderApi.summaries(targetPage, controller.signal))
      if (!controller.signal.aborted) {
        setOrders(management ? data : data.items)
        setHasNext(!management && data.hasNext)
        setPage(targetPage)
        setDraftNow(Date.now())
      }
    } catch (err) {
      if (!controller.signal.aborted) {
        if (management || [401, 403].includes(err?.response?.status)) {
          setOrders([])
          setHasNext(false)
        }
        setError(management ? orderError(err) : err?.response?.data?.detail || 'Không tải được đơn hàng. Vui lòng thử lại.')
      }
    } finally {
      if (!controller.signal.aborted) setLoading(false)
    }
  }, [management, showDrafts, canLoad])

  useEffect(() => {
    void load(0)
    return () => activeLoad.current?.abort()
  }, [load])

  useEffect(() => {
    if (management || showDrafts) return undefined
    const handlePageShow = event => {
      if (event.persisted) {
        setPayingOrderId(null)
        setBusy(false)
        void load(page)
      }
    }
    window.addEventListener('pageshow', handlePageShow)
    return () => window.removeEventListener('pageshow', handlePageShow)
  }, [management, showDrafts, load, page])

  useEffect(() => {
    if (management) return undefined
    const deadlines = showDrafts
      ? orders.filter(draft => !draft.expired).map(draft => Date.parse(draft.expiresAt))
      : orders
        .filter(order => ['PENDING_PAYMENT', 'PENDING_CONFIRMATION'].includes(order.status) && order.paymentStatus !== 'PAID')
        .map(order => Date.parse(order.expiresAt))
    const latest = Math.max(...deadlines)
    if (!Number.isFinite(latest) || latest <= Date.now()) return undefined
    const timer = setInterval(() => {
      const now = Date.now()
      setDraftNow(now)
      if (now >= latest) clearInterval(timer)
    }, 1000)
    return () => clearInterval(timer)
  }, [management, showDrafts, orders])

  const continuePayment = async order => {
    if (busy || payingOrderId) return
    setBusy(true)
    setPayingOrderId(order.id)
    setError('')
    setNotice('')
    try {
      const paymentUrl = await requestVnpayPaymentUrl({
        orderId: order.id,
        amount: order.total,
        createVnpayUrl: orderApi.createVnpayUrl,
      })
      window.location.assign(paymentUrl)
    } catch (err) {
      const message = err?.response?.data?.detail || err?.response?.data?.message || err?.message
        || 'Chưa thể chuyển sang cổng thanh toán VNPay. Vui lòng thử lại.'
      setPayingOrderId(null)
      setBusy(false)
      await load(page)
      setError(message)
    }
  }

  const run = async action => {
    if (busy) return
    setBusy(true)
    setError('')
    setNotice('')
    try {
      const { data: updated } = await action()
      if (management) {
        await load(page)
      } else {
        setOrders(current => current.map(order => order.id === updated.id
          ? { ...order, status: updated.status, paymentStatus: updated.paymentStatus, version: updated.version }
          : order))
        setNotice(`Đã hủy đơn hàng ${shortOrderCode(updated.code)}.`)
      }
    } catch (err) {
      const message = orderError(err)
      await load(page)
      setError(message)
    } finally {
      setBusy(false)
    }
  }

  if (management) {
    return <AdminOrdersList
      orders={orders} loading={loading} busy={busy} error={error}
      load={() => load(page)} run={run} page={page} setPage={load}
    />
  }

  return (
    <div className="orders-page customer-orders">
      <CartDemoPanel />
      <header className="customer-orders__header">
        <h1>Đơn hàng của tôi</h1>
        <nav className="customer-orders__actions" aria-label="Thao tác đơn hàng">
          <Link className="customer-orders__button" to="/cart"><ShoppingCart size={17} aria-hidden="true" /> Giỏ hàng</Link>
          <Link className="customer-orders__button" to="/warranties"><ShieldCheck size={17} aria-hidden="true" /> Bảo hành sản phẩm</Link>
          {adminAccess.account && <Link className="customer-orders__button" to="/admin/orders">Quản trị đơn</Link>}
          <button className="customer-orders__button" type="button" disabled={!canLoad || busy || loading} onClick={() => load(page)}>
            <RefreshCw size={16} className={canLoad && loading ? 'customer-orders__spinning' : undefined} aria-hidden="true" /> Tải lại
          </button>
        </nav>
      </header>
      <nav className="customer-orders__views" aria-label="Loại đơn hàng">
        <Link to="/orders" aria-current={!showDrafts ? 'page' : undefined}>Đơn đã đặt</Link>
        <Link to="/orders?view=drafts" aria-current={showDrafts ? 'page' : undefined}>Đơn đã lưu</Link>
      </nav>
      {!showDrafts && location.state?.created && (
        <div className="order-created-notice">
          <p role="status">Đơn hàng đã được tạo thành công.</p>
          <OrderReference code={location.state.created} />
        </div>
      )}
      {error && <p className="order-error" role="alert">{error}</p>}
      {notice && <p className="order-created-notice" role="status">{notice}</p>}
      <div className="customer-orders__list" aria-busy={authLoading || (canLoad && loading)}>
        {!authLoading && !viewerId ? (
          <div className="customer-orders__empty">
            <Package size={28} aria-hidden="true" />
            <p>Đăng nhập để xem đơn hàng của bạn.</p>
            <Link className="customer-orders__button customer-orders__button--primary" to="/login" state={{ from: '/orders' + location.search }}>Đăng nhập</Link>
          </div>
        ) : authLoading || (loading && orders.length === 0) ? (
          <div className="customer-orders__skeleton" role="status">
            <span>{showDrafts ? 'Đang tải đơn đã lưu…' : 'Đang tải đơn hàng…'}</span>
            <div aria-hidden="true"><i /><i /><i /></div>
          </div>
        ) : orders.length > 0 ? (
          showDrafts
            ? orders.map(draft => <CheckoutDraftCard key={draft.id} draft={draft} now={draftNow} />)
            : orders.map(order => (
              <CustomerOrderCard
                key={order.id}
                order={order}
                now={draftNow}
                busy={busy || loading}
                paying={payingOrderId === order.id}
                onCancel={setPendingCancellation}
                onPay={continuePayment}
              />
            ))
        ) : !error && (
          <div className="customer-orders__empty">
            <Package size={28} aria-hidden="true" />
            <p>{showDrafts ? 'Trang này chưa có đơn đã lưu.' : page ? 'Trang này chưa có đơn hàng.' : 'Bạn chưa có đơn hàng.'}</p>
            {!page && !showDrafts && <Link className="customer-orders__button customer-orders__button--primary" to="/catalog">Xem sản phẩm</Link>}
          </div>
        )}
      </div>
      {!authLoading && (page > 0 || hasNext) && (
        <nav className="customer-orders__pagination" aria-label="Phân trang đơn hàng">
          <button className="customer-orders__button" type="button" disabled={!page || loading || busy} onClick={() => load(page - 1)}>
            <ChevronLeft size={16} aria-hidden="true" /> Trang trước
          </button>
          <span>Trang {page + 1}</span>
          <button className="customer-orders__button" type="button" disabled={!hasNext || loading || busy} onClick={() => load(page + 1)}>
            Trang sau <ChevronRight size={16} aria-hidden="true" />
          </button>
        </nav>
      )}
      {pendingCancellation && (
        <CancelOrderDialog
          order={pendingCancellation}
          onClose={() => setPendingCancellation(null)}
          onConfirm={order => run(() => orderApi.cancel(order))}
        />
      )}
    </div>
  )
}
