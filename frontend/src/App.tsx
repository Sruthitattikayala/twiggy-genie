import { BrowserRouter, Navigate, Route, Routes, useLocation } from 'react-router-dom'
import { AuthProvider } from './context/AuthContext'
import { ProfileProvider } from './context/ProfileContext'
import { CartProvider } from './context/CartContext'
import { CelebrationProvider } from './context/CelebrationContext'
import { AnnouncementBar } from './components/layout/AnnouncementBar'
import { Navbar } from './components/layout/Navbar'
import { MobileNav } from './components/layout/MobileNav'
import { FloatingGenieButton } from './components/layout/FloatingGenieButton'
import { CelebrationOverlay } from './components/celebrations/CelebrationOverlay'
import { ProtectedRoute } from './components/layout/ProtectedRoute'
import { LoginPage } from './pages/LoginPage'
import { RegisterPage } from './pages/RegisterPage'
import { ProfilePage } from './pages/ProfilePage'
import { HomePage } from './pages/HomePage'
import { RestaurantsPage } from './pages/RestaurantsPage'
import { RestaurantDetailPage } from './pages/RestaurantDetailPage'
import { FoodSearchPage } from './pages/FoodSearchPage'
import { CartPage } from './pages/CartPage'
import { CheckoutPage } from './pages/CheckoutPage'
import { OrdersPage } from './pages/OrdersPage'
import { OrderTrackingPage } from './pages/OrderTrackingPage'
import { GenieChatPage } from './pages/GenieChatPage'

function AppShell() {
  const { pathname } = useLocation()
  const isChatPage = pathname === '/genie'

  return (
    <div
      className={`flex flex-col bg-cream ${
        isChatPage
          ? 'h-dvh overflow-hidden pb-[calc(4rem+env(safe-area-inset-bottom,0px))] md:pb-0'
          : 'min-h-screen pb-[calc(4rem+env(safe-area-inset-bottom,0px))] md:pb-0'
      }`}
    >
      <CelebrationOverlay />
      <AnnouncementBar />
      <Navbar />
      <main className={isChatPage ? 'flex min-h-0 flex-1 flex-col overflow-hidden' : 'flex-1'}>
        <Routes>
          <Route path="/login" element={<LoginPage />} />
          <Route path="/register" element={<RegisterPage />} />

          <Route
            path="/profile"
            element={
              <ProtectedRoute>
                <ProfilePage />
              </ProtectedRoute>
            }
          />

          <Route path="/" element={<HomePage />} />
          <Route path="/restaurants" element={<RestaurantsPage />} />
          <Route path="/restaurants/:restaurantId" element={<RestaurantDetailPage />} />
          <Route path="/foods" element={<FoodSearchPage />} />

          <Route
            path="/cart"
            element={
              <ProtectedRoute>
                <CartPage />
              </ProtectedRoute>
            }
          />
          <Route
            path="/checkout"
            element={
              <ProtectedRoute>
                <CheckoutPage />
              </ProtectedRoute>
            }
          />
          <Route
            path="/orders"
            element={
              <ProtectedRoute>
                <OrdersPage />
              </ProtectedRoute>
            }
          />
          <Route
            path="/orders/:orderId"
            element={
              <ProtectedRoute>
                <OrderTrackingPage />
              </ProtectedRoute>
            }
          />

          <Route
            path="/genie"
            element={
              <ProtectedRoute>
                <GenieChatPage />
              </ProtectedRoute>
            }
          />

          <Route path="*" element={<Navigate to="/" replace />} />
        </Routes>
      </main>
      <FloatingGenieButton />
      <MobileNav />
    </div>
  )
}

export default function App() {
  return (
    <BrowserRouter>
      <CelebrationProvider>
        <AuthProvider>
          <ProfileProvider>
            <CartProvider>
              <AppShell />
            </CartProvider>
          </ProfileProvider>
        </AuthProvider>
      </CelebrationProvider>
    </BrowserRouter>
  )
}
