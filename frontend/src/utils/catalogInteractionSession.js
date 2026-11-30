const interactions = new Set()

function interactionScope(accountId) {
  return accountId ? `account:${encodeURIComponent(accountId)}` : 'guest'
}

export function recordCatalogInteraction(accountId) {
  const scope = interactionScope(accountId)
  interactions.add(scope)
  try {
    sessionStorage.setItem(`pc_catalog_interaction:${scope}`, '1')
  } catch { /* Keep the flag in memory if storage is blocked. */ }
}

export function hasCatalogInteraction(accountId) {
  const scope = interactionScope(accountId)
  if (interactions.has(scope)) return true
  try {
    return sessionStorage.getItem(`pc_catalog_interaction:${scope}`) === '1'
      || sessionStorage.getItem(`pc_catalog_search:${scope}`) === '1'
  } catch {
    return false
  }
}
