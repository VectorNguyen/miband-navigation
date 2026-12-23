'use strict'

/**
 * Protocol v1 parser and display formatters shared between Mi Band 9 UI and Node tests.
 * Fixed schema: ts, spd, lim, nav {dir, dist, road}, alert {type, dist, val}, map {route, roads}.
 */

const DIRECTION_GLYPHS = {
  straight: '↑',
  left: '←',
  right: '→',
  slight_left: '↖',
  slight_right: '↗',
  sharp_left: '↰',
  sharp_right: '↱',
  uturn: '↺',
  roundabout: '◎',
  arrive: '★',
  none: '•'
}

const DIRECTION_LABELS = {
  straight: 'Đi thẳng',
  left: 'Rẽ trái',
  right: 'Rẽ phải',
  slight_left: 'Chếch trái',
  slight_right: 'Chếch phải',
  sharp_left: 'Rẽ gắt trái',
  sharp_right: 'Rẽ gắt phải',
  uturn: 'Quay đầu',
  roundabout: 'Vòng xuyến',
  arrive: 'Sắp đến nơi',
  none: 'Sẵn sàng'
}

const ALERT_LABELS = {
  speed_cam: 'CAM TOC DO',
  red_light_cam: 'CAM DEN DO',
  overspeed: 'QUA TOC DO',
  no_left: 'CAM RE TRAI',
  no_right: 'CAM RE PHAI',
  no_uturn: 'CAM QUAY DAU',
  one_way: 'DUONG 1 CHIEU',
  speed_limit: 'GIOI HAN',
  rail_crossing: 'DUONG SAT',
  school_zone: 'TRUONG HOC'
}

function parseIncomingMessage(rawInput) {
  let rawString = rawInput
  if (rawInput && typeof rawInput === 'object' && typeof rawInput.data === 'string') {
    rawString = rawInput.data
  }
  if (typeof rawString !== 'string' || rawString.trim().length === 0) {
    return null
  }

  let parsed
  try {
    parsed = JSON.parse(rawString)
  } catch (_err) {
    return null
  }

  if (!parsed || typeof parsed !== 'object') {
    return null
  }

  const ts = typeof parsed.ts === 'number' ? parsed.ts : Date.now()
  const isPing = Boolean(parsed.ping)
  const spd = typeof parsed.spd === 'number' && parsed.spd >= 0 ? Math.round(parsed.spd) : 0
  const lim = typeof parsed.lim === 'number' && parsed.lim >= 0 ? Math.round(parsed.lim) : 0

  let nav = null
  if (parsed.nav && typeof parsed.nav === 'object') {
    nav = {
      dir: typeof parsed.nav.dir === 'string' ? parsed.nav.dir : 'none',
      dist: typeof parsed.nav.dist === 'number' && parsed.nav.dist >= 0 ? Math.round(parsed.nav.dist) : 0,
      road: typeof parsed.nav.road === 'string' ? parsed.nav.road.slice(0, 24) : ''
    }
  }

  let alert = null
  if (parsed.alert && typeof parsed.alert === 'object' && typeof parsed.alert.type === 'string') {
    alert = {
      type: parsed.alert.type,
      dist: typeof parsed.alert.dist === 'number' && parsed.alert.dist >= 0 ? Math.round(parsed.alert.dist) : 0,
      val: typeof parsed.alert.val === 'number' && parsed.alert.val >= 0 ? Math.round(parsed.alert.val) : 0
    }
  }

  let map = null
  if (parsed.map && typeof parsed.map === 'object') {
    const route = Array.isArray(parsed.map.route) ? parsed.map.route : []
    const roads = Array.isArray(parsed.map.roads) ? parsed.map.roads : []
    map = { route, roads }
  }

  return { ts, isPing, spd, lim, nav, alert, map }
}

function buildAckJson(timestampMs) {
  return JSON.stringify({
    ts: typeof timestampMs === 'number' ? timestampMs : Date.now(),
    ack: true
  })
}

function formatDistance(meters) {
  if (typeof meters !== 'number' || meters < 0) return ''
  if (meters >= 1000) {
    const km = (meters / 1000).toFixed(1)
    return `${km}km`
  }
  return `${Math.round(meters)}m`
}

function directionGlyph(dir) {
  return DIRECTION_GLYPHS[dir] || DIRECTION_GLYPHS.none
}

function directionLabel(dir) {
  return DIRECTION_LABELS[dir] || DIRECTION_LABELS.none
}

function formatAlertBanner(alert) {
  if (!alert) return null
  const baseLabel = ALERT_LABELS[alert.type] || alert.type.toUpperCase()
  const valText = alert.val > 0 ? ` ${alert.val}` : ''
  const distText = alert.dist > 0 ? ` • ${formatDistance(alert.dist)}` : ''
  const isCritical =
    alert.type === 'speed_cam' ||
    alert.type === 'red_light_cam' ||
    alert.type === 'overspeed'

  return {
    title: `${baseLabel}${valText}`,
    detail: distText.trim(),
    isCritical
  }
}

function isOverspeed(spd, lim) {
  return typeof lim === 'number' && lim > 0 && typeof spd === 'number' && spd > lim + 3
}

/**
 * Determines whether an incoming navigation payload represents a newly triggered
 * critical event that should extend the 30-second smart screen awake window (AC-207).
 */
function isCriticalWakeEvent(previousPayload, nextPayload) {
  if (!nextPayload) return false
  if (nextPayload.isPing) return true

  if (nextPayload.alert && nextPayload.alert.type !== 'overspeed') {
    const prevType = previousPayload && previousPayload.alert ? previousPayload.alert.type : null
    if (nextPayload.alert.type !== prevType) {
      return true
    }
  }

  if (nextPayload.nav && nextPayload.nav.dist > 0 && nextPayload.nav.dist <= 100) {
    const prevDist = previousPayload && previousPayload.nav ? previousPayload.nav.dist : 9999
    if (prevDist > 100) {
      return true
    }
  }

  return false
}

module.exports = {
  DIRECTION_GLYPHS,
  DIRECTION_LABELS,
  ALERT_LABELS,
  parseIncomingMessage,
  buildAckJson,
  formatDistance,
  directionGlyph,
  directionLabel,
  formatAlertBanner,
  isOverspeed,
  isCriticalWakeEvent
}
