'use strict'

/**
 * Smart Screen Sleep Power Manager for Xiaomi Smart Band 9 (AC-207).
 *
 * Behavior requested by user:
 * - Never lock screen permanently ON during long trips.
 * - Whenever the user raises wrist (`onShow`), taps the screen (`onUserTouch`),
 *   or receives a new critical navigation/camera alert (`onCriticalEvent`),
 *   hold the screen awake for 30 seconds (`SCREEN_TIMEOUT_MS = 30000`).
 * - After 30 seconds of inactivity, release `keepScreenOn` so Mi Band 9 naturally
 *   turns off the screen to save battery like normal watch mode.
 * - While screen is off (`onHide`), pause `<canvas>` redraws (`shouldRenderCanvas() === false`)
 *   and immediately redraw the latest cached frame when the user raises wrist or taps.
 */

const DEFAULT_SCREEN_TIMEOUT_MS = 30000

function createDefaultBrightnessAdapter() {
  // [UNVERIFIED] Verify '@system.brightness' setKeepScreenOn signature on Mi Band 9 Global firmware.
  return {
    setKeepScreenOn(enabled) {
      try {
        // eslint-disable-next-line no-undef
        const brightness = require('@system.brightness')
        if (brightness && typeof brightness.setKeepScreenOn === 'function') {
          brightness.setKeepScreenOn({
            keepScreenOn: Boolean(enabled),
            fail(data, code) {
              console.warn(`[MiBandNav] setKeepScreenOn(${enabled}) failed: ${code} ${data}`)
            }
          })
        }
      } catch (_err) {
        // Safe no-op outside Vela runtime (e.g., Node tests or unsupported firmware).
      }
    }
  }
}

class ScreenPowerManager {
  constructor(options = {}) {
    this.timeoutMs = typeof options.timeoutMs === 'number' ? options.timeoutMs : DEFAULT_SCREEN_TIMEOUT_MS
    this.brightnessAdapter = options.brightnessAdapter || createDefaultBrightnessAdapter()
    this.scheduleTimer = options.scheduleTimer || ((fn, ms) => setTimeout(fn, ms))
    this.cancelTimer = options.cancelTimer || ((id) => clearTimeout(id))
    this.onWakeRedrawRequested = options.onWakeRedrawRequested || null

    this.screenVisible = false
    this.keepScreenOnActive = false
    this.sleepTimerId = null
  }

  onScreenShow() {
    this.screenVisible = true
    this.activateAwakeWindow()
    if (typeof this.onWakeRedrawRequested === 'function') {
      this.onWakeRedrawRequested()
    }
  }

  onUserTouch() {
    if (!this.screenVisible) {
      this.screenVisible = true
    }
    this.activateAwakeWindow()
  }

  onCriticalEvent() {
    if (!this.screenVisible) {
      // Do not force-draw while hidden; once user glances / wrist-raises, latest frame renders.
      return
    }
    this.activateAwakeWindow()
  }

  onScreenHide() {
    this.screenVisible = false
    this.clearSleepTimer()
    this.setKeepScreenOn(false)
  }

  destroy() {
    this.onScreenHide()
  }

  shouldRenderCanvas() {
    return this.screenVisible
  }

  isKeepScreenOnActive() {
    return this.keepScreenOnActive
  }

  activateAwakeWindow() {
    this.clearSleepTimer()
    this.setKeepScreenOn(true)
    this.sleepTimerId = this.scheduleTimer(() => {
      this.sleepTimerId = null
      this.setKeepScreenOn(false)
    }, this.timeoutMs)
  }

  setKeepScreenOn(enabled) {
    if (this.keepScreenOnActive === enabled) return
    this.keepScreenOnActive = enabled
    this.brightnessAdapter.setKeepScreenOn(enabled)
  }

  clearSleepTimer() {
    if (this.sleepTimerId !== null) {
      this.cancelTimer(this.sleepTimerId)
      this.sleepTimerId = null
    }
  }
}

module.exports = {
  DEFAULT_SCREEN_TIMEOUT_MS,
  ScreenPowerManager
}
