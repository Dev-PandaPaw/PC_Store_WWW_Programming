import React, { useMemo } from 'react'
import AddressSelect from '../AddressSelect'
import provinces from '../../data/vietnamDistricts.json'
import wardsByDistrict from '../../data/vietnamWards.json'
import { changeDistrict, changeProvince, formatFullAddress, selectedAddress } from '../../utils/addresses'

export default function AccountAddressesSection({
  addresses,
  loadingAddresses,
  addressMsg,
  addressFormOpen,
  setAddressFormOpen,
  editingAddressId,
  setEditingAddressId,
  addressForm,
  setAddressForm,
  addressBusy,
  confirmDeleteId,
  setConfirmDeleteId,
  onOpenCreateAddress,
  onOpenEditAddress,
  onSaveAddressBook,
  onSetDefaultAddress,
  onDeleteAddress,
}) {
  const formProvinceObj = useMemo(
    () => selectedAddress(provinces, addressForm.province),
    [addressForm.province],
  )
  const formDistrictOptions = formProvinceObj?.districts || []
  const formDistrictObj = useMemo(
    () => (formProvinceObj ? selectedAddress(formDistrictOptions, addressForm.district) : undefined),
    [formProvinceObj, formDistrictOptions, addressForm.district],
  )
  const formWardOptions = formDistrictObj ? (wardsByDistrict[formDistrictObj.code] || []) : []

  return (
    <div className="account-card">
      <div className="account-card__header">
        <div>
          <h1 className="account-card__title">Sổ địa chỉ nhận hàng</h1>
          <p className="account-card__subtitle">
            Lưu nhiều địa chỉ (Nhà riêng, Công ty...) và chọn địa chỉ mặc định khi đặt hàng.
          </p>
        </div>

        {!addressFormOpen && (
          <button
            type="button"
            onClick={onOpenCreateAddress}
            className="account-btn account-btn--soft"
          >
            + Thêm địa chỉ mới
          </button>
        )}
      </div>

      {addressMsg && (
        <div
          role={addressMsg.type === 'error' ? 'alert' : 'status'}
          className={`account-alert ${addressMsg.type === 'error' ? 'account-alert--error' : 'account-alert--success'}`}
        >
          {addressMsg.text}
        </div>
      )}

      {addressFormOpen && (
        <form
          onSubmit={onSaveAddressBook}
          style={{
            marginBottom: '1.35rem',
            padding: '1.2rem',
            borderRadius: '10px',
            background: '#f8fafc',
            border: '1px solid #cbd5e1',
            display: 'flex',
            flexDirection: 'column',
            gap: '0.95rem',
          }}
        >
          <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center' }}>
            <strong style={{ fontSize: '0.96rem', color: '#0f172a' }}>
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

          <div className="account-form__grid">
            <div>
              <label htmlFor="addr-label" className="account-field__label">
                Tên gợi nhớ
              </label>
              <input
                id="addr-label"
                type="text"
                maxLength={60}
                placeholder="VD: Nhà riêng, Văn phòng"
                value={addressForm.label}
                onChange={(e) => setAddressForm((f) => ({ ...f, label: e.target.value }))}
                className="account-field__input"
              />
            </div>

            <div>
              <label htmlFor="addr-recipient" className="account-field__label">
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
                className="account-field__input"
              />
            </div>

            <div>
              <label htmlFor="addr-phone" className="account-field__label">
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
                className="account-field__input"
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
                <label htmlFor="addr-ward" className="account-field__label">
                  Phường / Xã *
                </label>
                <input
                  id="addr-ward"
                  type="text"
                  required
                  maxLength={100}
                  value={addressForm.ward}
                  onChange={(e) => setAddressForm((f) => ({ ...f, ward: e.target.value }))}
                  className="account-field__input"
                />
              </div>
            )}

            <div className="account-form__full">
              <label htmlFor="addr-line" className="account-field__label">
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
                className="account-field__input"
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

          <div className="account-form__actions">
            <button
              type="button"
              onClick={() => {
                setAddressFormOpen(false)
                setEditingAddressId(null)
              }}
              className="account-btn account-btn--outline"
            >
              Hủy
            </button>
            <button type="submit" disabled={addressBusy} className="account-btn account-btn--primary">
              {addressBusy ? 'Đang lưu...' : editingAddressId ? 'Cập nhật địa chỉ' : 'Lưu địa chỉ'}
            </button>
          </div>
        </form>
      )}

      {loadingAddresses ? (
        <p style={{ color: '#64748b', fontSize: '0.9rem', margin: 0 }}>Đang tải sổ địa chỉ...</p>
      ) : addresses.length === 0 ? (
        <p style={{ color: '#64748b', fontSize: '0.9rem', margin: 0 }}>
          Bạn chưa có địa chỉ đã lưu nào. Hãy bấm <strong>+ Thêm địa chỉ mới</strong> để tạo địa chỉ giao hàng mặc định.
        </p>
      ) : (
        <div style={{ display: 'flex', flexDirection: 'column', gap: '0.8rem' }}>
          {addresses.map((addr) => (
            <div
              key={addr.id}
              style={{
                display: 'flex',
                justifyContent: 'space-between',
                alignItems: 'flex-start',
                flexWrap: 'wrap',
                gap: '0.75rem',
                padding: '1rem 1.1rem',
                borderRadius: '10px',
                border: addr.isDefault ? '1.5px solid #2563eb' : '1px solid #e2e8f0',
                background: addr.isDefault ? '#f8fbff' : '#ffffff',
              }}
            >
              <div style={{ flex: '1 1 280px' }}>
                <div style={{ display: 'flex', alignItems: 'center', gap: '0.5rem', flexWrap: 'wrap', marginBottom: '0.25rem' }}>
                  <strong style={{ fontSize: '0.94rem', color: '#0f172a' }}>
                    {addr.label || 'Địa chỉ giao hàng'}
                  </strong>
                  {addr.isDefault && (
                    <span
                      style={{
                        fontSize: '0.72rem',
                        fontWeight: 700,
                        padding: '0.15rem 0.55rem',
                        borderRadius: '999px',
                        background: '#dcfce7',
                        color: '#166534',
                      }}
                    >
                      Mặc định
                    </span>
                  )}
                </div>
                <div style={{ fontSize: '0.87rem', color: '#334155', fontWeight: 600 }}>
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
                    onClick={() => onSetDefaultAddress(addr.id)}
                    style={{
                      padding: '0.42rem 0.75rem',
                      borderRadius: '7px',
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
                  onClick={() => onOpenEditAddress(addr)}
                  style={{
                    padding: '0.42rem 0.75rem',
                    borderRadius: '7px',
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
                      onClick={() => onDeleteAddress(addr.id)}
                      style={{
                        padding: '0.42rem 0.75rem',
                        borderRadius: '7px',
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
                        padding: '0.42rem 0.65rem',
                        borderRadius: '7px',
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
                      padding: '0.42rem 0.75rem',
                      borderRadius: '7px',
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
    </div>
  )
}
