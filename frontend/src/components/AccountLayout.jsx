import React, { useEffect, useRef, useState } from 'react'
import { Link, useNavigate } from 'react-router-dom'
import {
  ArrowUpRight,
  KeyRound,
  LayoutGrid,
  LogOut,
  MapPin,
  Package,
  ShieldCheck,
  User,
} from 'lucide-react'
import { useAuth } from '../contexts/authContextStore'
import { ADMIN_HOME, hasAdminRole } from '../utils/authorization'
import '../styles/account.css'

const ACCOUNT_NAV_ITEMS = [
  { key: 'overview', label: 'Tổng quan', to: '/account/profile', icon: LayoutGrid },
  { key: 'orders', label: 'Đơn hàng của tôi', to: '/orders', icon: Package },
  { key: 'warranties', label: 'Bảo hành', to: '/warranties', icon: ShieldCheck },
  { key: 'info', label: 'Thông tin cá nhân', to: '/account/profile?tab=info', icon: User },
  { key: 'addresses', label: 'Sổ địa chỉ', to: '/account/profile?tab=addresses', icon: MapPin },
  { key: 'security', label: 'Đổi mật khẩu', to: '/account/change-password', icon: KeyRound },
]

function getAvatarInitial(user) {
  const source = (user?.fullName || user?.username || user?.email || 'P').trim()
  return source ? source.charAt(0).toUpperCase() : 'P'
}

function ConfirmLogoutDialog({ userName, busy, onCancel, onConfirm }) {
  const dialogRef = useRef(null)

  useEffect(() => {
    const dialog = dialogRef.current
    if (dialog && !dialog.open) {
      dialog.showModal()
    }
  }, [])

  const handleClose = (event) => {
    if (busy) {
      event.preventDefault()
      return
    }
    onCancel()
  }

  return (
    <dialog
      ref={dialogRef}
      className="account-logout-dialog"
      aria-labelledby="logout-confirm-title"
      aria-describedby="logout-confirm-desc"
      onCancel={handleClose}
      onClick={(event) => {
        if (event.target === dialogRef.current && !busy) {
          onCancel()
        }
      }}
    >
      <div className="account-logout-dialog__header">
        <span className="account-logout-dialog__icon" aria-hidden="true">
          <LogOut size={20} />
        </span>
        <div>
          <h2 id="logout-confirm-title" className="account-logout-dialog__title">
            Xác nhận đăng xuất
          </h2>
          <p id="logout-confirm-desc" className="account-logout-dialog__desc">
            Bạn có chắc chắn muốn đăng xuất khỏi tài khoản{' '}
            <strong>{userName}</strong> không?
          </p>
        </div>
      </div>

      <div className="account-logout-dialog__actions">
        <button
          type="button"
          className="account-logout-dialog__btn account-logout-dialog__btn--cancel"
          onClick={onCancel}
          disabled={busy}
        >
          Ở lại
        </button>
        <button
          type="button"
          className="account-logout-dialog__btn account-logout-dialog__btn--confirm"
          onClick={onConfirm}
          disabled={busy}
        >
          {busy ? 'Đang đăng xuất...' : 'Đăng xuất'}
        </button>
      </div>
    </dialog>
  )
}

export default function AccountLayout({ activeSection = 'overview', children }) {
  const { user, logout } = useAuth()
  const navigate = useNavigate()
  const [logoutConfirmOpen, setLogoutConfirmOpen] = useState(false)
  const [loggingOut, setLoggingOut] = useState(false)

  const displayName = user?.fullName || user?.username || 'Thành viên PixelCore'
  const avatarInitial = getAvatarInitial(user)
  const isVerified = Boolean(user?.emailVerified)
  const isAdmin = hasAdminRole(user)

  const handleConfirmLogout = async () => {
    if (loggingOut) return
    setLoggingOut(true)
    try {
      await logout()
    } finally {
      setLoggingOut(false)
      setLogoutConfirmOpen(false)
      navigate('/', { replace: true })
    }
  }

  return (
    <div className="account-shell">
      <div className="account-layout">
        <aside className="account-sidebar" aria-label="Menu tài khoản">
          <div className="account-sidebar__profile">
            <div className="account-sidebar__identity">
              <div className="account-sidebar__avatar" aria-hidden="true">
                {avatarInitial}
              </div>
              <div className="account-sidebar__meta">
                <p className="account-sidebar__name" title={displayName}>
                  {displayName}
                </p>
                {user?.email && (
                  <p className="account-sidebar__email" title={user.email}>
                    {user.email}
                  </p>
                )}
              </div>
            </div>

            <div className="account-sidebar__badges">
              <span
                className={`account-sidebar__badge ${
                  isVerified
                    ? 'account-sidebar__badge--verified'
                    : 'account-sidebar__badge--pending'
                }`}
              >
                {isVerified ? 'Email đã xác minh' : 'Chưa xác minh email'}
              </span>
              {isAdmin && (
                <Link to={ADMIN_HOME} className="account-sidebar__admin-link">
                  Trang quản trị
                  <ArrowUpRight size={13} aria-hidden="true" />
                </Link>
              )}
            </div>
          </div>

          <nav className="account-sidebar__nav" aria-label="Các mục tài khoản">
            {ACCOUNT_NAV_ITEMS.map((item) => {
              const Icon = item.icon
              const active = activeSection === item.key
              return (
                <Link
                  key={item.key}
                  to={item.to}
                  className={`account-sidebar__item${active ? ' is-active' : ''}`}
                  aria-current={active ? 'page' : undefined}
                >
                  <Icon size={18} aria-hidden="true" />
                  <span>{item.label}</span>
                </Link>
              )
            })}
          </nav>

          <div className="account-sidebar__footer">
            <button
              type="button"
              className="account-sidebar__logout"
              onClick={() => setLogoutConfirmOpen(true)}
              disabled={loggingOut}
            >
              <LogOut size={18} aria-hidden="true" />
              <span>Đăng xuất</span>
            </button>
          </div>
        </aside>

        <section className="account-main">{children}</section>
      </div>

      {logoutConfirmOpen && (
        <ConfirmLogoutDialog
          userName={displayName}
          busy={loggingOut}
          onCancel={() => {
            if (!loggingOut) setLogoutConfirmOpen(false)
          }}
          onConfirm={handleConfirmLogout}
        />
      )}
    </div>
  )
}
