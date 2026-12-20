import { existsSync, mkdirSync, readdirSync, readFileSync, writeFileSync } from "node:fs";
import { resolve } from "node:path";
import { DatabaseSync } from "node:sqlite";

interface AreaRow {
  zone_id: string;
  zone_name: string;
  geo_point_2d_lat: number;
  geo_point_2d_lon: number;
}

interface CoordRow {
  zone_id: string;
  latitude: number;
  longitude: number;
}

function pointInPolygon(lat: number, lon: number, poly: Array<[number, number]>): boolean {
  if (poly.length < 3) return false;
  let inside = false;
  for (let i = 0, j = poly.length - 1; i < poly.length; j = i++) {
    const [yi, xi] = poly[i]!;
    const [yj, xj] = poly[j]!;
    const intersect =
      yi > lat !== yj > lat && lon < ((xj - xi) * (lat - yi)) / (yj - yi + 1e-12) + xi;
    if (intersect) inside = !inside;
  }
  return inside;
}

function minPolygonDistanceMeters(
  polyA: Array<[number, number]>,
  polyB: Array<[number, number]>
): number {
  let minD = Infinity;
  for (const [latA, lonA] of polyA) {
    if (pointInPolygon(latA, lonA, polyB)) return 0;
    for (const [latB, lonB] of polyB) {
      const d = haversineMeters(latA, lonA, latB, lonB);
      if (d < minD) minD = d;
    }
  }
  for (const [latB, lonB] of polyB) {
    if (pointInPolygon(latB, lonB, polyA)) return 0;
  }
  return minD;
}

interface OsmNode {
  type: "node";
  id: number;
  lat: number;
  lon: number;
}

interface OsmWay {
  type: "way";
  id: number;
  nodes: number[];
  tags?: Record<string, string>;
}

interface OsmResponse {
  elements: Array<OsmNode | OsmWay>;
}

export interface StreetSegment {
  /** Street name (empty string if unnamed footway/path) */
  n: string;
  /** Length in meters (rounded integer) */
  d: number;
  /** Polyline coordinates [[lon, lat], ...] rounded to 5 decimals (~1.1m) */
  c: [number, number][];
}

export interface StreetRoutesBundle {
  version: number;
  generatedAt: string;
  segments: StreetSegment[];
  /**
   * Keyed by undirected pair `${a}|${b}` where `a < b`.
   * `d` = shortest street distance in meters.
   * `s` = signed 1-based segment indices (+(idx+1) = forward, -(idx+1) = reversed).
   */
  routes: Record<string, { d: number; s: number[] }>;
}

const RAW_OSM_CACHE = resolve(process.cwd(), "data/osm_roads_bologna.json");
const OUTPUT_PATH = resolve(process.cwd(), "public/data/street-routes.json");

// Bounding box covering all 81 Bologna Wi-Fi areas with generous routing margin
const BBOX = "44.462,11.250,44.558,11.415";

const OVERPASS_ENDPOINTS = [
  "https://overpass-api.de/api/interpreter",
  "https://overpass.kumi.systems/api/interpreter",
  "https://lz4.overpass-api.de/api/interpreter",
];

// Exclude highways unsuitable for urban walking/cycling/city-bus routing
const EXCLUDED_HIGHWAYS = new Set([
  "motorway",
  "motorway_link",
  "trunk",
  "trunk_link",
  "proposed",
  "construction",
  "abandoned",
  "disused",
  "raceway",
  "bus_guideway",
  "corridor",
  "elevator",
  "bridleway",
]);

function findLocalD1SqlitePath(): string | null {
  const dir = resolve(process.cwd(), ".wrangler/state/v3/d1/miniflare-D1DatabaseObject");
  if (!existsSync(dir)) return null;
  const entries = readdirSync(dir);
  const sqlite = entries.find((f) => f.endsWith(".sqlite"));
  return sqlite ? resolve(dir, sqlite) : null;
}

