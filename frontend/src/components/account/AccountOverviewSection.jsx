import React, { useEffect, useState } from 'react'
import { Link } from 'react-router-dom'
import { ArrowRight, MapPin, Package, ShieldCheck, User } from 'lucide-react'
import { orderApi, orderLabels } from '../../services/orders'
import { warrantyApi } from '../../services/warranties'
import { formatFullAddress } from '../../utils/addresses'
import { shortOrderCode } from '../../utils/checkout'

const TERMINAL_WARRANTY_STATUSES = new Set(['COMPLETED', 'REJECTED', 'CANCELLED'])

export default function AccountOverviewSection({
  profile,
  addresses,
  loadingProfile,
  loadingAddresses,
}) {
  const [summary, setSummary] = useState({
    loading: true,
    orderCount: 0,
    hasMoreOrders: false,
    latestOrder: null,
    activeWarrantyCount: 0,
    openTicketCount: 0,
  })

  useEffect(() => {
    const controller = new AbortController()
    Promise.allSettled([
      orderApi.summaries(0, controller.signal),
      warrantyApi.eligibleItems(controller.signal),
      warrantyApi.listMyRequests(controller.signal),
    ]).then(([ordersRes, eligibleRes, ticketsRes]) => {
      if (controller.signal.aborted) return
      const orderItems = ordersRes.status === 'fulfilled' ? (ordersRes.value?.data?.items || []) : []
      const hasMoreOrders = ordersRes.status === 'fulfilled' ? Boolean(ordersRes.value?.data?.hasNext) : false
      const eligibleItems = eligibleRes.status === 'fulfilled' ? (eligibleRes.value?.data || []) : []
      const tickets = ticketsRes.status === 'fulfilled' ? (ticketsRes.value?.data || []) : []

      setSummary({
        loading: false,
        orderCount: orderItems.length,
        hasMoreOrders,
        latestOrder: orderItems[0] || null,
        activeWarrantyCount: eligibleItems.filter((item) => item.warrantyActive).length,
        openTicketCount: tickets.filter((ticket) => !TERMINAL_WARRANTY_STATUSES.has(ticket.status)).length,
      })
    })
    return () => controller.abort()
  }, [])

  const defaultAddress = addresses.find((item) => item.isDefault) || addresses[0] || null

  return (
    <div className="account-card">
      <div className="account-card__header">
        <div>
          <h1 className="account-card__title">Tổng quan tài khoản</h1>
          <p className="account-card__subtitle">
            Xem nhanh trạng thái tài khoản, đơn hàng, bảo hành và sổ địa chỉ nhận hàng của bạn.
          </p>
        </div>
      </div>

      {!loadingProfile && !profile.emailVerified && (
        <div className="account-alert account-alert--warning" role="status">
          <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', flexWrap: 'wrap', gap: '0.75rem' }}>
            <span>
              Email <strong>{profile.email}</strong> chưa được xác minh. Hãy xác minh để tăng cường bảo mật tài khoản.
            </span>
            <Link to="/account/profile?tab=info" className="account-btn account-btn--soft">
              Xác minh email ngay
            </Link>
          </div>
        </div>
      )}

      <div className="account-overview-grid">
        <article className="account-overview-tile">
          <div>
            <div className="account-overview-tile__head">
              <span className="account-overview-tile__title">Đơn hàng của tôi</span>
              <span className="account-overview-tile__icon" aria-hidden="true">
                <Package size={17} />
              </span>
            </div>
            <div className="account-overview-tile__body" style={{ marginTop: '0.6rem' }}>
              <div className="account-overview-tile__stat">
                {summary.loading ? '...' : `${summary.orderCount}${summary.hasMoreOrders ? '+' : ''}`}
              </div>
              <p style={{ margin: '0.35rem 0 0' }}>
                {summary.loading
                  ? 'Đang tải thông tin đơn hàng...'
                  : summary.latestOrder
                    ? `Đơn gần nhất: ${shortOrderCode(summary.latestOrder.code)} (${orderLabels[summary.latestOrder.status] || summary.latestOrder.status})`
                    : 'Bạn chưa có đơn hàng nào được ghi nhận.'}
              </p>
            </div>
          </div>
          <Link to="/orders" className="account-overview-tile__link">
            Xem đơn hàng của tôi <ArrowRight size={15} aria-hidden="true" />
          </Link>
        </article>

        <article className="account-overview-tile">
          <div>
            <div className="account-overview-tile__head">
              <span className="account-overview-tile__title">Bảo hành sản phẩm</span>
              <span className="account-overview-tile__icon" aria-hidden="true">
                <ShieldCheck size={17} />
              </span>
            </div>
            <div className="account-overview-tile__body" style={{ marginTop: '0.6rem' }}>
              <div className="account-overview-tile__stat">
                {summary.loading ? '...' : summary.activeWarrantyCount}
              </div>
              <p style={{ margin: '0.35rem 0 0' }}>
                {summary.loading
                  ? 'Đang kiểm tra sản phẩm còn bảo hành...'
                  : `Sản phẩm còn hạn bảo hành · ${summary.openTicketCount} phiếu đang xử lý`}
              </p>
            </div>
          </div>
          <Link to="/warranties" className="account-overview-tile__link">
            Trung tâm bảo hành <ArrowRight size={15} aria-hidden="true" />
          </Link>
        </article>

        <article className="account-overview-tile">
          <div>
            <div className="account-overview-tile__head">
              <span className="account-overview-tile__title">Thông tin cá nhân</span>
              <span className="account-overview-tile__icon" aria-hidden="true">
                <User size={17} />
              </span>
            </div>
            <div className="account-overview-tile__body" style={{ marginTop: '0.6rem' }}>
              {loadingProfile ? (
                <p style={{ margin: 0 }}>Đang tải hồ sơ...</p>
              ) : (
                <>
                  <div style={{ fontWeight: 700, color: '#0f172a' }}>{profile.fullName || 'Chưa cập nhật họ tên'}</div>
                  <div style={{ marginTop: '0.2rem' }}>{profile.email}</div>
                  <div style={{ marginTop: '0.2rem' }}>SĐT: {profile.phone || 'Chưa cập nhật'}</div>
                </>
              )}
            </div>
          </div>
          <Link to="/account/profile?tab=info" className="account-overview-tile__link">
            Chỉnh sửa thông tin <ArrowRight size={15} aria-hidden="true" />
          </Link>
        </article>

        <article className="account-overview-tile">
          <div>
            <div className="account-overview-tile__head">
              <span className="account-overview-tile__title">Địa chỉ mặc định</span>
              <span className="account-overview-tile__icon" aria-hidden="true">
                <MapPin size={17} />
              </span>
            </div>
            <div className="account-overview-tile__body" style={{ marginTop: '0.6rem' }}>
              {loadingAddresses ? (
                <p style={{ margin: 0 }}>Đang tải sổ địa chỉ...</p>
              ) : defaultAddress ? (
                <>
                  <div style={{ fontWeight: 700, color: '#0f172a' }}>
                    {defaultAddress.recipientName} · {defaultAddress.phone}
                  </div>
                  <div style={{ marginTop: '0.2rem' }}>{formatFullAddress(defaultAddress)}</div>
                  <div style={{ marginTop: '0.25rem', fontSize: '0.78rem', color: '#64748b' }}>
                    Đang lưu {addresses.length} địa chỉ giao hàng
                  </div>
                </>
              ) : (
                <p style={{ margin: 0 }}>Bạn chưa lưu địa chỉ giao hàng nào trong sổ địa chỉ.</p>
              )}
            </div>
          </div>
          <Link to="/account/profile?tab=addresses" className="account-overview-tile__link">
            Quản lý sổ địa chỉ <ArrowRight size={15} aria-hidden="true" />
          </Link>
        </article>
      </div>
    </div>
  )
}
