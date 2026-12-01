import React, { useEffect, useMemo, useState } from 'react'
import { Link, useLocation } from 'react-router-dom'
import { useAuth } from '../contexts/authContextStore'
import AddressSelect from '../components/AddressSelect'
import provinces from '../data/vietnamDistricts.json'
import wardsByDistrict from '../data/vietnamWards.json'
import {
  changeDistrict,
  changeProvince,
  formatFullAddress,
  resolveWardName,
  selectedAddress,
} from '../utils/addresses'
import {
  changeAccountPassword,
  createAddress,
  deleteAddress,
  extractIdentityError,
  fetchAddresses,
  fetchProfile,
  saveProfile,
  sendEmailOtp,
  setDefaultAddress,
  updateAddress,
  verifyEmailOtp,
} from '../services/identity'
import '../styles/orders.css'

const sectionCardStyle = {
  background: 'var(--pc-surface, #ffffff)',
  border: '1px solid var(--pc-border, #e2e8f0)',
  borderRadius: 'var(--pc-radius-md, 10px)',
  padding: '1.75rem',
  boxShadow: 'var(--pc-shadow-sm, 0 1px 2px rgba(0,0,0,0.05))',
}

const labelStyle = {
  display: 'block',
  fontWeight: 600,
  fontSize: '0.84rem',
  marginBottom: '0.35rem',
  color: 'var(--pc-text, #0f172a)',
}

const inputStyle = {
  width: '100%',
  padding: '0.62rem 0.82rem',
  fontSize: '0.9rem',
  border: '1px solid var(--pc-border, #e2e8f0)',
  borderRadius: 'var(--pc-radius-sm, 6px)',
  outline: 'none',
  background: '#ffffff',
  boxSizing: 'border-box',
  color: '#0f172a',
}

const primaryBtnStyle = (disabled) => ({
  padding: '0.68rem 1.25rem',
  background: 'var(--pc-primary, #2563eb)',
  color: '#ffffff',
  border: 'none',
  borderRadius: 'var(--pc-radius-sm, 6px)',
  fontWeight: 600,
  fontSize: '0.88rem',
  cursor: disabled ? 'not-allowed' : 'pointer',
  opacity: disabled ? 0.7 : 1,
})

