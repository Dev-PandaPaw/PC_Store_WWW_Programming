import React, { useEffect, useState } from 'react'
import { Navigate, useLocation, useSearchParams } from 'react-router-dom'
import AccountLayout from '../components/AccountLayout'
import AccountOverviewSection from '../components/account/AccountOverviewSection'
import AccountInfoSection from '../components/account/AccountInfoSection'
import AccountAddressesSection from '../components/account/AccountAddressesSection'
import { useAuth } from '../contexts/authContextStore'
import provinces from '../data/vietnamDistricts.json'
import wardsByDistrict from '../data/vietnamWards.json'
import { resolveWardName, selectedAddress } from '../utils/addresses'
import {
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

const PROFILE_TABS = new Set(['overview', 'info', 'addresses'])

const EMPTY_ADDRESS_FORM = {
  label: '',
  recipientName: '',
  phone: '',
  province: '',
  district: '',
  ward: '',
  addressLine: '',
  isDefault: false,
}

export default function ProfilePage() {
  const { user, updateCachedUser } = useAuth()
  const location = useLocation()
  const [searchParams] = useSearchParams()
  const justRegistered = Boolean(location.state?.justRegistered)

  const requestedTab = searchParams.get('tab')
  const activeTab = PROFILE_TABS.has(requestedTab)
    ? requestedTab
    : justRegistered
      ? 'info'
      : 'overview'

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
  const [addresses, setAddresses] = useState([])
  const [loadingAddresses, setLoadingAddresses] = useState(true)
  const [addressMsg, setAddressMsg] = useState(null)
  const [addressFormOpen, setAddressFormOpen] = useState(false)
  const [editingAddressId, setEditingAddressId] = useState(null)
  const [addressForm, setAddressForm] = useState(EMPTY_ADDRESS_FORM)
  const [addressBusy, setAddressBusy] = useState(false)
  const [confirmDeleteId, setConfirmDeleteId] = useState(null)

  // Xác minh email OTP
  const [otpBoxOpen, setOtpBoxOpen] = useState(false)
  const [emailOtp, setEmailOtp] = useState('')
  const [otpCooldown, setOtpCooldown] = useState(0)
  const [otpBusy, setOtpBusy] = useState(false)
  const [otpMsg, setOtpMsg] = useState(null)

  useEffect(() => {
    const titles = {
      overview: 'Tổng quan tài khoản | PixelCore',
      info: 'Thông tin cá nhân | PixelCore',
      addresses: 'Sổ địa chỉ nhận hàng | PixelCore',
    }
    document.title = titles[activeTab] || 'Hồ sơ tài khoản | PixelCore'
    return () => {
      document.title = 'PixelCore - Cửa Hàng PC & Linh Kiện'
    }
  }, [activeTab])

  useEffect(() => {
    setProfileMsg(null)
    setAddressMsg(null)
  }, [activeTab])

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
      ...EMPTY_ADDRESS_FORM,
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
      setAddressForm(EMPTY_ADDRESS_FORM)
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
    if (savingProfile) return false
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

      setProfileMsg({ type: 'success', text: 'Cập nhật thông tin cá nhân thành công.' })
      return true
    } catch (err) {
      setProfileMsg({ type: 'error', text: extractIdentityError(err, 'Không thể lưu hồ sơ.') })
      return false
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

  if (requestedTab === 'security') {
    return <Navigate to="/account/change-password" replace />
  }

  return (
    <AccountLayout activeSection={activeTab}>
      {activeTab === 'overview' && (
        <AccountOverviewSection
          profile={profile}
          addresses={addresses}
          loadingProfile={loadingProfile}
          loadingAddresses={loadingAddresses}
        />
      )}

      {activeTab === 'info' && (
        <AccountInfoSection
          profile={profile}
          setProfile={setProfile}
          loadingProfile={loadingProfile}
          justRegistered={justRegistered}
          profileMsg={profileMsg}
          setProfileMsg={setProfileMsg}
          savingProfile={savingProfile}
          onSaveProfile={handleSaveProfile}
          otpBoxOpen={otpBoxOpen}
          emailOtp={emailOtp}
          setEmailOtp={setEmailOtp}
          otpCooldown={otpCooldown}
          otpBusy={otpBusy}
          otpMsg={otpMsg}
          onSendEmailOtp={handleSendEmailOtp}
          onVerifyEmailOtp={handleVerifyEmailOtp}
        />
      )}

      {activeTab === 'addresses' && (
        <AccountAddressesSection
          addresses={addresses}
          loadingAddresses={loadingAddresses}
          addressMsg={addressMsg}
          addressFormOpen={addressFormOpen}
          setAddressFormOpen={setAddressFormOpen}
          editingAddressId={editingAddressId}
          setEditingAddressId={setEditingAddressId}
          addressForm={addressForm}
          setAddressForm={setAddressForm}
          addressBusy={addressBusy}
          confirmDeleteId={confirmDeleteId}
          setConfirmDeleteId={setConfirmDeleteId}
          onOpenCreateAddress={openCreateAddress}
          onOpenEditAddress={openEditAddress}
          onSaveAddressBook={handleSaveAddressBook}
          onSetDefaultAddress={handleSetDefaultAddress}
          onDeleteAddress={handleDeleteAddress}
        />
      )}
    </AccountLayout>
  )
}
