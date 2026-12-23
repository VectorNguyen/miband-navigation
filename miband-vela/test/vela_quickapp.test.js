'use strict'

const test = require('node:test')
const assert = require('node:assert/strict')
const fs = require('node:fs')
const path = require('node:path')

const protocol = require('../src/common/protocol')
const { ScreenPowerManager } = require('../src/services/screenPowerManager')
const { HapticAlertController } = require('../src/services/hapticController')
const { InterconnectClient } = require('../src/services/interconnectClient')
const mapRenderer = require('../src/render/mapCanvasRenderer')

test('manifest.json matches com.vector.mibandnav and designWidth 192 (AC-101)', () => {
  const manifestPath = path.join(__dirname, '../src/manifest.json')
  const manifest = JSON.parse(fs.readFileSync(manifestPath, 'utf8'))
  assert.equal(manifest.package, 'com.vector.mibandnav')
  assert.equal(manifest.config.designWidth, 192)
  const featureNames = manifest.features.map((f) => f.name)
  assert.ok(featureNames.includes('system.interconnect'))
  assert.ok(featureNames.includes('system.vibrator'))
  assert.ok(featureNames.includes('system.brightness'))
})

test('protocol parses Ping, full navigation payload, and rejects malformed JSON safely', () => {
  const ping = protocol.parseIncomingMessage('{"ts":1766380000100,"ping":true}')
  assert.equal(ping.isPing, true)
  assert.equal(ping.ts, 1766380000100)

  const ack = JSON.parse(protocol.buildAckJson(ping.ts))
  assert.equal(ack.ts, 1766380000100)
  assert.equal(ack.ack, true)

  const full = protocol.parseIncomingMessage(
    JSON.stringify({
      ts: 1766380000200,
      spd: 55,
      lim: 50,
      nav: { dir: 'right', dist: 1250, road: 'Nguyen Hue' },
      alert: { type: 'speed_cam', dist: 220, val: 50 },
      map: { route: [[96, 200], [96, 100]], roads: [[[10, 100], [180, 100]]] }
    })
  )
  assert.equal(full.spd, 55)
  assert.equal(full.lim, 50)
  assert.equal(protocol.isOverspeed(full.spd, full.lim), true)
  assert.equal(protocol.formatDistance(full.nav.dist), '1.3km')
  assert.equal(protocol.directionGlyph(full.nav.dir), '→')
  assert.equal(protocol.directionLabel(full.nav.dir), 'Rẽ phải')
  assert.equal(protocol.parseIncomingMessage('{bad json'), null)
})

test('ScreenPowerManager holds screen awake for 60s (1 min) on wrist-raise/tap then sleeps and pauses redraws when hidden (AC-207)', () => {
  const keepOnLog = []
  let scheduledCallback = null
  let scheduledDelay = null
  let timerCounter = 1
  let redrawCount = 0

  const manager = new ScreenPowerManager({
    brightnessAdapter: {
      setKeepScreenOn(enabled) {
        keepOnLog.push(enabled)
      }
    },
    scheduleTimer(fn, ms) {
      scheduledCallback = fn
      scheduledDelay = ms
      return timerCounter++
    },
    cancelTimer() {
      scheduledCallback = null
    },
    onWakeRedrawRequested() {
      redrawCount += 1
    }
  })

  // Before onShow, rendering is paused
  assert.equal(manager.shouldRenderCanvas(), false)

  // Wrist raise (onShow) -> enables keepScreenOn for 60s & triggers immediate redraw
  manager.onScreenShow()
  assert.equal(manager.shouldRenderCanvas(), true)
  assert.equal(manager.isKeepScreenOnActive(), true)
  assert.equal(scheduledDelay, 60000)
  assert.equal(redrawCount, 1)

  // 60 seconds elapse -> automatically releases keepScreenOn so Mi Band sleeps naturally (pure black)
  scheduledCallback()
  assert.equal(manager.isKeepScreenOnActive(), false)
  assert.deepEqual(keepOnLog, [true, false])

  // User taps screen -> re-enables 60s window
  manager.onUserTouch()
  assert.equal(manager.isKeepScreenOnActive(), true)

  // System turns off screen (onHide) -> pauses rendering & releases keepScreenOn
  manager.onScreenHide()
  assert.equal(manager.shouldRenderCanvas(), false)
  assert.equal(manager.isKeepScreenOnActive(), false)
})

