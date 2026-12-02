import * as T from 'three'
import { RoundedBoxGeometry } from 'three/addons/geometries/RoundedBoxGeometry.js'
import { caseProfiles, gpuProfiles } from './modelProfiles'
import { boardTexture } from './surfaceTextures'
import furyDdr4 from '../../assets/products/kingston-fury-beast-16gb-ddr4.jpg'
import nv3 from '../../assets/products/kingston-nv3-2tb.jpg'
import samsung990 from '../../assets/products/ssd-samsung-990-pro-1tb.png'

const mm = value => value / 1000
const metal = (color, roughness = .43, metalness = .48) => new T.MeshStandardMaterial({ color, roughness, metalness })
const measure = (part, key, fallback, min, max) => {
  const value = Number(part?.dimensions?.[key])
  return mm(value >= min && value <= max ? value : fallback)
}

function box(parent, material, size, position, radius = 0) {
  const geometry = radius ? new RoundedBoxGeometry(...size, 2, radius) : new T.BoxGeometry(...size)
  const mesh = new T.Mesh(geometry, material)
  mesh.position.set(...position)
  parent.add(mesh)
  return mesh
}

function fins(parent, material, size, count, start, step) {
  const mesh = new T.InstancedMesh(new T.BoxGeometry(...size), material, count)
  const matrix = new T.Matrix4()
  for (let i = 0; i < count; i++) {
    mesh.setMatrixAt(i, matrix.makeTranslation(start[0] + step[0] * i, start[1], start[2] + step[1] * i))
  }
  parent.add(mesh)
}

function disk(parent, material, radius, height, position) {
  const mesh = new T.Mesh(new T.CylinderGeometry(radius, radius, height, 24), material)
  mesh.rotation.x = Math.PI / 2
  mesh.position.set(...position)
  parent.add(mesh)
  return mesh
}

function badge(parent, text, width, height, position, { background = '#202020', ink = '#e6e6e4' } = {}) {
  const canvas = document.createElement('canvas')
  canvas.width = 512
  canvas.height = 96
  const ctx = canvas.getContext('2d')
  ctx.fillStyle = background
  ctx.fillRect(0, 0, 512, 96)
  ctx.fillStyle = ink
  ctx.font = 'bold 43px sans-serif'
  ctx.textBaseline = 'middle'
  ctx.fillText(text.toUpperCase(), 20, 49, 472)
  const map = new T.CanvasTexture(canvas)
  map.colorSpace = T.SRGBColorSpace
  const face = new T.Mesh(new T.PlaneGeometry(width, height), new T.MeshStandardMaterial({ map, roughness: .62 }))
  face.position.set(...position)
  parent.add(face)
  return face
}

// The image is mapped to the face of a solid component. UV offsets omit the
// white studio margin without modifying the original catalog image.
function photoFace(parent, photo, width, height, position, draw) {
  const [url, imageW, imageH, x, y, w, h] = photo
  const map = new T.TextureLoader().load(url, draw)
  map.colorSpace = T.SRGBColorSpace
  map.offset.set(x / imageW, (imageH - y - h) / imageH)
  map.repeat.set(w / imageW, h / imageH)
  map.anisotropy = 4
  const face = new T.Mesh(new T.PlaneGeometry(width, height), new T.MeshStandardMaterial({
    map, color: '#e6e6e6', roughness: .65, metalness: .04,
  }))
  face.position.set(...position)
  parent.add(face)
  return face
}

function createGlowTexture() {
  const canvas = document.createElement('canvas')
  canvas.width = canvas.height = 64
  const ctx = canvas.getContext('2d')
  const falloff = ctx.createRadialGradient(32, 32, 3, 32, 32, 32)
  falloff.addColorStop(0, 'rgba(255, 255, 255, .88)')
  falloff.addColorStop(.58, 'rgba(255, 255, 255, .52)')
  falloff.addColorStop(1, 'rgba(255, 255, 255, 0)')
  ctx.fillStyle = falloff
  ctx.fillRect(0, 0, 64, 64)
  return new T.CanvasTexture(canvas)
}

function addLed(parent, effects, material, {
  position, size, reach, lightPosition = position, rotation = 0, diffuser = false, offColor,
  emission = diffuser ? 1.8 : 3.0,
}) {
  effects.glowTexture ??= createGlowTexture()
  const halo = new T.Mesh(new T.PlaneGeometry(...size), new T.MeshBasicMaterial({
    map: effects.glowTexture, transparent: true, opacity: 0, depthWrite: false,
    blending: T.AdditiveBlending, side: T.DoubleSide, toneMapped: false, forceSinglePass: true,
  }))
  halo.position.set(...position)
  halo.rotation.y = rotation
  halo.visible = false
  halo.raycast = () => {}
  const light = new T.PointLight('#ffffff', 0, reach, 2)
  light.position.set(...lightPosition)
  parent.add(halo, light)
  const led = { material, halo, light, diffuser, offColor, emission }
  effects.leds.push(led)
  return led
}

