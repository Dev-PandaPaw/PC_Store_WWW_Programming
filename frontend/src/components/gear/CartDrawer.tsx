import React, { useEffect, useId, useRef, useState } from 'react'
import { ArrowRight, Package, ShoppingBag, Trash2, X } from 'lucide-react'
import CartQuantity from '../CartQuantity'
import CartPackDetails from '../CartPackDetails'
import CheckoutLoginDialog from '../CheckoutLoginDialog'
import useCartCheckout from '../../hooks/useCartCheckout'
import { useCart } from '../../contexts/cartContextStore'
import { formatVND } from '../../utils/cart'
import { cartRows, hasUnavailableSelection } from '../../utils/cartPacks'
import { calculateSelectedPreview } from '../../utils/checkout'
import './CartDrawer.css'

export function CartDrawer({ addedProductId, onClose }: { addedProductId: string; onClose: () => void }) {
  const { items, packs, ready, syncing, setQuantity, removeItem, removePack,
    notice, dismissNotice, canRetryAdd, retryLastAdd, refresh } = useCart()
  const { authLoading, loginRequired, startCheckout, confirmLogin, dismissLogin } = useCartCheckout(onClose)
  const [selectedIds, setSelectedIds] = useState([addedProductId])
  const panel = useRef<HTMLDialogElement>(null)
  const titleId = useId()
  const rows = cartRows(items, packs).sort((a, b) => Number(b.id === addedProductId) - Number(a.id === addedProductId))
  const selectableIds = rows.filter(item => item.purchasable !== false && item.availableQuantity !== 0)
    .map(item => item.id)
  const allSelected = selectableIds.length > 0 && selectableIds.every(id => selectedIds.includes(id))
  const { selectedItems, selectedSubtotal, selectedQuantity } = calculateSelectedPreview(rows, selectedIds)
  const unavailableSelection = hasUnavailableSelection(selectedItems)

  useEffect(() => {
    const dialog = panel.current
    if (!dialog) return
    const previousOverflow = document.body.style.overflow
    document.body.style.overflow = 'hidden'
    if (!dialog.open) dialog.showModal()
    return () => { document.body.style.overflow = previousOverflow }
  }, [])

  const close = () => panel.current?.close()
  const toggleItem = (id: string) => setSelectedIds(current =>
    current.includes(id) ? current.filter(itemId => itemId !== id) : [...current, id])

  return (
    <>
      <dialog
        ref={panel}
        className="cart-drawer"
        aria-labelledby={titleId}
        onClose={onClose}
        onClick={event => {
          if (event.target !== event.currentTarget) return
          const bounds = event.currentTarget.getBoundingClientRect()
          if (event.clientX < bounds.left || event.clientX > bounds.right ||
              event.clientY < bounds.top || event.clientY > bounds.bottom) close()
        }}
      >
        <div className="cart-drawer__panel">
          <header className="cart-drawer__header">
            <span className="cart-drawer__header-icon"><ShoppingBag size={22} aria-hidden="true" /></span>
            <div>
              <h2 id={titleId}>Giỏ hàng</h2>
              {ready && <p>{rows.length} mặt hàng</p>}
            </div>
            <button type="button" className="cart-drawer__icon-button cart-drawer__close"
              aria-label="Đóng giỏ hàng" onClick={close}>
              <X size={22} />
            </button>
          </header>

          {ready && rows.length > 0 && (
            <label className="cart-drawer__select-all">
              <input type="checkbox" checked={allSelected} disabled={selectableIds.length === 0}
                onChange={() => setSelectedIds(allSelected ? [] : selectableIds)} />
              Chọn tất cả mặt hàng khả dụng
            </label>
          )}
          <div className="cart-drawer__body">
            {notice && (
              <div className="cart-drawer__error" role="alert">
                <p>{notice}</p>
                <div>
                  <button type="button" onClick={canRetryAdd ? retryLastAdd : refresh}>
                    {canRetryAdd ? 'Thử lại thao tác thêm' : 'Tải lại giỏ'}
                  </button>
                  <button type="button" onClick={dismissNotice}>Đóng thông báo</button>
                </div>
              </div>
            )}
            {!ready && !notice && <p className="cart-drawer__empty" role="status">Đang tải giỏ hàng…</p>}
            {ready && rows.length === 0 && (
              <div className="cart-drawer__empty">
                <ShoppingBag size={30} aria-hidden="true" />
                <p>Giỏ hàng đang trống</p>
                <button type="button" onClick={close}>Tiếp tục mua sắm</button>
              </div>
            )}
            {ready && rows.length > 0 && (
              <ul className="cart-drawer__items">
                {rows.map(item => {
                  const selected = selectedIds.includes(item.id)
                  const unavailable = item.purchasable === false || item.availableQuantity === 0
                  return (
                    <li key={item.id} className="cart-drawer__item">
                      <input type="checkbox" checked={selected} disabled={unavailable && !selected}
                        aria-label={`Chọn mua ${item.name}`} onChange={() => toggleItem(item.id)} />
                      <span className="cart-drawer__thumb">
                        {item.image
                          ? <img src={item.image} alt="" decoding="async" loading="lazy" />
                          : <Package size={25} aria-hidden="true" />}
                      </span>
                      <div className="cart-drawer__item-content">
                        <div className="cart-drawer__item-heading">
                          <h3 title={item.name}>{item.name}</h3>
                          <button type="button" className="cart-drawer__icon-button cart-drawer__remove"
                            onClick={() => item.packId ? removePack(item.packId) : removeItem(item.id)}
                            aria-label={`Xóa ${item.name}`}>
                            <Trash2 size={16} />
                          </button>
                        </div>
                        {unavailable && <p className="cart-drawer__unavailable">Sản phẩm không khả dụng</p>}
                        <div className="cart-drawer__item-controls">
                          {!item.packId && <CartQuantity {...item} onUpdate={setQuantity} />}
                          <strong className="cart-drawer__price">{formatVND(item.price * item.quantity)}</strong>
                        </div>
                        {item.packId && <CartPackDetails pack={item} />}
                      </div>
                    </li>
                  )
                })}
              </ul>
            )}
          </div>

          {ready && rows.length > 0 && (
            <footer className="cart-drawer__footer">
              <div className="cart-drawer__subtotal" aria-live="polite">
                <div><span>Tạm tính</span><small>{selectedItems.length} mặt hàng đã chọn</small></div>
                <strong>{formatVND(selectedSubtotal)}</strong>
              </div>
              {unavailableSelection && (
                <p className="cart-drawer__unavailable" role="status">Kiểm tra lại tồn kho của các mặt hàng đã chọn.</p>
              )}
              <button type="button" className="cart-drawer__buy"
                disabled={selectedItems.length === 0 || unavailableSelection || syncing || authLoading}
                onClick={() => startCheckout(selectedItems)}>
                Mua hàng ({selectedQuantity}) <ArrowRight size={18} aria-hidden="true" />
              </button>
              <button type="button" className="cart-drawer__continue" onClick={close}>Tiếp tục mua sắm</button>
            </footer>
          )}
        </div>
      </dialog>
      {loginRequired && <CheckoutLoginDialog onClose={dismissLogin} onConfirm={confirmLogin} />}
    </>
  )
}
