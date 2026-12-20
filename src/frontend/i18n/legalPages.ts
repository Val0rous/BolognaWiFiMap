import en, { type MessageSchema } from "./en";
import it from "./it";

export type StaticLegalPage = "privacy" | "terms" | "thanks";

function esc(text: string): string {
  return text
    .replaceAll("&", "&amp;")
    .replaceAll("<", "&lt;")
    .replaceAll(">", "&gt;")
    .replaceAll('"', "&quot;")
    .replaceAll("'", "&#39;");
}

function renderCards(page: StaticLegalPage, msg: MessageSchema): string {
  const l = msg.legal;
  if (page === "privacy") {
    return `
      <div class="page-head">
        <h1>${esc(l.privacyTitle)}</h1>
        <span class="chip">${esc(l.privacyUpdated)}</span>
      </div>
      <section class="card">
        <h2>${esc(l.privacyZeroTitle)}</h2>
        <p>${esc(l.privacyZeroBody)}</p>
      </section>
      <section class="card">
        <h2>${esc(l.privacyLocalTitle)}</h2>
        <p>${esc(l.privacyLocalBody)}</p>
      </section>
      <section class="card">
        <h2>${esc(l.privacyEdgeTitle)}</h2>
        <p>${esc(l.privacyEdgeBody)}</p>
      </section>
      <section class="card">
        <h2>${esc(l.privacyDataTitle)}</h2>
        <p>${esc(l.privacyDataBody)}</p>
      </section>
    `;
  }

  if (page === "terms") {
    return `
      <div class="page-head">
        <h1>${esc(l.termsTitle)}</h1>
      </div>
      <section class="card">
        <h2>${esc(l.termsLicenseTitle)}</h2>
        <p>${esc(l.termsLicenseBody)}</p>
      </section>
      <section class="card">
        <h2>${esc(l.termsDisclaimerTitle)}</h2>
        <p>${esc(l.termsDisclaimerBody)}</p>
      </section>
      <section class="card">
        <h2>${esc(l.termsThirdPartyTitle)}</h2>
        <p>${esc(l.termsThirdPartyBody)}</p>
      </section>
      <section class="card">
        <h2>${esc(l.termsContactTitle)}</h2>
        <p>${esc(l.termsContactBody)}</p>
        <p class="cta-row">
          <a class="pill-btn" href="https://github.com/Val0rous/BolognaWiFiMap/issues" target="_blank" rel="noopener noreferrer">
            ${esc(l.openGithubIssues)}
          </a>
        </p>
      </section>
    `;
  }

  return `
    <div class="page-head">
      <h1>${esc(l.thanksTitle)}</h1>
    </div>
    <p class="intro">${esc(l.thanksIntro)}</p>
    <section class="card">
      <h2>${esc(l.thanksOpenDataTitle)}</h2>
      <p>${esc(l.thanksOpenDataBody)}</p>
    </section>
    <section class="card">
      <h2>${esc(l.thanksMapsTitle)}</h2>
      <p>${esc(l.thanksMapsBody)}</p>
    </section>
    <section class="card">
      <h2>${esc(l.thanksEcosystemTitle)}</h2>
      <p>${esc(l.thanksEcosystemBody)}</p>
    </section>
  `;
}

function pageTitle(page: StaticLegalPage, msg: MessageSchema): string {
  if (page === "privacy") return `${msg.legal.privacyTitle} — ${msg.app.title}`;
  if (page === "terms") return `${msg.legal.termsTitle} — ${msg.app.title}`;
  return `${msg.legal.thanksTitle} — ${msg.app.title}`;
}

function pageDescription(page: StaticLegalPage, msg: MessageSchema): string {
  if (page === "privacy") return msg.legal.privacyZeroBody;
  if (page === "terms") return msg.legal.termsLicenseBody;
  return msg.legal.thanksIntro;
}

/**
 * Generates a self-contained, JS-free-readable M3E static HTML page directly from
 * `en.ts` and `it.ts` so store crawlers (Google Play / App Store) and direct visitors
 * always receive up-to-date, DRY legal & acknowledgement pages with HTTP 200 OK.
 */