function haversineMeters(lat1: number, lon1: number, lat2: number, lon2: number): number {
  const R = 6_371_000;
  const toRad = (deg: number) => (deg * Math.PI) / 180;
  const dLat = toRad(lat2 - lat1);
  const dLon = toRad(lon2 - lon1);
  const a =
    Math.sin(dLat / 2) * Math.sin(dLat / 2) +
    Math.cos(toRad(lat1)) * Math.cos(toRad(lat2)) * Math.sin(dLon / 2) * Math.sin(dLon / 2);
  return 2 * R * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
}

function round5(n: number): number {
  return Math.round(n * 1e5) / 1e5;
}

/**
 * Douglas-Peucker polyline simplification (tolerance in meters) so corridors stay
 * visually smooth on Bologna streets while keeping the JSON bundle lightweight.
 */
function simplifyCoords(coords: [number, number][], toleranceMeters: number): [number, number][] {
  if (coords.length <= 2) return coords;

  const first = coords[0]!;
  const last = coords[coords.length - 1]!;
  const cosLat = Math.cos(((first[1] + last[1]) / 2) * (Math.PI / 180));
  const mPerDegLat = 111_320;
  const mPerDegLon = 111_320 * cosLat;

  const toXY = (pt: [number, number]): [number, number] => [
    (pt[0] - first[0]) * mPerDegLon,
    (pt[1] - first[1]) * mPerDegLat,
  ];

  const [ax, ay] = toXY(first);
  const [bx, by] = toXY(last);
  const dx = bx - ax;
  const dy = by - ay;
  const lenSq = dx * dx + dy * dy;

  let maxDist = 0;
  let splitIdx = 0;

  for (let i = 1; i < coords.length - 1; i++) {
    const [px, py] = toXY(coords[i]!);
    let dist: number;
    if (lenSq === 0) {
      dist = Math.hypot(px - ax, py - ay);
    } else {
      const t = Math.max(0, Math.min(1, ((px - ax) * dx + (py - ay) * dy) / lenSq));
      dist = Math.hypot(px - (ax + t * dx), py - (ay + t * dy));
    }
    if (dist > maxDist) {
      maxDist = dist;
      splitIdx = i;
    }
  }

  if (maxDist > toleranceMeters) {
    const left = simplifyCoords(coords.slice(0, splitIdx + 1), toleranceMeters);
    const right = simplifyCoords(coords.slice(splitIdx), toleranceMeters);
    return [...left.slice(0, -1), ...right];
  }
  return [first, last];
}

async function loadBolognaOsmRoads(): Promise<OsmResponse> {
  if (existsSync(RAW_OSM_CACHE)) {
    console.log(`Using cached OSM roads: ${RAW_OSM_CACHE}`);
    return JSON.parse(readFileSync(RAW_OSM_CACHE, "utf8")) as OsmResponse;
  }

  const query = `[out:json][timeout:90];
(
  way["highway"]["highway"!~"motorway|motorway_link|trunk|trunk_link|proposed|construction|abandoned|disused|raceway|bus_guideway|corridor|elevator|bridleway"]["access"!="private"](${BBOX});
);
(._;>;);
out body;`;

  let lastErr: unknown = null;
  for (const endpoint of OVERPASS_ENDPOINTS) {
    try {
      console.log(`Fetching Bologna OSM road network from ${endpoint}...`);
      const res = await fetch(endpoint, {
        method: "POST",
        headers: {
          "Content-Type": "application/x-www-form-urlencoded;charset=UTF-8",
          "User-Agent": "BolognaWiFiMap/2.0 (offline route precomputation)",
        },
        body: `data=${encodeURIComponent(query)}`,
      });
      if (!res.ok) {
        throw new Error(`HTTP ${res.status} ${res.statusText}`);
      }
      const text = await res.text();
      const parsed = JSON.parse(text) as OsmResponse;
      if (!parsed.elements || parsed.elements.length === 0) {
        throw new Error("Empty Overpass response");
      }
      mkdirSync(resolve(process.cwd(), "data"), { recursive: true });
      writeFileSync(RAW_OSM_CACHE, text, "utf8");
      console.log(`Saved ${parsed.elements.length} OSM elements to ${RAW_OSM_CACHE}`);
      return parsed;
    } catch (err) {
      lastErr = err;
      console.warn(`Overpass endpoint failed (${endpoint}):`, err);
    }
  }
  throw new Error(`Failed to fetch Bologna OSM roads: ${String(lastErr)}`);
}