function fan(parent, palette, effects, radius, position, axis = 'z', lighting = true, style = {}) {
  const housing = new T.Group()
  housing.position.set(...position)
  if (axis === 'x') housing.rotation.y = Math.PI / 2
  if (axis === 'y') housing.rotation.x = -Math.PI / 2
  if (axis === '-y') housing.rotation.x = Math.PI / 2
  parent.add(housing)
  const frame = style.frame || palette.black
  const ring = new T.Mesh(new T.TorusGeometry(radius * .91, radius * .060, 8, 40), frame)
  housing.add(ring)
  if (style.square) {
    const edge = radius * .97
    for (const side of [-1, 1]) {
      box(housing, frame, [radius * 2.12, .005, .021], [0, side * edge, -.012], .0015)
      box(housing, frame, [.005, radius * 2.12, .021], [side * edge, 0, -.012], .0015)
    }
    for (const x of [-edge, edge]) {
      for (const y of [-edge, edge]) disk(housing, palette.silver, .0026, .0014, [x, y, .001])
    }
  }
  let blades = style.blades || palette.rotor
  if (lighting) {
    blades = metal('#e0dfdc', .46, .04)
    const led = addLed(housing, effects, blades, {
      position: [0, 0, .006], size: [radius * 2.56, radius * 2.56], reach: .115,
      lightPosition: [0, 0, style.intake ? -.022 : .016], diffuser: true,
    })
    const ringGeometry = new T.RingGeometry(radius * .87, radius * .94, 64)
    ringGeometry.setAttribute('color', new T.BufferAttribute(
      new Float32Array(ringGeometry.attributes.position.count * 3).fill(1), 3,
    ).setUsage(T.DynamicDrawUsage))
    const ringMaterial = new T.MeshStandardMaterial({
      color: '#ffffff', emissive: '#ffffff', emissiveIntensity: 0,
      vertexColors: true, roughness: .32, metalness: .05, side: T.DoubleSide,
    })
    ringMaterial.onBeforeCompile = shader => {
      shader.fragmentShader = shader.fragmentShader.replace('#include <emissivemap_fragment>',
        '#include <emissivemap_fragment>\n totalEmissiveRadiance *= vColor.rgb;')
    }
    ringMaterial.customProgramCacheKey = () => 'argb-diffuser-v1'
    led.ring = new T.Mesh(ringGeometry, ringMaterial)
    led.ring.position.z = .006
    housing.add(led.ring)
    // Rear diffuser stays visible through a mesh intake when viewed from outside.
    const rearRing = new T.Mesh(ringGeometry, ringMaterial)
    rearRing.position.z = -.019
    housing.add(rearRing)
  }
  const rotor = new T.Group()
  housing.add(rotor)
  for (let spoke = 0; spoke < 4; spoke++) {
    const support = box(housing, frame, [radius * .82, .004, .005], [0, 0, -.017], .001)
    const angle = Math.PI / 4 + spoke * Math.PI / 2
    support.position.set(Math.cos(angle) * radius * .55, Math.sin(angle) * radius * .55, -.017)
    support.rotation.z = angle
  }
  disk(rotor, frame, radius * .28, .010, [0, 0, .004])
  disk(rotor, style.detail || palette.grey, radius * .20, .001, [0, 0, .010])
  const blade = new T.Shape()
  blade.moveTo(radius * .2, 0)
  blade.quadraticCurveTo(radius * .47, -radius * .32, radius * .83, -radius * .24)
  blade.quadraticCurveTo(radius * .93, -radius * .04, radius * .85, radius * .19)
  blade.quadraticCurveTo(radius * .49, radius * .084, radius * .24, radius * .23)
  blade.closePath()
  const geometry = new T.ExtrudeGeometry(blade, { depth: .002, bevelEnabled: false, curveSegments: 5 })
  for (let index = 0; index < 7; index++) {
    const mesh = new T.Mesh(geometry, blades)
    mesh.position.z = .002
    mesh.rotation.z = index * 2 * Math.PI / 7
    rotor.add(mesh)
  }
  effects.rotors.push(rotor)
}

function vent(parent, color, width, height, position, rotation, pattern = 'round') {
  const canvas = document.createElement('canvas')
  canvas.width = canvas.height = 512
  const ctx = canvas.getContext('2d')
  ctx.fillStyle = 'white'
  ctx.fillRect(0, 0, 512, 512)
  ctx.fillStyle = 'black'
  const pitch = pattern === 'triangles' ? .008 : .0036
  const columns = Math.max(3, Math.round(width / pitch))
  const rows = Math.max(3, Math.round(height / pitch))
  const dx = 512 / columns
  const dy = 512 / rows
  ctx.beginPath()
  for (let y = 0; y < rows; y++) {
    for (let x = 0; x < columns; x++) {
      const cx = (x + .5) * dx
      const cy = (y + .5) * dy
      if (pattern === 'triangles') {
        ctx.moveTo(cx, cy - dy * .35)
        ctx.lineTo(cx + dx * .35, cy + dy * .28)
        ctx.lineTo(cx - dx * .35, cy + dy * .28)
        ctx.closePath()
      } else {
        ctx.moveTo(cx + dx * .38, cy)
        ctx.ellipse(cx, cy, dx * .38, dy * .38, 0, 0, Math.PI * 2)
      }
    }
  }
  ctx.fill()
  const alphaMap = new T.CanvasTexture(canvas)
  alphaMap.anisotropy = 4
  const material = metal(color, .75, .13)
  material.alphaMap = alphaMap
  material.alphaTest = .43
  material.side = T.DoubleSide
  const panel = new T.Mesh(new T.PlaneGeometry(width, height), material)
  panel.position.set(...position)
  panel.rotation.set(...rotation)
  parent.add(panel)
}

