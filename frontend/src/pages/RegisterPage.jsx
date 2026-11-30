import React, { useEffect, useState } from 'react'
import { Link, useNavigate } from 'react-router-dom'
import { useAuth } from '../contexts/authContextStore'
import { useCart } from '../contexts/cartContextStore'
import {
  confirmRegistrationWithOtp,
  extractIdentityError,
  requestRegistrationOtp,
} from '../services/identity'

const fieldLabelStyle = {
  display: 'block',
  fontWeight: 600,
  fontSize: '0.85rem',
  marginBottom: '0.4rem',
  color: 'var(--pc-text, #0f172a)',
}

const fieldInputStyle = {
  width: '100%',
  padding: '0.65rem 0.85rem',
  fontSize: '0.9rem',
  border: '1px solid var(--pc-border, #e2e8f0)',
  borderRadius: 'var(--pc-radius-sm, 6px)',
  outline: 'none',
  background: '#ffffff',
  boxSizing: 'border-box',
}

export default function RegisterPage() {
  const [step, setStep] = useState(1)
  const [fullName, setFullName] = useState('')
  const [email, setEmail] = useState('')
  const [phone, setPhone] = useState('')
  const [password, setPassword] = useState('')
  const [confirmPassword, setConfirmPassword] = useState('')
  const [otpCode, setOtpCode] = useState('')
  const [cooldown, setCooldown] = useState(0)

  const [error, setError] = useState('')
  const [notice, setNotice] = useState('')
  const [submitting, setSubmitting] = useState(false)

  const { user, loading } = useAuth()
  const { login } = useCart()
  const navigate = useNavigate()

  useEffect(() => {
    if (user && !loading) {
      navigate('/', { replace: true })
    }
  }, [user, loading, navigate])

  useEffect(() => {
    if (cooldown <= 0) return undefined
    const timer = setInterval(() => {
      setCooldown((prev) => (prev > 1 ? prev - 1 : 0))
    }, 1000)
    return () => clearInterval(timer)
  }, [cooldown])

  const handleRequestOtp = async (e) => {
    e.preventDefault()
    if (submitting) return
    setError('')
    setNotice('')

    if (password.length < 6) {
      setError('Mật khẩu phải chứa ít nhất 6 ký tự.')
      return
    }

    if (password !== confirmPassword) {
      setError('Mật khẩu xác nhận không khớp.')
      return
    }

    const cleanEmail = email.trim().toLowerCase()
    setSubmitting(true)
    try {
      const res = await requestRegistrationOtp({
        email: cleanEmail,
        phone: phone.trim() || null,
      })
      setEmail(cleanEmail)
      setOtpCode('')
      setStep(2)
      setCooldown(60)
      setNotice(res?.message || 'Mã OTP 6 chữ số đã được gửi tới email của bạn.')
    } catch (err) {
      setError(extractIdentityError(err, 'Không thể gửi mã OTP. Vui lòng kiểm tra thông tin và thử lại.'))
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
      const res = await requestRegistrationOtp({
        email: email.trim().toLowerCase(),
        phone: phone.trim() || null,
      })
      setCooldown(60)
      setNotice(res?.message || 'Đã gửi lại mã OTP mới đến email của bạn.')
    } catch (err) {
      setError(extractIdentityError(err, 'Chưa thể gửi lại mã OTP lúc này.'))
    } finally {
      setSubmitting(false)
    }
  }

  const handleConfirmRegister = async (e) => {
    e.preventDefault()
    if (submitting) return
    setError('')
    setNotice('')

    const cleanOtp = otpCode.trim()
    if (!/^[0-9]{6}$/.test(cleanOtp)) {
      setError('Mã OTP phải gồm đúng 6 chữ số.')
      return
    }

    const cleanEmail = email.trim().toLowerCase()
    setSubmitting(true)
    try {
      await confirmRegistrationWithOtp({
        fullName: fullName.trim(),
        email: cleanEmail,
        phone: phone.trim() || null,
        password,
        otpCode: cleanOtp,
      })

      // Đăng ký & xác thực email xong -> tự động đăng nhập luôn
      await login(cleanEmail, password)
      navigate('/', { replace: true })
    } catch (err) {
      setError(extractIdentityError(err, 'Xác thực OTP hoặc tạo tài khoản không thành công. Vui lòng thử lại.'))
    } finally {
      setSubmitting(false)
    }
  }

  return (
    <div style={{ maxWidth: '460px', margin: '3rem auto', padding: '0 1rem' }}>
      <div
        style={{
          background: 'var(--pc-surface, #ffffff)',
          border: '1px solid var(--pc-border, #e2e8f0)',
          borderRadius: 'var(--pc-radius-md, 10px)',
          padding: '2rem',
          boxShadow: 'var(--pc-shadow-sm, 0 1px 2px rgba(0,0,0,0.05))',
        }}
      >
        <h1
          style={{
            fontSize: '1.35rem',
            fontWeight: 700,
            textAlign: 'center',
            marginBottom: '0.45rem',
            color: 'var(--pc-text, #0f172a)',
          }}
        >
          {step === 1 ? 'Đăng Ký Tài Khoản' : 'Xác Minh Email Đăng Ký'}
        </h1>
        <p
          style={{
            textAlign: 'center',
            fontSize: '0.84rem',
            color: '#64748b',
            marginTop: 0,
            marginBottom: '1.4rem',
            lineHeight: 1.45,
          }}
        >
          {step === 1
            ? 'Điền thông tin và nhận mã OTP xác thực qua email để tạo tài khoản.'
            : `Nhập mã OTP 6 chữ số đã được gửi tới ${email}.`}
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
              lineHeight: 1.4,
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
              lineHeight: 1.4,
            }}
          >
            {notice}
          </div>
        )}

        {step === 1 ? (
          <form onSubmit={handleRequestOtp} style={{ display: 'flex', flexDirection: 'column', gap: '1rem' }}>
            <div>
              <label htmlFor="register-fullname" style={fieldLabelStyle}>
                Họ và tên
              </label>
              <input
                id="register-fullname"
                type="text"
                required
                autoFocus
                value={fullName}
                onChange={(e) => {
                  setFullName(e.target.value)
                  if (error) setError('')
                }}
                placeholder="Nguyễn Văn A"
                style={fieldInputStyle}
              />
            </div>

            <div>
              <label htmlFor="register-email" style={fieldLabelStyle}>
                Email
              </label>
              <input
                id="register-email"
                type="email"
                required
                value={email}
                onChange={(e) => {
                  setEmail(e.target.value)
                  if (error) setError('')
                }}
                placeholder="name@example.com"
                style={fieldInputStyle}
              />
            </div>

            <div>
              <label htmlFor="register-phone" style={fieldLabelStyle}>
                Số điện thoại
              </label>
              <input
                id="register-phone"
                type="tel"
                value={phone}
                onChange={(e) => {
                  setPhone(e.target.value)
                  if (error) setError('')
                }}
                placeholder="0901234567"
                style={fieldInputStyle}
              />
            </div>

            <div>
              <label htmlFor="register-password" style={fieldLabelStyle}>
                Mật khẩu
              </label>
              <input
                id="register-password"
                type="password"
                required
                value={password}
                onChange={(e) => {
                  setPassword(e.target.value)
                  if (error) setError('')
                }}
                placeholder="Tối thiểu 6 ký tự"
                style={fieldInputStyle}
              />
            </div>

            <div>
              <label htmlFor="register-confirm-password" style={fieldLabelStyle}>
                Xác nhận mật khẩu
              </label>
              <input
                id="register-confirm-password"
                type="password"
                required
                value={confirmPassword}
                onChange={(e) => {
                  setConfirmPassword(e.target.value)
                  if (error) setError('')
                }}
                placeholder="Nhập lại mật khẩu"
                style={fieldInputStyle}
              />
            </div>

            <button
              type="submit"
              disabled={submitting}
              style={{
                marginTop: '0.5rem',
                padding: '0.75rem',
                background: 'var(--pc-primary, #2563eb)',
                color: '#ffffff',
                border: 'none',
                borderRadius: 'var(--pc-radius-sm, 6px)',
                fontWeight: 600,
                fontSize: '0.92rem',
                cursor: submitting ? 'not-allowed' : 'pointer',
                opacity: submitting ? 0.7 : 1,
                transition: 'background 0.2s ease',
              }}
            >
              {submitting ? 'Đang gửi mã OTP...' : 'Tiếp tục & Gửi mã OTP'}
            </button>
          </form>
        ) : (
          <form onSubmit={handleConfirmRegister} style={{ display: 'flex', flexDirection: 'column', gap: '1rem' }}>
            <div>
              <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: '0.4rem' }}>
                <label htmlFor="register-otp" style={{ ...fieldLabelStyle, marginBottom: 0 }}>
                  Mã xác thực OTP (6 số)
                </label>
                <button
                  type="button"
                  disabled={submitting || cooldown > 0}
                  onClick={handleResendOtp}
                  style={{
                    background: 'transparent',
                    border: 'none',
                    padding: 0,
                    fontSize: '0.82rem',
                    fontWeight: 600,
                    color: cooldown > 0 ? '#94a3b8' : 'var(--pc-primary, #2563eb)',
                    cursor: submitting || cooldown > 0 ? 'not-allowed' : 'pointer',
                  }}
                >
                  {cooldown > 0 ? `Gửi lại sau ${cooldown}s` : 'Gửi lại mã OTP'}
                </button>
              </div>
              <input
                id="register-otp"
                type="text"
                inputMode="numeric"
                maxLength={6}
                required
                autoFocus
                value={otpCode}
                onChange={(e) => {
                  setOtpCode(e.target.value.replace(/\D/g, '').slice(0, 6))
                  if (error) setError('')
                }}
                placeholder="Nhập 6 chữ số OTP"
                style={{
                  ...fieldInputStyle,
                  letterSpacing: '0.25rem',
                  fontWeight: 600,
                  textAlign: 'center',
                }}
              />
            </div>

            <button
              type="submit"
              disabled={submitting}
              style={{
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
              {submitting ? 'Đang tạo tài khoản...' : 'Xác nhận OTP & Tạo tài khoản'}
            </button>

            <button
              type="button"
              disabled={submitting}
              onClick={() => {
                setStep(1)
                setError('')
                setNotice('')
              }}
              style={{
                padding: '0.6rem',
                background: '#f8fafc',
                color: '#475569',
                border: '1px solid #cbd5e1',
                borderRadius: 'var(--pc-radius-sm, 6px)',
                fontWeight: 600,
                fontSize: '0.85rem',
                cursor: submitting ? 'not-allowed' : 'pointer',
              }}
            >
              Quay lại sửa thông tin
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
          Đã có tài khoản?{' '}
          <Link
            to="/login"
            style={{
              color: 'var(--pc-primary, #2563eb)',
              fontWeight: 600,
              textDecoration: 'none',
            }}
          >
            Đăng nhập ngay
          </Link>
        </div>
      </div>
    </div>
  )
}
