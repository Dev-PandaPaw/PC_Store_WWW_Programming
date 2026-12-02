import React, { lazy, Suspense } from "react";
import { Routes, Route, useLocation, Navigate } from "react-router-dom";
import StoreShell from "./components/StoreShell";
import AdminShell from "./components/AdminShell";
import { ADMIN_HOME } from "./utils/authorization";

import HomePage from "./pages/HomePage";
import CatalogPage from "./pages/CatalogPage";
import AdminProductsPage from "./pages/AdminProductsPage";
import AiChatPage from "./pages/AiChatPage";
import CartPage from "./pages/CartPage";
import LoginPage from "./pages/LoginPage";
import RegisterPage from "./pages/RegisterPage";
import ForgotPasswordPage from "./pages/ForgotPasswordPage";
import AdminUsersPage from "./pages/AdminUsersPage";
import AdminVouchersPage from "./pages/AdminVouchersPage";
import AdminWarrantiesPage from "./pages/AdminWarrantiesPage";
import AdminBlogPage from "./pages/AdminBlogPage";
import AdminVectorsPage from "./pages/AdminVectorsPage";
import WarrantiesPage from "./pages/WarrantiesPage";
import BlogPage from "./pages/BlogPage";
import ArticlePage from "./pages/ArticlePage";
import ProductDetailPage from "./pages/ProductDetailPage";
import NotFoundPage from "./pages/NotFoundPage";
import PaymentPage from "./pages/PaymentPage";
import PaymentCompletePage from "./pages/PaymentCompletePage";

import OrdersPage from "./pages/OrdersPage";
import RequireLogin from "./components/RequireLogin";

import TopProgressBar from "./components/TopProgressBar";
const BuildShowroomPage = lazy(() => import("./pages/BuildShowroomPage"));
const CheckoutPage = lazy(() => import("./pages/CheckoutPage"));
const ProfilePage = lazy(() => import("./pages/ProfilePage"));
const ChangePasswordPage = lazy(() => import("./pages/ChangePasswordPage"));

export default function App() {
  const { pathname } = useLocation();
  React.useEffect(() => {
    window.scrollTo(0, 0);
  }, [pathname]);
  return (
    <>
      <TopProgressBar />
      <Routes>
        {/* Storefront Routes */}
        <Route element={<StoreShell />}>
          <Route path="/" element={<HomePage />} />
          <Route path="/catalog" element={<CatalogPage />} />
          <Route path="/products/:slug" element={<ProductDetailPage />} />
          <Route path="/blog" element={<BlogPage />} />
          <Route path="/blog/:slug" element={<ArticlePage />} />
          <Route path="/advisory" element={<AiChatPage />} />
          <Route
            path="/advisory/ai"
            element={<Navigate to="/advisory" replace />}
          />
          <Route path="/cart" element={<CartPage />} />
          <Route path="/build-pc/3d" element={<Suspense fallback={<p role="status">Đang mở showroom…</p>}><BuildShowroomPage /></Suspense>} />
          <Route
            path="/checkout"
            element={
              <RequireLogin>
                <Suspense fallback={<p className="orders-page" role="status">Đang mở thanh toán…</p>}>
                  <CheckoutPage />
                </Suspense>
              </RequireLogin>
            }
          />
          <Route path="/checkout/payment/:orderId" element={<PaymentPage />} />
          <Route path="/checkout/complete" element={<PaymentCompletePage />} />
          <Route path="/orders" element={<OrdersPage />} />
          <Route
            path="/warranties"
            element={
              <RequireLogin>
                <WarrantiesPage />
              </RequireLogin>
            }
          />
          <Route
            path="/account/orders"
            element={<Navigate to="/orders" replace />}
          />
          <Route
            path="/account/profile"
            element={
              <RequireLogin>
                <Suspense fallback={<p className="orders-page" role="status">Đang mở hồ sơ…</p>}>
                  <ProfilePage />
                </Suspense>
              </RequireLogin>
            }
          />
          <Route
            path="/account/change-password"
            element={
              <RequireLogin>
                <Suspense fallback={<p className="orders-page" role="status">Đang mở đổi mật khẩu…</p>}>
                  <ChangePasswordPage />
                </Suspense>
              </RequireLogin>
            }
          />
          <Route
            path="/profile"
            element={<Navigate to="/account/profile" replace />}
          />
          <Route
            path="/manage-orders"
            element={<Navigate to="/admin/orders" replace />}
          />
          <Route path="/login" element={<LoginPage />} />
          <Route path="/register" element={<RegisterPage />} />
          <Route path="/forgot-password" element={<ForgotPasswordPage />} />
          <Route path="*" element={<NotFoundPage />} />
        </Route>

        {/* Admin Routes */}
        <Route path="/admin" element={<AdminShell />}>
          <Route index element={<Navigate to={ADMIN_HOME} replace />} />
          <Route path="products" element={<AdminProductsPage />} />
          <Route path="orders" element={<OrdersPage management />} />
          <Route path="warranties" element={<AdminWarrantiesPage />} />
          <Route path="vouchers" element={<AdminVouchersPage />} />
          <Route path="users" element={<AdminUsersPage />} />
          <Route path="blog" element={<AdminBlogPage />} />
          <Route path="vectors" element={<AdminVectorsPage />} />
        </Route>
      </Routes>
    </>
  );
}
