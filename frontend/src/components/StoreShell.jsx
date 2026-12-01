import React, { useEffect, useRef } from 'react'
import { Outlet, useLocation } from 'react-router-dom'
import StoreHeader from './StoreHeader'
import StoreFooter from './StoreFooter'
import Breadcrumbs from './Breadcrumbs'
import { CatalogBoundary } from '../contexts/CatalogContext'
import { CartDrawer } from './gear/CartDrawer'
import { useCart } from '../contexts/cartContextStore'

export default function StoreShell() {
  const { pathname } = useLocation()
  const { cartPreviewProductId, closeCartPreview } = useCart()
  const cartLink = useRef(null)
  useEffect(() => closeCartPreview, [pathname, closeCartPreview])

  const handleCartClose = () => {
    closeCartPreview()
    if (document.activeElement === document.body) cartLink.current?.focus()
  }
  const isAiChat = ['/advisory', '/advisory/ai'].includes(pathname.replace(/\/$/, ''))
  const isShowroom = pathname.replace(/\/$/, '') === '/build-pc/3d'
  const pageBreadcrumbs = {
    '/login': [{ label: 'Đăng nhập' }],
    '/register': [{ label: 'Đăng ký' }],
    '/orders': [{ label: 'Đơn hàng của tôi' }],
    '/checkout': [{ label: 'Giỏ hàng', to: '/cart' }, { label: 'Thanh toán' }],
    '/checkout/complete': [{ label: 'Giỏ hàng', to: '/cart' }, { label: 'Kết quả thanh toán' }],
  }[pathname.replace(/\/$/, '')]

  return (
    <div className={`app-shell${isAiChat ? ' app-shell--ai' : ''}${isShowroom ? ' app-shell--showroom' : ''}`}>
      <StoreHeader cartLinkRef={cartLink} />

      <main className={`main-content${pathname === '/' ? ' main-content--home' : ''}${pathname.startsWith('/blog/') ? ' main-content--article' : ''}${pathname === '/checkout' ? ' main-content--checkout' : ''}`}>
        {pageBreadcrumbs && <Breadcrumbs items={pageBreadcrumbs} />}
        {/* The orders and checkout pages use independent APIs and need no catalog API */}
        {pathname === '/orders' || pathname === '/account/orders' || pathname.startsWith('/checkout') ? (
          <Outlet />
        ) : (
          <CatalogBoundary>
            <Outlet />
          </CatalogBoundary>
        )}
      </main>

      {!isAiChat && <StoreFooter />}
      {cartPreviewProductId !== null && <CartDrawer addedProductId={cartPreviewProductId} onClose={handleCartClose} />}
    </div>
  )
}
