import * as T from 'three'

// Deterministic board artwork: routed traces, solder pads and silkscreen stay
// registered when the assembly is rebuilt or a different part is selected.
export function boardTexture(width, height, brand) {
  const canvas = document.createElement('canvas')
  canvas.width = 1024
  canvas.height = Math.round(1024 * height / width)
  const ctx = canvas.getContext('2d')
  const h = canvas.height
  ctx.fillStyle = '#262c2b'
  ctx.fillRect(0, 0, 1024, h)
  ctx.lineWidth = 1.2
  for (let i = 0; i < 135; i++) {
    const x = 32 + (i * 73) % 940
    const y = 28 + (i * 97) % (h - 70)
    const run = 12 + (i * 19) % 110
    ctx.strokeStyle = i % 4 ? '#465049' : '#646b5a'
    ctx.beginPath()
    ctx.moveTo(x, y)
    ctx.lineTo(x + run * .4, y)
    ctx.lineTo(x + run * .65, y + run * .25)
    ctx.lineTo(x + run, y + run * .25)
    ctx.stroke()
    ctx.fillStyle = '#929a86'
    ctx.fillRect(x - 1, y - 1, 2.5, 2.5)
  }
  ctx.strokeStyle = '#a4ada0'
  ctx.lineWidth = 1
  for (let i = 0; i < 45; i++) {
    const x = 45 + (i * 139) % 920
    const y = 40 + (i * 67) % (h - 80)
    ctx.strokeRect(x, y, 17 + i % 9, 10)
    ctx.fillStyle = '#8d998e'
    ctx.font = '9px monospace'
    ctx.fillText(`R${i + 12}`, x, y - 3)
  }
  ctx.fillStyle = '#c2c8be'
  ctx.font = 'bold 22px monospace'
  ctx.fillText(String(brand || 'PIXELCORE').toUpperCase(), 56, h - 48)
  ctx.font = '11px monospace'
  ctx.fillText('PCI_E1     M2_1     USB     JAUD1', 170, h - 26)
  const texture = new T.CanvasTexture(canvas)
  texture.colorSpace = T.SRGBColorSpace
  texture.anisotropy = 4
  return texture
}