function caseFrame(root, palette, effects, layout) {
  const { length, height, width, profile, white } = layout
  const front = length / 2
  const side = width / 2
  const foot = mm(profile.feet || 17)
  const lower = foot + .012
  const top = height - .006
  const span = top - lower
  const center = lower + span / 2
  const panoramic = profile.front === 'glass'
  // Powder-coated steel has a dielectric paint surface, with a restrained
  // environment reflection rather than a bright bare-metal response.
  const painted = (color, roughness, metalness) => {
    const material = metal(color, roughness, white ? .02 : metalness)
    if (white) material.envMapIntensity = .55
    return material
  }
  const frame = painted(profile.finish, white ? .78 : .53, .13)
  const trim = painted(profile.trim, white ? .74 : .51, .19)
  const interior = profile.interior ? painted(profile.interior, .82, .12) : frame
  const glass = new T.MeshPhysicalMaterial({
    color: profile.tinted ? '#26343d' : '#a4b8c4',
    transparent: true, opacity: profile.tinted ? .08 : .035,
    roughness: .12, depthWrite: false, side: T.DoubleSide, metalness: 0,
    clearcoat: .22, clearcoatRoughness: .08, envMapIntensity: .30,
  })
  root.userData.glass = new T.Group()
  root.add(root.userData.glass)
  for (const x of [-front, front]) {
    for (const z of [-side, side]) {
      if (panoramic && x === front && z === side) continue
      box(root, frame, [.012, span, .013], [x - Math.sign(x) * .005, center, z - Math.sign(z) * .005], .0014)
    }
  }
  for (const y of [lower - .006, top]) {
    const thin = profile.roof === 'glass' && y === top
    for (const z of [-side, side]) box(root, frame, [length, thin ? .005 : .012, .012], [0, y, z - Math.sign(z) * .005], .0012)
    for (const x of [-front, front]) box(root, trim, [.014, thin ? .005 : .012, width], [x - Math.sign(x) * .006, y, 0], .0012)
  }
  if (profile.lightRails) {
    const railMaterial = metal('#313337', .65, .02)
    for (const y of [lower + .003, top - .008]) {
      box(root, railMaterial, [length - .009, .0028, .0025], [.0045, y, side])
      box(root, railMaterial, [.0025, .0028, width - .009], [front + .0005, y, .0045])
    }
    addLed(root, effects, railMaterial, {
      position: [0, top - .015, side + .001], size: [length, .02], reach: .08,
      lightPosition: [0, top - .022, side - .018],
      offColor: railMaterial.color.clone(), emission: 1.6,
    })
  }
  box(root, frame, [length - .008, .006, width - .009], [0, lower - .010, 0], .0012)
  box(root, trim, [length - .015, span - .005, .003], [0, center, -side + .002])
  const rearX = -front + .004
  const trayZ = layout.trayZ
  const rearWidth = side - trayZ
  const trayEnd = profile.sideMount ? front - .136 : front - (profile.frontFans ? .037 : .026)
  box(root, interior, [trayEnd - rearX, span * .91, .003], [(trayEnd + rearX) / 2, center, trayZ - .003], .001)
  const grommet = metal(white ? '#aaaeb4' : '#111111', .72, .04)
  for (let i = 0; i < 2; i++) {
    const slotY = top - .11 - i * .099
    box(root, trim, [.020, .056, .003], [trayEnd - .027, slotY, trayZ], .002)
    box(root, grommet, [.013, .045, .002], [trayEnd - .027, slotY, trayZ + .002], .002)
  }
  box(root, frame, [.003, span, .023], [rearX, center, side - .014])
  box(root, trim, [.003, span, .024], [rearX, center, trayZ + .010])
  vent(root, profile.trim, rearWidth - .046, span * .93, [rearX, center, trayZ + rearWidth / 2], [0, Math.PI / 2, 0])
  for (let index = 0; index < (profile.frontFans ? 4 : 7); index++) {
    const y = lower + .082 + .015 * index
    box(root, trim, [.006, .010, rearWidth * .55], [rearX + .002, y, trayZ + rearWidth * .54], .001)
  }
  for (const x of [-front + .036, front - .036]) {
    for (const z of [-side + .027, side - .027]) {
      box(root, frame, [.059, foot, .044], [x, foot / 2, z], .003)
      box(root, palette.black, [.049, .002, .033], [x, .001, z], .0008)
    }
  }
  const bottom = profile.footer ? mm(profile.footer) : lower
  box(root.userData.glass, glass, [length - .018, top - bottom - .011, .0025],
    [0, (top + bottom) / 2, side - .001])
  const edgeGlass = new T.MeshPhysicalMaterial({ color: '#688c97', transparent: true, opacity: .38,
    roughness: .14, metalness: .25, depthWrite: false })
  for (const x of [-front + .012, front - .012]) {
    box(root.userData.glass, edgeGlass, [.0013, top - bottom - .015, .003], [x, (top + bottom) / 2, side])
    if (!panoramic) for (const y of [bottom + .014, top - .016]) {
      disk(root.userData.glass, trim, .0038, .002, [x, y, side + .002])
      box(root.userData.glass, palette.black, [.003, .0006, .0004], [x, y, side + .0032])
    }
  }
  if (profile.footer) {
    vent(root, profile.finish, length - .027, bottom - lower, [0, (bottom + lower) / 2, side - .001], [0, 0, 0])
  }
  if (panoramic) {
    box(root.userData.glass, glass, [.003, span - .007, width - .012], [front - .003, center, 0])
  } else {
    const panelBottom = profile.lowerIO ? lower + .028 : lower
    const meshWidth = width - (profile.lowerIO ? .04 : .020)
    const meshHeight = top - panelBottom - .008
    vent(root, profile.finish, meshWidth, meshHeight,
      [front - (profile.front === 'wood' ? .009 : .002), (top + panelBottom) / 2, 0],
      [0, Math.PI / 2, 0], profile.front === 'triangles' ? 'triangles' : 'round')
    if (profile.front === 'wood') {
      const wood = ['#493124', '#644535', '#795640', '#543829'].map(color => metal(color, .86, 0))
      const slats = 16
      for (let i = 0; i < slats; i++) {
        const spacing = meshWidth / slats
        const z = (i + .5 - slats / 2) * spacing
        box(root, wood[i % wood.length], [.008, meshHeight - .002, spacing * .61],
          [front - .004, (top + panelBottom) / 2, z], .001)
      }
    }
    for (const z of [-1, 1]) {
      box(root, frame, [.011, span, (width - meshWidth) / 2], [front - .006, center, z * (width + meshWidth) / 4], .002)
    }
  }
  if (layout.glassRoof) {
    box(root.userData.glass, glass, [length - .018, .002, width - .017], [0, height - .002, 0])
  } else {
    vent(root, profile.trim, width - .029, length * .73, [-length * .078, height - .002, 0], [-Math.PI / 2, 0, Math.PI / 2])
    box(root, frame, [length * .17, .006, width], [front - length * .085, height - .004, 0], .001)
  }
  if (!profile.dualChamber) {
    const shroudY = mm(profile.shroud || 115)
    const shroudLength = profile.frontFans ? length - .084 : length * (panoramic ? .65 : .76)
    const shroudX = -front + shroudLength / 2 + .005
    box(root, interior, [shroudLength, shroudY - lower, .004], [shroudX, (shroudY + lower) / 2, side - .009], .0014)
    box(root, interior, [shroudLength, .004, width - .019], [shroudX, shroudY, 0], .0012)
    vent(root, profile.trim, shroudLength * (profile.perforatedShroud ? .90 : .64), width * .48,
      [shroudX, shroudY + .0025, 0], [-Math.PI / 2, 0, 0])
  }
  if (profile.sideMount) {
    const mountZ = trayZ - .016
    const mountX = front - .067
    const mountHeight = Math.min(.357, span - .050)
    vent(root, profile.trim, .106, mountHeight, [mountX, center, mountZ], [0, 0, 0])
    for (const offset of [-.060, .060]) {
      box(root, frame, [.010, mountHeight + .012, .010], [mountX + offset, center, mountZ + .004], .0015)
      for (let i = 0; i < 6; i++) {
        box(root, grommet, [.003, .013, .001], [mountX + offset, center + (i - 2.5) * mountHeight / 6, mountZ + .010], .0005)
      }
    }
    for (let i = 0; i < (profile.sideFans || 0); i++) {
      fan(root, palette, effects, .055, [mountX, center + .053 + (i - (profile.sideFans - 1) / 2) * .12, mountZ + .030],
        'z', true, { square: true })
    }
  }
  if (profile.lowerIO) {
    box(root, frame, [.008, .024, width - .025], [front - .005, lower + .010, 0], .001)
    const button = disk(root, palette.silver, .005, .003, [front - .001, lower + .011, -.045])
    button.rotation.set(0, 0, Math.PI / 2)
    for (let i = 0; i < 3; i++) box(root, palette.black, [.003, .006, i === 2 ? .009 : .014], [front, lower + .010, -.020 + .022 * i], .001)
  } else {
    for (let i = 0; i < 3; i++) box(root, palette.black, [.010, .002, i === 2 ? .006 : .014], [front - .023, height - .001, -.05 + .022 * i], .001)
    const button = disk(root, trim, .008, .002, [front - .024, height - .001, .052])
    button.rotation.set(0, 0, 0)
  }
  const caseFan = { frame: white ? trim : palette.black, square: true }
  const frontCount = profile.frontFans || 0
  const frontSize = mm(profile.frontFanSize || 120)
  for (let i = 0; i < frontCount; i++) {
    const y = profile.frontFanSize || frontCount === 1
      ? center + .025 + (i - (frontCount - 1) / 2) * frontSize
      : lower + .070 + .119 * i
    fan(root, palette, effects, frontSize * .465, [front - .012, y, 0], 'x',
      profile.frontRgb !== false, { ...caseFan, intake: true })
  }
  if (profile.rearFan) {
    fan(root, palette, effects, mm(profile.rearFanSize || 120) * .475,
      [rearX + .028, top - .091, trayZ + rearWidth * .50], 'x', profile.rearRgb !== false, caseFan)
  }
}