test('HapticAlertController distinguishes camera, overspeed, sign, and turn patterns with cooldown (AC-406)', () => {
  const buzzes = []
  const haptics = new HapticAlertController({
    vibratorAdapter: { vibrate(mode) { buzzes.push(mode) } },
    scheduleTimer(fn) {
      fn()
      return 1
    },
    cancelTimer() {}
  })

  // Camera -> 2 short pulses
  const camAction = haptics.evaluatePayload(
    { isPing: false, spd: 55, lim: 60, alert: { type: 'speed_cam', dist: 250, val: 60 }, nav: null },
    10000
  )
  assert.equal(camAction, 'camera_warning')
  assert.equal(buzzes.length, 2)

  // Repeated camera packet 2s later -> suppressed by cooldown
  assert.equal(
    haptics.evaluatePayload(
      { isPing: false, spd: 55, lim: 60, alert: { type: 'speed_cam', dist: 230, val: 60 }, nav: null },
      12000
    ),
    null
  )

  // Overspeed -> 3 short pulses
  buzzes.length = 0
  const overAction = haptics.evaluatePayload(
    { isPing: false, spd: 68, lim: 60, alert: { type: 'overspeed', dist: 0, val: 60 }, nav: null },
    20000
  )
  assert.equal(overAction, 'overspeed_warning')
  assert.equal(buzzes.length, 3)

  // Upcoming left turn <= 100m -> 1 long pulse once per maneuver
  buzzes.length = 0
  const turnAction = haptics.evaluatePayload(
    { isPing: false, spd: 30, lim: 50, alert: null, nav: { dir: 'left', dist: 70, road: 'Le Loi' } },
    25000
  )
  assert.equal(turnAction, 'upcoming_turn')
  assert.deepEqual(buzzes, ['long'])
  assert.equal(
    haptics.evaluatePayload(
      { isPing: false, spd: 30, lim: 50, alert: null, nav: { dir: 'left', dist: 50, road: 'Le Loi' } },
      26000
    ),
    null
  )

  // Upcoming right turn -> 2 short pulses; U-turn -> 3 short pulses
  buzzes.length = 0
  assert.equal(
    haptics.evaluatePayload(
      { isPing: false, spd: 30, lim: 50, alert: null, nav: { dir: 'right', dist: 85, road: 'Nguyen Hue' } },
      30000
    ),
    'upcoming_turn'
  )
  assert.deepEqual(buzzes, ['short', 'short'])

  buzzes.length = 0
  assert.equal(
    haptics.evaluatePayload(
      { isPing: false, spd: 20, lim: 50, alert: null, nav: { dir: 'uturn', dist: 60, road: 'Ham Nghi' } },
      35000
    ),
    'upcoming_turn'
  )
  assert.deepEqual(buzzes, ['short', 'short', 'short'])
})

test('InterconnectClient transitions Waiting -> Connected -> Disconnected and schedules reconnect (AC-105, AC-106)', () => {
  const states = []
  let fakeConn = null
  let reconnectScheduled = false

  const client = new InterconnectClient({
    onStateChange(label, hint) {
      states.push({ label, hint })
    },
    scheduleTimer() {
      reconnectScheduled = true
      return 1
    },
    cancelTimer() {},
    interconnectFactory() {
      fakeConn = { send() {} }
      return fakeConn
    }
  })

  client.connect()
  assert.equal(states[0].label, 'Waiting...')
  fakeConn.onopen()
  assert.equal(states[1].label, 'Connected')
  fakeConn.onclose({ code: 1006 })
  assert.equal(states[2].label, 'Disconnected')
  assert.equal(reconnectScheduled, true)
  client.destroy()
})

test('mapCanvasRenderer draws Daylight White background, crisp roads, blue Google route, chevron, and safe top alert (AC-306, AC-407)', () => {
  const ops = []
  const fakeCtx = {
    fillStyle: '',
    strokeStyle: '',
    lineWidth: 1,
    lineCap: '',
    lineJoin: '',
    font: '',
    fillRect(x, y, w, h) {
      ops.push({ op: 'fillRect', x, y, w, h, fill: this.fillStyle })
    },
    beginPath() {
      ops.push({ op: 'beginPath' })
    },
    moveTo(x, y) {
      ops.push({ op: 'moveTo', x, y })
    },
    lineTo(x, y) {
      ops.push({ op: 'lineTo', x, y })
    },
    closePath() {
      ops.push({ op: 'closePath' })
    },
    arc(x, y, r) {
      ops.push({ op: 'arc', x, y, r })
    },
    stroke() {
      ops.push({ op: 'stroke', color: this.strokeStyle, width: this.lineWidth })
    },
    fill() {
      ops.push({ op: 'fill', color: this.fillStyle })
    },
    fillText(text, x, y) {
      ops.push({ op: 'fillText', text, x, y })
    }
  }

  const ok = mapRenderer.renderNavigationFrame(fakeCtx, {
    spd: 45,
    lim: 50,
    alert: { type: 'speed_cam', dist: 200, val: 50 },
    map: {
      roads: [[[20, 120], [172, 120]]],
      route: [[96, 240], [96, 80], [140, 40]]
    }
  })

  assert.equal(ok, true)
  // First fillRect is Daylight White Google Maps ground
  assert.equal(ops[0].op, 'fillRect')
  assert.equal(ops[0].fill, '#F1F3F4')
  assert.equal(ops[0].w, 192)
  assert.equal(ops[0].h, 368)

  const strokes = ops.filter((o) => o.op === 'stroke')
  assert.ok(strokes.some((s) => s.color === '#CBD5E1' && s.width === 6), 'Road casing missing')
  assert.ok(strokes.some((s) => s.color === '#FFFFFF' && s.width === 4), 'Road white fill missing')
  assert.ok(strokes.some((s) => s.color === '#174EA6' && s.width === 9), 'Route casing missing')
  assert.ok(strokes.some((s) => s.color === '#1A73E8' && s.width === 5.5), 'Google Blue route core missing')

  // Alert overlay sits near top edge (y < 45), well above vehicle chevron at y = 240
  const alertRect = ops.find((o) => o.op === 'fillRect' && o.fill === '#DC2626')
  assert.ok(alertRect && alertRect.y + alertRect.h < 60, 'Alert overlay must not obscure vehicle chevron')
})
