import { formatVND } from '../utils/cart'
import { resolveProductImage } from '../assets/productImages'

const fallbackImage = resolveProductImage()

export default function CartPackDetails({ pack }) {
  return (
    <details className="cart-pack-details">
      <summary>Xem chi tiết · {pack.items.length} linh kiện</summary>
      <ul>
        {pack.items.map(item => (
          <li key={item.productId}>
            <div className="cart-pack-details__product">
              <img
                src={resolveProductImage(item.image)}
                alt=""
                width="40"
                height="40"
                loading="lazy"
                decoding="async"
                onError={event => {
                  const image = event.currentTarget
                  if (image.getAttribute('src') !== fallbackImage) image.src = fallbackImage
                }}
              />
              <span>{item.name}{!item.purchasable && <small> · Không khả dụng</small>}</span>
            </div>
            <span className="cart-pack-details__amount">×{item.quantity} · {formatVND(Number(item.unitPrice) * item.quantity)}</span>
          </li>
        ))}
      </ul>
    </details>
  )
}
