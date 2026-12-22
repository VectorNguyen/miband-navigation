'use strict'

const { formatAlertBanner } = require('../common/protocol')

/**
 * 1-Pass Google Maps Dark Mode Vector Canvas Renderer for Xiaomi Smart Band 9 (192 x 284).
 *
 * Design rules (docs/SPEC.md Section 3.3, AC-306, AC-407):
 * - Event-driven single pass ONLY when a new packet arrives and screen is ON (no 60fps loop).
 * - Pure AMOLED black background (#000000) to minimize battery drain and heat.
 * - Surrounding roads drawn in neutral slate gray (#64748B, 3px).
 * - Active OSRM route drawn Google Maps style: deep blue casing (#1D4ED8, 7px) + bright blue core (#4285F4, 5px).
 * - Crisp vehicle chevron fixed at (96, 200) (~70% canvas height) pointing UP (Heading-Up).
 * - Alert overlay banner drawn safely at top of canvas (y = 6..38), never covering vehicle chevron.
 */

const CANVAS_WIDTH = 192
const CANVAS_HEIGHT = 284
const VEHICLE_X = 96
const VEHICLE_Y = 200

const COLORS = {
  background: '#000000',
  radarRing: '#1E293B',
  road: '#64748B',
  routeCasing: '#1D4ED8',
  routeCore: '#4285F4',
  vehicleFill: '#FFFFFF',
  vehicleStroke: '#38BDF8',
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
  // Navigation arrow pointing straight UP at (96, 200)
  ctx.beginPath()
  ctx.fillStyle = COLORS.vehicleFill
  ctx.strokeStyle = COLORS.vehicleStroke
  ctx.lineWidth = 2
  ctx.moveTo(VEHICLE_X, VEHICLE_Y - 12)
  ctx.lineTo(VEHICLE_X + 9, VEHICLE_Y + 9)
  ctx.lineTo(VEHICLE_X, VEHICLE_Y + 4)
  ctx.lineTo(VEHICLE_X - 9, VEHICLE_Y + 9)
  ctx.closePath()
  ctx.fill()
  ctx.stroke()
}

function drawAlertOverlay(ctx, alert) {
  const banner = formatAlertBanner(alert)
  if (!banner) return

  const boxX = 8
  const boxY = 6
  const boxW = CANVAS_WIDTH - 16
  const boxH = 34

  ctx.fillStyle = banner.isCritical ? COLORS.alertCriticalBg : COLORS.alertNormalBg
  ctx.fillRect(boxX, boxY, boxW, boxH)

  ctx.fillStyle = COLORS.alertText
  ctx.font = 'bold 14px sans-serif'
  const label = banner.detail ? `${banner.title} ${banner.detail}` : banner.title
  // [UNVERIFIED] Verify fillText alignment/clipping on Mi Band 9 canvas 2D context.
  ctx.fillText(label.slice(0, 22), boxX + 8, boxY + 22)
}

function renderNavigationFrame(ctx, payload) {
  if (!ctx) return false

  // 1. Pure black AMOLED background
  ctx.fillStyle = COLORS.background
  ctx.fillRect(0, 0, CANVAS_WIDTH, CANVAS_HEIGHT)

  // 2. Subtle orientation ring centered on vehicle anchor
  ctx.beginPath()
  ctx.strokeStyle = COLORS.radarRing
  ctx.lineWidth = 1
  if (typeof ctx.arc === 'function') {
    ctx.arc(VEHICLE_X, VEHICLE_Y, 56, 0, Math.PI * 2)
    ctx.stroke()
  }

  // 3. Surrounding road grid (Google Maps Dark Mode slate gray)
  const mapData = payload && payload.map ? payload.map : null
  if (mapData && Array.isArray(mapData.roads)) {
    for (let i = 0; i < mapData.roads.length; i += 1) {
      drawPolyline(ctx, mapData.roads[i], COLORS.road, 3)
    }
  }

  // 4. Active route polyline (Google Blue casing + bright blue core)
  if (mapData && Array.isArray(mapData.route) && mapData.route.length >= 2) {
    drawPolyline(ctx, mapData.route, COLORS.routeCasing, 7)
    drawPolyline(ctx, mapData.route, COLORS.routeCore, 5)
  }

  // 5. Vehicle Heading-Up chevron fixed at (96, 200)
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
