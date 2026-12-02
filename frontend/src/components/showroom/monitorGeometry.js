import { ExtrudeGeometry, PlaneGeometry, Shape } from 'three'

// Width follows the panel's arc; radius is in metres (1000R = 1 m).
export function monitorSurface(width, height, radius = 0) {
  const geometry = new PlaneGeometry(width, height, radius > 0 ? 64 : 1, 1)
  if (radius > 0) {
    const positions = geometry.attributes.position
    for (let i = 0; i < positions.count; i++) {
      const angle = positions.getX(i) / radius
      positions.setX(i, radius * Math.sin(angle))
      positions.setZ(i, radius * (1 - Math.cos(angle)))
    }
    positions.needsUpdate = true
    geometry.computeVertexNormals()
  }
  geometry.computeBoundingBox()
  return geometry
}

export function monitorCabinet(width, height, radius, depth = .025) {
  const outline = new Shape()
  const segments = 64
  for (let i = 0; i <= segments; i++) {
    const angle = (i / segments - .5) * width / radius
    const x = radius * Math.sin(angle)
    const z = radius * (1 - Math.cos(angle))
    if (i === 0) outline.moveTo(x, z)
    else outline.lineTo(x, z)
  }
  for (let i = segments; i >= 0; i--) {
    const angle = (i / segments - .5) * width / radius
    outline.lineTo(radius * Math.sin(angle), radius * (1 - Math.cos(angle)) - depth)
  }
  outline.closePath()
  const geometry = new ExtrudeGeometry(outline, { depth: height, bevelEnabled: false })
  geometry.rotateX(Math.PI / 2)
  geometry.translate(0, height / 2, 0)
  geometry.computeBoundingBox()
  return geometry
}
