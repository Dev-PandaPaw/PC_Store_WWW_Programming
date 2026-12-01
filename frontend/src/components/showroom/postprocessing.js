import { Vector2 } from 'three'
import { EffectComposer } from 'three/addons/postprocessing/EffectComposer.js'
import { RenderPass } from 'three/addons/postprocessing/RenderPass.js'
import { UnrealBloomPass } from 'three/addons/postprocessing/UnrealBloomPass.js'
import { OutputPass } from 'three/addons/postprocessing/OutputPass.js'

export function createPostprocessing(renderer, scene, camera) {
  const composer = new EffectComposer(renderer)
  composer.renderTarget1.samples = composer.renderTarget2.samples = 4
  const bloom = new UnrealBloomPass(new Vector2(1, 1), .22, .32, 2.1)
  const output = new OutputPass()
  composer.addPass(new RenderPass(scene, camera))
  composer.addPass(bloom)
  composer.addPass(output)
  return {
    render: () => composer.render(),
    resize: (width, height, ratio) => {
      composer.setSize(width, height)
      composer.setPixelRatio(ratio)
    },
    dispose: () => {
      bloom.dispose()
      output.dispose()
      composer.dispose()
    },
  }
}
