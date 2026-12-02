// Exterior measurements are in millimetres. Layout details are reconstructed
// from the manufacturer galleries for the specific storefront variants.
const air100 = { length: 405, width: 210, height: 425, front: 'fineMesh', frontFans: 3, rearFan: true, feet: 17 }
const black = { finish: '#232323', trim: '#171717', tinted: true }
const white = { finish: '#cdd2d7', trim: '#b2bac2', interior: '#a2acb6' }
const h5 = { length: 430, width: 225, height: 465, front: 'fineMesh', frontFans: 1,
  rearFan: true, rearRgb: false, feet: 18, shroud: 112, perforatedShroud: true }
const lancool216 = { length: 480.9, width: 235, height: 491.7, front: 'fineMesh',
  frontFans: 2, frontFanSize: 160, rearFan: true, rearFanSize: 140, rearRgb: false, footer: 112, feet: 22 }
const o11Evo = { length: 478, width: 290, height: 471, front: 'glass',
  dualChamber: true, sideMount: true, lightRails: true, lowerIO: true, feet: 23 }

export const caseProfiles = {
  'montech-air-100-argb-black': { ...air100, finish: '#232323', trim: '#171717', tinted: true },
  'montech-air-100-argb-white': {
    ...air100, finish: '#cbd0d4', trim: '#b0b7bd', interior: '#a1aab2',
  },
  'corsair-frame-4000d-black': {
    length: 490, width: 239, height: 486, front: 'triangles', finish: '#222222',
    trim: '#131313', tinted: true, footer: 82, feet: 23, lowerIO: true,
  },
  'corsair-3500x-white': {
    length: 460, width: 240, height: 506, front: 'glass', finish: '#cdd2d7',
    trim: '#b2bac2', interior: '#a2acb6', feet: 19, shroud: 148, sideMount: true,
  },
  'lian-li-o11-vision-compact-black': {
    length: 447.5, width: 287.5, height: 446.4, front: 'glass', roof: 'glass',
    finish: '#202020', trim: '#141414', tinted: true, feet: 25, lowerIO: true, dualChamber: true, sideMount: true,
  },
  'nzxt-h5-flow-2024-black': { ...h5, ...black, frontRgb: false },
  'nzxt-h5-flow-rgb-2024-white': { ...h5, ...white, frontFans: 3 },
  'fractal-north-charcoal-tg': {
    ...black, length: 447, width: 215, height: 469, front: 'wood', feet: 19,
    frontFans: 2, frontFanSize: 140, frontRgb: false,
  },
  'lian-li-lancool-216-rgb-black': { ...lancool216, ...black },
  'lian-li-lancool-216-rgb-white': { ...lancool216, ...white },
  'lian-li-o11d-evo-rgb-black': { ...o11Evo, ...black },
  'lian-li-o11d-evo-rgb-white': { ...o11Evo, ...white },
  'phanteks-xt-view-black': {
    ...black, length: 440, width: 230, height: 500, front: 'glass', sideMount: true,
    sideFans: 2, rearFan: true, shroud: 126, feet: 20,
  },
}

export const gpuProfiles = {
  'asus-prime-rtx-5080-oc-16gb': { fans: 3, finish: '#292c30', detail: '#656b72', label: 'ASUS PRIME  |  GEFORCE RTX' },
  'sapphire-pulse-rx-6600': { fans: 2, finish: '#232326', detail: '#b12930', label: 'SAPPHIRE  |  PULSE', pulse: true, length: 193 },
  'sapphire-pulse-rx-7600': { fans: 2, finish: '#212123', detail: '#ab2834', label: 'SAPPHIRE  |  PULSE', pulse: true },
  'sapphire-pulse-rx-9070-xt': { fans: 3, finish: '#28292c', detail: '#9f2530', label: 'SAPPHIRE  |  PULSE', pulse: true },
  'sapphire-pure-rx-9070-xt': { fans: 3, finish: '#b9c2cb', detail: '#848c96', ink: '#293039', label: 'SAPPHIRE  |  PURE', round: true },
  'msi-rtx-5070-ti-ventus-3x-oc': { fans: 3, finish: '#33363c', detail: '#69737d', label: 'MSI  |  GEFORCE RTX' },
  'msi-rtx-3050-ventus-2x-6g-oc': { fans: 2, finish: '#292929', detail: '#55575a', label: 'MSI  |  GEFORCE RTX' },
  'msi-rtx-4060-ventus-2x-black': { fans: 2, finish: '#181819', detail: '#44474a', label: 'MSI  |  GEFORCE RTX' },
  'msi-rtx-5060-ti-shadow-2x': { fans: 2, finish: '#1c1d20', detail: '#33363a', label: 'MSI  |  GEFORCE RTX' },
  'zotac-rtx-5060-twin-edge-oc': { fans: 2, finish: '#28292b', detail: '#66686a', label: 'ZOTAC GAMING', round: true },
  'zotac-rtx-5070-solid-oc': { fans: 3, finish: '#26282a', detail: '#6a5a45', label: 'ZOTAC GAMING', round: true },
  'vga-gigabyte-rtx-4060-windforce-oc-8gb': { fans: 2, finish: '#1e2021', detail: '#56595d', label: 'GIGABYTE  |  GEFORCE RTX' },
  'vga-asus-rog-strix-rtx-4080-super-16gb': {
    fans: 3, finish: '#242428', detail: '#b22530', blue: '#1e4aab',
    label: 'REPUBLIC OF GAMERS', rgb: true,
  },
}