function motherboard(root, palette, width, height, part) {
  box(root, palette.pcb, [width, height, .003], [0, 0, 0])
  const artwork = new T.Mesh(new T.PlaneGeometry(width - .001, height - .001), new T.MeshStandardMaterial({
    map: boardTexture(width, height, part.brand), roughness: .72, metalness: .12,
  }))
  artwork.position.z = .0016
  root.add(artwork)
  const simple = /h610/i.test(part.slug)
  const sink = /asus-tuf/i.test(part.slug) ? palette.grey : palette.black
  box(root, simple ? palette.silver : sink, [.035, height * .34, .023], [-width * .39, height * .30, .011], .002)
  if (!simple) box(root, sink, [.082, .025, .013], [-width * .17, height * .41, .009], .001)
  for (let i = 0; i < 4; i++) {
    box(root, palette.silver, [.018, .018, .016], [-width / 2 + .012, height * .14 + i * .024, .013], .001)
  }
  box(root, palette.grey, [.05, .049, .007], [width * .21, -height * .30, .007])
  for (const x of [-width * .46, width * .46]) {
    for (const y of [-height * .46, height * .46]) disk(root, palette.silver, .0035, .002, [x, y, .003])
  }
  for (let i = 0; i < 8; i++) {
    disk(root, palette.silver, .0038, .009, [-width * .32 + i * .010, height * .33, .007])
    disk(root, palette.black, .0034, .0004, [-width * .32 + i * .010, height * .33, .0116])
    box(root, palette.silver, [.004, .0006, .0003], [-width * .32 + i * .010, height * .33, .012])
  }
  // Repeated SMD packages use a single draw call instead of individual meshes.
  const smd = new T.InstancedMesh(new T.BoxGeometry(.003, .0016, .0013), palette.grey, 100)
  const matrix = new T.Matrix4()
  for (let i = 0; i < 100; i++) {
    const x = -width * .42 + ((i * 37) % 83) / 100 * width
    const y = -height * .44 + ((i * 19) % 41) / 100 * height
    smd.setMatrixAt(i, matrix.makeTranslation(x, y, .0027))
  }
  root.add(smd)
  for (let i = 0; i < 6; i++) {
    box(root, palette.grey, [.008, .008, .006], [-width * .30 + i * .011, height * .285, .0045], .0005)
  }
  // CMOS battery, chipset fins and PCIe retention clips.
  disk(root, palette.black, .0115, .003, [-width * .30, -height * .32, .003])
  disk(root, palette.silver, .010, .001, [-width * .30, -height * .32, .005])
  fins(root, palette.grey, [.001, .040, .003], 12, [width * .13, -height * .30, .011], [.003, 0])
  for (let i = 0; i < 6; i++) {
    box(root, palette.black, [.011, .014, .005], [-width * .32 + i * .016, -height * .34, .004])
  }
  for (let i = 0; i < 11; i++) {
    box(root, palette.trace, [width * .47, .0006, .0004], [width * .07, -.019 - i * .005, .0018])
  }
  const slots = Math.min(4, Math.max(2, Number(part?.dimensions?.dimm_slots) || 4))
  for (let i = 0; i < slots; i++) {
    box(root, palette.black, [.005, .136, .004], [width * .20 + i * .010, height * .13, .003])
    for (const sign of [-1, 1]) box(root, palette.grey, [.006, .008, .007],
      [width * .20 + i * .010, height * .13 + sign * .068, .005], .0006)
  }
  box(root, palette.grey, [.094, .008, .007], [-width * .255, -height * .16, .004])
  box(root, palette.black, [.089, .0016, .001], [-width * .255, -height * .16, .008])
  box(root, palette.grey, [.009, .012, .010], [-width * .255 + .049, -height * .16, .005], .001)
  for (const x of [-.011, .011]) {
    const lever = box(root, palette.silver, [.0014, .049, .0014], [-width * .15 + x * 1.9, height * .19, .009])
    lever.rotation.z = -.04
  }
  box(root, palette.silver, [.044, .043, .006], [-width * .15, height * .19, .005])
  box(root, palette.black, [.037, .035, .003], [-width * .15, height * .19, .009], .001)
  box(root, palette.black, [.008, .049, .010], [width * .45, height * .12, .007], .001)
  badge(root, part.brand || 'MAINBOARD', .065, .014, [-width * .24, -height * .34, .004])
}