export default function ProfilePage() {
  const { user, updateCachedUser } = useAuth()
  const location = useLocation()
  const justRegistered = Boolean(location.state?.justRegistered)

  const [loadingProfile, setLoadingProfile] = useState(true)
  const [profile, setProfile] = useState({
    fullName: user?.fullName || '',
    email: user?.email || '',
    emailVerified: Boolean(user?.emailVerified),
    phone: user?.phone || '',
    recipientName: user?.recipientName || '',
    province: user?.province || '',
    district: user?.district || '',
    ward: user?.ward || '',
    addressLine: user?.addressLine || '',
    roles: user?.roles || [],
  })

  const [profileMsg, setProfileMsg] = useState(null)
  const [savingProfile, setSavingProfile] = useState(false)

  // Sổ địa chỉ nhận hàng đã lưu
  const emptyAddressForm = {
    label: '',
    recipientName: '',
    phone: '',
    province: '',
    district: '',
    ward: '',
    addressLine: '',
    isDefault: false,
  }
  const [addresses, setAddresses] = useState([])
  const [loadingAddresses, setLoadingAddresses] = useState(true)
  const [addressMsg, setAddressMsg] = useState(null)
  const [addressFormOpen, setAddressFormOpen] = useState(false)
  const [editingAddressId, setEditingAddressId] = useState(null)
  const [addressForm, setAddressForm] = useState(emptyAddressForm)
  const [addressBusy, setAddressBusy] = useState(false)
  const [confirmDeleteId, setConfirmDeleteId] = useState(null)

  // Xác minh email OTP
  const [otpBoxOpen, setOtpBoxOpen] = useState(false)
  const [emailOtp, setEmailOtp] = useState('')
  const [otpCooldown, setOtpCooldown] = useState(0)
  const [otpBusy, setOtpBusy] = useState(false)
  const [otpMsg, setOtpMsg] = useState(null)

  // Đổi mật khẩu
  const [passwords, setPasswords] = useState({
    currentPassword: '',
    newPassword: '',
    confirmPassword: '',
  })
  const [savingPassword, setSavingPassword] = useState(false)
  const [passwordMsg, setPasswordMsg] = useState(null)

  useEffect(() => {
    document.title = 'Hồ sơ tài khoản | PixelCore'
    return () => {
      document.title = 'PixelCore - Cửa Hàng PC & Linh Kiện'
    }
  }, [])

  const applyProfileData = (data) => {
    const provObj = selectedAddress(provinces, data.province)
    const distObj = provObj ? selectedAddress(provObj.districts || [], data.district) : undefined
    const distWards = distObj ? (wardsByDistrict[distObj.code] || []) : []
    const resolvedWard = distObj ? (resolveWardName(distWards, data.ward) || data.ward || '') : (data.ward || '')
    setProfile({
      fullName: data.fullName || '',
      email: data.email || '',
      emailVerified: Boolean(data.emailVerified),
      phone: data.phone || '',
      recipientName: data.recipientName || '',
      province: provObj?.name || data.province || '',
      district: distObj?.name || data.district || '',
      ward: resolvedWard,
      addressLine: data.addressLine || '',
      roles: data.roles || [],
    })
    if (updateCachedUser) {
      updateCachedUser({
        ...data,
        province: provObj?.name || data.province || '',
        district: distObj?.name || data.district || '',
        ward: resolvedWard,
      })
    }
  }

  const loadAddresses = async () => {
    setLoadingAddresses(true)
    try {
      const list = await fetchAddresses()
      setAddresses(list)
    } catch {
      /* optional initial fetch handled gracefully */
    } finally {
      setLoadingAddresses(false)
    }
  }

  useEffect(() => {
    let active = true
    setLoadingProfile(true)
    Promise.allSettled([fetchProfile(), fetchAddresses()])
      .then(([profileRes, addressesRes]) => {
        if (!active) return
        if (profileRes.status === 'fulfilled') {
          applyProfileData(profileRes.value)
        } else {
          setProfileMsg({ type: 'error', text: extractIdentityError(profileRes.reason, 'Không tải được thông tin hồ sơ.') })
        }
        if (addressesRes.status === 'fulfilled') {
          setAddresses(addressesRes.value)
        }
      })
      .finally(() => {
        if (active) {
          setLoadingProfile(false)
          setLoadingAddresses(false)
        }
      })
    return () => {
      active = false
    }
  }, [])

  useEffect(() => {
    if (otpCooldown <= 0) return undefined
    const timer = setInterval(() => {
      setOtpCooldown((prev) => (prev > 1 ? prev - 1 : 0))
    }, 1000)
    return () => clearInterval(timer)
  }, [otpCooldown])

  const selectedProvinceObj = useMemo(
    () => selectedAddress(provinces, profile.province),
    [profile.province]
  )
  const districtOptions = selectedProvinceObj?.districts || []
  const selectedDistrictObj = useMemo(
    () => (selectedProvinceObj ? selectedAddress(districtOptions, profile.district) : undefined),
    [selectedProvinceObj, districtOptions, profile.district]
  )
  const wardOptions = selectedDistrictObj ? (wardsByDistrict[selectedDistrictObj.code] || []) : []
  const hasAnyProfileAddress = Boolean(
    profile.province || profile.district || profile.ward || (profile.addressLine && profile.addressLine.trim())
  )

  const formProvinceObj = useMemo(
    () => selectedAddress(provinces, addressForm.province),
    [addressForm.province]
  )
  const formDistrictOptions = formProvinceObj?.districts || []
  const formDistrictObj = useMemo(
    () => (formProvinceObj ? selectedAddress(formDistrictOptions, addressForm.district) : undefined),
    [formProvinceObj, formDistrictOptions, addressForm.district]
  )
  const formWardOptions = formDistrictObj ? (wardsByDistrict[formDistrictObj.code] || []) : []

  const syncAfterAddressChange = async (msg) => {
    const [freshAddresses, freshProfile] = await Promise.all([fetchAddresses(), fetchProfile()])
    setAddresses(freshAddresses)
    applyProfileData(freshProfile)
    if (msg) setAddressMsg({ type: 'success', text: msg })
  }

  const openCreateAddress = () => {
    setAddressMsg(null)
    setEditingAddressId(null)
    setAddressForm({
      ...emptyAddressForm,
      recipientName: profile.recipientName || profile.fullName || '',
      phone: profile.phone || '',
      isDefault: addresses.length === 0,
    })
    setAddressFormOpen(true)
  }

  const openEditAddress = (addr) => {
    setAddressMsg(null)
    setEditingAddressId(addr.id)
    setAddressForm({
      label: addr.label || '',
      recipientName: addr.recipientName || '',
      phone: addr.phone || '',
      province: addr.province || '',
      district: addr.district || '',
      ward: addr.ward || '',
      addressLine: addr.addressLine || '',
      isDefault: Boolean(addr.isDefault),
    })
    setAddressFormOpen(true)
  }

  const handleSaveAddressBook = async (e) => {
    e.preventDefault()
    if (addressBusy) return
    setAddressMsg(null)
    setAddressBusy(true)
    try {
      const payload = {
        label: addressForm.label.trim() || null,
        recipientName: addressForm.recipientName.trim(),
        phone: addressForm.phone.trim(),
        province: addressForm.province,
        district: addressForm.district,
        ward: addressForm.ward.trim(),
        addressLine: addressForm.addressLine.trim(),
        isDefault: Boolean(addressForm.isDefault),
      }
      if (editingAddressId) {
        await updateAddress(editingAddressId, payload)
        await syncAfterAddressChange('Đã cập nhật địa chỉ nhận hàng.')
      } else {
        await createAddress(payload)
        await syncAfterAddressChange('Đã thêm địa chỉ nhận hàng mới.')
      }
      setAddressFormOpen(false)
      setEditingAddressId(null)
      setAddressForm(emptyAddressForm)
    } catch (err) {
      setAddressMsg({ type: 'error', text: extractIdentityError(err, 'Không thể lưu địa chỉ nhận hàng.') })
    } finally {
      setAddressBusy(false)
    }
  }

  const handleSetDefaultAddress = async (addrId) => {
    if (addressBusy) return
    setAddressMsg(null)
    setAddressBusy(true)
    try {
      await setDefaultAddress(addrId)
      await syncAfterAddressChange('Đã đặt làm địa chỉ nhận hàng mặc định.')
    } catch (err) {
      setAddressMsg({ type: 'error', text: extractIdentityError(err, 'Không thể đổi địa chỉ mặc định.') })
    } finally {
      setAddressBusy(false)
    }
  }

  const handleDeleteAddress = async (addrId) => {
    if (addressBusy) return
    setAddressMsg(null)
    setAddressBusy(true)
    try {
      await deleteAddress(addrId)
      setConfirmDeleteId(null)
      if (editingAddressId === addrId) {
        setAddressFormOpen(false)
        setEditingAddressId(null)
      }
      await syncAfterAddressChange('Đã xóa địa chỉ khỏi sổ địa chỉ.')
    } catch (err) {
      setAddressMsg({ type: 'error', text: extractIdentityError(err, 'Không thể xóa địa chỉ.') })
    } finally {
      setAddressBusy(false)
    }
  }

  const handleSaveProfile = async (e) => {
    e.preventDefault()
    if (savingProfile) return
    setProfileMsg(null)
    setSavingProfile(true)

    try {
      const updated = await saveProfile({
        fullName: profile.fullName.trim(),
        phone: profile.phone.trim() || null,
        recipientName: profile.recipientName.trim() || null,
        province: profile.province || null,
        district: profile.district || null,
        ward: profile.ward.trim() || null,
        addressLine: profile.addressLine.trim() || null,
      })

      applyProfileData(updated)
      await loadAddresses()

      setProfileMsg({ type: 'success', text: 'Cập nhật hồ sơ và địa chỉ nhận hàng mặc định thành công.' })
    } catch (err) {
      setProfileMsg({ type: 'error', text: extractIdentityError(err, 'Không thể lưu hồ sơ.') })
    } finally {
      setSavingProfile(false)
    }
  }

  const handleSendEmailOtp = async () => {
    if (otpBusy || otpCooldown > 0) return
    setOtpMsg(null)
    setOtpBusy(true)
    try {
      const res = await sendEmailOtp()
      setOtpBoxOpen(true)
      setOtpCooldown(60)
      setOtpMsg({
        type: 'success',
        text: res?.message || 'Đã gửi mã OTP 6 số đến email tài khoản của bạn.',
      })
    } catch (err) {
      setOtpMsg({
        type: 'error',
        text: extractIdentityError(err, 'Không thể gửi mã OTP lúc này. Vui lòng thử lại.'),
      })
    } finally {
      setOtpBusy(false)
    }
  }

  const handleVerifyEmailOtp = async (e) => {
    e.preventDefault()
    if (otpBusy) return
    const code = emailOtp.trim()
    if (!/^[0-9]{6}$/.test(code)) {
      setOtpMsg({ type: 'error', text: 'Mã OTP phải gồm đúng 6 chữ số.' })
      return
    }

    setOtpMsg(null)
    setOtpBusy(true)
    try {
      const updated = await verifyEmailOtp(code)
      setProfile((prev) => ({
        ...prev,
        emailVerified: Boolean(updated.emailVerified),
      }))
      if (updateCachedUser) updateCachedUser(updated)
      setEmailOtp('')
      setOtpBoxOpen(false)
      setOtpMsg({ type: 'success', text: 'Xác minh email tài khoản thành công.' })
    } catch (err) {
      setOtpMsg({ type: 'error', text: extractIdentityError(err, 'Mã xác minh không hợp lệ.') })
    } finally {
      setOtpBusy(false)
    }
  }

  const handleChangePassword = async (e) => {
    e.preventDefault()
    if (savingPassword) return
    setPasswordMsg(null)

    if (passwords.newPassword.length < 6) {
      setPasswordMsg({ type: 'error', text: 'Mật khẩu mới phải từ 6 ký tự trở lên.' })
      return
    }
    if (passwords.newPassword !== passwords.confirmPassword) {
      setPasswordMsg({ type: 'error', text: 'Mật khẩu xác nhận không khớp.' })
      return
    }

    setSavingPassword(true)
    try {
      const res = await changeAccountPassword({
        currentPassword: passwords.currentPassword,
        newPassword: passwords.newPassword,
      })
      setPasswords({ currentPassword: '', newPassword: '', confirmPassword: '' })
      setPasswordMsg({
        type: 'success',
        text: res?.message || 'Đổi mật khẩu thành công.',
      })
    } catch (err) {
      setPasswordMsg({
        type: 'error',
        text: extractIdentityError(err, 'Đổi mật khẩu không thành công.'),
      })
    } finally {
      setSavingPassword(false)
    }
  }

  return (
    <div style={{ maxWidth: '880px', margin: '2.5rem auto', padding: '0 1rem' }}>
      <div
        style={{
          display: 'flex',
          justifyContent: 'space-between',
          alignItems: 'center',
          flexWrap: 'wrap',
          gap: '0.75rem',
          marginBottom: '1.5rem',
        }}
      >
        <div>
          <h1 style={{ fontSize: '1.45rem', fontWeight: 700, margin: 0, color: 'var(--pc-text, #0f172a)' }}>
            Hồ Sơ Tài Khoản
          </h1>
          <p style={{ margin: '0.3rem 0 0', fontSize: '0.88rem', color: '#64748b' }}>
            Quản lý thông tin cá nhân, xác minh email tài khoản và địa chỉ nhận hàng mặc định.
          </p>
        </div>
        <div style={{ display: 'flex', gap: '0.6rem', flexWrap: 'wrap' }}>
          <Link
            to="/orders"
            style={{
              padding: '0.55rem 0.95rem',
              border: '1px solid #cbd5e1',
              borderRadius: '6px',
              background: '#ffffff',
              color: '#0f172a',
              fontSize: '0.85rem',
              fontWeight: 600,
              textDecoration: 'none',
            }}
          >
            Lịch sử đơn hàng
          </Link>
          <Link
            to="/warranties"
            style={{
              padding: '0.55rem 0.95rem',
              border: '1px solid #cbd5e1',
              borderRadius: '6px',
              background: '#ffffff',
              color: '#0f172a',
              fontSize: '0.85rem',
              fontWeight: 600,
              textDecoration: 'none',
            }}
          >
            Bảo hành sản phẩm
          </Link>
        </div>
      </div>

      {justRegistered && !loadingProfile && !profile.emailVerified && (
        <div
          role="status"
          style={{
            background: '#eff6ff',
            border: '1px solid #bfdbfe',
            color: '#1e40af',
            padding: '0.85rem 1rem',
            borderRadius: '8px',
            marginBottom: '1.25rem',
            fontSize: '0.88rem',
            lineHeight: 1.5,
          }}
        >
          Đăng ký tài khoản thành công! Vui lòng bấm <strong>Gửi mã OTP xác minh</strong> bên dưới để hoàn tất xác thực email <strong>{profile.email}</strong>.
        </div>
      )}

      <div style={{ display: 'flex', flexDirection: 'column', gap: '1.5rem' }}>
        {/* KHỐI 1: THÔNG TIN HỒ SƠ & ĐỊA CHỈ MẶC ĐỊNH */}
        <section style={sectionCardStyle}>
          <div
            style={{
              display: 'flex',
              justifyContent: 'space-between',
              alignItems: 'center',
              flexWrap: 'wrap',
              gap: '0.5rem',
              marginBottom: '1.25rem',
              paddingBottom: '0.85rem',
              borderBottom: '1px solid #e2e8f0',
            }}
          >
            <h2 style={{ fontSize: '1.05rem', fontWeight: 700, margin: 0, color: '#0f172a' }}>
              Thông tin cá nhân & Địa chỉ mặc định
            </h2>
            <span
              style={{
                fontSize: '0.78rem',
                fontWeight: 600,
                padding: '0.25rem 0.65rem',
                borderRadius: '999px',
                background: profile.emailVerified ? '#dcfce7' : '#fef3c7',
                color: profile.emailVerified ? '#166534' : '#92400e',
              }}
            >
              {profile.emailVerified ? 'Email đã xác minh' : 'Email chưa xác minh'}
            </span>
          </div>

          {profileMsg && (
            <div
              role={profileMsg.type === 'error' ? 'alert' : 'status'}
              style={{
                background: profileMsg.type === 'error' ? '#fef2f2' : '#f0fdf4',
                border: `1px solid ${profileMsg.type === 'error' ? '#fecaca' : '#bbf7d0'}`,
                color: profileMsg.type === 'error' ? '#b91c1c' : '#166534',
                padding: '0.65rem 0.85rem',
                borderRadius: '6px',
                marginBottom: '1.1rem',
                fontSize: '0.85rem',
              }}
            >
              {profileMsg.text}
            </div>
          )}

          {loadingProfile ? (
            <p style={{ color: '#64748b', fontSize: '0.9rem' }}>Đang tải thông tin tài khoản...</p>
          ) : (
            <form onSubmit={handleSaveProfile} style={{ display: 'flex', flexDirection: 'column', gap: '1rem' }}>
              <div style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fit, minmax(240px, 1fr))', gap: '1rem' }}>
                <div>
                  <label htmlFor="profile-email" style={labelStyle}>
                    Email đăng nhập
                  </label>
                  <input
                    id="profile-email"
                    type="email"
                    value={profile.email}
                    readOnly
                    style={{ ...inputStyle, background: '#f8fafc', color: '#64748b' }}
                  />
                </div>

                <div>
                  <label htmlFor="profile-fullname" style={labelStyle}>
                    Họ và tên *
                  </label>
                  <input
                    id="profile-fullname"
                    type="text"
                    required
                    maxLength={150}
                    value={profile.fullName}
                    onChange={(e) => setProfile((p) => ({ ...p, fullName: e.target.value }))}
                    style={inputStyle}
                  />
                </div>

                <div>
                  <label htmlFor="profile-phone" style={labelStyle}>
                    Số điện thoại liên hệ
                  </label>
                  <input
                    id="profile-phone"
                    type="tel"
                    maxLength={20}
                    placeholder="0912345678"
                    value={profile.phone}
                    onChange={(e) => setProfile((p) => ({ ...p, phone: e.target.value }))}
                    style={inputStyle}
                  />
                </div>

                <div>
                  <label htmlFor="profile-recipient" style={labelStyle}>
                    Tên người nhận mặc định
                  </label>
                  <input
                    id="profile-recipient"
                    type="text"
                    maxLength={150}
                    placeholder="Để trống sẽ lấy theo Họ và tên"
                    value={profile.recipientName}
                    onChange={(e) => setProfile((p) => ({ ...p, recipientName: e.target.value }))}
                    style={inputStyle}
                  />
                </div>

                <div className="profile-address-fields">
                  <AddressSelect
                    key="profile-province"
                    label="Tỉnh / Thành phố"
                    placeholder="Gõ để tìm Tỉnh / Thành phố"
                    options={provinces}
                    value={profile.province}
                    required={hasAnyProfileAddress}
                    onChange={(value) => setProfile((p) => changeProvince(p, value))}
                  />
                </div>

                <div className="profile-address-fields">
                  <AddressSelect
                    key={`profile-district:${profile.province}`}
                    label="Quận / Huyện"
                    placeholder={selectedProvinceObj ? 'Gõ để tìm Quận / Huyện' : 'Chọn Tỉnh / Thành phố trước'}
                    options={districtOptions}
                    value={profile.district}
                    disabled={!selectedProvinceObj}
                    required={hasAnyProfileAddress}
                    onChange={(value) => setProfile((p) => changeDistrict(p, value))}
                  />
                </div>

                {wardOptions.length > 0 || !selectedDistrictObj ? (
                  <div className="profile-address-fields">
                    <AddressSelect
                      key={`profile-ward:${profile.province}:${profile.district}`}
                      label="Phường / Xã"
                      placeholder={selectedDistrictObj ? 'Gõ để tìm Phường / Xã' : 'Chọn Quận / Huyện trước'}
                      options={wardOptions}
                      value={profile.ward}
                      disabled={!selectedDistrictObj}
                      required={hasAnyProfileAddress}
                      onChange={(value) => setProfile((p) => ({ ...p, ward: value }))}
                    />
                  </div>
                ) : (
                  <div>
                    <label htmlFor="profile-ward" style={labelStyle}>
                      Phường / Xã
                    </label>
                    <input
                      id="profile-ward"
                      type="text"
                      maxLength={100}
                      placeholder="Nhập Phường / Xã"
                      value={profile.ward}
                      onChange={(e) => setProfile((p) => ({ ...p, ward: e.target.value }))}
                      style={inputStyle}
                    />
                  </div>
                )}

                <div>
                  <label htmlFor="profile-address-line" style={labelStyle}>
                    Số nhà, tên đường
                  </label>
                  <input
                    id="profile-address-line"
                    type="text"
                    maxLength={255}
                    placeholder="Số nhà, đường, tòa nhà..."
                    value={profile.addressLine}
                    onChange={(e) => setProfile((p) => ({ ...p, addressLine: e.target.value }))}
                    style={inputStyle}
                  />
                </div>
              </div>

              <div style={{ display: 'flex', justifyContent: 'flex-end', marginTop: '0.4rem' }}>
                <button type="submit" disabled={savingProfile} style={primaryBtnStyle(savingProfile)}>
                  {savingProfile ? 'Đang lưu...' : 'Lưu thông tin hồ sơ'}
                </button>
              </div>
            </form>
          )}

          {/* KHU VỰC XÁC MINH EMAIL TÀI KHOẢN */}
          {!loadingProfile && !profile.emailVerified && (
            <div
              style={{
                marginTop: '1.35rem',
                paddingTop: '1.25rem',
                borderTop: '1px dashed #cbd5e1',
              }}
            >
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
                  <strong style={{ fontSize: '0.9rem', color: '#0f172a', display: 'block' }}>
                    Xác minh email tài khoản
                  </strong>
                  <span style={{ fontSize: '0.82rem', color: '#64748b' }}>
                    Nhận mã OTP 6 chữ số gửi tới <strong>{profile.email || 'email tài khoản'}</strong> để xác thực chủ sở hữu.
                  </span>
                </div>
                <button
                  type="button"
                  disabled={otpBusy || otpCooldown > 0 || !profile.email.trim()}
                  onClick={handleSendEmailOtp}
                  style={{
                    padding: '0.55rem 0.95rem',
                    borderRadius: '6px',
                    border: '1px solid #2563eb',
                    background: '#eff6ff',
                    color: '#1d4ed8',
                    fontWeight: 600,
                    fontSize: '0.84rem',
                    cursor: otpBusy || otpCooldown > 0 || !profile.email.trim() ? 'not-allowed' : 'pointer',
                    opacity: otpBusy || otpCooldown > 0 || !profile.email.trim() ? 0.65 : 1,
                  }}
                >
                  {otpCooldown > 0 ? `Gửi lại sau ${otpCooldown}s` : 'Gửi mã OTP xác minh'}
                </button>
              </div>

              {otpMsg && (
                <div
                  role={otpMsg.type === 'error' ? 'alert' : 'status'}
                  style={{
                    marginTop: '0.85rem',
                    background: otpMsg.type === 'error' ? '#fef2f2' : '#f0fdf4',
                    border: `1px solid ${otpMsg.type === 'error' ? '#fecaca' : '#bbf7d0'}`,
                    color: otpMsg.type === 'error' ? '#b91c1c' : '#166534',
                    padding: '0.6rem 0.85rem',
                    borderRadius: '6px',
                    fontSize: '0.84rem',
                  }}
                >
                  {otpMsg.text}
                </div>
              )}

              {otpBoxOpen && (
                <form
                  onSubmit={handleVerifyEmailOtp}
                  style={{
                    display: 'flex',
                    gap: '0.75rem',
                    alignItems: 'center',
                    flexWrap: 'wrap',
                    marginTop: '0.85rem',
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
                    style={{
                      ...inputStyle,
                      width: '200px',
                      letterSpacing: '0.2rem',
                      fontWeight: 600,
                    }}
                  />
                  <button type="submit" disabled={otpBusy} style={primaryBtnStyle(otpBusy)}>
                    {otpBusy ? 'Đang kiểm tra...' : 'Xác nhận mã'}
                  </button>
                </form>
              )}
            </div>
          )}

          {otpMsg && profile.emailVerified && (
            <div
              role="status"
              style={{
                marginTop: '1rem',
                background: '#f0fdf4',
                border: '1px solid #bbf7d0',
                color: '#166534',
                padding: '0.6rem 0.85rem',
                borderRadius: '6px',
                fontSize: '0.84rem',
              }}
            >
              {otpMsg.text}
            </div>
          )}
        </section>

        {/* KHỐI 2: SỔ ĐỊA CHỈ NHẬN HÀNG ĐÃ LƯU */}
        <section style={sectionCardStyle}>
          <div
            style={{
              display: 'flex',
              justifyContent: 'space-between',
              alignItems: 'center',
              flexWrap: 'wrap',
              gap: '0.75rem',
              marginBottom: '1.1rem',
              paddingBottom: '0.85rem',
              borderBottom: '1px solid #e2e8f0',
            }}
          >
            <div>
              <h2 style={{ fontSize: '1.05rem', fontWeight: 700, margin: 0, color: '#0f172a' }}>
                Sổ địa chỉ nhận hàng
              </h2>
              <p style={{ margin: '0.25rem 0 0', fontSize: '0.82rem', color: '#64748b' }}>
                Lưu nhiều địa chỉ (Nhà riêng, Công ty...) để chọn nhanh hoặc chỉnh sửa khi đặt hàng.
              </p>
            </div>
            {!addressFormOpen && (
              <button
                type="button"
                onClick={openCreateAddress}
                style={{
                  padding: '0.52rem 0.95rem',
                  borderRadius: '6px',
                  border: '1px solid #2563eb',
                  background: '#eff6ff',
                  color: '#1d4ed8',
                  fontWeight: 600,
                  fontSize: '0.84rem',
                  cursor: 'pointer',
                }}
              >
                + Thêm địa chỉ mới
              </button>
            )}
          </div>

          {addressMsg && (
            <div
              role={addressMsg.type === 'error' ? 'alert' : 'status'}
              style={{
                background: addressMsg.type === 'error' ? '#fef2f2' : '#f0fdf4',
                border: `1px solid ${addressMsg.type === 'error' ? '#fecaca' : '#bbf7d0'}`,
                color: addressMsg.type === 'error' ? '#b91c1c' : '#166534',
                padding: '0.65rem 0.85rem',
                borderRadius: '6px',
                marginBottom: '1rem',
                fontSize: '0.85rem',
              }}
            >
              {addressMsg.text}
            </div>
          )}

          {addressFormOpen && (
            <form
              onSubmit={handleSaveAddressBook}
              style={{
                marginBottom: '1.25rem',
                padding: '1.15rem',
                borderRadius: '8px',
                background: '#f8fafc',
                border: '1px solid #cbd5e1',
                display: 'flex',
                flexDirection: 'column',
                gap: '0.9rem',
              }}
            >
              <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center' }}>
                <strong style={{ fontSize: '0.95rem', color: '#0f172a' }}>
                  {editingAddressId ? 'Chỉnh sửa địa chỉ nhận hàng' : 'Thêm địa chỉ nhận hàng mới'}
                </strong>
                <button
                  type="button"
                  onClick={() => {
                    setAddressFormOpen(false)
                    setEditingAddressId(null)
                  }}
                  style={{
                    background: 'transparent',
                    border: 'none',
                    color: '#64748b',
                    fontSize: '0.84rem',
                    cursor: 'pointer',
                    fontWeight: 600,
                  }}
                >
                  Đóng
                </button>
              </div>

              <div style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fit, minmax(220px, 1fr))', gap: '0.85rem' }}>
                <div>
                  <label htmlFor="addr-label" style={labelStyle}>
                    Tên gợi nhớ
                  </label>
                  <input
                    id="addr-label"
                    type="text"
                    maxLength={60}
                    placeholder="VD: Nhà riêng, Văn phòng"
                    value={addressForm.label}
                    onChange={(e) => setAddressForm((f) => ({ ...f, label: e.target.value }))}
                    style={inputStyle}
                  />
                </div>

                <div>
                  <label htmlFor="addr-recipient" style={labelStyle}>
                    Tên người nhận *
                  </label>
                  <input
                    id="addr-recipient"
                    type="text"
                    required
                    minLength={2}
                    maxLength={100}
                    value={addressForm.recipientName}
                    onChange={(e) => setAddressForm((f) => ({ ...f, recipientName: e.target.value }))}
                    style={inputStyle}
                  />
                </div>

                <div>
                  <label htmlFor="addr-phone" style={labelStyle}>
                    Số điện thoại nhận hàng *
                  </label>
                  <input
                    id="addr-phone"
                    type="tel"
                    required
                    maxLength={20}
                    placeholder="0912345678"
                    value={addressForm.phone}
                    onChange={(e) => setAddressForm((f) => ({ ...f, phone: e.target.value }))}
                    style={inputStyle}
                  />
                </div>

                <div className="profile-address-fields">
                  <AddressSelect
                    key="addr-form-province"
                    label="Tỉnh / Thành phố"
                    placeholder="Gõ để tìm Tỉnh / Thành phố"
                    options={provinces}
                    value={addressForm.province}
                    required
                    onChange={(value) => setAddressForm((f) => changeProvince(f, value))}
                  />
                </div>

                <div className="profile-address-fields">
                  <AddressSelect
                    key={`addr-form-district:${addressForm.province}`}
                    label="Quận / Huyện"
                    placeholder={formProvinceObj ? 'Gõ để tìm Quận / Huyện' : 'Chọn Tỉnh / Thành phố trước'}
                    options={formDistrictOptions}
                    value={addressForm.district}
                    disabled={!formProvinceObj}
                    required
                    onChange={(value) => setAddressForm((f) => changeDistrict(f, value))}
                  />
                </div>

                {formWardOptions.length > 0 || !formDistrictObj ? (
                  <div className="profile-address-fields">
                    <AddressSelect
                      key={`addr-form-ward:${addressForm.province}:${addressForm.district}`}
                      label="Phường / Xã"
                      placeholder={formDistrictObj ? 'Gõ để tìm Phường / Xã' : 'Chọn Quận / Huyện trước'}
                      options={formWardOptions}
                      value={addressForm.ward}
                      disabled={!formDistrictObj}
                      required
                      onChange={(value) => setAddressForm((f) => ({ ...f, ward: value }))}
                    />
                  </div>
                ) : (
                  <div>
                    <label htmlFor="addr-ward" style={labelStyle}>
                      Phường / Xã *
                    </label>
                    <input
                      id="addr-ward"
                      type="text"
                      required
                      maxLength={100}
                      value={addressForm.ward}
                      onChange={(e) => setAddressForm((f) => ({ ...f, ward: e.target.value }))}
                      style={inputStyle}
                    />
                  </div>
                )}

                <div style={{ gridColumn: '1 / -1' }}>
                  <label htmlFor="addr-line" style={labelStyle}>
                    Số nhà, tên đường *
                  </label>
                  <input
                    id="addr-line"
                    type="text"
                    required
                    minLength={2}
                    maxLength={255}
                    placeholder="Số nhà, đường, tòa nhà..."
                    value={addressForm.addressLine}
                    onChange={(e) => setAddressForm((f) => ({ ...f, addressLine: e.target.value }))}
                    style={inputStyle}
                  />
                </div>
              </div>

              <label
                style={{
                  display: 'inline-flex',
                  alignItems: 'center',
                  gap: '0.5rem',
                  fontSize: '0.86rem',
                  color: '#334155',
                  fontWeight: 600,
                  cursor: 'pointer',
                }}
              >
                <input
                  type="checkbox"
                  checked={addressForm.isDefault}
                  onChange={(e) => setAddressForm((f) => ({ ...f, isDefault: e.target.checked }))}
                />
                Đặt làm địa chỉ nhận hàng mặc định
              </label>

              <div style={{ display: 'flex', justifyContent: 'flex-end', gap: '0.6rem' }}>
                <button
                  type="button"
                  onClick={() => {
                    setAddressFormOpen(false)
                    setEditingAddressId(null)
                  }}
                  style={{
                    padding: '0.6rem 1rem',
                    borderRadius: '6px',
                    border: '1px solid #cbd5e1',
                    background: '#ffffff',
                    color: '#475569',
                    fontWeight: 600,
                    fontSize: '0.85rem',
                    cursor: 'pointer',
                  }}
                >
                  Hủy
                </button>
                <button type="submit" disabled={addressBusy} style={primaryBtnStyle(addressBusy)}>
                  {addressBusy ? 'Đang lưu...' : editingAddressId ? 'Cập nhật địa chỉ' : 'Lưu địa chỉ'}
                </button>
              </div>
            </form>
          )}

          {loadingAddresses ? (
            <p style={{ color: '#64748b', fontSize: '0.88rem', margin: 0 }}>Đang tải sổ địa chỉ...</p>
          ) : addresses.length === 0 ? (
            <p style={{ color: '#64748b', fontSize: '0.88rem', margin: 0 }}>
              Bạn chưa có địa chỉ đã lưu nào. Hãy bấm <strong>+ Thêm địa chỉ mới</strong> hoặc điền đầy đủ địa chỉ mặc định ở trên rồi bấm Lưu.
            </p>
          ) : (
            <div style={{ display: 'flex', flexDirection: 'column', gap: '0.75rem' }}>
              {addresses.map((addr) => (
                <div
                  key={addr.id}
                  style={{
                    display: 'flex',
                    justifyContent: 'space-between',
                    alignItems: 'flex-start',
                    flexWrap: 'wrap',
                    gap: '0.75rem',
                    padding: '0.95rem 1.05rem',
                    borderRadius: '8px',
                    border: addr.isDefault ? '1.5px solid #2563eb' : '1px solid #e2e8f0',
                    background: addr.isDefault ? '#f8fbff' : '#ffffff',
                  }}
                >
                  <div style={{ flex: '1 1 280px' }}>
                    <div style={{ display: 'flex', alignItems: 'center', gap: '0.5rem', flexWrap: 'wrap', marginBottom: '0.25rem' }}>
                      <strong style={{ fontSize: '0.92rem', color: '#0f172a' }}>
                        {addr.label || 'Địa chỉ giao hàng'}
                      </strong>
                      {addr.isDefault && (
                        <span
                          style={{
                            fontSize: '0.72rem',
                            fontWeight: 700,
                            padding: '0.15rem 0.5rem',
                            borderRadius: '999px',
                            background: '#dcfce7',
                            color: '#166534',
                          }}
                        >
                          Mặc định
                        </span>
                      )}
                    </div>
                    <div style={{ fontSize: '0.86rem', color: '#334155', fontWeight: 600 }}>
                      {addr.recipientName} · {addr.phone}
                    </div>
                    <div style={{ fontSize: '0.84rem', color: '#64748b', marginTop: '0.2rem' }}>
                      {formatFullAddress(addr)}
                    </div>
                  </div>

                  <div style={{ display: 'flex', alignItems: 'center', gap: '0.45rem', flexWrap: 'wrap' }}>
                    {!addr.isDefault && (
                      <button
                        type="button"
                        disabled={addressBusy}
                        onClick={() => handleSetDefaultAddress(addr.id)}
                        style={{
                          padding: '0.4rem 0.72rem',
                          borderRadius: '6px',
                          border: '1px solid #2563eb',
                          background: '#ffffff',
                          color: '#2563eb',
                          fontSize: '0.8rem',
                          fontWeight: 600,
                          cursor: 'pointer',
                        }}
                      >
                        Đặt mặc định
                      </button>
                    )}
                    <button
                      type="button"
                      disabled={addressBusy}
                      onClick={() => openEditAddress(addr)}
                      style={{
                        padding: '0.4rem 0.72rem',
                        borderRadius: '6px',
                        border: '1px solid #cbd5e1',
                        background: '#ffffff',
                        color: '#334155',
                        fontSize: '0.8rem',
                        fontWeight: 600,
                        cursor: 'pointer',
                      }}
                    >
                      Sửa
                    </button>
                    {confirmDeleteId === addr.id ? (
                      <>
                        <button
                          type="button"
                          disabled={addressBusy}
                          onClick={() => handleDeleteAddress(addr.id)}
                          style={{
                            padding: '0.4rem 0.72rem',
                            borderRadius: '6px',
                            border: '1px solid #dc2626',
                            background: '#dc2626',
                            color: '#ffffff',
                            fontSize: '0.8rem',
                            fontWeight: 600,
                            cursor: 'pointer',
                          }}
                        >
                          Xác nhận xóa
                        </button>
                        <button
                          type="button"
                          disabled={addressBusy}
                          onClick={() => setConfirmDeleteId(null)}
                          style={{
                            padding: '0.4rem 0.6rem',
                            borderRadius: '6px',
                            border: '1px solid #cbd5e1',
                            background: '#ffffff',
                            color: '#64748b',
                            fontSize: '0.8rem',
                            cursor: 'pointer',
                          }}
                        >
                          Hủy
                        </button>
                      </>
                    ) : (
                      <button
                        type="button"
                        disabled={addressBusy}
                        onClick={() => setConfirmDeleteId(addr.id)}
                        style={{
                          padding: '0.4rem 0.72rem',
                          borderRadius: '6px',
                          border: '1px solid #fecaca',
                          background: '#fef2f2',
                          color: '#b91c1c',
                          fontSize: '0.8rem',
                          fontWeight: 600,
                          cursor: 'pointer',
                        }}
                      >
                        Xóa
                      </button>
                    )}
                  </div>
                </div>
              ))}
            </div>
          )}
        </section>

        {/* KHỐI 3: ĐỔI MẬT KHẨU */}
        <section style={sectionCardStyle}>
          <h2
            style={{
              fontSize: '1.05rem',
              fontWeight: 700,
              margin: '0 0 1.25rem',
              paddingBottom: '0.85rem',
              borderBottom: '1px solid #e2e8f0',
              color: '#0f172a',
            }}
          >
            Đổi mật khẩu bảo mật
          </h2>

          {passwordMsg && (
            <div
              role={passwordMsg.type === 'error' ? 'alert' : 'status'}
              style={{
                background: passwordMsg.type === 'error' ? '#fef2f2' : '#f0fdf4',
                border: `1px solid ${passwordMsg.type === 'error' ? '#fecaca' : '#bbf7d0'}`,
                color: passwordMsg.type === 'error' ? '#b91c1c' : '#166534',
                padding: '0.65rem 0.85rem',
                borderRadius: '6px',
                marginBottom: '1.1rem',
                fontSize: '0.85rem',
              }}
            >
              {passwordMsg.text}
            </div>
          )}

          <form onSubmit={handleChangePassword} style={{ display: 'flex', flexDirection: 'column', gap: '1rem' }}>
            <div style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fit, minmax(220px, 1fr))', gap: '1rem' }}>
              <div>
                <label htmlFor="current-password" style={labelStyle}>
                  Mật khẩu hiện tại *
                </label>
                <input
                  id="current-password"
                  type="password"
                  required
                  autoComplete="current-password"
                  value={passwords.currentPassword}
                  onChange={(e) => setPasswords((p) => ({ ...p, currentPassword: e.target.value }))}
                  style={inputStyle}
                />
              </div>

              <div>
                <label htmlFor="new-password" style={labelStyle}>
                  Mật khẩu mới *
                </label>
                <input
                  id="new-password"
                  type="password"
                  required
                  autoComplete="new-password"
                  placeholder="Tối thiểu 6 ký tự"
                  value={passwords.newPassword}
                  onChange={(e) => setPasswords((p) => ({ ...p, newPassword: e.target.value }))}
                  style={inputStyle}
                />
              </div>

              <div>
                <label htmlFor="confirm-new-password" style={labelStyle}>
                  Xác nhận mật khẩu mới *
                </label>
                <input
                  id="confirm-new-password"
                  type="password"
                  required
                  autoComplete="new-password"
                  value={passwords.confirmPassword}
                  onChange={(e) => setPasswords((p) => ({ ...p, confirmPassword: e.target.value }))}
                  style={inputStyle}
                />
              </div>
            </div>

            <div style={{ display: 'flex', justifyContent: 'flex-end', marginTop: '0.25rem' }}>
              <button type="submit" disabled={savingPassword} style={primaryBtnStyle(savingPassword)}>
                {savingPassword ? 'Đang cập nhật...' : 'Đổi mật khẩu'}
              </button>
            </div>
          </form>
        </section>
      </div>
    </div>
  )
}

