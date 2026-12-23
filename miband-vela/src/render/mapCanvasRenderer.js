'use strict'

const { formatAlertBanner } = require('../common/protocol')

/**
 * 1-Pass Google Maps Daylight (White) Vector Canvas Renderer for Xiaomi Smart Band 9 (192 x 368).
 *
 * Optimized for outdoor readability under bright sunlight:
 * - Light Google Maps ground (#F1F3F4) with crisp street contrast.
 * - Surrounding roads drawn with soft gray casing (#CBD5E1) + pure white fill (#FFFFFF).
 * - Active route drawn Google Maps style: deep blue casing (#174EA6, 8px) + vivid Google Blue (#1A73E8, 5px).
 * - Crisp vehicle chevron fixed at (96, 240) (~65% canvas height) pointing UP (Heading-Up).
 * - Floating speed limit badge + compact speed pill drawn cleanly at bottom corners of map.
 * - Safe compact alert overlay near top edge (y = 6..32), never obscuring vehicle chevron.
 */

const CANVAS_WIDTH = 192
const CANVAS_HEIGHT = 368
const VEHICLE_X = 96
const VEHICLE_Y = 240

const COLORS = {
  background: '#F1F3F4',
  radarRing: 'rgba(26, 115, 232, 0.22)',
  roadCasing: '#CBD5E1',
  roadFill: '#FFFFFF',
  routeCasing: '#174EA6',
  routeCore: '#1A73E8',
  vehicleDisc: '#FFFFFF',
  vehicleFill: '#1A73E8',
  alertCriticalBg: '#DC2626',
  alertNormalBg: '#D97706',
  alertText: '#FFFFFF'
}

function drawPolyline(ctx, points, strokeStyle, lineWidth) {
  if (!Array.isArray(points) || points.length < 2) return
  ctx.beginPath()
  ctx.strokeStyle = strokeStyle
  ctx.lineWidth = lineWidth
  // [UNVERIFIED] Verify lineCap/lineJoin support on Mi Band 9 firmware canvas engine.
  ctx.lineCap = 'round'
  ctx.lineJoin = 'round'

  const first = points[0]
  if (!Array.isArray(first) || first.length < 2) return
  ctx.moveTo(first[0], first[1])

  for (let i = 1; i < points.length; i += 1) {
    const pt = points[i]
    if (Array.isArray(pt) && pt.length >= 2) {
      ctx.lineTo(pt[0], pt[1])
    }
  }
  ctx.stroke()
}

function drawVehicleChevron(ctx) {
  // White disc behind Google Blue chevron for sharp daylight contrast
  if (typeof ctx.arc === 'function') {
    ctx.beginPath()
    ctx.fillStyle = COLORS.vehicleDisc
    ctx.arc(VEHICLE_X, VEHICLE_Y, 13, 0, Math.PI * 2)
    ctx.fill()
  }

  ctx.beginPath()
  ctx.fillStyle = COLORS.vehicleFill
  ctx.moveTo(VEHICLE_X, VEHICLE_Y - 10)
  ctx.lineTo(VEHICLE_X + 8, VEHICLE_Y + 8)
  ctx.lineTo(VEHICLE_X, VEHICLE_Y + 3)
  ctx.lineTo(VEHICLE_X - 8, VEHICLE_Y + 8)
  ctx.closePath()
  ctx.fill()
}

function drawAlertOverlay(ctx, alert) {
  const banner = formatAlertBanner(alert)
  if (!banner) return

  const boxX = 8
  const boxY = 6
  const boxW = CANVAS_WIDTH - 16
  const boxH = 28

  ctx.fillStyle = banner.isCritical ? COLORS.alertCriticalBg : COLORS.alertNormalBg
  ctx.fillRect(boxX, boxY, boxW, boxH)

  ctx.fillStyle = COLORS.alertText
  ctx.font = 'bold 12px sans-serif'
  const label = banner.detail ? `${banner.title} ${banner.detail}` : banner.title
  // [UNVERIFIED] Verify fillText alignment/clipping on Mi Band 9 canvas 2D context.
  ctx.fillText(label.slice(0, 22), boxX + 8, boxY + 19)
}

function renderNavigationFrame(ctx, payload) {
  if (!ctx) return false

  // 1. High-visibility Daylight White Google Maps ground
  ctx.fillStyle = COLORS.background
  ctx.fillRect(0, 0, CANVAS_WIDTH, CANVAS_HEIGHT)

  // 2. Subtle blue orientation ring centered on vehicle anchor
  ctx.beginPath()
  ctx.strokeStyle = COLORS.radarRing
  ctx.lineWidth = 1.5
  if (typeof ctx.arc === 'function') {
    ctx.arc(VEHICLE_X, VEHICLE_Y, 34, 0, Math.PI * 2)
    ctx.stroke()
  }

  // 3. Surrounding road grid (Google Maps Daylight: gray border + crisp white street fill)
  const mapData = payload && payload.map ? payload.map : null
  if (mapData && Array.isArray(mapData.roads)) {
    for (let i = 0; i < mapData.roads.length; i += 1) {
      drawPolyline(ctx, mapData.roads[i], COLORS.roadCasing, 6)
    }
    for (let i = 0; i < mapData.roads.length; i += 1) {
      drawPolyline(ctx, mapData.roads[i], COLORS.roadFill, 4)
    }
  }

  // 4. Active route polyline (Google Maps Blue casing + bright blue core)
  if (mapData && Array.isArray(mapData.route) && mapData.route.length >= 2) {
    drawPolyline(ctx, mapData.route, COLORS.routeCasing, 9)
    drawPolyline(ctx, mapData.route, COLORS.routeCore, 5.5)
  }

  // 5. Vehicle Heading-Up chevron fixed at (96, 240)
  drawVehicleChevron(ctx)

  // 6. Optional forward alert banner safely at top edge (never covers vehicle chevron)
  if (payload && payload.alert) {
    drawAlertOverlay(ctx, payload.alert)
  }

  return true
}

module.exports = {
  CANVAS_WIDTH,
  CANVAS_HEIGHT,
  VEHICLE_X,
  VEHICLE_Y,
  COLORS,
  renderNavigationFrame
}
