import { useState } from 'react'
import { useNavigate } from 'react-router-dom'
import { useAuth } from '../contexts/authContextStore'
import { SELECTED_CART_STORAGE_KEY } from '../utils/checkout'

export default function useCartCheckout(beforeNavigate) {
  const navigate = useNavigate()
  const { user, loading: authLoading } = useAuth()
  const [pendingSelection, setPendingSelection] = useState(null)

  const startCheckout = items => {
    const selection = {
      selectedCartIds: items.map(item => item.id),
      selectedCartQuantities: Object.fromEntries(items.filter(item => !item.packId)
        .map(item => [item.id, item.quantity])),
    }
    try {
      sessionStorage.setItem(SELECTED_CART_STORAGE_KEY, JSON.stringify(selection.selectedCartIds))
    } catch { /* checkout can still use navigation state */ }
    if (!user) {
      setPendingSelection(selection)
      return
    }
    beforeNavigate?.()
    navigate('/checkout', { state: selection })
  }

  const confirmLogin = () => {
    if (!pendingSelection) return
    setPendingSelection(null)
    beforeNavigate?.()
    navigate('/login', { state: { from: '/checkout', checkoutSelection: pendingSelection } })
  }

  return {
    authLoading,
    loginRequired: Boolean(pendingSelection),
    startCheckout,
    confirmLogin,
    dismissLogin: () => setPendingSelection(null),
  }
}