export function renderStaticLegalPage(page: StaticLegalPage): string {
  const title = pageTitle(page, en);
  const desc = pageDescription(page, en);

  const navLink = (target: StaticLegalPage, labelEn: string, labelIt: string) => {
    const active = target === page ? ' class="tab active" aria-current="page"' : ' class="tab"';
    return `<a href="/${target}"${active}><span data-lang="en">${esc(labelEn)}</span><span data-lang="it">${esc(labelIt)}</span></a>`;
  };

  return `<!DOCTYPE html>
<html lang="en" data-active-lang="en">
  <head>
    <meta charset="UTF-8" />
    <meta name="viewport" content="width=device-width, initial-scale=1.0" />
    <title>${esc(title)}</title>
    <meta name="description" content="${esc(desc)}" />
    <meta name="theme-color" content="#f8f9fc" media="(prefers-color-scheme: light)" />
    <meta name="theme-color" content="#111318" media="(prefers-color-scheme: dark)" />
    <link rel="icon" type="image/svg+xml" href="/icons/favicon.svg" />
    <link rel="apple-touch-icon" sizes="180x180" href="/icons/apple-touch-icon.png" />
    <style>
      :root {
        --bg: #f8f9fc;
        --surface: #ffffff;
        --surface-2: #eff2f8;
        --surface-3: #e6eaf2;
        --text: #181c22;
        --muted: #444b57;
        --outline: rgba(115, 123, 137, 0.3);
        --primary: #1976d2;
        --primary-container: #d7e7ff;
        --on-primary-container: #001d3b;
        color-scheme: light dark;
      }
      @media (prefers-color-scheme: dark) {
        :root {
          --bg: #111318;
          --surface: #181b22;
          --surface-2: #1d212a;
          --surface-3: #262b36;
          --text: #e4e7ef;
          --muted: #a8b0c0;
          --outline: rgba(168, 176, 192, 0.24);
          --primary: #8cc4ff;
          --primary-container: #0c4882;
          --on-primary-container: #d7e7ff;
        }
      }
      * { box-sizing: border-box; }
      body {
        margin: 0;
        min-height: 100dvh;
        font-family: -apple-system, BlinkMacSystemFont, "Segoe UI", Roboto, sans-serif;
        background: var(--bg);
        color: var(--text);
        line-height: 1.55;
      }
      .wrap {
        max-width: 680px;
        margin: 0 auto;
        padding: 20px 16px 48px;
      }
      header {
        display: flex;
        align-items: center;
        justify-content: space-between;
        flex-wrap: wrap;
        gap: 12px;
        padding: 12px 16px;
        border-radius: 24px;
        background: var(--surface);
        border: 1px solid var(--outline);
        margin-bottom: 16px;
      }
      .brand {
        display: inline-flex;
        align-items: center;
        gap: 10px;
        text-decoration: none;
        color: var(--text);
        font-weight: 700;
        font-size: 16px;
      }
      .brand img {
        width: 30px;
        height: 30px;
        border-radius: 9px;
      }
      .header-right {
        display: inline-flex;
        align-items: center;
        gap: 8px;
      }
      .lang-switch {
        display: inline-flex;
        padding: 3px;
        border-radius: 999px;
        background: var(--surface-2);
        border: 1px solid var(--outline);
      }
      .lang-switch button {
        border: none;
        background: transparent;
        color: var(--muted);
        font-size: 12px;
        font-weight: 700;
        padding: 5px 10px;
        border-radius: 999px;
        cursor: pointer;
      }
      .lang-switch button.active {
        background: var(--primary-container);
        color: var(--on-primary-container);
      }
      .pill-btn {
        display: inline-flex;
        align-items: center;
        gap: 6px;
        height: 34px;
        padding: 0 14px;
        border-radius: 999px;
        background: var(--primary-container);
        color: var(--on-primary-container);
        text-decoration: none;
        font-size: 13px;
        font-weight: 700;
      }
      nav.tabs {
        display: flex;
        gap: 4px;
        padding: 4px;
        border-radius: 999px;
        background: var(--surface-2);
        border: 1px solid var(--outline);
        margin-bottom: 18px;
      }
      nav.tabs .tab {
        flex: 1;
        text-align: center;
        padding: 8px 10px;
        border-radius: 999px;
        text-decoration: none;
        color: var(--muted);
        font-size: 13px;
        font-weight: 600;
      }
      nav.tabs .tab.active {
        background: var(--primary-container);
        color: var(--on-primary-container);
        font-weight: 700;
      }
      .page-head {
        display: flex;
        align-items: center;
        justify-content: space-between;
        flex-wrap: wrap;
        gap: 8px;
        margin-bottom: 12px;
      }
      h1 {
        margin: 0;
        font-size: 22px;
        letter-spacing: -0.02em;
      }
      .chip {
        font-size: 12px;
        font-weight: 600;
        padding: 4px 10px;
        border-radius: 999px;
        background: var(--surface-2);
        color: var(--muted);
      }
      .intro {
        margin: 0 0 14px;
        color: var(--muted);
        font-size: 14.5px;
      }
      .card {
        padding: 16px 18px;
        border-radius: 20px;
        background: var(--surface);
        border: 1px solid var(--outline);
        margin-bottom: 12px;
      }
      .card h2 {
        margin: 0 0 6px;
        font-size: 12px;
        font-weight: 700;
        text-transform: uppercase;
        letter-spacing: 0.04em;
        color: var(--primary);
      }
      .card p {
        margin: 0;
        font-size: 14px;
        color: var(--muted);
      }
      .cta-row {
        margin-top: 10px !important;
      }
      footer {
        margin-top: 24px;
        text-align: center;
        font-size: 12px;
        color: var(--muted);
      }
      html[data-active-lang="en"] [data-lang="it"],
      html[data-active-lang="it"] [data-lang="en"] {
        display: none;
      }
    </style>
  </head>
  <body>
    <div class="wrap">
      <header>
        <a class="brand" href="/">
          <img src="/icons/icon-192.png" alt="${esc(en.app.title)}" width="30" height="30" />
          <span>${esc(en.app.title)}</span>
        </a>
        <div class="header-right">
          <div class="lang-switch" role="group" aria-label="Language">
            <button type="button" id="btn-en" class="active">EN</button>
            <button type="button" id="btn-it">IT</button>
          </div>
          <a class="pill-btn" href="/">
            <span data-lang="en">Open Map</span>
            <span data-lang="it">Apri Mappa</span>
          </a>
        </div>
      </header>

      <nav class="tabs" aria-label="${esc(en.legal.title)}">
        ${navLink("privacy", en.legal.privacyTab, it.legal.privacyTab)}
        ${navLink("terms", en.legal.termsTab, it.legal.termsTab)}
        ${navLink("thanks", en.legal.thanksTab, it.legal.thanksTab)}
      </nav>

      <main>
        <article data-lang="en" lang="en">
          ${renderCards(page, en)}
        </article>
        <article data-lang="it" lang="it">
          ${renderCards(page, it)}
        </article>
      </main>

      <footer>
        <span data-lang="en">${esc(en.guide.copyrightLine)}</span>
        <span data-lang="it">${esc(it.guide.copyrightLine)}</span>
      </footer>
    </div>

    <script>
      (function () {
        var root = document.documentElement;
        var btnEn = document.getElementById("btn-en");
        var btnIt = document.getElementById("btn-it");
        function setLang(lang) {
          var next = lang === "it" ? "it" : "en";
          root.setAttribute("data-active-lang", next);
          root.setAttribute("lang", next);
          btnEn.classList.toggle("active", next === "en");
          btnIt.classList.toggle("active", next === "it");
          try { localStorage.setItem("bwfm-locale", next); } catch (e) {}
        }
        var saved = null;
        try { saved = localStorage.getItem("bwfm-locale"); } catch (e) {}
        var initial = saved === "it" || saved === "en"
          ? saved
          : ((navigator.language || "").toLowerCase().startsWith("it") ? "it" : "en");
        setLang(initial);
        btnEn.addEventListener("click", function () { setLang("en"); });
        btnIt.addEventListener("click", function () { setLang("it"); });
      })();
    </script>
  </body>
</html>
`;
}
