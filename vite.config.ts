import { createReadStream, existsSync, statSync } from "node:fs";
import { resolve } from "node:path";
import { fileURLToPath, URL } from "node:url";
import { defineConfig, type Plugin } from "vite";
import vue from "@vitejs/plugin-vue";
import { cloudflare } from "@cloudflare/vite-plugin";
import { renderStaticLegalPage, type StaticLegalPage } from "./src/frontend/i18n/legalPages";

/**
 * Dev-only Vite middleware that serves local `data/tiles/*.pmtiles` at
 * `/local-tiles/bologna/*` with HTTP 206 Range Request support so PMTiles
 * work 100% offline locally without touching Cloudflare R2.
 */
function localPmtilesDevPlugin(): Plugin {
  const tilesDir = resolve(process.cwd(), "data/tiles");
  const prefix = "/local-tiles/bologna/";

  return {
    name: "local-pmtiles-dev-server",
    configureServer(server) {
      server.middlewares.use((req, res, next) => {
        const rawUrl = req.url?.split("?")[0];
        if (!rawUrl || !rawUrl.startsWith(prefix)) {
          return next();
        }

        const relName = rawUrl.slice(prefix.length);
        if (!relName || relName.includes("..") || relName.includes("/")) {
          res.statusCode = 400;
          res.end("Invalid tile path");
          return;
        }

        const filePath = resolve(tilesDir, relName);
        if (!existsSync(filePath)) {
          res.statusCode = 404;
          res.end("Tile file not found");
          return;
        }

        const stat = statSync(filePath);
        const totalSize = stat.size;
        const rangeHeader = req.headers.range;

        res.setHeader("Accept-Ranges", "bytes");
        res.setHeader("Content-Type", "application/octet-stream");
        res.setHeader("Access-Control-Allow-Origin", "*");

        if (req.method === "HEAD") {
          res.setHeader("Content-Length", totalSize);
          res.statusCode = 200;
          res.end();
          return;
        }

        if (rangeHeader && rangeHeader.startsWith("bytes=")) {
          const [startStr, endStr] = rangeHeader.slice(6).split("-");
          const start = startStr ? Number.parseInt(startStr, 10) : 0;
          const end = endStr ? Math.min(Number.parseInt(endStr, 10), totalSize - 1) : totalSize - 1;

          if (Number.isNaN(start) || Number.isNaN(end) || start > end || start >= totalSize) {
            res.statusCode = 416;
            res.setHeader("Content-Range", `bytes */${totalSize}`);
            res.end();
            return;
          }

          res.statusCode = 206;
          res.setHeader("Content-Range", `bytes ${start}-${end}/${totalSize}`);
          res.setHeader("Content-Length", end - start + 1);
          createReadStream(filePath, { start, end }).pipe(res);
          return;
        }

        res.statusCode = 200;
        res.setHeader("Content-Length", totalSize);
        createReadStream(filePath).pipe(res);
      });
    },
  };
}

/**
 * Emits standalone, crawler-friendly static HTML pages (`/privacy`, `/terms`, `/thanks`)
 * directly from `src/frontend/i18n/{en,it}.ts` at build time so copy stays 100% DRY
 * and Play Store / App Store bots can read them without executing JavaScript.
 */
function staticLegalPagesPlugin(): Plugin {
  const pages: StaticLegalPage[] = ["privacy", "terms", "thanks"];

  return {
    name: "static-legal-pages",
    apply: "build",
    generateBundle() {
      // Emit only into the client static assets bundle (not the SSR Worker bundle)
      if (this.environment && this.environment.name !== "client") return;
      for (const page of pages) {
        this.emitFile({
          type: "asset",
          fileName: `${page}.html`,
          source: renderStaticLegalPage(page),
        });
      }
    },
  };
}

export default defineConfig({
  server: {
    host: "0.0.0.0",
    port: 5173,
  },
  plugins: [localPmtilesDevPlugin(), staticLegalPagesPlugin(), vue(), cloudflare()],
  resolve: {
    alias: {
      "@": fileURLToPath(new URL("./src/frontend", import.meta.url)),
      "@shared": fileURLToPath(new URL("./src/shared", import.meta.url)),
      "@backend": fileURLToPath(new URL("./src/backend", import.meta.url)),
    },
  },
  build: {
    chunkSizeWarningLimit: 1200,
    rollupOptions: {
      output: {
        manualChunks(id) {
          if (
            id.includes("node_modules/maplibre-gl") ||
            id.includes("node_modules/pmtiles") ||
            id.includes("node_modules/@protomaps/")
          ) {
            return "vendor-map";
          }
        },
      },
    },
  },
});
