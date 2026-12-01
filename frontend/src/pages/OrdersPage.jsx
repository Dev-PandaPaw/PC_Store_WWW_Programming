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
import { shortOrderCode } from '../utils/checkout'
import { hasAdminRole } from '../utils/authorization'
import { CalendarDays, MapPin, Package, RefreshCw, X } from 'lucide-react'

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

function OrderCard({ order, management, busy, run, onCancel }) {
  const [reason, setReason] = useState('')
  const [showDetails, setShowDetails] = useState(null)
  const detailsId = useId()
  const next = NEXT_ADMIN_STATUS[order.status]
  const cancellable = management
    ? ['PENDING_PAYMENT', 'PENDING_CONFIRMATION', 'CONFIRMED', 'PROCESSING'].includes(order.status) && order.paymentStatus !== 'PAID'
    : ['PENDING_PAYMENT', 'PENDING_CONFIRMATION'].includes(order.status) && order.paymentStatus !== 'PAID' &&
      Date.parse(order.expiresAt) > Date.now()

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
      {management && <OrderBreakdown order={order} />}
      <div className="order-row">
        <strong>Tổng thanh toán</strong>
        <strong>{formatVND(Number(order.total))}</strong>
      </div>
      {management && (
        <label>
          Lý do thao tác
          <input maxLength={500} value={reason} onChange={event => setReason(event.target.value)} />
        </label>
      )}
      <div className="order-actions">
        {!management && (
          <button
            type="button"
            aria-expanded={Boolean(showDetails)}
            aria-controls={showDetails !== null ? detailsId : undefined}
            onClick={() => setShowDetails(value => !value)}
          >
            {showDetails ? 'Thu gọn chi tiết' : 'Xem chi tiết và lịch sử'}
          </button>
        )}
        {cancellable && (
          <button
            type="button"
            className={management ? 'admin-list__button admin-list__button--negative' : undefined}
            disabled={busy || (management && !reason.trim())}
            onClick={() => management
              ? run(() => orderApi.transition(order, 'CANCELLED', reason))
              : onCancel(order)}
          >
            Hủy đơn
          </button>
        )}
        {management && next && (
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
      {management && <OrderHistory order={order} />}
      {!management && showDetails !== null && (
        <CustomerOrderDetails key={order.version} id={detailsId} orderId={order.id} hidden={!showDetails} />
      )}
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
      <OrderCard key={`${order.id}:${order.version}`} order={order} management busy={busy} run={run} />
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
  const adminAccess = useAdminAccess(!management && (hasAdminRole(user) || (!user && Boolean(demo?.userId))))
  const location = useLocation()
  const [orders, setOrders] = useState([])
  const [hasNext, setHasNext] = useState(false)
  const [page, setPage] = useState(0)
  const [error, setError] = useState('')
  const [notice, setNotice] = useState('')
  const [busy, setBusy] = useState(false)
  const [loading, setLoading] = useState(true)
  const [pendingCancellation, setPendingCancellation] = useState(null)
  const activeLoad = useRef(null)

  const load = useCallback(async () => {
    if (authLoading) return
    activeLoad.current?.abort()
    const controller = new AbortController()
    activeLoad.current = controller
    setLoading(true)
    try {
      const { data } = await (management
        ? orderApi.list(true, page, controller.signal)
        : orderApi.summaries(page, controller.signal))
      if (!controller.signal.aborted) {
        setOrders(management ? data : data.items)
        setHasNext(!management && data.hasNext)
        setError('')
      }
    } catch (err) {
      if (!controller.signal.aborted) {
        setOrders([])
        setHasNext(false)
        setError(orderError(err))
      }
    } finally {
      if (!controller.signal.aborted) setLoading(false)
    }
  }, [management, page, authLoading, user?.id, demo?.userId])

  useEffect(() => {
    setOrders([])
    setPendingCancellation(null)
    setNotice('')
    load()
    return () => activeLoad.current?.abort()
  }, [load])

  const run = async action => {
    if (busy) return
    setBusy(true)
    setError('')
    setNotice('')
    try {
      const { data: updated } = await action()
      if (management) {
        await load()
      } else {
        setOrders(current => current.map(order => order.id === updated.id
          ? { ...order, status: updated.status, paymentStatus: updated.paymentStatus, version: updated.version }
          : order))
        setNotice(`Đã hủy đơn hàng ${shortOrderCode(updated.code)}.`)
      }
    } catch (err) {
      const message = orderError(err)
      await load()
      setError(message)
    } finally {
      setBusy(false)
    }
  }

  if (management) {
    return <AdminOrdersList
      orders={orders} loading={loading} busy={busy} error={error}
      load={load} run={run} page={page} setPage={setPage}
    />
  }

  return (
    <div className="orders-page">
      <CartDemoPanel />
      <nav className="order-actions">
        <Link to="/cart">Giỏ hàng</Link>
        <Link to="/warranties">Bảo hành sản phẩm</Link>
        {adminAccess.account && <Link to="/admin/orders">Quản trị đơn</Link>}
        <button disabled={busy || loading} onClick={load}>Tải lại</button>
      </nav>
      <h1>Đơn hàng của tôi</h1>
      {location.state?.created && (
        <div className="order-created-notice">
          <p role="status">Đơn hàng đã được tạo thành công.</p>
          <OrderReference code={location.state.created} />
        </div>
      )}
      {error && <p className="order-error" role="alert">{error}</p>}
      {notice && <p className="order-created-notice" role="status">{notice}</p>}
      {loading ? (
        <p role="status">Đang tải đơn hàng…</p>
      ) : orders.length === 0 && !error ? (
        <p>Chưa có đơn hàng ở trang này.</p>
      ) : (
        orders.map(order => (
          <OrderCard key={order.id} order={order} busy={busy} onCancel={setPendingCancellation} />
        ))
      )}
      <div className="order-actions">
        <button disabled={!page || loading || busy} onClick={() => setPage(page - 1)}>Trang trước</button>
        <span>Trang {page + 1}</span>
        <button disabled={!hasNext || loading || busy} onClick={() => setPage(page + 1)}>Trang sau</button>
      </div>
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
