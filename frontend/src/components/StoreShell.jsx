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
  const storePath = pathname.replace(/\/$/, '') || '/'
  const isAiChat = ['/advisory', '/advisory/ai'].includes(storePath)
  const isShowroom = storePath === '/build-pc/3d'
  const needsCatalog = isShowroom || storePath === '/' || storePath === '/catalog' || storePath.startsWith('/products/')
  const pageBreadcrumbs = {
    '/login': [{ label: 'Đăng nhập' }],
    '/register': [{ label: 'Đăng ký' }],
    '/account/profile': [{ label: 'Hồ sơ tài khoản' }],
    '/account/change-password': [{ label: 'Hồ sơ tài khoản', to: '/account/profile' }, { label: 'Đổi mật khẩu' }],
    '/orders': [{ label: 'Đơn hàng của tôi' }],
    '/warranties': [{ label: 'Bảo hành sản phẩm' }],
    '/checkout': [{ label: 'Giỏ hàng', to: '/cart' }, { label: 'Thanh toán' }],
    '/checkout/complete': [{ label: 'Giỏ hàng', to: '/cart' }, { label: 'Kết quả thanh toán' }],
  }[storePath]

  return (
    <div className={`app-shell${isAiChat ? ' app-shell--ai' : ''}${isShowroom ? ' app-shell--showroom' : ''}`}>
      <StoreHeader cartLinkRef={cartLink} />

      <main className={`main-content${pathname === '/' ? ' main-content--home' : ''}${pathname.startsWith('/blog/') ? ' main-content--article' : ''}${pathname === '/checkout' ? ' main-content--checkout' : ''}`}>
        {pageBreadcrumbs && <Breadcrumbs items={pageBreadcrumbs} />}
        {needsCatalog ? (
          <CatalogBoundary>
            <Outlet />
          </CatalogBoundary>
        ) : (
          <Outlet />
        )}
      </main>

      {!isAiChat && <StoreFooter />}
      {cartPreviewProductId !== null && <CartDrawer addedProductId={cartPreviewProductId} onClose={handleCartClose} />}
    </div>
  )
}
