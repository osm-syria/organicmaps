// A recorded trip on the map, drawn like the trip map of the admin panel (syria-om-api
// admin/src/components/map/RouteMap.tsx). The app computes the speeds and colours (TripStyle.kt) and calls
// showTrip() with them once the page has loaded.
'use strict';

/** Screen distance between two direction arrows. */
var ARROW_SPACING_PX = 70;
/** How far from a recorded point a tap still picks it. */
// Room kept between the trip and the map's edges or the legend.
var FIT_EDGE_PX = 24;
// Height of a speed tooltip with its pointer.
var TIP_ROOM_PX = 70;
var TAP_RADIUS_PX = 32;

var map = L.map('map', {zoomControl: false, attributionControl: true});
map.attributionControl.setPrefix(false);
L.tileLayer('https://tile.openstreetmap.org/{z}/{x}/{y}.png', {
  maxZoom: 19,
  attribution: '&copy; <a href="https://www.openstreetmap.org/copyright">OpenStreetMap</a>',
}).addTo(map);
// The casing lives in its own pane under the overlay pane, so the coloured line stays on top of it.
map.createPane('casing').style.zIndex = '390';

function dot(cls) {
  return L.divIcon({className: '', html: '<span class="map-pin ' + cls + '"></span>', iconSize: [18, 18]});
}

function arrowIcon(angleDeg) {
  // An arrowhead pointing along +x, turned to the travel direction (screen angles: clockwise, y down).
  return L.divIcon({
    className: '',
    html:
      '<svg class="route-arrow" viewBox="0 0 20 20" width="20" height="20" style="transform:rotate(' +
      angleDeg.toFixed(1) +
      'deg)"><circle cx="10" cy="10" r="8.5"/><path d="M5.5 5l9.5 5-9.5 5 2.5-5z"/></svg>',
    iconSize: [20, 20],
    iconAnchor: [10, 10],
  });
}

/** Arrows every ARROW_SPACING_PX along the lines, in screen space so the spacing stays even at every zoom. */
function placeArrows(lines, layer) {
  layer.clearLayers();
  lines.forEach(function (line) {
    var pts = line.map(function (ll) {
      return map.latLngToLayerPoint(ll);
    });
    var untilNext = ARROW_SPACING_PX / 2;
    for (var i = 1; i < pts.length; i++) {
      var a = pts[i - 1];
      var b = pts[i];
      var len = a.distanceTo(b);
      if (len === 0) continue;
      var angle = (Math.atan2(b.y - a.y, b.x - a.x) * 180) / Math.PI;
      var along = untilNext;
      while (along <= len) {
        var p = L.point(a.x + ((b.x - a.x) * along) / len, a.y + ((b.y - a.y) * along) / len);
        L.marker(map.layerPointToLatLng(p), {icon: arrowIcon(angle), interactive: false, keyboard: false}).addTo(layer);
        along += ARROW_SPACING_PX;
      }
      untilNext = along - len;
    }
  });
}

function legend(trip) {
  var box = document.getElementById('legend');
  var bands = trip.bands
    .map(function (b) {
      return '<span><i style="background:' + b.color + '"></i>' + b.label + '</span>';
    })
    .join('');
  box.innerHTML = '<b></b><span class="bands" dir="ltr">' + bands + '</span>';
  box.firstChild.textContent = trip.legend;
  // The page stays left to right, as Leaflet places its tooltips wrongly in a right-to-left page.
  box.dir = trip.rtl ? 'rtl' : 'ltr';
  box.style[trip.rtl ? 'right' : 'left'] = '10px';
  box.hidden = false;
}

/** The speed and time of the recorded point nearest to a tap. */
function speedProbe(trip) {
  var tip = L.tooltip({direction: 'top', offset: [0, -8], className: 'speed-tip'});
  var probe = L.circleMarker([0, 0], {
    radius: 7,
    color: '#fff',
    weight: 2,
    fillColor: '#21242A',
    fillOpacity: 1,
    interactive: false,
  });
  map.on('click', function (e) {
    var best = -1;
    var bestD = TAP_RADIUS_PX * TAP_RADIUS_PX;
    trip.points.forEach(function (p, i) {
      var c = map.latLngToContainerPoint([p[0], p[1]]);
      var d = Math.pow(c.x - e.containerPoint.x, 2) + Math.pow(c.y - e.containerPoint.y, 2);
      if (d < bestD) {
        bestD = d;
        best = i;
      }
    });
    if (best < 0) {
      probe.remove();
      tip.remove();
      return;
    }
    var p = trip.points[best];
    var ll = L.latLng(p[0], p[1]);
    probe.setLatLng(ll).setStyle({fillColor: p[3]}).addTo(map);
    var content = document.createElement('div');
    content.dir = trip.rtl ? 'rtl' : 'ltr';
    var speed = document.createElement('b');
    speed.textContent = p[2];
    var time = document.createElement('span');
    time.textContent = p[4];
    content.appendChild(speed);
    content.appendChild(time);
    // Open below the point when the legend would cover a tooltip above it.
    var legendBox = document.getElementById('legend');
    var below = map.latLngToContainerPoint(ll).y < legendBox.offsetTop + legendBox.offsetHeight + TIP_ROOM_PX;
    tip.remove();
    tip.options.direction = below ? 'bottom' : 'top';
    tip.options.offset = [0, below ? 8 : -8];
    tip.setLatLng(ll).setContent(content).addTo(map);
  });
}

/**
 * trip: {dark, rtl, legend, bands: [{color, label}], runs: [{color, points: [[lat, lon]]}], lines: [[[lat, lon]]],
 * points: [[lat, lon, speedText, color, timeText]]}
 */
window.showTrip = function (trip) {
  document.documentElement.classList.toggle('dark', trip.dark);

  var lines = trip.lines.map(function (line) {
    return line.map(function (p) {
      return L.latLng(p[0], p[1]);
    });
  });
  var group = L.featureGroup().addTo(map);
  // Road casing under the trip, like the brand's road band.
  lines.forEach(function (line) {
    L.polyline(line, {pane: 'casing', color: '#21242A', weight: 9, opacity: 0.25, interactive: false}).addTo(group);
  });
  trip.runs.forEach(function (run) {
    L.polyline(run.points, {color: run.color, weight: 5, opacity: 0.95, interactive: false}).addTo(group);
  });
  var first = lines[0][0];
  var lastLine = lines[lines.length - 1];
  L.marker(first, {icon: dot('start'), interactive: false}).addTo(group);
  L.marker(lastLine[lastLine.length - 1], {icon: dot('end'), interactive: false}).addTo(group);
  // The legend comes first so that the trip is fitted below it, not under it.
  legend(trip);
  var box = document.getElementById('legend');
  map.fitBounds(group.getBounds(), {
    paddingTopLeft: [FIT_EDGE_PX, box.offsetTop + box.offsetHeight + FIT_EDGE_PX],
    paddingBottomRight: [FIT_EDGE_PX, FIT_EDGE_PX],
    maxZoom: 17,
    animate: false,
  });

  var arrows = L.layerGroup().addTo(map);
  var redraw = function () {
    placeArrows(lines, arrows);
  };
  redraw();
  map.on('zoomend', redraw);

  speedProbe(trip);
};
