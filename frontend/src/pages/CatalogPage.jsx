import React, { useCallback, useEffect, useMemo, useState } from 'react'
import { useSearchParams } from 'react-router-dom'
import Breadcrumbs from '../components/Breadcrumbs'
import { SlidersHorizontal, Search, ArrowLeft, LoaderCircle, Sparkles } from 'lucide-react'
import {
  CATEGORIES,
  CATEGORY_LABELS,
  matchesCategory,
} from '../data/storeData'
import CategoryIcon from '../components/CategoryIcon'
import { ProductCard } from '../components/gear/ProductCard'
import { useCatalog } from '../contexts/catalogContextStore'
import { searchProductsByKeyword, searchProductsWithAi } from '../services/productSearch'
import { useCatalogInteraction, useCatalogTracker } from '../hooks/useUserTracker'

export default function CatalogPage() {
  const { PRODUCTS, revision } = useCatalog()
  const [params, setParams] = useSearchParams()
  const category = params.get('category') || 'ALL'
  const keyword = params.get('q')?.trim() || ''
  const aiQuery = params.get('keyword')?.trim() || ''
  const [draft, setDraft] = useState(aiQuery)
  const query = keyword || aiQuery
  const searchByKeyword = Boolean(keyword)
  const sort = params.get('sort') || 'featured'
  const dealsOnly = params.get('deals') === '1'

  // Theo doi hanh vi loc danh muc va tim kiem tu khoa (User Tracking)
  useCatalogTracker(category, query)

  const [searchState, setSearchState] = useState({ key: '', products: [], summary: '', mode: '', error: false, pending: false })
  const [attempt, setAttempt] = useState(0)
  useCatalogInteraction(searchState.key)
  const searchKey = JSON.stringify([query, searchByKeyword, category, sort, dealsOnly, attempt, revision])
  const searching = Boolean(query) && (searchState.key !== searchKey || searchState.pending)
  const searchError = Boolean(query) && searchState.key === searchKey && searchState.error

  const submitAiSearch = useCallback((value) => {
    const nextQuery = value.trim()
    setDraft(value)
    setParams(previous => {
      const next = new URLSearchParams(previous)
      next.delete('q')
      if (nextQuery) next.set('keyword', nextQuery)
      else next.delete('keyword')
      return next
    }, { replace: true })
  }, [setParams])

  useEffect(() => { setDraft(aiQuery) }, [aiQuery, keyword])
  useEffect(() => {
    if (draft.trim() === aiQuery) return
    const timer = setTimeout(() => submitAiSearch(draft), 500)
    return () => clearTimeout(timer)
  }, [draft, aiQuery, submitAiSearch])

  useEffect(() => {
    if (!query) return
    const controller = new AbortController()
    const search = searchByKeyword ? searchProductsByKeyword : searchProductsWithAi
    setSearchState(previous => ({ ...previous, key: searchKey, pending: true, error: false }))
    search({ keyword: query, category, sort, deals: dealsOnly }, controller.signal)
      .then(result => {
        if (!controller.signal.aborted) setSearchState({ ...result, key: searchKey, pending: false, error: false })
      })
      .catch(() => {
        if (!controller.signal.aborted) setSearchState({ key: searchKey, products: [], summary: '', pending: false, error: true })
      })
    return () => controller.abort()
  }, [query, searchByKeyword, category, sort, dealsOnly, searchKey])
  const title = dealsOnly
    ? 'Flash Deal PC & linh kiện'
    : CATEGORY_LABELS[category] || 'Tất cả sản phẩm'

  React.useEffect(() => {
    document.title = `${title} | PixelCore`
    return () => {
      document.title = 'PixelCore - Cửa Hàng PC & Linh Kiện'
    }
  }, [title])
  const update = (key, value) =>
    setParams(
      (previous) => {
        const next = new URLSearchParams(previous)
        if (value && value !== 'ALL' && value !== 'featured')
          next.set(key, value)
        else next.delete(key)
        return next
      },
      { replace: true },
    )
  const products = useMemo(() => {
    if (query) return searching ? [] : searchState.products
    const result = PRODUCTS.filter(
      (product) =>
        matchesCategory(product, category) &&
        (!dealsOnly || product.originalPrice > product.price),
    )
    if (sort === 'price-asc') result.sort((a, b) => a.price - b.price)
    if (sort === 'price-desc') result.sort((a, b) => b.price - a.price)
    if (sort === 'name')
      result.sort((a, b) => a.name.localeCompare(b.name, 'vi'))
    if (sort === 'featured' && dealsOnly)
      result.sort(
        (a, b) =>
          1 - b.price / b.originalPrice - (1 - a.price / a.originalPrice),
      )
    return result
  }, [PRODUCTS, category, query, sort, dealsOnly, searchState.products, searching])

  return (
    <div className="catalog-page">
      <Breadcrumbs items={category !== 'ALL' ? [{ label: 'Sản phẩm', to: '/catalog' }, { label: title }] : [{ label: title }]} />
      <div className="page-heading">
        <p className="section-eyebrow">PIXELCORE COLLECTION</p>
        <h1>{title}</h1>
        <p>
          {dealsOnly
            ? 'Ưu đãi cho PC, linh kiện và thiết bị trong góc máy của bạn.'
            : 'PC bộ, linh kiện và thiết bị cho góc máy của bạn.'}
        </p>
      </div>
      <div className="catalog-layout">
        <aside className="catalog-filters">
          <h2>
            <SlidersHorizontal size={18} /> Danh mục
          </h2>
          <button
            className={category === 'ALL' ? 'is-active' : ''}
            onClick={() => update('category', 'ALL')}
          >
            Tất cả sản phẩm <span>{PRODUCTS.length}</span>
          </button>
          {CATEGORIES.map((item) => (
            <button
              key={item.id}
              className={category === item.id ? 'is-active' : ''}
              onClick={() => update('category', item.id)}
            >
              <CategoryIcon name={item.icon} />
              <span>{item.name}</span>
            </button>
          ))}
        </aside>
        <div className="catalog-results">
          <div className="catalog-toolbar">
            <label className="catalog-search">
              <Search size={18} />
              <input
                aria-label="Tìm theo nhu cầu bằng AI"
                placeholder="Tìm bằng AI, ví dụ: PC chơi game dưới 20 triệu…"
                maxLength={300}
                value={draft}
                onChange={(event) => setDraft(event.target.value)}
                onKeyDown={(event) => {
                  if (event.key === 'Enter' && !event.nativeEvent.isComposing) submitAiSearch(draft)
                }}
              />
            </label>
            <label className="catalog-sort">
              <span>Sắp xếp</span>
              <select
                aria-label="Sắp xếp sản phẩm"
                value={sort}
                onChange={(event) => update('sort', event.target.value)}
              >
                <option value="featured">Nổi bật</option>
                <option value="price-asc">Giá tăng dần</option>
                <option value="price-desc">Giá giảm dần</option>
                <option value="name">Tên A–Z</option>
              </select>
            </label>
          </div>
          <div className="catalog-search-suggestions" aria-label="Gợi ý tìm kiếm">
            <span><Sparkles size={14} /> Tìm theo nhu cầu bằng AI</span>
            {['Chuột giá rẻ chơi game', 'PC cá nhân', 'Màn hình làm việc dưới 4 triệu'].map(query => (
              <button type="button" key={query} onClick={() => submitAiSearch(query)}>{query}</button>
            ))}
          </div>
          <p className="catalog-count" role="status" aria-live="polite">
            {searching ? 'Đang tìm sản phẩm phù hợp…' : searchError ? 'Chưa tải được kết quả tìm kiếm' : `${products.length} sản phẩm`}
            {query && <> cho “{query}”</>}
          </p>
          {!searchByKeyword && !searching && !searchError && query && searchState.summary && (
            <p className="catalog-search-summary"><Sparkles size={15} />{searchState.summary}</p>
          )}
          {searching ? (
            <div className="store-empty" aria-busy="true"><LoaderCircle className="catalog-search-spinner" size={30} /><p>Đang tìm sản phẩm…</p></div>
          ) : searchError ? (
            <div className="store-empty" role="alert"><h2>Chưa tải được kết quả</h2><p>Vui lòng kiểm tra kết nối và thử lại.</p><button type="button" className="store-button" onClick={() => setAttempt(value => value + 1)}>Thử lại</button></div>
          ) : products.length ? (
            <div className="product-grid product-grid--catalog">
              {products.map((product) => (
                <ProductCard key={product.id} product={product} />
              ))}
            </div>
          ) : (
            <div className="store-empty">
              <Search size={36} />
              <h2>Chưa tìm thấy sản phẩm phù hợp</h2>
              <p>{searchByKeyword ? 'Thử tên, mã SKU hoặc thương hiệu khác.' : 'Thử điều chỉnh ngân sách, nhu cầu hoặc chọn danh mục khác.'}</p>
              <button className="store-button" onClick={() => setParams({})}>
                <ArrowLeft size={16} /> Xem tất cả sản phẩm
              </button>
            </div>
          )}
        </div>
      </div>
    </div>
  )
}