function gpu(root, palette, effects, length, width, thickness, part) {
  const style = gpuProfiles[part.slug] || { finish: '#252525', detail: '#555', label: part.brand }
  const shroud = metal(style.finish, .54, .18)
  const accent = metal(style.detail, .45, .24)
  const center = length / 2
  box(root, palette.dark, [length - .010, thickness * .62, width * .91], [center, .002, 0], .003)
  box(root, shroud, [length + .001, .003, width - .002], [center, thickness / 2, 0], .0015)
  for (const x of [.023, length * .47, length - .022]) {
    for (const z of [-width * .34, width * .34]) {
      const screw = disk(root, palette.silver, .0023, .001, [x, thickness / 2 + .002, z])
      screw.rotation.x = 0
    }
  }
  const copper = metal('#b88b61', .30, .8)
  for (const z of [-width * .29, width * .29]) {
    cable(root, [[.019, -.001, z], [length * .25, thickness * .20, z],
      [length * .72, thickness * .20, z], [length - .014, -.003, z]], copper, .0022)
  }
  const backplateSlots = new T.InstancedMesh(new T.BoxGeometry(.0035, .0005, width * .42), palette.black, 14)
  const slotMatrix = new T.Matrix4()
  for (let i = 0; i < 14; i++) backplateSlots.setMatrixAt(i,
    slotMatrix.makeTranslation(length * .56 + i * length * .025, thickness / 2 + .0018, 0))
  root.add(backplateSlots)
  fins(root, palette.silver, [.0012, thickness * .67, width * .86], 28, [length / 29, -.001, 0], [length / 29, 0])
  const listed = Number(part.dimensions.fan_count)
  const count = style.fans || (listed >= 1 && listed <= 3 ? listed : length < .18 ? 1 : length < .30 ? 2 : 3)
  const radius = Math.min(.050, width * .42, length / (count * 2.13))
  for (const sign of [-1, 1]) {
    box(root, shroud, [length, thickness * .3, width / 2 - radius * .82],
      [center, -thickness * .35, sign * (width / 4 + radius * .41)], style.round ? .004 : .002)
  }
  box(root, shroud, [.013, thickness * .8, width], [length - .007, -.002, 0], .004)
  const fascia = box(root, shroud, [length * .89, thickness * .56, .004], [center, .004, width / 2 - .003], .0017)
  fascia.rotation.z = style.pulse ? .025 : 0
  box(root, accent, [length * .91, .0025, .002], [center, thickness * .34, width * .495], .001)
  if (style.blue) {
    box(root, metal(style.blue), [length * .44, .004, .003], [length * .71, -.005, width / 2], .001)
  }
  for (let index = 0; index < count; index++) {
    const rotorPosition = [length * (index + .5) / count, -thickness / 2 - .001, 0]
    fan(root, palette, effects, radius, rotorPosition, '-y', false, { frame: shroud, detail: accent })
  }
  if (style.rgb) {
    const led = metal('#e1ded9', .31, .10)
    box(root, led, [.003, thickness * .70, width - .019], [length + .001, -.002, 0], .001)
    addLed(root, effects, led, {
      position: [length + .003, -.002, 0], size: [width, thickness * .90], reach: .085, rotation: Math.PI / 2,
    })
  }
  box(root, palette.silver, [.003, thickness + .018, width], [0, 0, 0])
  for (let i = 0; i < 3; i++) {
    box(root, palette.black, [.0035, .010, .017], [-.002, -thickness * .16, (i - 1) * .021])
  }
  badge(root, style.label || part.brand, Math.min(.125, length * .70), .012,
    [length * .53, .002, width / 2 + .001], { background: style.finish, ink: style.ink })
}

