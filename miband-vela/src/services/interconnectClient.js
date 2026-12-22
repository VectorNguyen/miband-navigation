'use strict'

/**
 * Xiaomi Vela @system.interconnect wrapper with reconnect backoff and error diagnostics (AC-105, AC-106).
 *
 * [UNVERIFIED] Verify exact '@system.interconnect' method signatures (`instance()`, `getReadyState()`,
 * `onmessage`, `onopen`, `onclose`, `onerror`, `send({ data, success, fail })`) on Mi Band 9 Global firmware.
 */

const ERROR_CODE_HINTS = {
  1001: '1001: Sai package/chu ky',
  204: '204: Qua thoi gian cho',
  1006: '1006: Mat ket noi BLE'
}

const BACKOFF_STEPS_MS = [2000, 4000, 8000, 15000]

class InterconnectClient {
  constructor(options = {}) {
    this.onStateChange = options.onStateChange || (() => {})
    this.onMessage = options.onMessage || (() => {})
    this.scheduleTimer = options.scheduleTimer || ((fn, ms) => setTimeout(fn, ms))
    this.cancelTimer = options.cancelTimer || ((id) => clearTimeout(id))
    this.interconnectFactory = options.interconnectFactory || defaultInterconnectFactory

    this.connection = null
    this.reconnectAttempt = 0
    this.reconnectTimerId = null
    this.destroyed = false
  }

  connect() {
    if (this.destroyed) return
    this.clearReconnectTimer()

    const conn = this.interconnectFactory()
    if (!conn) {
      this.onStateChange('Disconnected', 'Khong tim thay @system.interconnect')
      return
    }

    this.connection = conn
    this.onStateChange('Waiting...', '')

    // [UNVERIFIED] Vela Interconnect event callbacks
    conn.onopen = () => {
      this.reconnectAttempt = 0
      this.onStateChange('Connected', '')
    }

    conn.onmessage = (event) => {
      this.reconnectAttempt = 0
      const payload = event && typeof event.data === 'string' ? event.data : event
      this.onMessage(payload)
    }

    conn.onclose = (event) => {
      const code = event && event.code ? event.code : 1006
      const hint = ERROR_CODE_HINTS[code] || `Dong kenh (${code})`
      this.onStateChange('Disconnected', hint)
      this.scheduleReconnect()
    }

    conn.onerror = (event) => {
      const code = event && event.code ? event.code : 'ERR'
      const hint = ERROR_CODE_HINTS[code] || `Loi kenh (${code})`
      this.onStateChange('Disconnected', hint)
      this.scheduleReconnect()
    }

    if (typeof conn.getReadyState === 'function') {
      conn.getReadyState({
        success: (res) => {
          if (res && res.status === 1) {
            this.onStateChange('Connected', '')
          }
        },
        fail: (_data, code) => {
          const hint = ERROR_CODE_HINTS[code] || `Trang thai (${code})`
          this.onStateChange('Disconnected', hint)
          this.scheduleReconnect()
        }
      })
    }
  }

  sendJson(jsonString) {
    if (!this.connection || typeof this.connection.send !== 'function') {
      return false
    }
    // [UNVERIFIED] Verify whether Mi Band 9 Vela expects { data: string } or { data: object }.
    this.connection.send({
      data: jsonString,
      fail: (data, code) => {
        const hint = ERROR_CODE_HINTS[code] || `Gui loi (${code})`
        console.warn(`[MiBandNav] interconnect.send failed: ${hint} ${data}`)
      }
    })
    return true
  }

  scheduleReconnect() {
    if (this.destroyed) return
    this.clearReconnectTimer()
    const index = Math.min(this.reconnectAttempt, BACKOFF_STEPS_MS.length - 1)
    const delayMs = BACKOFF_STEPS_MS[index]
    this.reconnectAttempt += 1
    this.reconnectTimerId = this.scheduleTimer(() => {
      this.reconnectTimerId = null
      this.connect()
    }, delayMs)
  }

  clearReconnectTimer() {
    if (this.reconnectTimerId !== null) {
      this.cancelTimer(this.reconnectTimerId)
      this.reconnectTimerId = null
    }
  }

  destroy() {
    this.destroyed = true
    this.clearReconnectTimer()
    if (this.connection) {
      this.connection.onopen = null
      this.connection.onmessage = null
      this.connection.onclose = null
      this.connection.onerror = null
      this.connection = null
    }
  }
}

function defaultInterconnectFactory() {
  try {
    // [UNVERIFIED] Xiaomi Vela Interconnect module import
    // eslint-disable-next-line no-undef
    const interconnect = require('@system.interconnect')
    if (interconnect && typeof interconnect.instance === 'function') {
      return interconnect.instance()
    }
    return interconnect || null
  } catch (_err) {
    return null
  }
}

module.exports = {
  ERROR_CODE_HINTS,
  InterconnectClient
}