interface RawAdjEdge {
  to: number;
  dist: number;
  name: string;
}

class MinHeap {
  private items: Array<{ node: number; dist: number }> = [];

  get size(): number {
    return this.items.length;
  }

  push(node: number, dist: number): void {
    this.items.push({ node, dist });
    let i = this.items.length - 1;
    while (i > 0) {
      const p = (i - 1) >> 1;
      if (this.items[p]!.dist <= this.items[i]!.dist) break;
      const tmp = this.items[p]!;
      this.items[p] = this.items[i]!;
      this.items[i] = tmp;
      i = p;
    }
  }

  pop(): { node: number; dist: number } | undefined {
    if (this.items.length === 0) return undefined;
    const top = this.items[0]!;
    const last = this.items.pop()!;
    if (this.items.length > 0) {
      this.items[0] = last;
      let i = 0;
      const len = this.items.length;
      while (true) {
        const l = 2 * i + 1;
        const r = l + 1;
        let smallest = i;
        if (l < len && this.items[l]!.dist < this.items[smallest]!.dist) smallest = l;
        if (r < len && this.items[r]!.dist < this.items[smallest]!.dist) smallest = r;
        if (smallest === i) break;
        const tmp = this.items[i]!;
        this.items[i] = this.items[smallest]!;
        this.items[smallest] = tmp;
        i = smallest;
      }
    }
    return top;
  }
}

