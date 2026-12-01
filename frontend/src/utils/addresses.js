export function normalizeAddress(value) {
  return String(value || '').normalize('NFD').replace(/[\u0300-\u036f]/g, '').replace(/đ/g, 'd').replace(/Đ/g, 'D').toLowerCase().trim().replace(/\s+/g, ' ')
}

export function filterAddresses(options, query) {
  const words = normalizeAddress(query).split(/\s+/).filter(Boolean)
  return options.filter(option => words.every(word => normalizeAddress(option.name).includes(word)))
}

export function selectedAddress(options, name) {
  return options.find(option => normalizeAddress(option.name) === normalizeAddress(name))
}

export function changeProvince(shipping, province) {
  return { ...shipping, province, district: '', ward: '' }
}

export function changeDistrict(shipping, district) {
  return { ...shipping, district, ward: '' }
}

/** Resolves legacy free-text ward inputs (e.g. "12") against official GSO ward options when unambiguous. */
export function resolveWardName(wards, rawWard) {
  if (!Array.isArray(wards) || wards.length === 0 || !rawWard) return ''
  const exact = selectedAddress(wards, rawWard)
  if (exact) return exact.name
  const trimmed = String(rawWard).trim()
  if (/^\d+$/.test(trimmed)) {
    const padded = trimmed.padStart(2, '0')
    for (const prefix of ['Phường ', 'Xã ', 'Thị trấn ']) {
      const candidate = selectedAddress(wards, `${prefix}${trimmed}`) || selectedAddress(wards, `${prefix}${padded}`)
      if (candidate) return candidate.name
    }
  }
  return ''
}

export function formatFullAddress(addr) {
  if (!addr) return ''
  return [addr.addressLine, addr.ward, addr.district, addr.province].filter(Boolean).join(', ')
}

function matchDivision(options, raw, prefixes) {
  const exact = selectedAddress(options, raw)
  if (exact) return exact
  const norm = normalizeAddress(raw)
  if (!norm) return undefined
  let stripped = norm
  for (const prefix of prefixes) {
    if (stripped.startsWith(prefix + ' ')) {
      stripped = stripped.slice(prefix.length + 1).trim()
      break
    }
  }
  return options.find(opt => {
    let optNorm = normalizeAddress(opt.name)
    for (const prefix of prefixes) {
      if (optNorm.startsWith(prefix + ' ')) {
        optNorm = optNorm.slice(prefix.length + 1).trim()
        break
      }
    }
    return optNorm === stripped
  })
}

/** Matches legacy saved province/district/ward text against official GSO dropdown names. */
export function canonicalizeShippingLocation(shipping, provinces, wardsByDistrict) {
  if (!shipping) return shipping
  const prov = matchDivision(provinces, shipping.province, ['thanh pho', 'tp.', 'tp', 'tinh'])
  const dist = prov ? matchDivision(prov.districts || [], shipping.district, ['quan', 'huyen', 'thi xa', 'thanh pho']) : undefined
  const wards = dist ? (wardsByDistrict[dist.code] || []) : []
  const ward = dist ? (resolveWardName(wards, shipping.ward) || shipping.ward || '') : (shipping.ward || '')
  return {
    ...shipping,
    province: prov?.name || shipping.province || '',
    district: dist?.name || shipping.district || '',
    ward,
  }
}
