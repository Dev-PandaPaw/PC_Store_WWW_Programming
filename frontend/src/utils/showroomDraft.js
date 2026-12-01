const prefix = 'pixelcore:showroom:v2'
const maxHistory = 40
const maxParts = 9

export function restoreSlugs(value) {
  const slugs = Array.isArray(value) ? value : typeof value === 'string' ? value.split(',') : []
  return [...new Set(slugs.filter(slug => typeof slug === 'string' && /^[a-z0-9][a-z0-9-]{0,159}$/.test(slug)))].slice(0, maxParts)
}

export function readShowroomDraft(storage, scope, shared, fallback) {
  const fresh = { past: [], current: restoreSlugs(shared ?? fallback), future: [] }
  try {
    const saved = JSON.parse(storage.getItem(`${prefix}:${scope}:draft`))
    if (!Array.isArray(saved?.history?.current) || (shared !== null && shared !== saved.shared)) return fresh
    const steps = value => Array.isArray(value) ? value.filter(Array.isArray).map(restoreSlugs) : []
    return {
      past: steps(saved.history.past).slice(-maxHistory),
      current: restoreSlugs(saved.history.current),
      future: steps(saved.history.future).slice(0, maxHistory),
    }
  } catch {
    return fresh
  }
}

export function writeShowroomDraft(storage, scope, shared, history) {
  try { storage.setItem(`${prefix}:${scope}:draft`, JSON.stringify({ shared, history })) } catch { /* storage may be disabled */ }
}

export const showroomSavedKey = scope => `${prefix}:${scope}:saved`

export function downloadShowroomFile(blob, filename) {
  const url = URL.createObjectURL(blob)
  try {
    const link = document.createElement('a')
    link.href = url
    link.download = filename
    link.hidden = true
    document.body.appendChild(link)
    try { link.click() } finally { link.remove() }
  } finally {
    setTimeout(() => URL.revokeObjectURL(url), 30000)
  }
}

export function showroomConfigBlob(parts, labels, partPrice, totalLabel, total) {
  const lines = ['Custom PC', ...parts.map(part => `${labels[part.category]}\t${part.name}\t${partPrice(part)}`), '', `${totalLabel}\t${total}`]
  return new Blob(['\uFEFF', lines.join('\r\n')], { type: 'text/plain;charset=utf-8' })
}
