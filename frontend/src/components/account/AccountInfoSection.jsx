import React, { useEffect, useRef, useState } from 'react'
import { Link } from 'react-router-dom'
import { Pencil } from 'lucide-react'

export default function AccountInfoSection({
  profile,
  setProfile,
  loadingProfile,
  justRegistered,
  profileMsg,
  setProfileMsg,
  savingProfile,
  onSaveProfile,
  otpBoxOpen,
  emailOtp,
  setEmailOtp,
  otpCooldown,
  otpBusy,
  otpMsg,
  onSendEmailOtp,
  onVerifyEmailOtp,
}) {
  const [isEditing, setIsEditing] = useState(false)
  const snapshotRef = useRef(null)
  const fullNameInputRef = useRef(null)

  useEffect(() => {
    if (isEditing) {
      fullNameInputRef.current?.focus()
    }
  }, [isEditing])

  const startEditing = () => {
    setProfileMsg(null)
    snapshotRef.current = {
      fullName: profile.fullName,
      phone: profile.phone,
      recipientName: profile.recipientName,
    }
    setIsEditing(true)
  }

  const cancelEditing = () => {
    if (snapshotRef.current) {
      setProfile((prev) => ({
        ...prev,
        ...snapshotRef.current,
      }))
    }
    setProfileMsg(null)
    setIsEditing(false)
  }

  const handleSubmit = async (event) => {
    const savedOk = await onSaveProfile(event)
    if (savedOk) {
      setIsEditing(false)
      snapshotRef.current = null
    }
  }

  return (
    <div className="account-card">
      <div className="account-card__header">
        <div>
          <h1 className="account-card__title">Thông tin cá nhân</h1>
          <p className="account-card__subtitle">
            Cập nhật họ tên, số điện thoại liên hệ và xác minh email tài khoản của bạn.
          </p>
        </div>

        <div style={{ display: 'flex', alignItems: 'center', gap: '0.6rem', flexWrap: 'wrap' }}>
          <span
            className={`account-sidebar__badge ${
              profile.emailVerified
                ? 'account-sidebar__badge--verified'
                : 'account-sidebar__badge--pending'
            }`}
          >
            {profile.emailVerified ? 'Email đã xác minh' : 'Email chưa xác minh'}
          </span>

          {!loadingProfile && (
            isEditing ? (
              <button
                type="button"
                className="account-btn account-btn--outline"
                onClick={cancelEditing}
                disabled={savingProfile}
              >
                Hủy chỉnh sửa
              </button>
            ) : (
              <button
                type="button"
                className="account-btn--edit"
                onClick={startEditing}
              >
                <Pencil size={14} aria-hidden="true" />
                Chỉnh sửa
              </button>
            )
          )}
        </div>
      </div>

      {justRegistered && !loadingProfile && !profile.emailVerified && (
        <div className="account-alert account-alert--info" role="status">
          Đăng ký tài khoản thành công! Vui lòng bấm <strong>Gửi mã OTP xác minh</strong> bên dưới để hoàn tất xác thực email{' '}
          <strong>{profile.email}</strong>.
        </div>
      )}

      {profileMsg && (
        <div
          role={profileMsg.type === 'error' ? 'alert' : 'status'}
          className={`account-alert ${profileMsg.type === 'error' ? 'account-alert--error' : 'account-alert--success'}`}
        >
          {profileMsg.text}
        </div>
      )}

      {loadingProfile ? (
        <p style={{ color: '#64748b', fontSize: '0.9rem', margin: 0 }}>Đang tải thông tin tài khoản...</p>
      ) : (
        <form onSubmit={handleSubmit} className="account-form">
          <div className="account-form__grid">
            <div>
              <label htmlFor="profile-fullname" className="account-field__label">
                Họ và tên *
              </label>
              <input
                ref={fullNameInputRef}
                id="profile-fullname"
                type="text"
                required
                maxLength={150}
                readOnly={!isEditing}
                value={profile.fullName}
                onChange={(e) => setProfile((p) => ({ ...p, fullName: e.target.value }))}
                className="account-field__input"
              />
            </div>

            <div>
              <label htmlFor="profile-phone" className="account-field__label">
                Số điện thoại liên hệ
              </label>
              <input
                id="profile-phone"
                type="tel"
                maxLength={20}
                placeholder="0912345678"
                readOnly={!isEditing}
                value={profile.phone}
                onChange={(e) => setProfile((p) => ({ ...p, phone: e.target.value }))}
                className="account-field__input"
              />
            </div>

            <div>
              <label htmlFor="profile-email" className="account-field__label">
                Email đăng nhập
              </label>
              <input
                id="profile-email"
                type="email"
                value={profile.email}
                readOnly
                className="account-field__input"
              />
            </div>

            <div>
              <label htmlFor="profile-recipient" className="account-field__label">
                Tên người nhận mặc định
              </label>
              <input
                id="profile-recipient"
                type="text"
                maxLength={150}
                placeholder="Để trống sẽ lấy theo Họ và tên"
                readOnly={!isEditing}
                value={profile.recipientName}
                onChange={(e) => setProfile((p) => ({ ...p, recipientName: e.target.value }))}
                className="account-field__input"
              />
            </div>
          </div>

          <div
            style={{
              display: 'flex',
              justifyContent: 'space-between',
              alignItems: 'center',
              flexWrap: 'wrap',
              gap: '0.75rem',
            }}
          >
            <span style={{ fontSize: '0.82rem', color: '#64748b' }}>
              Địa chỉ nhận hàng được quản lý riêng tại mục{' '}
              <Link to="/account/profile?tab=addresses" style={{ color: '#2563eb', fontWeight: 600 }}>
                Sổ địa chỉ
              </Link>
              .
            </span>

            <button
              type="submit"
              disabled={!isEditing || savingProfile}
              className="account-btn account-btn--primary"
            >
              {savingProfile ? 'Đang cập nhật...' : 'Cập nhật'}
            </button>
          </div>
        </form>
      )}

      {!loadingProfile && !profile.emailVerified && (
        <div className="account-otp-box">
          <div
            style={{
              display: 'flex',
              justifyContent: 'space-between',
              alignItems: 'center',
              flexWrap: 'wrap',
              gap: '0.75rem',
            }}
          >
            <div>
              <strong style={{ fontSize: '0.92rem', color: '#0f172a', display: 'block' }}>
                Xác minh email tài khoản
              </strong>
              <span style={{ fontSize: '0.83rem', color: '#64748b' }}>
                Nhận mã OTP 6 chữ số gửi tới <strong>{profile.email || 'email tài khoản'}</strong> để xác thực chủ sở hữu.
              </span>
            </div>
            <button
              type="button"
              disabled={otpBusy || otpCooldown > 0 || !profile.email.trim()}
              onClick={onSendEmailOtp}
              className="account-btn account-btn--soft"
            >
              {otpCooldown > 0 ? `Gửi lại sau ${otpCooldown}s` : 'Gửi mã OTP xác minh'}
            </button>
          </div>

          {otpMsg && (
            <div
              role={otpMsg.type === 'error' ? 'alert' : 'status'}
              className={`account-alert ${otpMsg.type === 'error' ? 'account-alert--error' : 'account-alert--success'}`}
              style={{ marginTop: '0.9rem', marginBottom: 0 }}
            >
              {otpMsg.text}
            </div>
          )}

          {otpBoxOpen && (
            <form
              onSubmit={onVerifyEmailOtp}
              style={{
                display: 'flex',
                gap: '0.75rem',
                alignItems: 'center',
                flexWrap: 'wrap',
                marginTop: '0.9rem',
              }}
            >
              <input
                type="text"
                inputMode="numeric"
                maxLength={6}
                required
                placeholder="Nhập 6 chữ số OTP"
                value={emailOtp}
                onChange={(e) => setEmailOtp(e.target.value.replace(/\D/g, '').slice(0, 6))}
                className="account-field__input"
                style={{ width: '210px', letterSpacing: '0.2rem', fontWeight: 600 }}
              />
              <button
                type="submit"
                disabled={otpBusy}
                className="account-btn account-btn--primary"
              >
                {otpBusy ? 'Đang kiểm tra...' : 'Xác nhận mã'}
              </button>
            </form>
          )}
        </div>
      )}

      {otpMsg && profile.emailVerified && (
        <div
          role="status"
          className="account-alert account-alert--success"
          style={{ marginTop: '1rem', marginBottom: 0 }}
        >
          {otpMsg.text}
        </div>
      )}
    </div>
  )
}
