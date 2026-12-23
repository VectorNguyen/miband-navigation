'use strict'

/**
 * Distinct haptic alert controller for Xiaomi Smart Band 9 (AC-105, AC-406).
 *
 * Vibration patterns:
 * - Connected Ping confirm  : 1 short pulse
 * - Speed / Red-light camera: 2 crisp short pulses (on entry <= 300m, optional reminder <= 100m if speeding)
 * - Overspeed               : 3 short pulses (10-second cooldown)
 * - Prohibition / Hazard    : 1 short pulse (12-second cooldown)
 * - Upcoming turn <= 80m    : 1 short pulse once per maneuver transition
 */

function createDefaultVibratorAdapter() {
  // [UNVERIFIED] Verify '@system.vibrator' vibrate({ mode: 'short' | 'long' }) on Mi Band 9 Global firmware.
  return {
    vibrate(mode) {
      try {
        // eslint-disable-next-line no-undef
        const vibrator = require('@system.vibrator')
        if (vibrator && typeof vibrator.vibrate === 'function') {
          vibrator.vibrate({ mode: mode === 'long' ? 'long' : 'short' })
        }
      } catch (_err) {
        // Safe no-op outside Vela runtime.
      }
    }
  }
}

class HapticAlertController {
  constructor(options = {}) {
    this.vibrator = options.vibratorAdapter || createDefaultVibratorAdapter()
    this.scheduleTimer = options.scheduleTimer || ((fn, ms) => setTimeout(fn, ms))
    this.cancelTimer = options.cancelTimer || ((id) => clearTimeout(id))
    this.overspeedCooldownMs = options.overspeedCooldownMs || 10000
    this.cameraCooldownMs = options.cameraCooldownMs || 15000
    this.signCooldownMs = options.signCooldownMs || 12000

    this.lastOverspeedBuzzMs = -Infinity
    this.lastCameraBuzzMs = -Infinity
    this.lastCameraCloseReminderMs = -Infinity
    this.lastSignBuzzMs = -Infinity
    this.lastTurnSignature = null
    this.pendingTimers = []
  }

  vibrateConnectedConfirm() {
    this.triggerPattern(['short'])
    return 'connected_confirm'
  }

  evaluatePayload(payload, nowMs) {
    if (!payload) return null
    const timestamp = typeof nowMs === 'number' ? nowMs : Date.now()

    if (payload.isPing) {
      return this.vibrateConnectedConfirm()
    }

    if (payload.alert) {
      const type = payload.alert.type
      if (type === 'speed_cam' || type === 'red_light_cam') {
        const isCloseSpeeding =
          payload.alert.dist > 0 &&
          payload.alert.dist <= 100 &&
          payload.lim > 0 &&
          payload.spd > payload.lim + 3

        if (isCloseSpeeding && timestamp - this.lastCameraCloseReminderMs >= this.cameraCooldownMs) {
          this.lastCameraCloseReminderMs = timestamp
          this.triggerPattern(['short', 'short'])
          return 'camera_close_reminder'
        }
        if (timestamp - this.lastCameraBuzzMs >= this.cameraCooldownMs) {
          this.lastCameraBuzzMs = timestamp
          this.triggerPattern(['short', 'short'])
          return 'camera_warning'
        }
        return null
      }

      if (type === 'overspeed') {
        if (timestamp - this.lastOverspeedBuzzMs >= this.overspeedCooldownMs) {
          this.lastOverspeedBuzzMs = timestamp
          this.triggerPattern(['short', 'short', 'short'])
          return 'overspeed_warning'
        }
        return null
      }

      // Prohibition & hazard signs
      if (timestamp - this.lastSignBuzzMs >= this.signCooldownMs) {
        this.lastSignBuzzMs = timestamp
        this.triggerPattern(['short'])
        return 'road_sign_warning'
      }
      return null
    }

    // Upcoming turn haptic (<= 100m, fires once per maneuver signature)
    // Distinct directional vibration patterns so rider can tell Left vs Right without looking:
    // - Left turns  : 1 long pulse
    // - Right turns : 2 short pulses
    // - U-turn/Rbt  : 3 short pulses
    // - Arrival     : 1 long + 1 short pulse
    if (payload.nav && payload.nav.dir !== 'none' && payload.nav.dir !== 'straight') {
      const signature = `${payload.nav.dir}|${payload.nav.road}`
      if (payload.nav.dist > 0 && payload.nav.dist <= 100 && signature !== this.lastTurnSignature) {
        this.lastTurnSignature = signature
        const dir = payload.nav.dir
        if (dir === 'right' || dir === 'slight_right' || dir === 'sharp_right') {
          this.triggerPattern(['short', 'short'])
        } else if (dir === 'uturn' || dir === 'roundabout') {
          this.triggerPattern(['short', 'short', 'short'])
        } else if (dir === 'arrive') {
          this.triggerPattern(['long', 'short'])
        } else {
          this.triggerPattern(['long'])
        }
        return 'upcoming_turn'
      }
      if (payload.nav.dist > 140 && signature === this.lastTurnSignature) {
        this.lastTurnSignature = null
      }
    }

    return null
  }

  triggerPattern(pulses) {
    pulses.forEach((mode, index) => {
      if (index === 0) {
        this.vibrator.vibrate(mode)
      } else {
        const id = this.scheduleTimer(() => {
          this.vibrator.vibrate(mode)
        }, index * 180)
        this.pendingTimers.push(id)
      }
    })
  }

  destroy() {
    for (const id of this.pendingTimers) {
      this.cancelTimer(id)
    }
    this.pendingTimers = []
  }
}

module.exports = {
  HapticAlertController
}