// Panel and cabinet measurements are millimetres. The preview image is the
// active display region cropped from the corresponding local catalog photo.
export const monitorProfiles = {
  'samsung-odyssey-g5-34': {
    panel: [797.22, 333.72], cabinet: [806.6, 380.9, 152.7], clearance: 94.4,
    curvature: 1000, stand: 'wishbone', foot: [480, 272.6, 15], neck: 48,
    photo: ['samsung-odyssey-g5-34.webp', 800, 533, 68, 86, 645, 270],
  },
  'gigabyte-g34wqc-a': {
    panel: [797.22, 333.72], cabinet: [808.89, 363.45, 114.45], clearance: 125.34,
    curvature: 1500, stand: 'wishbone', foot: [490, 234.81, 14], neck: 62,
    photo: ['gigabyte-g34wqc-a.webp', 800, 800, 414, 345, 210, 88],
  },
  'msi-mag-32cq6f': {
    panel: [697.344, 392.256], cabinet: [709.4, 419.1, 107.2], clearance: 88.1,
    curvature: 1500, stand: 'polygon', foot: [300, 249.8, 16], neck: 52,
    photo: ['msi-mag-32cq6f.webp', 800, 640, 165, 98, 480, 270],
  },
  'aoc-c27g2ze': {
    cabinet: [612.37, 367.33, 73.16], clearance: 161.27,
    curvature: 1500, stand: 'wishbone', foot: [400, 227.4, 13], neck: 52, footAccent: '#b52434',
    photo: ['aoc-c27g2ze.webp', 800, 800, 50, 115, 696, 390],
  },
  'asus-tuf-vg259q5a': {
    panel: [543.74, 302.62], cabinet: [559, 329, 62], clearance: 72,
    stand: 'wishbone', foot: [408, 174, 12], neck: 52,
    photo: ['asus-tuf-vg259q5a.jpg', 480, 480, 40, 172, 342, 192],
  },
  'viewsonic-vx24g30-w': {
    panel: [528, 297], cabinet: [541.86, 322.95, 43.1], clearance: 92.8,
    stand: 'oval', foot: [232, 190, 7], neck: 15, finish: '#cbd0d6', trim: '#bac2c9',
    photo: ['viewsonic-vx24g30-w.jpg', 480, 480, 22, 118, 436, 245],
  },
  'acer-kg251q-z1': {
    panel: [544, 303], cabinet: [560, 328, 56], clearance: 75,
    stand: 'polygon', foot: [214, 197, 24], neck: 34,
    photo: ['acer-kg251q-z1.jpg', 480, 480, 21, 96, 436, 245],
  },
  'aoc-24g4': {
    panel: [527, 296.5], cabinet: [540, 325, 50.6], clearance: 138,
    stand: 'wishbone', foot: [372, 239.7, 13], neck: 58, neckAccent: '#a2202d',
    photo: ['aoc-24g4.png', 2000, 1500, 319, 195, 1358, 764],
  },
  'lg-ultragear-27gp850-b': {
    panel: [597.7, 336.2], cabinet: [614.2, 364.8, 51.7], clearance: 155,
    stand: 'wishbone', foot: [444, 291.2, 16], neck: 63, footAccent: '#b52434',
    photo: ['lg-ultragear-27gp850-b.jpg', 1100, 730, 289, 118, 518, 291],
  },
  'msi-g274qpf-e2': {
    panel: [597.6, 336.15], cabinet: [613.5, 362.5, 69.8], clearance: 108,
    stand: 'polygon', foot: [284, 227.9, 19], neck: 68, trim: '#424851',
    photo: ['msi-g274qpf-e2.webp', 1000, 800, 133, 106, 735, 414],
  },
  'msi-pro-mp251': {
    panel: [543.74, 302.62], cabinet: [557.5, 327, 51.6], clearance: 95.1,
    stand: 'plate', foot: [239, 207.2, 15], neck: 52, tray: true,
    photo: ['msi-pro-mp251.webp', 1000, 800, 77, 63, 860, 484],
  },
}
