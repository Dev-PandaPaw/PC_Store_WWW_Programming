import React, { useEffect, useState } from 'react'
import { Link, useNavigate } from 'react-router-dom'
import { useAuth } from '../contexts/authContextStore'
import {
  changeAccountPassword,
  extractIdentityError,
  requestChangePasswordOtp,
} from '../services/identity'

const cardStyle = {
  background: 'var(--pc-surface, #ffffff)',
  border: '1px solid var(--pc-border, #e2e8f0)',
  borderRadius: 'var(--pc-radius-md, 10px)',
  padding: '2rem',
  boxShadow: 'var(--pc-shadow-sm, 0 1px 2px rgba(0,0,0,0.05))',
}

const labelStyle = {
  display: 'block',
  fontWeight: 600,
  fontSize: '0.85rem',
  marginBottom: '0.4rem',
  color: 'var(--pc-text, #0f172a)',
}

const inputStyle = {
  width: '100%',
  padding: '0.65rem 0.85rem',
  fontSize: '0.9rem',
  border: '1px solid var(--pc-border, #e2e8f0)',
  borderRadius: 'var(--pc-radius-sm, 6px)',
  outline: 'none',
  background: '#ffffff',
  boxSizing: 'border-box',
}

export default function ChangePasswordPage() {
  const { user, clearAuthSession } = useAuth()
  const navigate = useNavigate()

  const [step, setStep] = useState(1)
  const [currentPassword, setCurrentPassword] = useState('')
  const [newPassword, setNewPassword] = useState('')
  const [confirmPassword, setConfirmPassword] = useState('')
  const [otpCode, setOtpCode] = useState('')

  const [cooldown, setCooldown] = useState(0)
  const [submitting, setSubmitting] = useState(false)
  const [error, setError] = useState('')
  const [notice, setNotice] = useState('')

  useEffect(() => {
    document.title = 'Đổi mật khẩu | PixelCore'
    return () => {
      document.title = 'PixelCore - Cửa Hàng PC & Linh Kiện'
    }
  }, [])

  useEffect(() => {
    if (cooldown <= 0) return undefined
    const timer = setInterval(() => {
      setCooldown((prev) => (prev > 1 ? prev - 1 : 0))
    }, 1000)
    return () => clearInterval(timer)
  }, [cooldown])

  const validatePasswordFields = () => {
    if (!currentPassword) {
      return 'Vui lòng nhập mật khẩu hiện tại.'
    }
    if (newPassword.length < 6 || newPassword.length > 50) {
      return 'Mật khẩu mới phải từ 6 đến 50 ký tự.'
    }
    if (newPassword !== confirmPassword) {
      return 'Mật khẩu xác nhận không khớp.'
    }
    if (newPassword === currentPassword) {
      return 'Mật khẩu mới phải khác mật khẩu hiện tại.'
    }
    return ''
  }

  const handleSendOtp = async (e) => {
    e.preventDefault()
    if (submitting) return
    const validationErr = validatePasswordFields()
    if (validationErr) {
      setError(validationErr)
      return
    }

    setError('')
    setNotice('')
    setSubmitting(true)
    try {
      const res = await requestChangePasswordOtp({ currentPassword, newPassword })
      setOtpCode('')
      setStep(2)
      setCooldown(60)
      setNotice(res?.message || 'Mã OTP 6 chữ số đã được gửi đến email tài khoản của bạn.')
    } catch (err) {
      setError(extractIdentityError(err, 'Không thể gửi mã OTP lúc này. Vui lòng thử lại.'))
    } finally {
      setSubmitting(false)
    }
  }

  const handleResendOtp = async () => {
    if (submitting || cooldown > 0) return
    setError('')
    setNotice('')
    setSubmitting(true)
    try {
      const res = await requestChangePasswordOtp({ currentPassword, newPassword })
      setCooldown(60)
      setNotice(res?.message || 'Đã gửi lại mã OTP mới đến email tài khoản của bạn.')
    } catch (err) {
      setError(extractIdentityError(err, 'Chưa thể gửi lại mã OTP lúc này.'))
    } finally {
      setSubmitting(false)
    }
  }

  const handleConfirmChange = async (e) => {
    e.preventDefault()
    if (submitting) return

    const cleanOtp = otpCode.trim()
    if (!/^[0-9]{6}$/.test(cleanOtp)) {
      setError('Mã OTP phải gồm đúng 6 chữ số.')
      return
    }

    setError('')
    setNotice('')
    setSubmitting(true)
    try {
      const res = await changeAccountPassword({
        currentPassword,
        newPassword,
        otpCode: cleanOtp,
      })
      const prefillEmail = user?.email || ''
      const successMsg =
        res?.message || 'Đổi mật khẩu thành công. Phiên đăng nhập đã kết thúc, vui lòng đăng nhập lại bằng mật khẩu mới.'
      navigate('/login', {
        replace: true,
        state: {
          notice: successMsg,
          prefillEmail,
        },
      })
      clearAuthSession()
    } catch (err) {
      setError(extractIdentityError(err, 'Xác nhận đổi mật khẩu thất bại. Vui lòng kiểm tra mã OTP.'))
    } finally {
      setSubmitting(false)
    }
  }

  return (
    <div style={{ maxWidth: '440px', margin: '3rem auto', padding: '0 1rem' }}>
      <div style={cardStyle}>
        <h1
          style={{
            fontSize: '1.35rem',
            fontWeight: 700,
            textAlign: 'center',
            marginBottom: '0.5rem',
            color: 'var(--pc-text, #0f172a)',
          }}
        >
          Đổi Mật Khẩu
        </h1>
        <p
          style={{
            textAlign: 'center',
            fontSize: '0.84rem',
            color: 'var(--pc-text-muted, #64748b)',
            marginBottom: '1.35rem',
            lineHeight: 1.5,
          }}
        >
          {step === 1
            ? 'Nhập mật khẩu hiện tại, mật khẩu mới và nhận mã OTP qua email để xác nhận.'
            : 'Nhập mã OTP 6 chữ số gửi tới email tài khoản để hoàn tất đổi mật khẩu.'}
        </p>

        {error && (
          <div
            role="alert"
            style={{
              background: '#fef2f2',
              border: '1px solid #fecaca',
              color: '#b91c1c',
              padding: '0.65rem 0.85rem',
              borderRadius: 'var(--pc-radius-sm, 6px)',
              marginBottom: '1.1rem',
              fontSize: '0.85rem',
              lineHeight: 1.45,
            }}
          >
            {error}
          </div>
        )}

        {notice && (
          <div
            role="status"
            style={{
              background: '#f0fdf4',
              border: '1px solid #bbf7d0',
              color: '#166534',
              padding: '0.65rem 0.85rem',
              borderRadius: 'var(--pc-radius-sm, 6px)',
              marginBottom: '1.1rem',
              fontSize: '0.85rem',
              lineHeight: 1.45,
            }}
          >
            {notice}
          </div>
        )}

        {step === 1 ? (
          <form onSubmit={handleSendOtp} style={{ display: 'flex', flexDirection: 'column', gap: '1rem' }}>
            <div>
              <label htmlFor="change-email" style={labelStyle}>
                Email nhận mã OTP
              </label>
              <input
                id="change-email"
                type="email"
                value={user?.email || ''}
                readOnly
                style={{ ...inputStyle, background: '#f8fafc', color: '#475569' }}
              />
            </div>

            <div>
              <label htmlFor="change-current-password" style={labelStyle}>
                Mật khẩu hiện tại *
              </label>
              <input
                id="change-current-password"
                type="password"
                required
                autoFocus
                autoComplete="current-password"
                disabled={submitting}
                value={currentPassword}
                onChange={(e) => {
                  setCurrentPassword(e.target.value)
                  if (error) setError('')
                }}
                placeholder="••••••••"
                style={inputStyle}
              />
            </div>

            <div>
              <label htmlFor="change-new-password" style={labelStyle}>
                Mật khẩu mới *
              </label>
              <input
                id="change-new-password"
                type="password"
                required
                autoComplete="new-password"
                disabled={submitting}
                value={newPassword}
                onChange={(e) => {
                  setNewPassword(e.target.value)
                  if (error) setError('')
                }}
                placeholder="Từ 6 đến 50 ký tự"
                style={inputStyle}
              />
            </div>

            <div>
              <label htmlFor="change-confirm-password" style={labelStyle}>
                Xác nhận mật khẩu mới *
              </label>
              <input
                id="change-confirm-password"
                type="password"
                required
                autoComplete="new-password"
                disabled={submitting}
                value={confirmPassword}
                onChange={(e) => {
                  setConfirmPassword(e.target.value)
                  if (error) setError('')
                }}
                placeholder="Nhập lại mật khẩu mới"
                style={inputStyle}
              />
            </div>

            <div
              style={{
                background: '#fffbeb',
                border: '1px solid #fde68a',
                color: '#92400e',
                padding: '0.6rem 0.8rem',
                borderRadius: 'var(--pc-radius-sm, 6px)',
                fontSize: '0.8rem',
                lineHeight: 1.45,
              }}
            >
              Lưu ý: Sau khi đổi mật khẩu thành công, phiên đăng nhập hiện tại sẽ kết thúc và bạn sẽ cần đăng nhập lại.
            </div>

            <button
              type="submit"
              disabled={submitting}
              style={{
                marginTop: '0.2rem',
                padding: '0.75rem',
                background: 'var(--pc-primary, #2563eb)',
                color: '#ffffff',
                border: 'none',
                borderRadius: 'var(--pc-radius-sm, 6px)',
                fontWeight: 600,
                fontSize: '0.92rem',
                cursor: submitting ? 'not-allowed' : 'pointer',
                opacity: submitting ? 0.7 : 1,
              }}
            >
              {submitting ? 'Đang gửi mã OTP...' : 'Nhận mã OTP xác nhận'}
            </button>
          </form>
        ) : (
          <form onSubmit={handleConfirmChange} style={{ display: 'flex', flexDirection: 'column', gap: '1rem' }}>
            <div>
              <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: '0.35rem' }}>
                <label htmlFor="confirm-change-email" style={{ ...labelStyle, marginBottom: 0 }}>
                  Email nhận mã OTP
                </label>
                <button
                  type="button"
                  disabled={submitting}
                  onClick={() => {
                    setStep(1)
                    setOtpCode('')
                    setError('')
                    setNotice('')
                  }}
                  style={{
                    background: 'none',
                    border: 'none',
                    padding: 0,
                    color: 'var(--pc-primary, #2563eb)',
                    fontSize: '0.8rem',
                    fontWeight: 600,
                    cursor: 'pointer',
                  }}
                >
                  Sửa mật khẩu
                </button>
              </div>
              <input
                id="confirm-change-email"
                type="email"
                value={user?.email || ''}
                readOnly
                style={{ ...inputStyle, background: '#f8fafc', color: '#475569' }}
              />
            </div>

            <div>
              <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: '0.4rem' }}>
                <label htmlFor="change-otp-code" style={{ ...labelStyle, marginBottom: 0 }}>
                  Mã OTP (6 chữ số)
                </label>
                <button
                  type="button"
                  onClick={handleResendOtp}
                  disabled={submitting || cooldown > 0}
                  style={{
                    background: 'none',
                    border: 'none',
                    padding: 0,
                    fontSize: '0.8rem',
                    fontWeight: 600,
                    color: cooldown > 0 ? '#94a3b8' : 'var(--pc-primary, #2563eb)',
                    cursor: cooldown > 0 || submitting ? 'default' : 'pointer',
                  }}
                >
                  {cooldown > 0 ? `Gửi lại sau ${cooldown}s` : 'Gửi lại mã OTP'}
                </button>
              </div>
              <input
                id="change-otp-code"
                type="text"
                inputMode="numeric"
                maxLength={6}
                required
                autoFocus
                disabled={submitting}
                value={otpCode}
                onChange={(e) => {
                  setOtpCode(e.target.value.replace(/\D/g, '').slice(0, 6))
                  if (error) setError('')
                }}
                placeholder="Nhập 6 chữ số OTP"
                style={{ ...inputStyle, letterSpacing: '0.25rem', fontWeight: 600 }}
              />
            </div>

            <div
              style={{
                background: '#fffbeb',
                border: '1px solid #fde68a',
                color: '#92400e',
                padding: '0.6rem 0.8rem',
                borderRadius: 'var(--pc-radius-sm, 6px)',
                fontSize: '0.8rem',
                lineHeight: 1.45,
              }}
            >
              Khi xác nhận đổi mật khẩu, hệ thống sẽ kết thúc phiên đăng nhập hiện tại và chuyển bạn về trang Đăng nhập.
            </div>

            <button
              type="submit"
              disabled={submitting}
              style={{
                marginTop: '0.2rem',
                padding: '0.75rem',
                background: 'var(--pc-primary, #2563eb)',
                color: '#ffffff',
                border: 'none',
                borderRadius: 'var(--pc-radius-sm, 6px)',
                fontWeight: 600,
                fontSize: '0.92rem',
                cursor: submitting ? 'not-allowed' : 'pointer',
                opacity: submitting ? 0.7 : 1,
              }}
            >
              {submitting ? 'Đang xác nhận...' : 'Xác nhận đổi mật khẩu'}
            </button>
          </form>
        )}

        <div
          style={{
            marginTop: '1.5rem',
            paddingTop: '1.25rem',
            borderTop: '1px solid var(--pc-border, #e2e8f0)',
            textAlign: 'center',
            fontSize: '0.85rem',
            color: 'var(--pc-text-muted, #64748b)',
          }}
        >
          <Link
            to="/account/profile"
            style={{
              color: 'var(--pc-primary, #2563eb)',
              fontWeight: 600,
              textDecoration: 'none',
            }}
          >
            Quay lại Hồ sơ tài khoản
          </Link>
        </div>
      </div>
    </div>
  )
}
