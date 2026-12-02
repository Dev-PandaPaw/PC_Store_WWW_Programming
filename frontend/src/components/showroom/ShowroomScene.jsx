import { memo, useEffect, useRef, useState } from 'react'
import * as T from 'three'
import { OrbitControls } from 'three/addons/controls/OrbitControls.js'
import { RoomEnvironment } from 'three/addons/environments/RoomEnvironment.js'
import { createAssembly } from './models'
import { createDesk, createMonitor, deskCasePosition, deskCaseYaw, deskHeight, monitorPromptPosition } from './deskScene'

const angles = {
  perspective: [1, .52, 1.43],
  front: [1, .12, .001],
  side: [.001, .09, 1],
}
const deskAngles = { perspective: [.76, .72, 2.4], front: [.001, .52, 2.4], side: [1.6, .56, 1.8] }

function dispose(root) {
  const geometries = new Set()
  const materials = new Set(root.userData.materials || [])
  root.traverse(object => {
    if (object.geometry) geometries.add(object.geometry)
    if (object.material) (Array.isArray(object.material) ? object.material : [object.material]).forEach(m => materials.add(m))
    if (object.isInstancedMesh) object.dispose()
  })
  geometries.forEach(geometry => geometry.dispose())
  const textures = new Set()
  materials.forEach(material => {
    Object.values(material).filter(value => value?.isTexture).forEach(value => textures.add(value))
    material.dispose()
  })
  textures.forEach(texture => texture.dispose())
}

