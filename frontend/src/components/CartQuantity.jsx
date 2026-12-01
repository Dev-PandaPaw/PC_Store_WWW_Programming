import React, { useEffect, useId, useRef, useState } from 'react'
import { Minus, Plus } from 'lucide-react'
import './CartQuantity.css'

export default function CartQuantity({ id, name, quantity, availableQuantity, onUpdate, disabled = false, onValidityChange }) {
  const [draft, setDraft] = useState(String(quantity))
  const [error, setError] = useState('')
  const draftRef = useRef(String(quantity))
  const requested = useRef(quantity)
  const attempt = useRef(0)
  const errorId = useId()
  const max = Math.max(1, Math.min(99, availableQuantity ?? 99))

  useEffect(() => {
    requested.current = quantity
    draftRef.current = String(quantity)
    setDraft(String(quantity))
    if (onValidityChange) {
      setError('')
      onValidityChange(id, true)
    }
  }, [quantity, id, onValidityChange])

  const reportError = message => {
    setError(message)
    onValidityChange?.(id, !message)
  }

  const commit = async (value = draftRef.current) => {
    if (disabled) return
    const trimmed = String(value ?? '').trim()
    if (/^[+-]?\d+[.,]\d+$/.test(trimmed)) {
      reportError('Số lượng phải là số nguyên, không chấp nhận số thập phân.')
      return
    }
    const next = Number(trimmed)
    if (!/^\d+$/.test(trimmed) || !Number.isInteger(next) || next < 1 || next > max) {
      reportError(`Nhập số nguyên từ 1 đến ${max}.`)
      return
    }
    reportError('')
    if (next === requested.current) return
    requested.current = next
    const current = ++attempt.current
    try {
      const result = await onUpdate(id, next)
      if (current === attempt.current && !result?.success) {
        requested.current = quantity
        reportError(result?.message || 'Không thể cập nhật số lượng. Vui lòng thử lại.')
      }
    } catch {
      if (current === attempt.current) {
        requested.current = quantity
        reportError('Không thể cập nhật số lượng. Vui lòng thử lại.')
      }
    }
  }

  const step = delta => {
    const next = String(Math.min(max, Math.max(1, (Number(draftRef.current) || quantity) + delta)))
    draftRef.current = next
    setDraft(next)
    commit(next)
  }

  return (
    <form className="cart-quantity-editor"
      onSubmit={event => { event.preventDefault(); commit() }}
      onBlur={event => { if (!event.currentTarget.contains(event.relatedTarget)) commit() }}>
      <div className="cart-quantity-controls">
        <button type="button" disabled={disabled || Number(draft) <= 1}
          onClick={() => step(-1)} aria-label={`Giảm số lượng ${name}`}><Minus size={14} /></button>
        <input type="text" inputMode="numeric" value={draft}
          aria-label={`Số lượng ${name}`} aria-invalid={Boolean(error)}
          aria-describedby={error ? errorId : undefined} disabled={disabled}
          onChange={event => {
            const value = event.target.value
            draftRef.current = value
            setDraft(value)
            if (onValidityChange || /^\d+$/.test(value)) commit(value)
            else setError('')
          }}
          onKeyDown={event => {
            if (event.key === 'Escape') { draftRef.current = String(quantity); setDraft(String(quantity)); reportError('') }
          }} />
        <button type="button" disabled={disabled || Number(draft) >= max}
          onClick={() => step(1)} aria-label={`Tăng số lượng ${name}`}><Plus size={14} /></button>
      </div>
      {error && <small id={errorId} className="cart-quantity-error" role="alert">{error}</small>}
    </form>
  )
}
