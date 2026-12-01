import { formatVND } from '../utils/cart'

export default function CartPackDetails({ pack }) {
  return (
    <details className="cart-pack-details">
      <summary>Xem chi tiết · {pack.items.length} linh kiện</summary>
      <ul>
        {pack.items.map(item => (
          <li key={item.productId}>
            <span>{item.name}{!item.purchasable && <small> · Không khả dụng</small>}</span>
            <span>×{item.quantity} · {formatVND(Number(item.unitPrice) * item.quantity)}</span>
          </li>
        ))}
      </ul>
    </details>
  )
}