function cable(root, points, material, radius = .004) {
  const curve = new T.CatmullRomCurve3(points.map(point => new T.Vector3(...point)))
  root.add(new T.Mesh(new T.TubeGeometry(curve, 16, radius, 6), material))
}

function airCooler(node, palette, effects, part) {
  const dual = /ak620/i.test(part.slug)
  const noctua = part.slug === 'noctua-nh-u12a'
  const spectrum = /hyper-212-spectrum/.test(part.slug)
  const rgb = spectrum || /argb|rgb/i.test(part.name)
  const height = measure(part, 'height_mm', dual ? 160 : 150, 32, 180)
  const finWidth = dual ? .046 : spectrum ? .047 : .068
  const finLength = noctua ? .121 : dual || spectrum ? .116 : .111
  const positions = dual ? [-.035, .035] : [-.011]
  const pipe = spectrum || noctua ? palette.silver : metal('#ad7c61', .32, .73)
  box(node, palette.silver, [.045, .046, .011], [0, 0, .014], .0012)
  const stackDepth = height - .031
  const finCount = 32
  // Each tower uses real fin gaps so light can reach it at grazing angles.
  for (const x of positions) {
    fins(node, palette.silver, [finWidth, finLength, .0008], finCount, [x, 0, .026], [0, stackDepth / finCount])
    if (dual) box(node, palette.black, [finWidth + .003, finLength + .004, .004], [x, 0, height - .004], .0014)
    const heatpipes = noctua ? 7 : dual ? 6 : 4
    for (let i = 0; i < heatpipes; i++) {
      const y = -.036 + i * .072 / (heatpipes - 1)
      cable(node, [[0, y * .56, .015], [x / 2, y * .81, .019], [x, y, .029], [x, y, height - .003]], pipe, .0026)
      if (!dual) disk(node, palette.silver, .0033, .008, [x, y, height - .006])
    }
  }
  const fanStyle = noctua ? {
    square: true, frame: metal('#ad9272', .79, .02), blades: metal('#684638', .67, .02),
  } : { square: true }
  fan(node, palette, effects, .053, [dual ? .064 : .036, 0, height * .57], 'x', rgb, fanStyle)
  if (dual) fan(node, palette, effects, .053, [.008, 0, height * .57], 'x', false, fanStyle)
  if (noctua) fan(node, palette, effects, .053, [-.054, 0, height * .57], 'x', false, fanStyle)
}

