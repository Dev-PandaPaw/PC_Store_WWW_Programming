import * as T from 'three'
import { RoundedBoxGeometry } from 'three/addons/geometries/RoundedBoxGeometry.js'
import { resolveProductImage } from '../../assets/productImages'
import { monitorProfiles } from './modelProfiles'
import { monitorCabinet, monitorSurface } from './monitorGeometry'

export const deskHeight = .74
export const deskCasePosition = [.45, deskHeight, -.012]
// Local +X faces the front grille. Yaw reveals it without tilting the tower.
export const deskCaseYaw = -Math.PI / 4.5
const monitorX = -.22
const monitorZ = -.20

function material(color, roughness = .62, metalness = .05) {
  return new T.MeshStandardMaterial({ color, roughness, metalness })
}

function block(root, surface, size, position, radius = 0) {
  const geometry = radius ? new RoundedBoxGeometry(...size, 2, radius) : new T.BoxGeometry(...size)
  const mesh = new T.Mesh(geometry, surface)
  mesh.position.set(...position)
  mesh.castShadow = mesh.receiveShadow = true
  root.add(mesh)
  return mesh
}

function oakTexture() {
  const canvas = document.createElement('canvas')
  canvas.width = 1024
  canvas.height = 256
  const ctx = canvas.getContext('2d')
  ctx.fillStyle = '#8c654c'
  ctx.fillRect(0, 0, 1024, 256)
  for (let i = 0; i < 360; i++) {
    const y = (i * 139.71) % 256
    const wave = 1 + i % 5
    ctx.strokeStyle = i % 3 === 0 ? 'rgba(235, 194, 151, .16)' : 'rgba(49, 27, 21, .14)'
    ctx.lineWidth = .3 + i % 4 * .27
    ctx.beginPath()
    ctx.moveTo(0, y)
    ctx.bezierCurveTo(350, y + wave, 650, y - wave * 2, 1024, y + wave)
    ctx.stroke()
  }
  const map = new T.CanvasTexture(canvas)
  map.colorSpace = T.SRGBColorSpace
  map.anisotropy = 4
  return map
}

export function createDesk() {
  const root = new T.Group()
  const paint = material('#26303a', .72, .08)
  const wall = material('#52606a', .94, 0)
  const woodEdge = material('#88654d', .72, 0)
  const wood = new T.MeshStandardMaterial({ map: oakTexture(), roughness: .65 })
  block(root, woodEdge, [1.51, .034, .73], [0, deskHeight - .019, 0], .006)
  const tabletop = new T.Mesh(new T.PlaneGeometry(1.494, .714), wood)
  tabletop.rotation.x = -Math.PI / 2
  tabletop.position.y = deskHeight
  tabletop.receiveShadow = true
  root.add(tabletop)
  const backdrop = block(root, wall, [12, 4, .06], [0, 1.95, -.56])
  backdrop.castShadow = false
  for (const x of [-.66, .66]) {
    for (const z of [-.28, .28]) block(root, paint, [.042, .709, .042], [x, .355, z], .003)
    block(root, paint, [.041, .036, .595], [x, .13, 0], .003)
  }
  block(root, paint, [1.34, .045, .03], [0, .675, -.26], .002)
  const mat = material('#29363b', .92, 0)
  block(root, mat, [.68, .004, .31], [-.21, deskHeight + .002, .165], .013)
  const plastic = material('#171f28', .67, .05)
  const keyboard = block(root, plastic, [.39, .019, .13], [-.27, deskHeight + .013, .165], .005)
  keyboard.rotation.y = .035
  const keys = new T.InstancedMesh(new T.BoxGeometry(.018, .004, .015), material('#495965', .74), 84)
  const matrix = new T.Matrix4()
  for (let row = 0; row < 6; row++) {
    for (let col = 0; col < 14; col++) keys.setMatrixAt(row * 14 + col,
      matrix.makeTranslation(-.446 + col * .0255, deskHeight + .024, .114 + row * .0195))
  }
  keys.receiveShadow = true
  root.add(keys)
  const mouse = block(root, plastic, [.063, .033, .103], [.045, deskHeight + .020, .163], .015)
  mouse.rotation.y = -.11
  block(root, mat, [.009, .009, .016], [.044, deskHeight + .036, .138], .003)
  return root
}

