import React, { useEffect, useState, useMemo, useCallback } from 'react'
import http from '../services/http'
import { matchesCategory, selectFlashDeals, CATEGORIES } from '../data/storeData'
import { resolveProductImage } from '../assets/productImages'
import { ARTICLES as initialArticles, mergeArticles } from '../data/articles'
import { CatalogContext, useCatalog } from './catalogContextStore'

export function CatalogProvider({ children }) {
  const [data, setData] = useState({
    products: [],
    articles: initialArticles,
    categories: CATEGORIES,
  })
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState(false)
  const [revision, setRevision] = useState(0)
  const retry = useCallback(() => {
    setLoading(true)
    setError(false)
    setRevision(value => value + 1)
  }, [])

  useEffect(() => {
    window.addEventListener('focus', retry)
    return () => window.removeEventListener('focus', retry)
  }, [retry])

  useEffect(() => {
    const controller = new AbortController()
    http.get('/catalog/storefront', { signal: controller.signal, timeout: 15000 })
      .then(({ data: fetchedData }) => {
        if (controller.signal.aborted) return
        if (!Array.isArray(fetchedData.products) || !Array.isArray(fetchedData.articles) || !Array.isArray(fetchedData.categories)) {
          throw new Error('Invalid storefront response')
        }
        setData({
          ...fetchedData,
          products: fetchedData.products.map(product => ({
            ...product,
            imageKey: product.image,
            image: resolveProductImage(product.image),
          })),
        })
      })
      .catch(() => {
        if (controller.signal.aborted) return
        setData(previous => ({ ...previous, products: [] }))
        setError(true)
      })
      .finally(() => { if (!controller.signal.aborted) setLoading(false) })
    return () => controller.abort()
  }, [revision])

  const value = useMemo(() => {
    const hasMongoManagedArticles =
      Array.isArray(data.articles) && data.articles.some(item => Boolean(item?.id))
    return {
      PRODUCTS: data.products,
      ARTICLES: hasMongoManagedArticles ? data.articles : mergeArticles(data.articles),
      categories: data.categories,
      FLASH_DEAL_PRODUCTS: selectFlashDeals(data.products),
      findProduct: slug => data.products.find(product => product.slug === slug),
      productsInCategory: category => data.products.filter(product => matchesCategory(product, category)),
      loading, error, retry, revision,
    }
  }, [data, loading, error, retry, revision])

  return <CatalogContext.Provider value={value}>{children}</CatalogContext.Provider>
}



export function CatalogBoundary({ children }) {
  const { loading, error, retry, PRODUCTS } = useCatalog()
  if (loading && PRODUCTS.length === 0) {
    return <div className="store-empty" role="status">Đang tải sản phẩm…</div>
  }
  if (error) {
    return (
      <div className="store-empty" role="alert">
        <h2>Chưa tải được dữ liệu cửa hàng</h2>
        <p>Vui lòng kiểm tra kết nối và thử lại.</p>
        <button type="button" className="store-button" onClick={retry}>Thử lại</button>
      </div>
    )
  }
  return children
}