// Scene coordinates are metres. Anchors are relative to the case tray, board and socket.
export function createAssembly(parts, draw) {
  const root = new T.Group()
  const nodes = new Map()
  const effects = { rotors: [], leds: [] }
  const palette = {
    black: metal('#181818', .58, .12), grey: metal('#484848', .55, .32), silver: metal('#babbb8', .29, .71),
    pcb: metal('#252523', .70, .04), gold: metal('#bf943d', .30, .72), dark: metal('#242425', .66, .17),
    rotor: metal('#2c2b2a', .55, .07), trace: metal('#7b7466', .64, .19),
  }
  // Keep even unused shared materials in the disposal scope.
  root.userData.materials = Object.values(palette)
  const pcCase = parts.case
  const white = /white|trắng/i.test([pcCase?.dimensions.color, pcCase?.slug, pcCase?.name].join(' '))
  const profile = caseProfiles[pcCase?.slug] || {
    length: 460, width: 230, height: 465, front: 'fineMesh',
    finish: white ? '#d5d4d2' : '#232323', trim: white ? '#bfbfbd' : '#171717',
    interior: white ? '#b9b9b7' : undefined,
  }
  const caseLength = measure(pcCase, 'length_mm', profile.length, 290, 650)
  const caseHeight = measure(pcCase, 'height_mm', profile.height, 275, 670)
  const caseWidth = measure(pcCase, 'width_mm', profile.width, 150, 360)
  const trayZ = -caseWidth / 2 + (profile.dualChamber ? .087 : .021)
  const aio = /aio|liquid|nautilus/i.test(parts.cooling?.dimensions.cooler_type || parts.cooling?.name || '')
  const layout = { length: caseLength, height: caseHeight, width: caseWidth,
    profile, white, trayZ, glassRoof: profile.roof === 'glass' && !aio }
  const format = String(parts.mainboard?.dimensions.form_factor || '').replace(/[- ]/g, '').toUpperCase()
  const itx = /ITX/.test(format)
  const matx = /MATX|MICROATX/.test(format) || (profile.frontFans && !format)
  const boardWidth = itx ? .17 : /h610m-g/.test(parts.mainboard?.slug || '') ? .211 : .244
  const boardHeight = itx ? .17 : matx ? .244 : .305
  const board = [-caseLength / 2 + boardWidth / 2 + .019, caseHeight - boardHeight / 2 - .046, trayZ]
  const socket = [board[0] - boardWidth * .15, board[1] + boardHeight * .19, board[2] + .008]
  const gpuWidth = measure(parts.vga, 'width_mm', 115, 65, 170)
  const gpuThickness = measure(parts.vga, 'thickness_mm', 42, 18, 95)
  const anchor = {
    case: [0, 0, 0], mainboard: board, cpu: socket, cooling: socket,
    ram: [board[0] + boardWidth * .20, board[1] + boardHeight * .13, board[2] + .008],
    storage: [board[0] - boardWidth * .20, board[1] - boardHeight * .02, board[2] + .008],
    vga: [-caseLength / 2 + .012, board[1] - boardHeight * .17 - gpuThickness * .45, board[2] + gpuWidth / 2 + .012],
    psu: [-caseLength / 2 + .084, profile.dualChamber ? .116 : .069, profile.dualChamber ? -caseWidth / 2 + .040 : 0],
  }
  const separation = {
    case: [0, 0, 0], mainboard: [-.09, .12, .09], cpu: [-.13, .24, .16], cooling: [.06, .29, .2],
    ram: [.14, .16, .20], storage: [.23, .07, .24], vga: [-.11, -.015, .30], psu: [-.15, -.07, .24],
  }
  for (const [slot, position] of Object.entries(anchor)) {
    const part = parts[slot]
    if (!part) continue
    const node = new T.Group()
    const previousLedCount = effects.leds.length
    node.position.set(...position)
    node.userData.slot = slot
    node.userData.mount = new T.Vector3(...position)
    node.userData.separation = new T.Vector3(...separation[slot])
    nodes.set(slot, node)
    root.add(node)
    if (slot === 'case') caseFrame(node, palette, effects, layout)
    if (slot === 'mainboard') motherboard(node, palette, boardWidth, boardHeight, part)
    if (slot === 'cpu') {
      const intel = /intel/i.test(part.brand)
      box(node, palette.pcb, [intel ? .0375 : .04, intel ? .045 : .04, .002], [0, 0, .001], .0008)
      box(node, palette.silver, [intel ? .031 : .034, intel ? .039 : .034, .003], [0, 0, .003], .0017)
      if ((part.dimensions.socket === 'AM5' || /7[0678]\d{2}|7800x3d/i.test(part.slug)) && !intel) {
        for (const x of [-.017, .017]) {
          for (const y of [-.012, .012]) box(node, palette.silver, [.007, .005, .003], [x, y, .003], .001)
        }
      }
      const model = part.name.match(/\b\d{4,5}(?:X3D|[A-Z]+)?\b/i)?.[0]
      badge(node, model || (intel ? 'INTEL CORE' : 'AMD RYZEN'), .025, .008, [0, 0, .0046],
        { background: '#b2b5b3', ink: '#414342' })
    }
    if (slot === 'ram') {
      const modules = Math.min(4, Math.max(1, Number(part.dimensions.module_count) || (/2\s*[x×]|2 thanh/i.test(part.name) ? 2 : 1)))
      const hasRgb = /rgb/i.test(part.name)
      const beastDdr4 = /^kingston-fury-beast-.*ddr4$/.test(part.slug)
      const vengeance = /corsair-vengeance-rgb/.test(part.slug)
      const whiteRam = /white|trắng/i.test([part.dimensions.color, part.slug, part.name].join(' '))
      const height = measure(part, 'height_mm', vengeance ? 44 : 35, 25, 65)
      const spreader = whiteRam ? metal('#dfdfe2', .51, .24) : palette.dark
      const inlay = whiteRam ? metal('#a5a6ab', .53, .38) : palette.grey
      const orientation = new T.Matrix4().makeBasis(new T.Vector3(0, 1, 0), new T.Vector3(0, 0, 1), new T.Vector3(1, 0, 0))
      for (let i = 0; i < modules; i++) {
        const x = .01 * i
        box(node, palette.gold, [.0018, .132, .005], [x, 0, .003])
        box(node, spreader, [.0068, .133, height - .007], [x, 0, height / 2], .0014)
        if (beastDdr4) {
          const face = photoFace(node, [furyDdr4, 416, 416, 20, 159, 376, 98], .133, height - .001,
            [x + .0035, 0, height * .48], draw)
          face.quaternion.setFromRotationMatrix(orientation)
        } else {
          for (let j = 0; j < 3; j++) {
            box(node, inlay, [.0012, .029, .002], [x + .0035, -.037 + j * .035, height * .73]).rotation.x = -.22
          }
          const label = vengeance ? 'VENGEANCE' : /kingston/i.test(part.brand) ? 'FURY BEAST' : part.brand
          const face = badge(node, label, .062, .010, [x + .0035, -.018, height * .51],
            whiteRam ? { background: '#dfdfe2', ink: '#313136' } : undefined)
          face.quaternion.setFromRotationMatrix(orientation)
        }
        if (hasRgb) {
          const rgb = metal('#c9c7c4', .46, .04)
          const barHeight = vengeance ? .010 : .004
          box(node, rgb, [.006, .129, barHeight], [x, 0, height - barHeight / 2], .001)
          addLed(node, effects, rgb, {
            position: [x, 0, height + .001], size: [.016, .146], reach: .070,
          })
        }
      }
    }
    if (slot === 'storage') {
      const isM2 = /nvme|m\.2/i.test(part.dimensions.interface || part.name)
      const length = measure(part, 'length_mm', isM2 ? 80 : 100, 20, 150)
      if (!isM2) node.position.copy(node.userData.mount.set(caseLength * .25, .055, -caseWidth * .25))
      const isNv3 = part.slug === 'kingston-nv3-2tb'
      const is990 = part.slug === 'ssd-samsung-990-pro-1tb'
      const pcb = isNv3 ? metal('#153c8a', .59, .13) : palette.pcb
      box(node, isM2 ? pcb : palette.black, [length, isM2 ? .022 : .069, isM2 ? .003 : .008], [0, 0, 0], .0005)
      if (isM2) {
        box(node, palette.gold, [.0045, .017, .0015], [length / 2 - .002, 0, .001])
        disk(node, palette.silver, .0021, .0017, [-length / 2 + .003, 0, .001])
      }
      if (isNv3 || is990) {
        const photo = isNv3 ? [nv3, 416, 416, 21, 156, 373, 103] : [samsung990, 1164, 776, 117, 259, 928, 257]
        photoFace(node, photo, length * .99, .022, [0, 0, .0016], draw)
      } else {
        box(node, palette.black, [length * .82, isM2 ? .018 : .063, .0017], [0, 0, .003])
        badge(node, /crucial/i.test(part.brand) ? 'crucial  |  P3 Plus' : part.brand, length * .72, .013,
          [0, 0, .0041])
      }
    }
    if (slot === 'vga') {
      const length = measure(part, 'length_mm', gpuProfiles[part.slug]?.length || (/4080|5070/i.test(part.name) ? 305 : 237), 120, 380)
      gpu(node, palette, effects, length, gpuWidth, gpuThickness, part)
    }
    if (slot === 'psu') {
      const length = measure(part, 'length_mm', 140, 95, 220)
      if (profile.dualChamber) node.rotation.x = -Math.PI / 2
      box(node, palette.black, [length, .085, .150], [length / 2 - .07, 0, 0], .002)
      fan(node, palette, effects, .048, [length / 2 - .07, .044, 0], 'y', false)
      for (let i = -4; i <= 4; i++) {
        const z = i * .010
        box(node, palette.black, [2 * Math.sqrt(.052 ** 2 - z ** 2), .002, .0017], [length / 2 - .07, .052, z])
      }
      badge(node, part.name.match(/\d{3,4}\s*W/i)?.[0] || part.brand, .080, .018, [0, 0, .076])
      if (parts.vga && !profile.dualChamber) {
        const tip = new T.Vector3(...anchor.vga).sub(node.position)
        tip.x += Math.min(.16, measure(parts.vga, 'length_mm', 237, 120, 380) * .73)
        tip.z += gpuWidth / 2
        const start = length - .066
        for (const offset of [-.006, 0, .006]) {
          cable(node, [[start, .013, .045 + offset], [start + .035, .02, .065 + offset],
            [tip.x + .04, tip.y - .054, tip.z + .016 + offset], [tip.x, tip.y - .009, tip.z + offset]],
          palette.black, .002)
        }
      }
    }
    if (slot === 'cooling') {
      if (aio) {
        const size = measure(part, 'radiator_size_mm', 240, 120, 420)
        const radiatorLength = measure(part, 'length_mm', size * 1000 + 12, 125, 470)
        const thickness = measure(part, 'thickness_mm', 26, 20, 50)
        const top = caseHeight - socket[1] - .013 - thickness / 2
        const topX = -socket[0]
        const topZ = -socket[2]
        const frame = /^white$/i.test(part.dimensions.color) ? metal('#b8c1c8', .75, .02) : palette.black
        box(node, frame, [radiatorLength, thickness, .121], [topX, top, topZ], .0015)
        const fans = Number(part.dimensions.fan_count) || (size >= .35 ? 3 : size >= .23 ? 2 : 1)
        const fanY = top - thickness / 2 - .023
        for (let i = 0; i < fans; i++) fan(node, palette, effects, size / fans * .44,
          [topX + size * ((i + .5) / fans - .5), fanY, topZ], '-y', /argb|rgb/i.test(part.name), { square: true, frame })
        disk(node, frame, .031, .025, [0, 0, .022])
        fins(node, palette.grey, [radiatorLength - .034, .001, .001], 28,
          [topX, top - thickness / 2 - .001, topZ - .052], [0, .0038])
        if (/argb|rgb/i.test(part.name)) {
          const pumpMaterial = metal('#e5e5e5', .28, .05)
          const pumpRing = new T.Mesh(new T.TorusGeometry(.026, .0018, 8, 48), pumpMaterial)
          pumpRing.position.set(0, 0, .035)
          node.add(pumpRing)
          addLed(node, effects, pumpMaterial, { position: [0, 0, .038], size: [.070, .070], reach: .085 })
        }
        for (const dx of [-.012, .012]) cable(node, [[dx, .015, .03], [.10 + dx, .035, .10],
          [topX + size / 2 + dx, top * .63, topZ + .02], [topX + size / 2 + dx, top, topZ]], frame, .005)
        badge(node, part.brand, .046, .012, [0, 0, .036])
      } else airCooler(node, palette, effects, part)
    }
    for (let i = previousLedCount; i < effects.leds.length; i++) effects.leds[i].slot = slot
  }
  // Route the ATX and EPS looms to the tray cut-outs. Keep them on the
  // motherboard node so visibility and exploded assembly remain consistent.
  if (parts.psu && nodes.has('mainboard')) {
    const node = nodes.get('mainboard')
    const sleeve = metal(white ? '#c2c5cc' : '#343840', .88, .02)
    root.userData.materials.push(sleeve)
    const x = boardWidth * .45
    const y = boardHeight * .12
    box(node, palette.black, [.012, .050, .014], [x, y, .010], .001)
    for (let i = 0; i < 12; i++) {
      const dy = (i - 5.5) * .0036
      cable(node, [[x, y + dy, .017], [x + .027, y + dy, .039],
        [x + .048, y + dy - .006, .032], [x + .052, y + dy - .012, -.010]], sleeve, .00135)
    }
    for (const dx of [.025, .040]) box(node, palette.black, [.003, .046, .004], [x + dx, y - .003, .038], .0005)
    for (let i = 0; i < 8; i++) {
      const dx = i * .0032
      cable(node, [[-boardWidth * .29 + dx, boardHeight * .43, .013],
        [-boardWidth * .30 + dx, boardHeight * .50, .024],
        [-boardWidth * .30 + dx, boardHeight * .54, -.015]], sleeve, .0012)
    }
  }
  root.traverse(mesh => {
    if (!mesh.isMesh || mesh.material.transparent) return
    mesh.receiveShadow = true
    mesh.castShadow = mesh.geometry.type !== 'PlaneGeometry'
  })
  for (const rotor of effects.rotors) rotor.traverse(mesh => { mesh.castShadow = false })
  return { root, nodes, effects, layout }
}
