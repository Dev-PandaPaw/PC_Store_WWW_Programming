import React, { useEffect, useId, useRef } from 'react'
import { ArrowRight } from 'lucide-react'

export default function CheckoutLoginDialog({ onClose, onConfirm }) {
  const dialog = useRef(null)
  const titleId = useId()
  const descriptionId = useId()

  useEffect(() => {
    if (!dialog.current.open) dialog.current.showModal()
  }, [])

  return (
    <dialog ref={dialog} className="cart-login-dialog" aria-labelledby={titleId}
      aria-describedby={descriptionId} onClose={event => {
        if (event.currentTarget.returnValue === 'login') onConfirm()
        else onClose()
      }}>
      <h2 id={titleId}>Đăng nhập để tiếp tục mua hàng</h2>
      <p id={descriptionId}>Các sản phẩm bạn đã chọn sẽ được giữ lại sau khi đăng nhập.</p>
      <form method="dialog" className="cart-summary__actions">
        <button className="store-button cart-summary__continue" value="stay">Quay lại giỏ</button>
        <button className="store-button" value="login">Đăng nhập <ArrowRight size={16} aria-hidden="true" /></button>
      </form>
    </dialog>
  )
}