function displaySize(product) {
  const diagonalSpec = product.technicalSpecs?.find(spec => /inch|đường chéo/i.test(spec.label))
  const diagonalInName = product.name.match(/\b(\d{2}(?:[.,]\d+)?)\s*(?:inch|″|")/i)?.[1]
  const diagonal = Number.parseFloat(String(diagonalSpec?.value ?? diagonalInName ?? 27).replace(',', '.'))
  const resolution = product.technicalSpecs?.find(spec => /độ phân giải|resolution/i.test(spec.label))?.value
  const pixels = resolution?.match(/(\d{3,4})\s*[x×]\s*(\d{3,4})/i)
  const ratio = pixels ? T.MathUtils.clamp(Number(pixels[1]) / Number(pixels[2]), 1.3, 3.6) : 16 / 9
  const height = (Number.isFinite(diagonal) ? T.MathUtils.clamp(diagonal, 17, 49) : 27) * .0254 / Math.hypot(ratio, 1)
  return [height * ratio, height]
}

function wallpaper() {
  const canvas = document.createElement('canvas')
  canvas.width = 640
  canvas.height = 360
  const ctx = canvas.getContext('2d')
  const backdrop = ctx.createLinearGradient(0, 0, 620, 365)
  backdrop.addColorStop(0, '#142a43')
  backdrop.addColorStop(.50, '#31566a')
  backdrop.addColorStop(1, '#735959')
  ctx.fillStyle = backdrop
  ctx.fillRect(0, 0, 640, 360)
  for (const [color, start, crest, end] of [
    ['#b78676', 295, 48, 280], ['#5b8894', 324, 108, 307], ['#264d62', 355, 166, 329], ['#162e4a', 393, 222, 367],
  ]) {
    ctx.fillStyle = color
    ctx.beginPath()
    ctx.moveTo(-20, start)
    ctx.bezierCurveTo(188, crest, 330, crest, 660, end)
    ctx.lineTo(660, 360)
    ctx.lineTo(-20, 360)
    ctx.fill()
  }
  const map = new T.CanvasTexture(canvas)
  map.colorSpace = T.SRGBColorSpace
  return map
}

function standBase(root, profile, frame) {
  const [width, depth, thickness] = (profile.foot || [225, 150, 12]).map(mm => mm / 1000)
  if (profile.stand === 'oval') {
    const foot = new T.Mesh(new T.CylinderGeometry(.5, .48, thickness, 48), frame)
    foot.position.y = thickness / 2
    foot.scale.set(width, 1, depth)
    foot.castShadow = foot.receiveShadow = true
    root.add(foot)
    return
  }
  if (profile.stand === 'wishbone' || profile.stand === 'polygon') {
    const outline = profile.stand === 'wishbone'
      ? [[-.12, -.5], [.12, -.5], [.5, .42], [.48, .5], [0, .02], [-.48, .5], [-.5, .42]]
      : [[-.29, -.5], [.29, -.5], [.5, -.18], [.45, .4], [.29, .5], [-.29, .5], [-.45, .4], [-.5, -.18]]
    const shape = new T.Shape(outline.map(([x, z]) => new T.Vector2(x * width, z * depth)))
    const addLayer = (surface, top, height) => {
      const base = new T.Mesh(new T.ExtrudeGeometry(shape, { depth: height, bevelEnabled: false }), surface)
      base.rotation.x = Math.PI / 2
      base.position.y = top
      base.castShadow = base.receiveShadow = true
      root.add(base)
    }
    const accentHeight = profile.footAccent ? .003 : 0
    addLayer(frame, thickness, thickness - accentHeight)
    if (accentHeight) addLayer(material(profile.footAccent), accentHeight, accentHeight)
    return
  }
  block(root, frame, [width, thickness, depth], [0, thickness / 2, 0], .006)
  if (profile.tray) block(root, material('#15191e', .81), [width * .67, .001, .008], [0, thickness + .0005, depth * .29], .0004)
}

function screenTexture(photo, draw) {
  if (!photo) return wallpaper()
  const [file, imageWidth, imageHeight, x, y, width, height] = photo
  const map = new T.TextureLoader().load(resolveProductImage('products/' + file), draw)
  map.colorSpace = T.SRGBColorSpace
  map.offset.set(x / imageWidth, (imageHeight - y - height) / imageHeight)
  map.repeat.set(width / imageWidth, height / imageHeight)
  map.anisotropy = 4
  return map
}

export function createMonitor(product, draw) {
  const root = new T.Group()
  const profile = monitorProfiles[product.slug] || {}
  const [width, height] = profile.panel?.map(mm => mm / 1000) || displaySize(product)
  const [cabinetWidth, cabinetHeight, cabinetDepth] =
    profile.cabinet?.map(mm => mm / 1000) || [width + .016, height + .024, .043]
  const clearance = (profile.clearance || 100) / 1000
  const white = /white|trắng/i.test(product.name) || /-w$/.test(product.slug)
  const frame = material(profile.finish || (white ? '#bec7ce' : '#202730'), .59, .09)
  const stem = material(profile.trim || (white ? '#a7b1b9' : '#3b434b'), .56, .14)
  const glassEdge = material('#181d23', .43, .13)
  root.position.set(monitorX, deskHeight, monitorZ)
  root.rotation.y = .08
  standBase(root, profile, frame)
  const neckWidth = (profile.neck || 45) / 1000
  const neckHeight = clearance + cabinetHeight * .32
  const neckZ = -.035
  block(root, stem, [neckWidth, neckHeight, Math.min(.040, neckWidth)], [0, neckHeight / 2, neckZ], .003)
  if (profile.neckAccent) {
    block(root, material(profile.neckAccent), [.019, .047, .002], [.013, clearance * .61, neckZ + .021], .001)
    block(root, glassEdge, [.013, .036, .002], [.013, clearance * .61, neckZ + .0225], .0008)
  }
  const cabinetCenter = clearance + cabinetHeight / 2
  const screenCenter = clearance + cabinetHeight - .006 - height / 2
  const radius = (profile.curvature || 0) / 1000
  if (radius > 0) {
    const cabinet = new T.Mesh(monitorCabinet(cabinetWidth, cabinetHeight, radius), frame)
    cabinet.position.set(0, cabinetCenter, .015)
    cabinet.castShadow = cabinet.receiveShadow = true
    root.add(cabinet)
    const bezel = new T.Mesh(monitorSurface(cabinetWidth - .003, height + .008, radius), glassEdge)
    bezel.position.set(0, screenCenter, .016)
    root.add(bezel)
    const sag = radius * (1 - Math.cos(cabinetWidth / (2 * radius)))
    const rearDepth = Math.max(.025, cabinetDepth - sag - .025)
    block(root, frame, [cabinetWidth * .48, cabinetHeight * .6, rearDepth],
      [0, cabinetCenter - .012, -.010 - rearDepth / 2], .009)
  } else {
    block(root, frame, [cabinetWidth, cabinetHeight, .014], [0, cabinetCenter, .009], .003)
    block(root, frame, [cabinetWidth * .68, cabinetHeight * .68, cabinetDepth - .014],
      [0, cabinetCenter - .012, .016 - (cabinetDepth + .014) / 2], .012)
    block(root, glassEdge, [cabinetWidth - .003, height + .008, .002], [0, screenCenter, .016], .001)
  }
  const face = new T.MeshBasicMaterial({ map: screenTexture(profile.photo, draw) })
  const screen = new T.Mesh(monitorSurface(width, height, radius), face)
  screen.position.set(0, screenCenter, .0171)
  root.add(screen)
  block(root, material(white ? '#7b8287' : '#8d969e'), [.023, .002, .0005], [0, clearance + .006, .0164])
  block(root, new T.MeshBasicMaterial({ color: '#b6c8cf' }), [.0018, .0012, .001], [cabinetWidth * .44, clearance + .005, .0164])
  return root
}

export const monitorPromptPosition = [monitorX, deskHeight + .294, monitorZ + .018]
