import test from 'node:test'
import assert from 'node:assert/strict'
import { monitorCabinet, monitorSurface } from '../src/components/showroom/monitorGeometry.js'

test('a flat display stays planar while curved ultrawide edges turn toward the viewer', () => {
  const flat = monitorSurface(.79722, .33372)
  const curved = monitorSurface(.79722, .33372, 1)
  try {
    assert.equal(flat.boundingBox.max.z, 0)
    assert.ok(curved.boundingBox.max.z > .075)
    assert.ok(Math.abs(curved.boundingBox.min.z) < .00001)
    assert.ok(Math.abs(curved.boundingBox.min.x + curved.boundingBox.max.x) < .00001)
    assert.ok(curved.attributes.normal.getZ(0) > .9)
    assert.ok(curved.attributes.normal.getX(0) > 0, 'left edge must face inward')
    assert.ok(curved.attributes.uv.count === curved.attributes.position.count)
  } finally { flat.dispose(); curved.dispose() }
})

test('1000R bends more strongly than 1500R at the same ultrawide size', () => {
  const tight = monitorSurface(.79722, .33372, 1)
  const gentle = monitorSurface(.79722, .33372, 1.5)
  try {
    assert.ok(tight.boundingBox.max.z > gentle.boundingBox.max.z * 1.4)
    assert.ok(tight.boundingBox.max.x < gentle.boundingBox.max.x)
    assert.ok(Math.abs(tight.boundingBox.max.y - .33372 / 2) < .00001)
  } finally { tight.dispose(); gentle.dispose() }
})

test('curved cabinet encloses its display without invalid vertices or open-ended thickness', () => {
  const shell = monitorCabinet(.8066, .3809, 1)
  const panel = monitorSurface(.79722, .33372, 1)
  try {
    assert.ok(shell.boundingBox.min.x < panel.boundingBox.min.x)
    assert.ok(shell.boundingBox.max.x > panel.boundingBox.max.x)
    assert.ok(shell.boundingBox.min.y < panel.boundingBox.min.y)
    assert.ok(shell.boundingBox.max.y > panel.boundingBox.max.y)
    assert.ok(shell.boundingBox.min.z < -.024)
    assert.ok([...shell.attributes.position.array].every(Number.isFinite))
  } finally { shell.dispose(); panel.dispose() }
})