function ShowroomScene({ parts, monitor, monitorPrompt, settings, command, onPick, capture, onAvailability }) {
  const surface = useRef(null)
  const engine = useRef(null)
  const runtime = useRef({ settings, onPick, onAvailability })
  const [status, setStatus] = useState('loading')
  const [retry, setRetry] = useState(0)
  useEffect(() => {
    runtime.current = { settings, onPick, onAvailability }
    engine.current?.refresh()
  }, [settings, onPick, onAvailability])

  useEffect(() => {
    const host = surface.current
    let renderer
    try {
      renderer = new T.WebGLRenderer({ antialias: true, alpha: true, powerPreference: 'default' })
    } catch {
      setStatus('unavailable')
      runtime.current.onAvailability(false)
      return
    }
    const canvas = renderer.domElement
    canvas.setAttribute('aria-label', 'Mô hình PC 3D tương tác')
    canvas.tabIndex = 0
    canvas.setAttribute('role', 'region')
    host.append(canvas)
    renderer.toneMapping = T.ACESFilmicToneMapping
    renderer.toneMappingExposure = 1.05
    renderer.shadowMap.enabled = true
    renderer.shadowMap.type = T.PCFShadowMap
    renderer.shadowMap.autoUpdate = false
    const scene = new T.Scene()
    scene.background = new T.Color('#171c24')
    scene.fog = new T.Fog('#171c24', 1.2, 3.5)
    const room = new RoomEnvironment()
    const reflections = new T.PMREMGenerator(renderer)
    const environment = reflections.fromScene(room, .035)
    room.dispose()
    reflections.dispose()
    scene.environment = environment.texture
    scene.environmentIntensity = .72
    const camera = new T.PerspectiveCamera(38, 1, .01, 30)
    let effects
    let loadingEffects = false
    const render = () => {
      if (effects) effects.render()
      else renderer.render(scene, camera)
    }
    const controls = new OrbitControls(camera, canvas)
    controls.enableDamping = true
    controls.minDistance = .36
    controls.maxDistance = 3.8
    controls.maxPolarAngle = Math.PI * .86
    controls.autoRotateSpeed = 1.35
    const ambient = new T.HemisphereLight('#dce8ff', '#35303c', .46)
    scene.add(ambient)
    const key = new T.DirectionalLight('#fff1df', 2.4)
    key.position.set(.64, 1.06, 1.28)
    key.target.position.y = .23
    key.castShadow = true
    key.shadow.mapSize.set(1024, 1024)
    Object.assign(key.shadow.camera, { left: -.60, right: .60, top: .60, bottom: -.60, near: .15, far: 3 })
    key.shadow.camera.updateProjectionMatrix()
    key.shadow.normalBias = .0015
    key.shadow.bias = -.0003
    key.shadow.radius = 2.2
    key.shadow.intensity = .80
    scene.add(key, key.target)
    const studioLights = []
    for (const [color, intensity, position] of [
      ['#b6d4ff', 1.65, [-1.3, .8, -.5]], ['#ffffff', .85, [1.2, .21, -.95]],
    ]) {
      const light = new T.DirectionalLight(color, intensity)
      light.position.set(...position)
      scene.add(light)
      studioLights.push(light)
    }
    const stage = new T.Mesh(
      new T.PlaneGeometry(200, 200),
      new T.MeshStandardMaterial({ color: '#10151d', roughness: .82, metalness: .06, envMapIntensity: .18 }),
    )
    stage.rotation.x = -Math.PI / 2
    stage.position.y = -.002
    stage.receiveShadow = true
    scene.add(stage)
    const shadowMap = new T.CanvasTexture(makeShadowTexture())
    const shadow = new T.Mesh(new T.PlaneGeometry(.77, .62), new T.MeshBasicMaterial({
      map: shadowMap, transparent: true, depthWrite: false, opacity: .44,
    }))
    shadow.rotation.x = -Math.PI / 2
    shadow.position.y = .001
    scene.add(shadow)
    let desk
    let monitorProduct
    let displayedMonitor
    let assembly
    let builtParts
    let display
    let alive = true
    let inView = true
    let contextReady = true
    let frame = 0
    let previous = 0
    let invalidated = false
    let started = 0
    let assemble = 0
    let selected
    let lastOptions
    let width = 0
    let height = 0
    let pixelRatio = 0
    let view = 'perspective'
    const target = new T.Vector3()
    const movement = new T.Vector3()
    const projectedPrompt = new T.Vector3()
    const ledColor = new T.Color()
    const spectrumColor = new T.Color()
    const fanOffColor = new T.Color('#8e8d89')
    const fanLitColor = new T.Color('#666463')
    const diffuserOffColor = new T.Color('#c9c7c4')
    const ledStates = new WeakMap()
    const outline = new T.BoxHelper(new T.Group(), '#64e4f0')
    outline.visible = false
    scene.add(outline)
    const reducedMotion = window.matchMedia('(prefers-reduced-motion: reduce)').matches
    const visible = () => alive && contextReady && inView && !document.hidden
    const queueFrame = () => { if (visible() && !frame) frame = requestAnimationFrame(tick) }
    const draw = () => { invalidated = true; queueFrame() }
    const updateVisibility = () => {
      if (visible()) { previous = 0; draw() }
      else if (frame) { cancelAnimationFrame(frame); frame = 0 }
    }

    function updateEffects(quality) {
      if (quality !== 'high') {
        effects?.dispose()
        effects = undefined
      } else if (!effects && !loadingEffects) {
        loadingEffects = true
        import('./postprocessing').then(({ createPostprocessing }) => {
          if (!alive || !contextReady || runtime.current.settings.quality !== 'high') return
          effects = createPostprocessing(renderer, scene, camera)
          if (width && height) effects.resize(width, height, pixelRatio)
          draw()
        }).catch(() => {
          // The directly rendered scene remains available if effects cannot load.
        }).finally(() => { loadingEffects = false })
      }
    }
    function setView(next = view) {
      view = next
      const { desk: onDesk, exploded } = runtime.current.settings
      const height = assembly?.layout.height || .49
      const spread = !onDesk && (exploded || assemble)
      const radius = onDesk ? Math.max(1.9, 2.30 / camera.aspect, 1.8 + height * .28)
        : (spread ? 1.44 : .96) * Math.max(1, height / .49) * Math.max(1, .94 / camera.aspect)
      if (onDesk) controls.target.set(.025, deskHeight + .115, -.035)
      else controls.target.set(0, height * (spread ? .70 : .48), spread ? .08 : 0)
      const direction = onDesk ? deskAngles[next] : angles[next]
      camera.position.copy(controls.target).add(target.set(...direction).normalize().multiplyScalar(radius))
      controls.update()
      draw()
    }
    function resize() {
      const { clientWidth, clientHeight } = host
      if (!clientWidth || !clientHeight) return
      const quality = { low: 1, medium: 1.5, high: 2 }[runtime.current.settings.quality]
      const nextRatio = Math.min(window.devicePixelRatio || 1, quality)
      if (clientWidth === width && clientHeight === height && nextRatio === pixelRatio) return
      width = clientWidth
      height = clientHeight
      pixelRatio = nextRatio
      renderer.setDrawingBufferSize(width, height, pixelRatio)
      effects?.resize(width, height, pixelRatio)
      const aspect = clientWidth / clientHeight
      const changed = Math.abs(camera.aspect - aspect) > .02
      camera.aspect = aspect
      camera.updateProjectionMatrix()
      if (changed && runtime.current.settings.desk) setView()
      draw()
    }
    function refresh(modelChanged = false) {
      const options = runtime.current.settings
      // White paint reflects substantially more light than the black chassis.
      // Reduce the studio fill and exposure together to retain panel shading;
      // RGB emission stays independent of the case finish and light rig.
      if (modelChanged || !lastOptions) {
        const whiteCase = assembly?.layout.white
        renderer.toneMappingExposure = whiteCase ? .88 : 1.05
        scene.environmentIntensity = whiteCase ? .38 : .72
        ambient.intensity = whiteCase ? .30 : .46
        key.intensity = whiteCase ? 1.8 : 2.4
        studioLights[0].intensity = whiteCase ? .75 : 1.65
        studioLights[1].intensity = whiteCase ? .55 : .85
      }
      if (options.quality !== lastOptions?.quality) {
        renderer.shadowMap.enabled = options.quality !== 'low'
        updateEffects(options.quality)
        resize()
      }
      if (modelChanged || options.desk !== lastOptions?.desk || options.exploded !== lastOptions?.exploded
          || options.hidden !== lastOptions?.hidden || options.glass !== lastOptions?.glass || options.quality !== lastOptions?.quality) {
        renderer.shadowMap.needsUpdate = true
      }
      if (options.desk !== lastOptions?.desk || options.exploded !== lastOptions?.exploded) {
        assemble = 0
        const extent = options.desk ? 1.3 : .60
        Object.assign(key.shadow.camera, { left: -extent, right: extent, top: extent, bottom: -extent })
        key.shadow.camera.updateProjectionMatrix()
        key.target.position.y = options.desk ? .84 : .23
        key.position.y = options.desk ? 1.80 : 1.06
        controls.minDistance = options.desk ? 1.1 : .36
        controls.maxDistance = options.desk ? 4.3 : 3.8
        controls.maxPolarAngle = Math.PI * (options.desk ? .53 : .86)
        controls.minAzimuthAngle = options.desk ? -.85 : -Infinity
        controls.maxAzimuthAngle = options.desk ? 1.28 : Infinity
        setView()
      }
      if (options.desk !== lastOptions?.desk) updateDesk()
      shadow.visible = !options.desk
      if (assembly) {
        assembly.root.position.set(...(options.desk ? deskCasePosition : [0, 0, 0]))
        assembly.root.rotation.y = options.desk ? deskCaseYaw : 0
      }
      lastOptions = options
      draw()
    }
    function tick(now) {
      frame = 0
      if (!visible()) return
      const options = runtime.current.settings
      if (!invalidated && options.quality !== 'high' && previous && now - previous < 1000 / 30 - 1) {
        queueFrame()
        return
      }
      invalidated = false
      const delta = previous ? Math.min(.05, (now - previous) / 1000) : 0
      previous = now
      controls.autoRotate = options.rotate && !reducedMotion
      let moving = false
      let animatedLights = false
      let highlightMoved = false
      if (assembly) {
        const glass = assembly.nodes.get('case')?.userData.glass
        if (glass) glass.visible = options.glass && !options.exploded && !assemble
        let order = 0
        for (const [slot, node] of assembly.nodes) {
          node.visible = !options.hidden.includes(slot)
          let spread = options.exploded ? 1 : 0
          if (assemble && slot !== 'case') {
            const elapsed = now - started - order++ * 290
            spread = 1 - T.MathUtils.smoothstep(elapsed, 0, 600)
            if (spread > 0) moving = true
          }
          movement.copy(node.userData.mount).addScaledVector(node.userData.separation, spread)
          const remaining = node.position.distanceToSquared(movement)
          if (remaining > 0) {
            renderer.shadowMap.needsUpdate = true
            if (slot === options.active) highlightMoved = true
          }
          if (reducedMotion || remaining < .00000003) node.position.copy(movement)
          else { node.position.lerp(movement, .24); moving = true }
        }
        if (assemble && now - started > 3100) {
          assemble = 0
          setView()
        }
        if (options.power && !reducedMotion) {
          assembly.effects.rotors.forEach(rotor => { rotor.rotation.z -= delta * 8 })
        }
        assembly.effects.leds.forEach((led, index) => {
          const { material, halo, light, diffuser, slot, ring, offColor = diffuserOffColor, emission } = led
          if (!assembly.nodes.get(slot).visible) return
          const style = options.rgb[slot] || options.rgb.all
          const powered = options.power && style.mode !== 'off' && style.brightness > 0
          const animate = powered && !reducedMotion && style.mode !== 'static' && style.speed > 0
          animatedLights ||= animate
          let state = ledStates.get(led)
          if (!state) { state = {}; ledStates.set(led, state) }
          const changed = state.style !== style || state.powered !== powered
          if (!changed && !animate) return
          state.style = style
          state.powered = powered
          const phase = animate ? now / 1000 * style.speed : 0
          let intensity = powered ? style.brightness : 0
          ledColor.set(style.color)
          const spatial = style.mode === 'rainbow' || style.mode === 'wave'
          if (spatial || style.mode === 'cycle') {
            const offset = style.mode === 'rainbow' ? index * .075 : style.mode === 'wave' ? index * .10 : 0
            ledColor.setHSL((phase * .18 + offset) % 1, .90, .58, T.SRGBColorSpace)
          }
          if (style.mode === 'breathing' || style.mode === 'wave') intensity *= .62 + .38 * Math.sin(phase * 4 + (style.mode === 'wave' ? index : 0))
          if (diffuser) {
            material.color.copy(intensity > 0 ? fanLitColor : fanOffColor).lerp(ledColor, Math.min(.80, intensity * .95))
          } else {
            material.color.copy(offColor).lerp(ledColor, Math.min(.72, intensity * .62))
          }
          material.emissive.copy(ledColor)
          material.emissiveIntensity = intensity * emission
          if (ring) {
            // Breathing only changes intensity. Its vertex colors can stay on the GPU.
            if (changed || (animate && style.mode !== 'breathing')) {
              const colors = ring.geometry.attributes.color
              if (powered && spatial && !state.angles) {
                const positions = ring.geometry.attributes.position
                state.angles = Float32Array.from({ length: colors.count }, (_, vertex) =>
                  Math.atan2(positions.getY(vertex), positions.getX(vertex)) / (Math.PI * 2))
              }
              const offset = phase * .18 + index * .075 + 1
              for (let vertex = 0; vertex < colors.count; vertex++) {
                if (!powered) spectrumColor.copy(diffuserOffColor)
                else if (spatial) spectrumColor.setHSL((state.angles[vertex] + offset) % 1, .85, .58, T.SRGBColorSpace)
                else spectrumColor.copy(ledColor)
                colors.setXYZ(vertex, spectrumColor.r, spectrumColor.g, spectrumColor.b)
              }
              colors.needsUpdate = true
            }
            ring.material.emissiveIntensity = intensity * 4.5
            ring.material.color.setScalar(intensity > 0 ? 1 : .18)
          }
          halo.visible = intensity > 0
          halo.material.color.copy(ledColor)
          halo.material.opacity = intensity * (diffuser ? .16 : .20)
          light.color.copy(ledColor)
          light.intensity = intensity * .008
        })
      }
      const highlighted = assembly?.nodes.get(options.active)
      outline.visible = Boolean(highlighted?.visible && !options.desk && options.active !== 'case')
      if (outline.visible) {
        if (selected !== highlighted) { selected = highlighted; outline.setFromObject(highlighted) }
        else if (highlightMoved) outline.update()
      } else selected = undefined
      const cameraMoving = controls.update(delta)
      const prompt = monitorPrompt.current
      if (options.desk && prompt) {
        camera.updateMatrixWorld()
        projectedPrompt.set(...monitorPromptPosition).project(camera)
        const visible = projectedPrompt.z < 1 && Math.abs(projectedPrompt.x) < .84 && Math.abs(projectedPrompt.y) < .9
        prompt.style.visibility = visible ? '' : 'hidden'
        if (visible) {
          prompt.style.left = `${50 + 50 * projectedPrompt.x}%`
          prompt.style.top = `${50 - 50 * projectedPrompt.y}%`
        }
      }
      render()
      const animated = options.power && !reducedMotion && (animatedLights || assembly?.effects.rotors.length)
      if (moving || controls.autoRotate || cameraMoving || animated) queueFrame()
    }
    function rebuild(nextParts) {
      // Changing the optional monitor alone does not change the PC assembly.
      if (builtParts && Object.keys(nextParts).length === Object.keys(builtParts).length
          && Object.entries(nextParts).every(([slot, part]) => builtParts[slot] === part)) return
      builtParts = nextParts
      const previousLayout = assembly?.layout
      if (assembly) { scene.remove(assembly.root); dispose(assembly.root) }
      assembly = createAssembly(nextParts, draw)
      scene.add(assembly.root)
      if (previousLayout?.height !== assembly.layout.height || previousLayout?.length !== assembly.layout.length) setView()
      if (!reducedMotion) {
        const active = assembly.nodes.get(runtime.current.settings.active)
        if (active) active.position.add(new T.Vector3(0, .045, .04))
      }
      refresh(true)
      setStatus('ready')
      runtime.current.onAvailability(true)
    }
    function updateDesk() {
      const enabled = runtime.current.settings.desk
      if (!enabled) {
        if (desk) desk.visible = false
        return
      }
      if (!desk) {
        desk = createDesk()
        scene.add(desk)
      }
      desk.visible = true
      if (displayedMonitor === monitorProduct) return
      if (display) { desk.remove(display); dispose(display) }
      displayedMonitor = monitorProduct
      display = monitorProduct ? createMonitor(monitorProduct, draw) : undefined
      if (display) desk.add(display)
      renderer.shadowMap.needsUpdate = true
      draw()
    }
    function setMonitor(nextMonitor) {
      monitorProduct = nextMonitor
      updateDesk()
    }
    const raycaster = new T.Raycaster()
    const pointer = new T.Vector2()
    let down
    const pointerDown = event => { down = [event.clientX, event.clientY] }
    const pointerUp = event => {
      if (!down || !assembly || Math.hypot(event.clientX - down[0], event.clientY - down[1]) > 5) return
      const rect = canvas.getBoundingClientRect()
      pointer.set((event.clientX - rect.left) / rect.width * 2 - 1, -(event.clientY - rect.top) / rect.height * 2 + 1)
      raycaster.setFromCamera(pointer, camera)
      if (runtime.current.settings.desk) {
        if (display && raycaster.intersectObject(display, true).length) runtime.current.onPick('monitor')
        else {
          const pcCase = assembly.nodes.get('case')
          if (pcCase?.visible && raycaster.intersectObject(pcCase, true).length) runtime.current.onPick('case')
        }
        return
      }
      const selectable = [...assembly.nodes.entries()].filter(([slot, node]) => slot !== 'case' && node.visible).map(([, node]) => node)
      let object = raycaster.intersectObjects(selectable, true)[0]?.object
      while (object && !object.userData.slot) object = object.parent
      if (object?.userData.slot) runtime.current.onPick(object.userData.slot)
    }
    function keyboard(event) {
      const moves = { ArrowLeft: -.16, ArrowRight: .16, ArrowUp: -.12, ArrowDown: .12 }
      if (!(event.key in moves)) return
      event.preventDefault()
      const offset = camera.position.clone().sub(controls.target)
      const orbit = new T.Spherical().setFromVector3(offset)
      if (event.key === 'ArrowLeft' || event.key === 'ArrowRight') orbit.theta += moves[event.key]
      else orbit.phi = T.MathUtils.clamp(orbit.phi + moves[event.key], .08, Math.PI * .85)
      camera.position.copy(controls.target).add(offset.setFromSpherical(orbit))
      controls.update()
      draw()
    }
    const contextLost = event => {
      event.preventDefault()
      contextReady = false
      updateVisibility()
      setStatus('unavailable')
      runtime.current.onAvailability(false)
    }
    const contextRestored = () => setRetry(value => value + 1)
    const observer = new ResizeObserver(resize)
    observer.observe(host)
    const visibilityObserver = new IntersectionObserver(([entry]) => {
      if (inView === entry.isIntersecting) return
      inView = entry.isIntersecting
      updateVisibility()
    })
    visibilityObserver.observe(host)
    document.addEventListener('visibilitychange', updateVisibility)
    canvas.addEventListener('pointerdown', pointerDown)
    canvas.addEventListener('pointerup', pointerUp)
    canvas.addEventListener('keydown', keyboard)
    canvas.addEventListener('webglcontextlost', contextLost)
    canvas.addEventListener('webglcontextrestored', contextRestored)
    controls.addEventListener('change', draw)
    engine.current = { rebuild, refresh, setView, setMonitor, zoom(factor) {
      target.copy(camera.position).sub(controls.target)
      target.setLength(T.MathUtils.clamp(target.length() * factor, controls.minDistance, controls.maxDistance))
      camera.position.copy(controls.target).add(target)
      controls.update()
      draw()
    }, assemble() {
      if (reducedMotion || runtime.current.settings.desk) return
      assemble = 1
      started = performance.now()
      setView()
    } }
    capture.current = callback => { render(); canvas.toBlob(callback, 'image/png') }
    resize()
    setView('perspective')
    runtime.current.onAvailability(true)
    return () => {
      alive = false
      cancelAnimationFrame(frame)
      observer.disconnect()
      visibilityObserver.disconnect()
      document.removeEventListener('visibilitychange', updateVisibility)
      controls.dispose()
      dispose(scene)
      environment.dispose()
      key.shadow.dispose()
      effects?.dispose()
      renderer.dispose()
      canvas.removeEventListener('webglcontextlost', contextLost)
      canvas.removeEventListener('webglcontextrestored', contextRestored)
      renderer.forceContextLoss()
      canvas.remove()
      engine.current = null
      capture.current = null
    }
  }, [capture, monitorPrompt, retry])

  useEffect(() => { engine.current?.rebuild(parts) }, [parts, retry])
  useEffect(() => { engine.current?.setMonitor(monitor) }, [monitor, retry])
  useEffect(() => {
    if (!command) return
    const { action, value } = command
    engine.current?.[action]?.(value)
  }, [command])

  return <>
    <div ref={surface} className="showroom-canvas" data-status={status}/>
    {status !== 'ready' && <div className="showroom-scene-status" role="status">
      {status === 'loading' ? <p>Đang tải mô hình 3D…</p> : <>
        <p>Thiết bị chưa thể hiển thị 3D. Bạn vẫn có thể chọn linh kiện và kiểm tra cấu hình.</p>
        <button type="button" onClick={() => setRetry(value => value + 1)}>Thử lại 3D</button>
      </>}
    </div>}
  </>
}

export default memo(ShowroomScene)

function makeShadowTexture() {
  const canvas = document.createElement('canvas')
  canvas.width = canvas.height = 128
  const context = canvas.getContext('2d')
  const gradient = context.createRadialGradient(64, 64, 9, 64, 64, 63)
  gradient.addColorStop(0, 'rgba(0, 0, 0, .96)')
  gradient.addColorStop(.48, 'rgba(0, 0, 0, .7)')
  gradient.addColorStop(1, 'rgba(0, 0, 0, 0)')
  context.fillStyle = gradient
  context.fillRect(0, 0, 128, 128)
  return canvas
}