async function main() {
  const dbPath = findLocalD1SqlitePath();
  if (!dbPath) {
    console.error("Local Wrangler D1 SQLite database not found. Run `npm run sync` first.");
    process.exit(1);
  }

  const db = new DatabaseSync(dbPath, { readOnly: true });
  const areas = db
    .prepare(
      "SELECT zone_id, zone_name, geo_point_2d_lat, geo_point_2d_lon FROM areas ORDER BY zone_id"
    )
    .all() as unknown as AreaRow[];

  const coordRows = db
    .prepare('SELECT zone_id, latitude, longitude FROM coordinates ORDER BY zone_id, "order"')
    .all() as unknown as CoordRow[];
  const areaPolygons = new Map<string, Array<[number, number]>>();
  for (const r of coordRows) {
    let poly = areaPolygons.get(r.zone_id);
    if (!poly) {
      poly = [];
      areaPolygons.set(r.zone_id, poly);
    }
    poly.push([r.latitude, r.longitude]);
  }

  // Also read all historically active O-D pairs (plus we compute all pairs within 5.5km)
  const activePairsRows = db
    .prepare(
      `SELECT DISTINCT
         CASE WHEN zone_id_from < zone_id_to THEN zone_id_from ELSE zone_id_to END AS a,
         CASE WHEN zone_id_from < zone_id_to THEN zone_id_to ELSE zone_id_from END AS b
       FROM movements
       WHERE zone_id_from != zone_id_to`
    )
    .all() as unknown as Array<{ a: string; b: string }>;

  const targetPairs = new Set<string>();
  for (const row of activePairsRows) {
    targetPairs.add(`${row.a}|${row.b}`);
  }
  // Precompute all pairs within 5.5 km as well so any newly emerging movement pair in future data is covered!
  for (let i = 0; i < areas.length; i++) {
    for (let j = i + 1; j < areas.length; j++) {
      const a = areas[i]!;
      const b = areas[j]!;
      const d = haversineMeters(
        a.geo_point_2d_lat,
        a.geo_point_2d_lon,
        b.geo_point_2d_lat,
        b.geo_point_2d_lon
      );
      if (d <= 5500) {
        targetPairs.add(`${a.zone_id}|${b.zone_id}`);
      }
    }
  }
  console.log(
    `Loaded ${areas.length} Bologna Wi-Fi areas (${activePairsRows.length} historical O-D pairs, ${targetPairs.size} total precomputed pairs).`
  );

  const osm = await loadBolognaOsmRoads();

  // Index OSM nodes -> compact integer index
  const osmNodeCoords = new Map<number, [number, number]>();
  for (const el of osm.elements) {
    if (el.type === "node") {
      osmNodeCoords.set(el.id, [el.lon, el.lat]);
    }
  }

  const osmIdToIdx = new Map<number, number>();
  const nodeCoords: [number, number][] = [];
  const adj: RawAdjEdge[][] = [];

  const getNodeIdx = (osmId: number): number | null => {
    const existing = osmIdToIdx.get(osmId);
    if (existing !== undefined) return existing;
    const c = osmNodeCoords.get(osmId);
    if (!c) return null;
    const idx = nodeCoords.length;
    osmIdToIdx.set(osmId, idx);
    nodeCoords.push(c);
    adj.push([]);
    return idx;
  };

  let wayCount = 0;
  for (const el of osm.elements) {
    if (el.type !== "way" || !el.nodes || el.nodes.length < 2) continue;
    const hw = el.tags?.["highway"] ?? "";
    if (!hw || EXCLUDED_HIGHWAYS.has(hw)) continue;
    if (el.tags?.["foot"] === "no" && el.tags?.["bicycle"] === "no") continue;

    wayCount++;
    const name = (el.tags?.["name"] ?? el.tags?.["ref"] ?? "").trim();

    // Slight preference (factor 1.0) for real streets/pedestrian paths over tiny service/steps shortcuts
    const weightFactor =
      hw === "steps" ? 1.35 : hw === "service" || hw === "track" ? 1.15 : 1.0;

    for (let i = 0; i < el.nodes.length - 1; i++) {
      const u = getNodeIdx(el.nodes[i]!);
      const v = getNodeIdx(el.nodes[i + 1]!);
      if (u === null || v === null || u === v) continue;
      const cu = nodeCoords[u]!;
      const cv = nodeCoords[v]!;
      const rawDist = haversineMeters(cu[1], cu[0], cv[1], cv[0]);
      if (rawDist <= 0.1) continue;
      const weighted = rawDist * weightFactor;
      adj[u]!.push({ to: v, dist: weighted, name });
      adj[v]!.push({ to: u, dist: weighted, name });
    }
  }

  console.log(`Built OSM graph: ${wayCount} ways, ${nodeCoords.length} nodes.`);

  // Find largest connected component via BFS so no zone snaps to a disconnected courtyard/island
  const compId = new Int32Array(nodeCoords.length).fill(-1);
  let bestComp = -1;
  let bestCompSize = 0;
  let nextComp = 0;

  for (let i = 0; i < nodeCoords.length; i++) {
    if (compId[i] !== -1 || adj[i]!.length === 0) continue;
    const q: number[] = [i];
    compId[i] = nextComp;
    let head = 0;
    while (head < q.length) {
      const cur = q[head++]!;
      for (const e of adj[cur]!) {
        if (compId[e.to] === -1) {
          compId[e.to] = nextComp;
          q.push(e.to);
        }
      }
    }
    if (q.length > bestCompSize) {
      bestCompSize = q.length;
      bestComp = nextComp;
    }
    nextComp++;
  }
  console.log(`Main connected component: ${bestCompSize} / ${nodeCoords.length} nodes.`);

  // Snap each of the 81 Bologna areas to MULTIPLE entry nodes around/inside its Wi-Fi polygon
  // (using a virtual zone centroid node) so routes always exit on the optimal side of a park/building
  // instead of looping around the entire perimeter!
  const mainNodes: number[] = [];
  for (let i = 0; i < nodeCoords.length; i++) {
    if (compId[i] === bestComp) mainNodes.push(i);
  }

  const areaVirtualNode = new Map<string, number>();
  const areaPortalNodes = new Map<string, Set<number>>();

  for (const area of areas) {
    const poly = areaPolygons.get(area.zone_id) ?? [];
    const scored: Array<{ ni: number; dist: number; inside: boolean }> = [];

    for (const ni of mainNodes) {
      const c = nodeCoords[ni]!;
      // Quick bounding filter (~220m)
      if (
        Math.abs(c[1] - area.geo_point_2d_lat) > 0.0022 ||
        Math.abs(c[0] - area.geo_point_2d_lon) > 0.003
      ) {
        continue;
      }
      const d = haversineMeters(area.geo_point_2d_lat, area.geo_point_2d_lon, c[1], c[0]);
      const inside = poly.length >= 3 && pointInPolygon(c[1], c[0], poly);
      let nearPolyEdge = false;
      if (!inside && d <= 160 && poly.length > 0) {
        for (const [pLat, pLon] of poly) {
          if (haversineMeters(pLat, pLon, c[1], c[0]) <= 38) {
            nearPolyEdge = true;
            break;
          }
        }
      }
      if (inside || nearPolyEdge || d <= 120) {
        scored.push({ ni, dist: d, inside });
      }
    }

    scored.sort((a, b) => a.dist - b.dist);
    if (scored.length === 0) {
      // Fallback: find absolute nearest main-component node
      let bestNi = mainNodes[0]!;
      let bestDist = Infinity;
      for (const ni of mainNodes) {
        const c = nodeCoords[ni]!;
        const d = haversineMeters(area.geo_point_2d_lat, area.geo_point_2d_lon, c[1], c[0]);
        if (d < bestDist) {
          bestDist = d;
          bestNi = ni;
        }
      }
      scored.push({ ni: bestNi, dist: bestDist, inside: false });
    }

    const vIdx = nodeCoords.length;
    nodeCoords.push([area.geo_point_2d_lon, area.geo_point_2d_lat]);
    adj.push([]);
    areaVirtualNode.set(area.zone_id, vIdx);

    const portals = new Set<number>();
    const picked = scored.slice(0, 18);
    for (const p of picked) {
      portals.add(p.ni);
      // Connect virtual centroid -> street portal (one-way out / in via bidirectional weighted edge)
      // Slight discount inside polygon so exiting on the near side of a large park/building is free of bias
      const portalDist = Math.max(1, p.inside ? p.dist * 0.75 : p.dist);
      adj[vIdx]!.push({ to: p.ni, dist: portalDist, name: "" });
      adj[p.ni]!.push({ to: vIdx, dist: portalDist, name: "" });
    }
    areaPortalNodes.set(area.zone_id, portals);
  }

  // Run Dijkstra from each area's virtual node and reconstruct shortest street node sequences
  const rawPaths = new Map<string, { nodes: number[]; distMeters: number }>();
  const directWalkPairs = new Map<string, { from: [number, number]; to: [number, number]; distMeters: number }>();
  const usedUndirectedEdge = new Set<string>();
  const edgeNames = new Map<string, string>();
  const nodeUsageDegree = new Map<number, Set<number>>();
  const virtualNodeSet = new Set<number>(areaVirtualNode.values());

  const edgeKey = (u: number, v: number) => (u < v ? `${u}:${v}` : `${v}:${u}`);

  for (let i = 0; i < areas.length; i++) {
    const fromArea = areas[i]!;
    const startV = areaVirtualNode.get(fromArea.zone_id)!;

    // Collect targets j > i that need routing from this source
    const targets: AreaRow[] = [];
    for (let j = i + 1; j < areas.length; j++) {
      const toArea = areas[j]!;
      if (targetPairs.has(`${fromArea.zone_id}|${toArea.zone_id}`)) {
        targets.push(toArea);
      }
    }
    if (targets.length === 0) continue;

    const dist = new Float64Array(nodeCoords.length).fill(Infinity);
    const prev = new Int32Array(nodeCoords.length).fill(-1);
    const prevName = new Array<string>(nodeCoords.length).fill("");
    const heap = new MinHeap();

    dist[startV] = 0;
    heap.push(startV, 0);

    while (heap.size > 0) {
      const cur = heap.pop()!;
      if (cur.dist > dist[cur.node]!) continue;
      // Do not route *through* other zones' virtual centroid nodes (shortcuts across buildings!)
      if (cur.node !== startV && virtualNodeSet.has(cur.node)) continue;

      for (const e of adj[cur.node]!) {
        const nd = cur.dist + e.dist;
        if (nd < dist[e.to]!) {
          dist[e.to] = nd;
          prev[e.to] = cur.node;
          prevName[e.to] = e.name;
          heap.push(e.to, nd);
        }
      }
    }

    const polyFrom = areaPolygons.get(fromArea.zone_id) ?? [];

    for (const toArea of targets) {
      const endV = areaVirtualNode.get(toArea.zone_id)!;
      const pairKey = `${fromArea.zone_id}|${toArea.zone_id}`;
      const havDist = haversineMeters(
        fromArea.geo_point_2d_lat,
        fromArea.geo_point_2d_lon,
        toArea.geo_point_2d_lat,
        toArea.geo_point_2d_lon
      );

      // Reconstruct path, trimming virtual centroid endpoints so corridor geometry stays strictly on real streets
      const fullPath: number[] = [];
      if (Number.isFinite(dist[endV]!)) {
        let cur = endV;
        while (cur !== -1) {
          fullPath.push(cur);
          if (cur === startV) break;
          cur = prev[cur]!;
        }
        fullPath.reverse();
      }

      const streetPath = fullPath.filter((n) => !virtualNodeSet.has(n));

      // Compute true physical street length (including short centroid-to-street entry/exit if endpoints differ)
      let streetDist = 0;
      for (let k = 0; k < streetPath.length - 1; k++) {
        const cu = nodeCoords[streetPath[k]!]!;
        const cv = nodeCoords[streetPath[k + 1]!]!;
        streetDist += haversineMeters(cu[1], cu[0], cv[1], cv[0]);
      }

      // Check if these two zones are immediately adjacent / inside the same park or complex
      // (e.g. Museo della Tappezzeria & Biblioteca Tassinari in Parco Villa Spada, Palazzo d'Accursio & Salaborsa)
      // where OSM lacks a courtyard/lawn footpath, causing an artificial perimeter detour.
      const polyTo = areaPolygons.get(toArea.zone_id) ?? [];
      const polyGap =
        polyFrom.length > 0 && polyTo.length > 0
          ? minPolygonDistanceMeters(polyFrom, polyTo)
          : havDist;
      const isDirectWalkNeeded =
        streetPath.length < 2 ||
        (havDist <= 180 && (polyGap <= 45 || streetDist > havDist * 2.0)) ||
        (polyGap <= 25 && streetDist > havDist * 1.9);

      if (isDirectWalkNeeded) {
        directWalkPairs.set(pairKey, {
          from: [fromArea.geo_point_2d_lon, fromArea.geo_point_2d_lat],
          to: [toArea.geo_point_2d_lon, toArea.geo_point_2d_lat],
          distMeters: Math.max(15, Math.round(havDist)),
        });
        continue;
      }

      for (let k = 0; k < streetPath.length - 1; k++) {
        const u = streetPath[k]!;
        const v = streetPath[k + 1]!;
        const ek = edgeKey(u, v);
        usedUndirectedEdge.add(ek);
        if (!edgeNames.has(ek)) {
          const nm = prevName[v] || adj[u]!.find((x) => x.to === v)?.name || "";
          edgeNames.set(ek, nm);
        }
        let su = nodeUsageDegree.get(u);
        if (!su) {
          su = new Set();
          nodeUsageDegree.set(u, su);
        }
        su.add(v);
        let sv = nodeUsageDegree.get(v);
        if (!sv) {
          sv = new Set();
          nodeUsageDegree.set(v, sv);
        }
        sv.add(u);
      }

      rawPaths.set(pairKey, {
        nodes: streetPath,
        distMeters: Math.max(Math.round(havDist), Math.round(streetDist)),
      });
    }
  }

  console.log(
    `Computed ${rawPaths.size} street routes + ${directWalkPairs.size} direct plaza/park walkways using ${usedUndirectedEdge.size} raw OSM edges.`
  );

  // Mark terminal/junction nodes in the traversed subgraph
  const areaAnchorSet = new Set<number>();
  for (const portals of areaPortalNodes.values()) {
    for (const p of portals) areaAnchorSet.add(p);
  }
  const isJunction = new Set<number>();

  for (const [node, neighbors] of nodeUsageDegree.entries()) {
    if (areaAnchorSet.has(node) || neighbors.size !== 2) {
      isJunction.add(node);
      continue;
    }
    const [n1, n2] = Array.from(neighbors);
    const name1 = edgeNames.get(edgeKey(node, n1!)) ?? "";
    const name2 = edgeNames.get(edgeKey(node, n2!)) ?? "";
    if (name1 !== name2) {
      isJunction.add(node);
    }
  }

  // Collapse degree-2 same-street chains between junctions into compact StreetSegments!
  const segments: StreetSegment[] = [];
  // Map directed micro-edge `u->v` to signed 1-based segment index
  const directedMicroToSeg = new Map<string, number>();
  const visitedMicroEdge = new Set<string>();

  for (const startJ of isJunction) {
    const neighbors = nodeUsageDegree.get(startJ);
    if (!neighbors) continue;

    for (const nextN of neighbors) {
      const firstEk = edgeKey(startJ, nextN);
      if (visitedMicroEdge.has(firstEk)) continue;

      const chain: number[] = [startJ, nextN];
      visitedMicroEdge.add(firstEk);

      let prevN = startJ;
      let curN = nextN;
      while (!isJunction.has(curN)) {
        const curNeighbors = Array.from(nodeUsageDegree.get(curN)!);
        const nxt = curNeighbors[0] === prevN ? curNeighbors[1]! : curNeighbors[0]!;
        const ek = edgeKey(curN, nxt);
        if (visitedMicroEdge.has(ek)) break;
        visitedMicroEdge.add(ek);
        chain.push(nxt);
        prevN = curN;
        curN = nxt;
      }

      // Compute exact chain length & simplified polyline
      let chainDist = 0;
      const rawCoords: [number, number][] = [];
      for (let k = 0; k < chain.length; k++) {
        const c = nodeCoords[chain[k]!]!;
        rawCoords.push([c[0], c[1]]);
        if (k > 0) {
          const prevC = nodeCoords[chain[k - 1]!]!;
          chainDist += haversineMeters(prevC[1], prevC[0], c[1], c[0]);
        }
      }
      const simplified = simplifyCoords(rawCoords, 4.5).map(
        ([lon, lat]): [number, number] => [round5(lon), round5(lat)]
      );
      const segName = edgeNames.get(firstEk) ?? "";
      const segIdx = segments.length;
      segments.push({
        n: segName,
        d: Math.round(chainDist),
        c: simplified,
      });

      const signedForward = segIdx + 1;
      for (let k = 0; k < chain.length - 1; k++) {
        const u = chain[k]!;
        const v = chain[k + 1]!;
        directedMicroToSeg.set(`${u}->${v}`, signedForward);
        directedMicroToSeg.set(`${v}->${u}`, -signedForward);
      }
    }
  }

  // Convert each raw node-path into a compact signed segment-index sequence
  const routes: Record<string, { d: number; s: number[] }> = {};
  for (const [pairKey, { nodes, distMeters }] of rawPaths.entries()) {
    const segSeq: number[] = [];
    for (let k = 0; k < nodes.length - 1; k++) {
      const signed = directedMicroToSeg.get(`${nodes[k]}->${nodes[k + 1]}`);
      if (signed === undefined) continue;
      if (segSeq.length === 0 || segSeq[segSeq.length - 1] !== signed) {
        segSeq.push(signed);
      }
    }
    if (segSeq.length > 0) {
      routes[pairKey] = { d: distMeters, s: segSeq };
    }
  }

  // Append direct plaza/park walkway segments for adjacent zones
  for (const [pairKey, dw] of directWalkPairs.entries()) {
    const segIdx = segments.length;
    segments.push({
      n: "",
      d: dw.distMeters,
      c: [
        [round5(dw.from[0]), round5(dw.from[1])],
        [round5(dw.to[0]), round5(dw.to[1])],
      ],
    });
    routes[pairKey] = { d: dw.distMeters, s: [segIdx + 1] };
  }

  const bundle: StreetRoutesBundle = {
    version: 1,
    generatedAt: new Date().toISOString(),
    segments,
    routes,
  };

  mkdirSync(resolve(process.cwd(), "public/data"), { recursive: true });
  const json = JSON.stringify(bundle);
  writeFileSync(OUTPUT_PATH, json, "utf8");

  console.log(
    `Wrote ${OUTPUT_PATH}: ${segments.length} corridor segments, ${Object.keys(routes).length} routes (${(json.length / 1024).toFixed(1)} KB uncompressed).`
  );
}

main().catch((err) => {
  console.error(err);
  process.exit(1);
});
